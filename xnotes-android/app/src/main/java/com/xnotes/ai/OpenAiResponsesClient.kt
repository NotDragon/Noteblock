package com.xnotes.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Direct, image-and-text conversations with OpenAI's Responses API. */
class OpenAiResponsesClient(
    private val credentials: OpenAiCredentialStore,
    private val chatGptAuth: ChatGptPlanAuth? = null,
    private val model: String? = null,
) : AiProvider {
    override val id: String = "openai"

    override suspend fun answer(request: AiRequest, onEvent: suspend (AiProviderEvent) -> Unit) {
        try {
            val planSession = chatGptAuth?.let {
                runCatching { it.hasStoredSession() || it.hasRegistration() }.getOrDefault(false)
            } == true
            val accessToken = if (planSession) chatGptAuth!!.accessToken() else withContext(Dispatchers.IO) {
                credentials.load()?.takeIf(String::isNotBlank)
                    ?: throw IOException("Connect ChatGPT or add an OpenAI API key in Preferences first.")
            }
            val actualModel = if (planSession) availableModel(accessToken) else model?.takeIf(String::isNotBlank) ?: DEFAULT_MODEL
            onEvent(AiProviderEvent.Started(AiProviderInfo(id, actualModel)))
            val answer = withContext(Dispatchers.IO) {
                requestResponse(accessToken, request, actualModel, planSession) { delta ->
                    withContext(Dispatchers.Main.immediate) { onEvent(AiProviderEvent.TextDelta(delta)) }
                }
            }
            onEvent(AiProviderEvent.Finished(listOf(AiResponseBlock.Paragraph(answer))))
        } catch (failure: Exception) {
            if (failure is kotlinx.coroutines.CancellationException) throw failure
            onEvent(AiProviderEvent.Failed(failure.message ?: "OpenAI request failed."))
        }
    }

    private suspend fun requestResponse(accessToken: String, request: AiRequest, model: String, planUsage: Boolean, onDelta: suspend (String) -> Unit): String {
        val input = JSONArray()
        request.history.forEach { message ->
            input.put(JSONObject().put("role", message.role.name.lowercase())
                .put("content", message.contextContent ?: message.content))
        }
        val content = JSONArray().put(JSONObject().put("type", "input_text").put("text", request.prompt))
        if (request.objects.isNotEmpty()) {
            val objects = JSONArray().apply {
                request.objects.forEach { selected ->
                    put(JSONObject().put("kind", selected.kind)
                        .put("page", selected.page ?: JSONObject.NULL)
                        .put("bounds", JSONArray().put(selected.bounds.left).put(selected.bounds.top)
                            .put(selected.bounds.right).put(selected.bounds.bottom))
                        .put("text", selected.text ?: JSONObject.NULL))
                }
            }
            content.put(JSONObject().put("type", "input_text")
                .put("text", "Selected editable objects (page coordinates): ${objects}"))
        }
        request.imageFile?.let { imageFile ->
            val imageBytes = imageFile.length()
            if (imageBytes <= 0L || imageBytes > MAX_IMAGE_BYTES) {
                throw IOException("The selected image is empty or too large. Try a smaller selection.")
            }
            val bytes = imageFile.readBytes()
            val imageData = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val mime = if (bytes.size >= 3 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte())
                "image/jpeg" else "image/png"
            content.put(
                JSONObject()
                    .put("type", "input_image")
                    .put("detail", "high")
                    .put("image_url", "data:$mime;base64,$imageData"),
            )
        }
        input.put(JSONObject().put("role", "user").put("content", content))
        val payload = JSONObject()
            .put("model", model)
            .put("store", false)
            .put("stream", true)
            .put("input", input)
        // The ChatGPT plan sharing preview rejects max_output_tokens and several other
        // API-only fields, so keep that parameter exclusively on the API-key billing route.
        if (!planUsage) payload.put("max_output_tokens", MAX_OUTPUT_TOKENS)

        val connection = (URL(RESPONSES_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "text/event-stream")
        }
        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) {
                val body = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                throw IOException(errorMessage(status, body, planUsage))
            }
            val state = StreamState()
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                var data = StringBuilder()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) {
                        handleEvent(data.toString(), state, onDelta)
                        data = StringBuilder()
                    } else if (line.startsWith("data:")) {
                        if (data.isNotEmpty()) data.append('\n')
                        data.append(line.substringAfter("data:").trimStart())
                    }
                }
                handleEvent(data.toString(), state, onDelta)
            }
            state.failure?.let { throw IOException(it) }
            if (!state.completed) throw IOException("OpenAI response ended before it was complete. Try again.")
            return state.answer.toString().ifBlank { throw IOException("OpenAI returned an empty answer.") }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun handleEvent(jsonText: String, state: StreamState, onDelta: suspend (String) -> Unit) {
        if (jsonText.isBlank() || jsonText == "[DONE]") return
        val event = runCatching { JSONObject(jsonText) }
            .getOrElse { throw IOException("OpenAI returned an unreadable streaming response.") }
        when (event.optString("type")) {
            "response.output_text.delta" -> {
                val delta = event.optString("delta")
                if (delta.isNotEmpty()) {
                    state.answer.append(delta)
                    onDelta(delta)
                }
            }
            "response.completed" -> state.completed = true
            "response.failed", "response.incomplete", "error" -> {
                val responseError = event.optJSONObject("response")?.optJSONObject("error")
                    ?: event.optJSONObject("error")
                state.failure = when (responseError?.optString("code")) {
                    "subscription_sharing_usage_limit_exceeded" -> "ChatGPT usage limit reached. Check your plan usage at https://chatgpt.com/settings/usage."
                    "subscription_sharing_usage_unavailable" -> "ChatGPT usage is temporarily unavailable. Try again later."
                    "subscription_sharing_unsupported_capability" -> "This request uses an input or model feature that ChatGPT plan access does not support."
                    else -> responseError?.optString("message")
                    ?.takeIf(String::isNotBlank)
                    ?: "OpenAI could not complete this response."
                }
            }
        }
    }

    private class StreamState {
        val answer = StringBuilder()
        var completed = false
        var failure: String? = null
    }

    private fun errorMessage(status: Int, body: String, planUsage: Boolean): String {
        val apiMessage = runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull()
            ?.takeIf(String::isNotBlank)
        val errorCode = runCatching { JSONObject(body).optJSONObject("error")?.optString("code") }.getOrNull()
        return when (status) {
            401 -> if (planUsage) "ChatGPT sign-in was not accepted. Reconnect ChatGPT in Preferences." else "OpenAI rejected the API key. Check it in Preferences."
            403 -> if (planUsage) apiMessage ?: "ChatGPT plan access is unavailable for this account or region." else apiMessage ?: "OpenAI denied this request."
            429 -> if (planUsage) "ChatGPT usage limit reached. Check your plan usage at https://chatgpt.com/settings/usage." else "OpenAI API usage limit reached. Check API billing and try again."
            503 -> if (planUsage) "ChatGPT plan access is temporarily unavailable. Try again later." else apiMessage ?: "OpenAI service is temporarily unavailable."
            else -> if (errorCode?.startsWith("subscription_sharing_") == true) apiMessage ?: "ChatGPT plan request was not accepted." else
                apiMessage ?: "OpenAI request failed (HTTP $status). Try again later."
        }
    }

    private suspend fun availableModel(accessToken: String): String {
        val available = OpenAiModelCatalog.list(accessToken, chatGptPlan = true)
        val requested = model?.trim()?.takeIf(String::isNotEmpty)
        if (requested != null) {
            return available.firstOrNull { it.id == requested }?.id
                ?: throw IOException("The selected model is not available to this ChatGPT account. Choose another model in Preferences.")
        }
        return available.firstOrNull { it.id == DEFAULT_MODEL }?.id
            ?: available.first().id
    }

    companion object {
        /** Current low-cost vision-capable model; can be changed here without changing the app flow. */
        const val DEFAULT_MODEL = "gpt-5.4-mini"
        private const val RESPONSES_URL = "https://api.openai.com/v1/responses"
        private const val MAX_IMAGE_BYTES = 12L * 1024L * 1024L
        private const val MAX_OUTPUT_TOKENS = 2500
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 120_000
    }
}
