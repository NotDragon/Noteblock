package com.xnotes.format

import com.xnotes.core.model.AiButtonPosition
import com.xnotes.core.model.AiBubble
import com.xnotes.core.model.AiConversation
import com.xnotes.core.model.AiConversationMessage
import com.xnotes.core.model.AiConversationRole
import com.xnotes.core.model.AiDocumentState
import com.xnotes.core.model.AiRegionAnchor
import com.xnotes.core.model.AiSourceRef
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
        root.put("bubbles", JSONArray().apply {
            state.bubbles.forEach { bubble ->
                put(JSONObject()
                    .put("id", bubble.id)
                    .put("page", bubble.position.pageIndex ?: JSONObject.NULL)
                    .put("x", bubble.position.x).put("y", bubble.position.y)
                    .put("left", bubble.anchor.left).put("top", bubble.anchor.top)
                    .put("right", bubble.anchor.right).put("bottom", bubble.anchor.bottom)
                    .put("image", bubble.imageBase64)
                    .put("title", bubble.title)
                    .put("pending", bubble.pending)
                    .put("error", bubble.error ?: JSONObject.NULL)
                    .put("sources", JSONArray().apply { bubble.sourceRefs.forEach { ref ->
                        put(JSONObject().put("page", ref.pageIndex ?: JSONObject.NULL).put("index", ref.itemIndex)
                            .put("fingerprint", ref.fingerprint ?: JSONObject.NULL))
                    } })
                    .put("messages", JSONArray().apply { bubble.messages.forEach { message ->
                        put(JSONObject().put("role", message.role.name.lowercase())
                            .put("content", message.content)
                            .put("context", message.contextContent ?: JSONObject.NULL))
                    } }))
            }
        })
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
        val bubblesJson = root.optJSONArray("bubbles") ?: JSONArray()
        val bubbles = (0 until bubblesJson.length()).mapNotNull { index ->
            val json = bubblesJson.optJSONObject(index) ?: return@mapNotNull null
            val id = json.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val page = if (json.isNull("page")) null else json.optInt("page")
            val messagesJson = json.optJSONArray("messages") ?: JSONArray()
            val messages = (0 until messagesJson.length()).mapNotNull { n ->
                val message = messagesJson.optJSONObject(n) ?: return@mapNotNull null
                val role = when (message.optString("role")) {
                    "user" -> AiConversationRole.USER
                    "assistant" -> AiConversationRole.ASSISTANT
                    else -> return@mapNotNull null
                }
                AiConversationMessage(role, message.optString("content"),
                    if (message.isNull("context")) null else message.optString("context"))
            }
            val sourcesJson = json.optJSONArray("sources") ?: JSONArray()
            val sources = (0 until sourcesJson.length()).mapNotNull { n ->
                val ref = sourcesJson.optJSONObject(n) ?: return@mapNotNull null
                AiSourceRef(if (ref.isNull("page")) null else ref.optInt("page"), ref.optInt("index"),
                    if (ref.isNull("fingerprint")) null else ref.optString("fingerprint"))
            }
            AiBubble(id, AiButtonPosition(page, json.optDouble("x"), json.optDouble("y")),
                AiRegionAnchor(page, json.optDouble("left"), json.optDouble("top"),
                    json.optDouble("right"), json.optDouble("bottom")),
                json.optString("image"), json.optString("title", "AI note"), messages, false,
                if (json.isNull("error")) null else json.optString("error"), sources)
        }
        return AiDocumentState(button, conversation, bubbles)
    }
}
