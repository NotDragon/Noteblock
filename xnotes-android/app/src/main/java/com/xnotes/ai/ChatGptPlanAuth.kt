package com.xnotes.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAPublicKeySpec
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ChatGptSession(
    val clientId: String,
    val subject: String,
    val email: String,
    val idToken: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long,
    val scopes: Set<String>,
)

data class ChatGptRegistration(val clientId: String, val subject: String, val email: String, val planEnabled: Boolean)

/** Encrypted, no-backup storage for the single ChatGPT account currently connected to Xnotes. */
class ChatGptPlanSessionStore(private val directory: File) {
    private val file = AtomicFile(File(directory, "chatgpt-plan-session.bin"))
    private val registrationFile = AtomicFile(File(directory, "chatgpt-plan-registration.bin"))

    init { directory.mkdirs() }

    @Synchronized fun load(): ChatGptSession? {
        if (!file.baseFile.exists()) return null
        val blob = file.openRead().use { it.readBytes() }
        require(blob.size > 13) { "Saved ChatGPT sign-in data is unreadable. Sign in again." }
        val ivLength = blob[0].toInt() and 0xff
        require(ivLength in 12..16 && blob.size > ivLength + 1) { "Saved ChatGPT sign-in data is unreadable. Sign in again." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob.copyOfRange(1, ivLength + 1)))
        }
        val json = JSONObject(cipher.doFinal(blob.copyOfRange(ivLength + 1, blob.size)).toString(Charsets.UTF_8))
        return ChatGptSession(
            clientId = json.getString("client_id"), subject = json.getString("subject"),
            email = json.optString("email"), idToken = json.getString("id_token"),
            accessToken = json.getString("access_token"), refreshToken = json.getString("refresh_token"),
            expiresAtMillis = json.getLong("expires_at"),
            scopes = json.getJSONArray("scopes").let { array -> (0 until array.length()).map { array.getString(it) }.toSet() },
        )
    }

    @Synchronized fun save(session: ChatGptSession) {
        val json = JSONObject()
            .put("client_id", session.clientId).put("subject", session.subject).put("email", session.email)
            .put("id_token", session.idToken).put("access_token", session.accessToken)
            .put("refresh_token", session.refreshToken).put("expires_at", session.expiresAtMillis)
            .put("scopes", org.json.JSONArray(session.scopes.toList()))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        var stream: java.io.FileOutputStream? = null
        try {
            stream = file.startWrite()
            stream.write(byteArrayOf(cipher.iv.size.toByte()))
            stream.write(cipher.iv)
            stream.write(encrypted)
            file.finishWrite(stream)
            stream = null
        } catch (failure: Throwable) {
            stream?.let(file::failWrite)
            throw failure
        }
    }

    @Synchronized fun clear() { file.delete() }
    @Synchronized fun clearRegistration() { registrationFile.delete() }
    @Synchronized fun hasRegistration(): Boolean = registrationFile.baseFile.exists()

    @Synchronized fun loadRegistration(): ChatGptRegistration? {
        if (!registrationFile.baseFile.exists()) return null
        val json = readEncrypted(registrationFile)
        return ChatGptRegistration(json.getString("client_id"), json.getString("subject"), json.optString("email"), json.optBoolean("plan_enabled"))
    }

    @Synchronized fun saveRegistration(registration: ChatGptRegistration) {
        writeEncrypted(registrationFile, JSONObject()
            .put("client_id", registration.clientId).put("subject", registration.subject)
            .put("email", registration.email).put("plan_enabled", registration.planEnabled))
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }

    private fun readEncrypted(atomicFile: AtomicFile): JSONObject {
        val blob = atomicFile.openRead().use { it.readBytes() }
        require(blob.size > 13) { "Saved ChatGPT account data is unreadable." }
        val ivLength = blob[0].toInt() and 0xff
        require(ivLength in 12..16 && blob.size > ivLength + 1) { "Saved ChatGPT account data is unreadable." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob.copyOfRange(1, ivLength + 1)))
        }
        return JSONObject(cipher.doFinal(blob.copyOfRange(ivLength + 1, blob.size)).toString(Charsets.UTF_8))
    }

    private fun writeEncrypted(atomicFile: AtomicFile, json: JSONObject) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        var stream: java.io.FileOutputStream? = null
        try {
            stream = atomicFile.startWrite()
            stream.write(byteArrayOf(cipher.iv.size.toByte()))
            stream.write(cipher.iv)
            stream.write(encrypted)
            atomicFile.finishWrite(stream)
            stream = null
        } catch (failure: Throwable) {
            stream?.let(atomicFile::failWrite)
            throw failure
        }
    }

    companion object { private const val KEY_ALIAS = "com.xnotes.chatgpt.plan.v1" }
}

