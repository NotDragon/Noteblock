package com.xnotes.ai

import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.AudioItem
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.ConnectorItem
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.ShapeItem
import com.xnotes.core.model.Stroke
import com.xnotes.core.model.TextItem
import java.io.File

/** A deliberate user selection prepared for handoff to an AI provider. */
data class AiSelection(
    val imageFile: File,
    val prompt: String,
    val documentId: String = "",
    val page: Int? = null,
    val anchor: AiAnchor = AiAnchor(0.0, 0.0, 0.0, 0.0),
    val pageRef: com.xnotes.core.model.Page? = null,
)

/** Builds a bounded description of selected editable objects for multimodal prompts. */
object AiSelectionContext {
    private const val MAX_CONTEXT_CHARS = 12_000
    private const val MAX_TEXT_CHARS = 2_000

    fun prompt(items: List<CanvasItem>, pageOf: (CanvasItem) -> Int?): String {
        val context = buildString {
            for (item in items) {
                val description = describe(item, pageOf(item))
                if (isNotEmpty()) append('\n')
                append(description)
                if (length >= MAX_CONTEXT_CHARS) break
            }
        }.take(MAX_CONTEXT_CHARS)
        return buildString {
            append("Help me understand or solve the material in this selected notebook region. ")
            append("Use the attached image as the visual source. For mathematics or science, show clear reasoning and state any uncertainty.")
            if (context.isNotBlank()) {
                append("\n\nStructured details from selected editable objects:\n")
                append(context)
            }
        }
    }

    private fun describe(item: CanvasItem, page: Int?): String {
        val location = "page ${page ?: "canvas"}, bounds ${item.paintBounds().rounded()}"
        val detail = when (item) {
            is Stroke -> "ink stroke (${item.tool.name.lowercase()}, ${item.sampleCount} points)"
            is TextItem -> "text: ${item.content.plain.take(MAX_TEXT_CHARS)}"
            is ShapeItem -> buildString {
                append("shape: ${item.shape.id}")
                item.label?.text?.takeIf(String::isNotBlank)?.let { append("; label: $it") }
            }
            is ConnectorItem -> "connector${item.label?.text?.takeIf(String::isNotBlank)?.let { ": $it" }.orEmpty()}"
            is ImageItem -> "image (${item.image.width} × ${item.image.height})"
            is AudioItem -> "audio recording: ${item.name}"
            else -> "${item.kind} object"
        }
        return "- $location: $detail"
    }

    private fun Rect.rounded(): String = "(${left.toInt()}, ${top.toInt()}, ${right.toInt()}, ${bottom.toInt()})"
}
