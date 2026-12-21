package com.xnotes.ai

import java.io.File
import com.xnotes.core.model.AiConversationMessage

/** Input passed to an AI provider after the user explicitly starts a request. */
data class AiRequest(
    val prompt: String,
    val imageFile: File?,
    val documentId: String,
    val page: Int?,
    val anchor: AiAnchor,
    val history: List<AiConversationMessage> = emptyList(),
    val objects: List<AiSelectedObject> = emptyList(),
)

/** Stable page-space location for keeping an AI response attached to the work it addresses. */
data class AiAnchor(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
)

/** Provider information saved with the response for later display and diagnostics. */
data class AiProviderInfo(
    val providerId: String,
    val modelId: String,
)

/** Safe, renderable response parts. Arbitrary HTML is deliberately not part of this model. */
sealed interface AiResponseBlock {
    data class Paragraph(val text: String) : AiResponseBlock
    data class Math(val latex: String) : AiResponseBlock
    data class BulletList(val items: List<String>) : AiResponseBlock
}

/** State of one request or saved AI annotation. */
enum class AiRequestStatus {
    QUEUED,
    STREAMING,
    COMPLETE,
    FAILED,
    CANCELLED,
}

/** An immutable provider event; text deltas can be rendered as they arrive. */
sealed interface AiProviderEvent {
    data class Started(val provider: AiProviderInfo) : AiProviderEvent
    data class TextDelta(val text: String) : AiProviderEvent
    data class Finished(val blocks: List<AiResponseBlock>) : AiProviderEvent
    data class Failed(val message: String) : AiProviderEvent
}

/**
 * Provider boundary for AI features. Implementations own network, credential and streaming
 * details; callers own explicit consent, persistence, lifecycle and insertion approval.
 */
interface AiProvider {
    val id: String

    suspend fun answer(
        request: AiRequest,
        onEvent: suspend (AiProviderEvent) -> Unit,
    )
}
