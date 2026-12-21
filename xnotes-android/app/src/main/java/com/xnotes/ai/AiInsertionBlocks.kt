package com.xnotes.ai

/** Splits an approved Markdown answer at blank lines, keeping fenced code and math intact. */
object AiInsertionBlocks {
    fun split(answer: String): List<String> {
        val blocks = mutableListOf<String>()
        val current = StringBuilder()
        var fence: String? = null
        var math = false
        for (line in answer.lines()) {
            val trimmed = line.trim()
            val marker = when {
                trimmed.startsWith("```") -> "```"
                trimmed.startsWith("~~~") -> "~~~"
                else -> null
            }
            if (trimmed.isEmpty() && fence == null && !math) {
                val part = current.toString().trim()
                if (part.isNotEmpty()) blocks += part
                current.clear()
                continue
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
            if (marker != null) fence = if (fence == marker) null else fence ?: marker
            if (trimmed == "$$" && fence == null) math = !math
        }
        val part = current.toString().trim()
        if (part.isNotEmpty()) blocks += part
        return blocks
    }
}
