package com.xnotes.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class OpenAiModelChoice(val id: String, val name: String)

/** Non-secret preference: an empty model means choose automatically from the active account. */
class OpenAiModelPreference(context: Context) {
    private val preferences = context.getSharedPreferences("openai_ai_settings", Context.MODE_PRIVATE)

    fun selectedModel(chatGptPlan: Boolean): String? = preferences.getString(
        if (chatGptPlan) KEY_CHATGPT_MODEL else KEY_API_MODEL,
        null,
    )?.trim()?.takeIf(String::isNotEmpty)

    fun setSelectedModel(model: String?, chatGptPlan: Boolean) {
        val key = if (chatGptPlan) KEY_CHATGPT_MODEL else KEY_API_MODEL
        preferences.edit().apply {
            if (model.isNullOrBlank()) remove(key) else putString(key, model.trim())
        }.apply()
    }

    companion object {
        private const val KEY_CHATGPT_MODEL = "chatgpt_model"
        private const val KEY_API_MODEL = "api_model"
    }
}

object OpenAiModelCatalog {
    private const val MODELS_URL = "https://api.openai.com/v1/models"

    suspend fun list(accessToken: String, chatGptPlan: Boolean): List<OpenAiModelChoice> = withContext(Dispatchers.IO) {
        val connection = (URL(MODELS_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw IOException("Could not load models available to this OpenAI connection (HTTP $status).")
            val response = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            val models = (if (chatGptPlan) response.optJSONArray("models") else response.optJSONArray("data"))
                ?: response.optJSONArray("models")
                ?: throw IOException("OpenAI did not return a model list.")
            val choices = (0 until models.length()).mapNotNull { index ->
                val item = models.optJSONObject(index) ?: return@mapNotNull null
                if (chatGptPlan && item.optString("visibility") != "list") return@mapNotNull null
                val id = (if (chatGptPlan) item.optString("slug") else item.optString("id"))
                    .takeIf(String::isNotBlank) ?: return@mapNotNull null
                val name = if (chatGptPlan) item.optString("display_name").ifBlank { id } else id
                OpenAiModelChoice(id, name)
            }
            if (choices.isEmpty()) throw IOException("No models are currently available to this OpenAI connection.")
            choices
        } finally {
            connection.disconnect()
        }
    }
}
