package com.xnotes.format

import com.xnotes.core.model.AiButtonPosition
import com.xnotes.core.model.AiConversation
import com.xnotes.core.model.AiConversationMessage
import com.xnotes.core.model.AiConversationRole
import com.xnotes.core.model.AiDocumentState
import com.xnotes.core.model.AiRegionAnchor
import org.json.JSONArray
import org.json.JSONObject

/** Small optional ZIP entry for note-relative AI controls and their saved chat transcript. */
internal object AiDocumentStateCodec {
    const val ENTRY = "ai-state.json"

    fun write(state: AiDocumentState): ByteArray {
        val root = JSONObject()
        state.button?.let { button ->
            root.put("button", JSONObject()
                .put("page", button.pageIndex ?: JSONObject.NULL)
                .put("x", button.x)
                .put("y", button.y))
        }
        state.conversation?.let { thread ->
            val anchor = thread.anchor
            root.put("conversation", JSONObject()
                .put("page", anchor.pageIndex ?: JSONObject.NULL)
                .put("left", anchor.left)
                .put("top", anchor.top)
                .put("right", anchor.right)
                .put("bottom", anchor.bottom)
                .put("messages", JSONArray().apply {
                    thread.messages.forEach { message ->
                        put(JSONObject()
                            .put("role", message.role.name.lowercase())
                            .put("content", message.content)
                            .put("context", message.contextContent ?: JSONObject.NULL))
                    }
                }))
        }
        return root.toString().toByteArray(Charsets.UTF_8)
    }

    fun read(bytes: ByteArray): AiDocumentState {
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        val button = root.optJSONObject("button")?.let {
            AiButtonPosition(if (it.isNull("page")) null else it.optInt("page"), it.optDouble("x"), it.optDouble("y"))
        }
        val conversation = root.optJSONObject("conversation")?.let { json ->
            val messagesJson = json.optJSONArray("messages") ?: JSONArray()
            val messages = (0 until messagesJson.length()).mapNotNull { index ->
                val message = messagesJson.optJSONObject(index) ?: return@mapNotNull null
                val role = when (message.optString("role")) {
                    "user" -> AiConversationRole.USER
                    "assistant" -> AiConversationRole.ASSISTANT
                    else -> return@mapNotNull null
                }
                AiConversationMessage(role, message.optString("content"), if (message.isNull("context")) null else message.optString("context"))
            }
            AiConversation(
                AiRegionAnchor(
                    if (json.isNull("page")) null else json.optInt("page"),
                    json.optDouble("left"), json.optDouble("top"), json.optDouble("right"), json.optDouble("bottom"),
                ),
                messages,
            )
        }
        return AiDocumentState(button, conversation)
    }
}
