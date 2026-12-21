package com.xnotes.core.model

/** A position in note coordinates: page-local for a paged note, canvas content coordinates otherwise. */
data class AiButtonPosition(val pageIndex: Int?, val x: Double, val y: Double)

data class AiRegionAnchor(
    val pageIndex: Int?,
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
)

enum class AiConversationRole { USER, ASSISTANT }

/** A visible chat turn and its optional model context, persisted with the notebook. */
data class AiConversationMessage(
    val role: AiConversationRole,
    val content: String,
    val contextContent: String? = null,
)

data class AiConversation(
    val anchor: AiRegionAnchor,
    val messages: List<AiConversationMessage>,
)

/** Index of an object in its page (or in the infinite canvas). */
data class AiSourceRef(val pageIndex: Int?, val itemIndex: Int, val fingerprint: String? = null)

/** A movable answer whose source image is frozen when the request is made. */
data class AiBubble(
    val id: String,
    val position: AiButtonPosition,
    val anchor: AiRegionAnchor,
    val imageBase64: String,
    val title: String = "AI note",
    val messages: List<AiConversationMessage> = emptyList(),
    val pending: Boolean = false,
    val error: String? = null,
    val sourceRefs: List<AiSourceRef> = emptyList(),
)

/** AI button placement and active conversation are part of the note, not device-wide preferences. */
data class AiDocumentState(
    val button: AiButtonPosition? = null,
    val conversation: AiConversation? = null,
    val bubbles: List<AiBubble> = emptyList(),
) {
    val isEmpty: Boolean get() = button == null && conversation == null && bubbles.isEmpty()

    fun snapshot(): AiDocumentState = copy(
        conversation = conversation?.copy(messages = conversation.messages.toList()),
        bubbles = bubbles.map { it.copy(messages = it.messages.toList()) },
    )
}