/** Implements OpenAI's public-client Sign in with ChatGPT flow for open-source applications. */
class ChatGptPlanAuth(private val context: Context, private val store: ChatGptPlanSessionStore) {
    fun hasSession(): Boolean = runCatching { store.load()?.let { "chatgpt.tokens.use.direct" in it.scopes } == true }.getOrDefault(false)
    fun hasStoredSession(): Boolean = File(context.noBackupFilesDir, "chatgpt-plan-session.bin").exists()
    fun hasRegistration(): Boolean = store.hasRegistration()
    fun accountEmail(): String = runCatching { store.load()?.email.orEmpty() }.getOrDefault("")
    private val refreshMutex = Mutex()

    suspend fun disconnect(): Boolean {
        return try {
            val session = store.load()
            if (session != null) withContext(Dispatchers.IO) {
                val endpoint = getJson(OPENID_CONFIG_URL).optString("revocation_endpoint")
                    .takeIf(String::isNotBlank) ?: throw IOException("No ChatGPT session revocation endpoint was provided.")
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                }
                try {
                    val body = mapOf(
                        "token" to session.refreshToken,
                        "token_type_hint" to "refresh_token",
                        "client_id" to session.clientId,
                    ).entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
                    connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    if (connection.responseCode !in 200..299) throw IOException("ChatGPT session revocation was not confirmed.")
                } finally { connection.disconnect() }
            }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        } finally {
            // Clear local credentials even if the device is offline. The caller reports whether
            // remote revocation was confirmed so the user can revoke in ChatGPT settings if needed.
            store.clear()
        }
    }

    suspend fun signIn() = withContext(Dispatchers.IO) {
        val existing = store.load()
        val registration = store.loadRegistration()
        val registeredClientId = existing?.clientId ?: registration?.clientId
        val hostId = hostId()
        val state = randomToken()
        val nonce = randomToken()
        val verifier = randomToken(48)
        val challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        loopbackServer().use { server ->
            server.soTimeout = CALLBACK_TIMEOUT_MS
            val redirect = "http://127.0.0.1:${server.localPort}/auth/callback"
            val registering = registeredClientId == null
            val authUri = Uri.parse(AUTH_URL).buildUpon()
                .appendQueryParameter("client_id", registeredClientId ?: DYNAMIC_CLIENT_ID)
                .apply {
                    if (registering) {
                        appendQueryParameter("agent_name_hint", "Xnotes")
                        appendQueryParameter("ext_agent_host_id", hostId)
                    } else {
                        if (existing != null) appendQueryParameter("id_token_hint", existing.idToken)
                        val email = existing?.email ?: registration?.email.orEmpty()
                        if (email.isNotBlank()) appendQueryParameter("login_hint", email)
                    }
                }
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("redirect_uri", redirect)
                .appendQueryParameter("scope", SCOPES)
                .appendQueryParameter("resource", RESOURCE)
                .appendQueryParameter("state", state)
                .appendQueryParameter("nonce", nonce)
                .appendQueryParameter("code_challenge_method", "S256")
                .appendQueryParameter("code_challenge", challenge)
                .apply {
                    // This is an explicit user attempt to enable ChatGPT plan access after a
                    // prior sign-in without the permission; ordinary authorization is not forced.
                    if (registeredClientId != null && (registration?.planEnabled == false || existing?.scopes?.contains("chatgpt.tokens.use.direct") == false)) {
                        appendQueryParameter("prompt", "consent")
                    }
                }
                .build()
            withContext(Dispatchers.Main.immediate) {
                context.startActivity(Intent(Intent.ACTION_VIEW, authUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            val callback = awaitCallback(server, state)
            callback["error"]?.let { code -> throw IOException(if (code == "access_denied") "ChatGPT plan access was not approved." else "ChatGPT sign-in failed: $code") }
            val code = callback["code"]?.takeIf(String::isNotBlank) ?: throw IOException("ChatGPT did not return an authorization code.")
            val issuedClientId = callback["client_id"]?.takeIf(String::isNotBlank) ?: registeredClientId
                ?: throw IOException("ChatGPT did not complete app registration.")
            if (registeredClientId != null && issuedClientId != registeredClientId) throw IOException("ChatGPT returned a different app registration. Disconnect and sign in again.")
            val token = postForm(TOKEN_URL, mapOf(
                "grant_type" to "authorization_code", "code" to code, "client_id" to issuedClientId,
                "code_verifier" to verifier, "redirect_uri" to redirect, "resource" to RESOURCE,
            ))
            val idToken = token.getString("id_token")
            val identity = verifyIdToken(idToken, issuedClientId, nonce)
            val scopes = token.optString("scope").split(' ').filter(String::isNotBlank).toSet()
            val previousSubject = existing?.subject ?: registration?.subject
            if (previousSubject != null && previousSubject != identity.first) throw IOException("The signed-in ChatGPT account changed. Clear the saved ChatGPT account before switching.")
            store.save(ChatGptSession(
                issuedClientId, identity.first, identity.second, idToken,
                token.getString("access_token"), token.getString("refresh_token"),
                System.currentTimeMillis() + token.optLong("expires_in", 3600) * 1000L, scopes,
            ))
            store.saveRegistration(ChatGptRegistration(issuedClientId, identity.first, identity.second, "chatgpt.tokens.use.direct" in scopes))
        }
    }

    suspend fun accessToken(): String {
        refreshMutex.lock()
        try {
            return withContext(Dispatchers.IO) {
        var session = store.load() ?: throw IOException("Sign in with ChatGPT in Preferences first.")
        if ("chatgpt.tokens.use.direct" !in session.scopes) throw IOException("ChatGPT plan access is not enabled. Sign in again in Preferences.")
        if (session.expiresAtMillis > System.currentTimeMillis() + 60_000L) return@withContext session.accessToken
        val refreshed = try {
            postForm(TOKEN_URL, mapOf(
                "grant_type" to "refresh_token", "refresh_token" to session.refreshToken,
                "client_id" to session.clientId, "resource" to RESOURCE,
            ))
        } catch (failure: IOException) {
            val error = failure.message.orEmpty()
            if (listOf("invalid_grant", "invalid_refresh_token", "token_expired", "refresh_token_expired", "refresh_token_invalidated", "refresh_token_reused")
                    .any { error.contains(it, ignoreCase = true) }) {
                store.clear()
                throw IOException("ChatGPT sign-in expired. Sign in again in Preferences.")
            }
            throw failure
        }
        val refreshedIdToken = refreshed.optString("id_token")
        val renewedIdToken = refreshedIdToken.ifBlank { session.idToken }
        if (refreshedIdToken.isNotBlank()) {
            val identity = verifyIdToken(refreshedIdToken, session.clientId, expectedNonce = null)
            if (identity.first != session.subject) throw IOException("ChatGPT account validation failed. Sign in again in Preferences.")
        }
        val scopes = refreshed.optString("scope").ifBlank { session.scopes.joinToString(" ") }.split(' ').filter(String::isNotBlank).toSet()
        if ("chatgpt.tokens.use.direct" !in scopes) throw IOException("ChatGPT plan access is no longer enabled. Sign in again in Preferences.")
        session = session.copy(
            idToken = renewedIdToken, accessToken = refreshed.getString("access_token"),
            refreshToken = refreshed.optString("refresh_token").ifBlank { session.refreshToken },
            expiresAtMillis = System.currentTimeMillis() + refreshed.optLong("expires_in", 3600) * 1000L,
            scopes = scopes,
        )
        store.save(session)
        session.accessToken
            }
        } finally {
            refreshMutex.unlock()
        }
    }

    private fun hostId(): String {
        val file = File(context.noBackupFilesDir, "chatgpt-agent-host-id")
        if (file.exists()) return file.readText().trim().takeIf(String::isNotBlank) ?: "urn:uuid:${UUID.randomUUID()}".also(file::writeText)
        val value = "urn:uuid:${UUID.randomUUID()}"
        file.writeText(value)
        return value
    }

    private fun loopbackServer(): ServerSocket {
        val loopback = InetAddress.getByName("127.0.0.1")
        return try {
            ServerSocket(1455, 4, loopback)
        } catch (_: IOException) {
            // An existing app may already own the conventional first-registration port.
            ServerSocket(0, 4, loopback)
        }
    }

    private fun awaitCallback(server: ServerSocket, expectedState: String): Map<String, String> {
        while (true) {
            val socket = try {
                server.accept()
            } catch (_: SocketTimeoutException) {
                throw IOException("ChatGPT sign-in timed out. Return to Xnotes and try again.")
            }
            socket.use callbackSocket@ {
                // Chrome can preconnect and abandon a socket without sending a request. Such a
                // connection must not end the listener before the real OAuth callback arrives.
                val path = try {
                    socket.soTimeout = 10_000
                    val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                    val requestLine = reader.readLine().orEmpty()
                    if (!requestLine.startsWith("GET ")) return@callbackSocket
                    while (reader.readLine()?.isNotEmpty() == true) Unit
                    requestLine.split(' ').getOrNull(1).orEmpty()
                } catch (_: IOException) {
                    return@callbackSocket
                }
                val uri = Uri.parse("http://127.0.0.1$path")
                val params = uri.queryParameterNames.associateWith { key -> uri.getQueryParameter(key).orEmpty() }
                val validPath = path.substringBefore('?') == "/auth/callback"
                val validState = params["state"] == expectedState
                val status = when {
                    !validPath -> "404 Not Found"
                    !validState -> "400 Bad Request"
                    else -> "200 OK"
                }
                val message = if (validState && validPath) "You can return to Xnotes." else "This sign-in request is not valid. Return to Xnotes and try again."
                val body = "<!doctype html><meta charset=utf-8><title>Xnotes sign-in</title><p>$message</p>"
                val bytes = body.toByteArray(Charsets.UTF_8)
                runCatching {
                    socket.getOutputStream().apply {
                        write(("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nConnection: close\r\nContent-Length: ${bytes.size}\r\n\r\n").toByteArray(Charsets.US_ASCII))
                        write(bytes)
                        flush()
                    }
                }
                // A browser may close the socket after sending the code. Its failure to read our
                // confirmation page must not discard a valid authorization callback.
                if (validPath && validState) return params
            }
        }
    }

    private fun verifyIdToken(token: String, clientId: String, expectedNonce: String?): Pair<String, String> {
        val parts = token.split('.')
        require(parts.size == 3) { "ChatGPT returned an invalid identity token." }
        val header = JSONObject(String(Base64.decode(parts[0], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8))
        val claims = JSONObject(String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8))
        require(header.optString("alg") == "RS256") { "ChatGPT returned an unsupported identity token." }
        val keys = getJson(JWKS_URL).getJSONArray("keys")
        val jwk = (0 until keys.length()).map { keys.getJSONObject(it) }.firstOrNull { it.optString("kid") == header.optString("kid") }
            ?: throw IOException("Could not verify ChatGPT identity. Please try signing in again.")
        val modulus = BigInteger(1, b64decode(jwk.getString("n")))
        val exponent = BigInteger(1, b64decode(jwk.getString("e")))
        val publicKey = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(modulus, exponent)) as RSAPublicKey
        val verifier = Signature.getInstance("SHA256withRSA").apply { initVerify(publicKey); update("${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII)) }
        require(verifier.verify(b64decode(parts[2]))) { "ChatGPT identity signature is invalid." }
        require(claims.optString("iss") == ISSUER) { "ChatGPT identity issuer is invalid." }
        val audience = claims.opt("aud")
        val audienceMatches = when (audience) {
            is String -> audience == clientId
            is org.json.JSONArray -> (0 until audience.length()).any { audience.optString(it) == clientId }
            else -> false
        }
        require(audienceMatches) { "ChatGPT identity audience is invalid." }
        require(claims.optLong("exp") > System.currentTimeMillis() / 1000L) { "ChatGPT identity token has expired." }
        if (claims.has("nbf")) require(claims.optLong("nbf") <= System.currentTimeMillis() / 1000L + 60L) { "ChatGPT identity token is not yet valid." }
        if (audience is org.json.JSONArray && audience.length() > 1) require(claims.optString("azp") == clientId) { "ChatGPT identity authorized party is invalid." }
        if (expectedNonce != null) require(claims.optString("nonce") == expectedNonce) { "ChatGPT identity nonce is invalid." }
        val subject = claims.optString("sub").takeIf(String::isNotBlank) ?: throw IOException("ChatGPT identity is missing an account ID.")
        return subject to claims.optString("email")
    }

    private fun randomToken(bytes: Int = 32): String {
        val value = ByteArray(bytes)
        SecureRandom().nextBytes(value)
        return b64(value)
    }

    private fun getJson(url: String): JSONObject = requestJson(url, "GET", null)
    private fun postForm(url: String, fields: Map<String, String>): JSONObject {
        val body = fields.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
        return requestJson(url, "POST", body.toByteArray(Charsets.UTF_8), "application/x-www-form-urlencoded")
    }

    private fun requestJson(url: String, method: String, body: ByteArray?, contentType: String? = null): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 30_000
            if (body != null) { doOutput = true; setRequestProperty("Content-Type", contentType) }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val text = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val json = runCatching { JSONObject(text) }.getOrNull()
                val errorValue = json?.opt("error")
                throw IOException(json?.optJSONObject("error")?.optString("error_description")?.takeIf(String::isNotBlank)
                    ?: json?.optJSONObject("error")?.optString("message")?.takeIf(String::isNotBlank)
                    ?: errorValue?.takeIf { it is String }?.toString()
                    ?: json?.optString("detail")?.takeIf(String::isNotBlank)
                    ?: "ChatGPT sign-in request failed (HTTP $status). Try again later.")
            }
            return JSONObject(text)
        } finally { connection.disconnect() }
    }

    private fun enc(value: String) = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
    private fun b64(value: ByteArray) = Base64.encodeToString(value, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    private fun b64decode(value: String) = Base64.decode(value, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    companion object {
        private const val CALLBACK_TIMEOUT_MS = 10 * 60 * 1000
        private const val DYNAMIC_CLIENT_ID = "dynamic_agent_client"
        private const val AUTH_URL = "https://auth.openai.com/api/accounts/authorize"
        private const val TOKEN_URL = "https://auth.openai.com/api/accounts/oauth/token"
        private const val JWKS_URL = "https://auth.openai.com/.well-known/jwks.json"
        private const val OPENID_CONFIG_URL = "https://auth.openai.com/.well-known/openid-configuration"
        private const val ISSUER = "https://auth.openai.com"
        private const val RESOURCE = "https://api.openai.com/v1"
        private const val SCOPES = "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct"
    }
}
