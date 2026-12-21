package com.xnotes.core.math

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.delay
import android.net.Uri

/** URL in app preferences; service token encrypted with a device Keystore key. */
class NotebookServiceSettings(private val context: Context) {
    private val preferences = context.getSharedPreferences("noteblock_service", Context.MODE_PRIVATE)
    private val tokenFile = AtomicFile(File(context.noBackupFilesDir, "noteblock-service-token.bin"))

    val url: String get() = preferences.getString("url", "").orEmpty()
    fun hasToken(): Boolean = tokenFile.baseFile.exists()

    fun save(url: String, token: String) {
        val normalized = url.trim().trimEnd('/')
        require(normalized.startsWith("https://") && URL(normalized).host.isNotBlank()) {
            "Enter an HTTPS Vercel service URL."
        }
        require(token.length >= 20) { "Enter the service token configured on Vercel." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        var stream: java.io.FileOutputStream? = null
        try {
            stream = tokenFile.startWrite()
            stream.write(cipher.iv.size)
            stream.write(cipher.iv)
            stream.write(encrypted)
            tokenFile.finishWrite(stream)
            stream = null
            preferences.edit().putString("url", normalized).apply()
        } catch (failure: Throwable) {
            stream?.let(tokenFile::failWrite)
            throw failure
        }
    }

    fun token(): String? {
        if (!hasToken()) return null
        val bytes = tokenFile.openRead().use { it.readBytes() }
        if (bytes.isEmpty()) return null
        val size = bytes[0].toInt() and 0xff
        require(size in 12..16 && bytes.size > size + 1) { "Saved service token is unreadable." }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(1, size + 1)))
        }.doFinal(bytes.copyOfRange(size + 1, bytes.size)).toString(Charsets.UTF_8)
    }

    fun clear() { tokenFile.delete(); preferences.edit().remove("url").apply() }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("com.xnotes.noteblock.service.v1", null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder("com.xnotes.noteblock.service.v1",
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }
}

data class CasAnswer(val exact: String, val numerical: String, val latex: String)

/** Advanced CAS requests are optional; BasicMathEngine remains the offline path. */
class NotebookServiceClient(private val settings: NotebookServiceSettings) {
    suspend fun calculate(expression: String, operation: String): CasAnswer = withContext(Dispatchers.IO) {
        val normalized = MathInput.normalize(expression)
        val resolvedOperation = if (operation == "solve" && normalized.count { it == '=' } >= 2)
            "solve_system" else operation
        val response = request("POST", "api/calculate", JSONObject()
            .put("expression", normalized.take(1200)).put("operation", resolvedOperation))
        CasAnswer(response.getString("exact"), response.optString("numerical"), response.optString("latex"))
    }

    suspend fun startDocx(): JSONObject = withContext(Dispatchers.IO) { request("POST", "api/docx/start", JSONObject()) }

    suspend fun docxStatus(jobId: String): JSONObject = withContext(Dispatchers.IO) {
        require(jobId.matches(Regex("[A-Za-z0-9-]{8,80}"))) { "Invalid conversion job ID" }
        request("GET", "api/docx/status/$jobId", null)
    }

    /** Uploads directly to the conversion provider, then saves a checked PDF in app cache. */
    suspend fun convertDocx(context: Context, uri: Uri, filename: String): File = withContext(Dispatchers.IO) {
        val started = startDocx()
        val jobId = started.getString("job_id")
        val uploadUrl = URL(started.getString("upload_url"))
        require(uploadUrl.protocol == "https" && uploadUrl.host.endsWith(".cloudconvert.com")) {
            "Conversion provider returned an invalid upload URL"
        }
        val params = started.getJSONObject("upload_parameters")
        val boundary = "xnotes-${java.util.UUID.randomUUID()}"
        val connection = (uploadUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 90_000
            setChunkedStreamingMode(64 * 1024)
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        try {
            connection.outputStream.use { out ->
                fun part(name: String, value: String) {
                    out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n"
                        .toByteArray(Charsets.UTF_8))
                }
                params.keys().forEach { key -> part(key, params.getString(key)) }
                val safeName = filename.replace(Regex("[^A-Za-z0-9._-]"), "_").take(100).ifBlank { "document.docx" }
                out.write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\n".toByteArray())
                out.write("Content-Type: application/vnd.openxmlformats-officedocument.wordprocessingml.document\r\n\r\n".toByteArray())
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        require(total <= 40L * 1024 * 1024) { "Word document exceeds 40 MB" }
                        out.write(buffer, 0, read)
                    }
                } ?: error("Could not read the selected Word document")
                out.write("\r\n--$boundary--\r\n".toByteArray())
            }
            if (connection.responseCode !in 200..299) error("Word upload failed (HTTP ${connection.responseCode})")
        } finally { connection.disconnect() }

        var pdfUrl: String? = null
        for (attempt in 0 until 60) {
            val status = docxStatus(jobId)
            if (status.optString("status") == "error") error(status.optString("message", "Word conversion failed"))
            pdfUrl = status.optString("pdf_url").takeIf(String::isNotBlank)
            if (pdfUrl != null) break
            delay(2_000)
        }
        val url = URL(pdfUrl ?: error("Word conversion timed out"))
        require(url.protocol == "https" && url.host.endsWith(".cloudconvert.com")) {
            "Conversion provider returned an invalid PDF URL"
        }
        val dir = File(context.cacheDir, "docx").apply { mkdirs() }
        val file = File.createTempFile("converted-", ".pdf", dir)
        try {
            val download = url.openConnection().apply { connectTimeout = 20_000; readTimeout = 90_000 }
            download.getInputStream().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        require(total <= 80L * 1024 * 1024) { "Converted PDF exceeds 80 MB" }
                        output.write(buffer, 0, read)
                    }
                }
            }
            require(file.inputStream().use { input -> ByteArray(5).also { input.read(it) }.contentEquals("%PDF-".toByteArray()) }) {
                "Conversion provider returned an invalid PDF"
            }
            file
        } catch (failure: Throwable) { file.delete(); throw failure }
    }

    private fun request(method: String, path: String, body: JSONObject?): JSONObject {
        val base = settings.url.takeIf(String::isNotBlank) ?: error("Configure the Vercel service in Preferences first.")
        val token = settings.token() ?: error("Configure the Vercel service token in Preferences first.")
        val connection = (URL("$base/$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 70_000
            setRequestProperty("X-Noteblock-Token", token)
            setRequestProperty("Content-Type", "application/json")
            if (body != null) doOutput = true
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val text = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = runCatching { JSONObject(text).optString("detail") }.getOrNull().orEmpty()
                error(detail.ifBlank { "Service returned HTTP $status" })
            }
            return JSONObject(text)
        } finally { connection.disconnect() }
    }
}
