package com.xnotes.core.math

/** Converts a small, unambiguous LaTeX arithmetic subset to calculator syntax. */
object MathInput {
    fun normalize(input: String): String {
        var text = input.trim().removeSurrounding("$$").removeSurrounding("$").trim()
        text = text.removeSurrounding("\\[", "\\]").removeSurrounding("\\(", "\\)").trim()
        text = text.replace(Regex("""\\(?:begin|end)\{(?:cases|aligned|align\*?)\}"""), "")
            .replace("\\left\\{", "").replace("\\right.", "")
            .replace("\\\\", "\n").replace("&", "")
            .replace("\\left", "").replace("\\right", "")
            .replace("\\cdot", "*").replace("\\times", "*")
            .replace("\\div", "/").replace("\\pi", "pi")
        text = expandCommands(text)
        return text.replace('{', '(').replace('}', ')')
            .replace(Regex("""(?<=\d)(?=[xyzt(])"""), "*")
            // OCR can leave a lone backslash at a row ending after the LaTeX break is removed.
            .lineSequence().map { it.trim().trimEnd('\\').trimEnd() }
            .filter(String::isNotEmpty).joinToString("\n")
    }

    private fun expandCommands(source: String): String {
        val out = StringBuilder()
        var at = 0
        while (at < source.length) {
            val name = when {
                source.startsWith("\\frac", at) -> "frac"
                source.startsWith("\\sqrt", at) -> "sqrt"
                else -> null
            }
            if (name == null) {
                out.append(source[at++])
                continue
            }
            val first = group(source, at + name.length + 1)
            val second = if (name == "frac" && first != null) group(source, first.second) else null
            if (first == null || (name == "frac" && second == null)) {
                out.append(source[at++])
                continue
            }
            if (name == "frac") {
                out.append('(').append(expandCommands(first.first)).append(")/(" )
                    .append(expandCommands(second!!.first)).append(')')
                at = second.second
            } else {
                out.append("sqrt(").append(expandCommands(first.first)).append(')')
                at = first.second
            }
        }
        return out.toString()
    }

    private fun group(source: String, start: Int): Pair<String, Int>? {
        var at = start
        while (at < source.length && source[at].isWhitespace()) at++
        if (at >= source.length || source[at] != '{') return null
        var depth = 1
        val begin = ++at
        while (at < source.length) {
            when (source[at]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return source.substring(begin, at) to at + 1
            }
            at++
        }
        return null
    }
}
