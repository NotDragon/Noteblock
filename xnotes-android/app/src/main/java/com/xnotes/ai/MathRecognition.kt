package com.xnotes.ai

/** Recognition remains separate from the notebook editor and can use another provider later. */
interface MathRecognitionProvider {
    suspend fun recognize(selection: AiSelection): MathRecognitionResult
}

sealed interface MathRecognitionResult {
    data class Recognized(val latex: String) : MathRecognitionResult
    data class Failed(val reason: String) : MathRecognitionResult
}

class OpenAiMathRecognitionProvider(private val provider: AiProvider) : MathRecognitionProvider {
    override suspend fun recognize(selection: AiSelection): MathRecognitionResult {
        var answer = StringBuilder()
        var failure: String? = null
        provider.answer(AiRequest(
            prompt = "Transcribe only the mathematical expression in this image as LaTeX source. " +
                "Keep all lines, fractions, powers, subscripts and matrices. " +
                "Return only LaTeX, with no prose, code fence, or dollar delimiters. " +
                "If there is no legible math, return UNRECOGNIZED.",
            imageFile = selection.imageFile,
            documentId = selection.documentId,
            page = selection.page,
            anchor = selection.anchor,
            objects = selection.objects,
        )) { event ->
            when (event) {
                is AiProviderEvent.TextDelta -> answer.append(event.text)
                is AiProviderEvent.Finished -> if (answer.isEmpty()) {
                    answer = StringBuilder(event.blocks.filterIsInstance<AiResponseBlock.Paragraph>()
                        .joinToString("\n") { it.text })
                }
                is AiProviderEvent.Failed -> failure = event.message
                else -> Unit
            }
        }
        failure?.let { return MathRecognitionResult.Failed(it) }
        val latex = cleanLatex(answer.toString())
        return if (latex.isEmpty() || latex.equals("UNRECOGNIZED", ignoreCase = true))
            MathRecognitionResult.Failed("No mathematical expression was recognized.")
        else MathRecognitionResult.Recognized(latex)
    }

    companion object {
        fun cleanLatex(source: String): String {
            var value = source.trim()
            if (value.startsWith("```")) {
                value = value.substringAfter('\n', "").substringBeforeLast("```").trim()
            }
            if (value.startsWith("$$") && value.endsWith("$$") && value.length >= 4)
                value = value.substring(2, value.length - 2).trim()
            else if (value.startsWith("$") && value.endsWith("$") && value.length >= 2)
                value = value.substring(1, value.length - 1).trim()
            return value.take(4000)
        }
    }
}
