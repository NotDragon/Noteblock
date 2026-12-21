package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.core.text.ListKind
import com.xnotes.core.text.MarkdownParser
import com.xnotes.core.text.Paragraph
import com.xnotes.core.pal.MathBox
import com.xnotes.platform.MathRendering
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.caverock.androidsvg.SVG

/** Chat Markdown rendered with the same parser that powers Markdown in the note editor. */
@Composable
fun MarkdownContent(markdown: String, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val paragraphs = remember(markdown) { MarkdownParser.parse(markdown) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        var index = 0
        var ordered = 0
        while (index < paragraphs.size) {
            val paragraph = paragraphs[index]
            when {
                paragraph.table != null -> {
                    val table = paragraph.table!!
                    val cells = mutableListOf<Paragraph>()
                    while (index < paragraphs.size && paragraphs[index].table === table) cells += paragraphs[index++]
                    val columns = table.widths.size.coerceAtLeast(1)
                    Column(Modifier.fillMaxWidth().border(1.dp, palette.border.toComposeColor())) {
                        cells.chunked(columns).forEachIndexed { rowIndex, row ->
                            Row(Modifier.fillMaxWidth().background(
                                (if (rowIndex == 0) palette.surfaceHi else palette.panel).toComposeColor())) {
                                row.forEach { cell ->
                                    MarkdownText(cell, 13, Modifier.weight(1f).padding(6.dp))
                                }
                            }
                        }
                    }
                }
                paragraph.codeLang != null -> {
                    val language = paragraph.codeLang
                    val lines = mutableListOf<String>()
                    while (index < paragraphs.size && paragraphs[index].codeLang != null) {
                        lines += paragraphs[index++].plainText()
                    }
                    val source = lines.joinToString("\n")
                    if (language == "svg") SvgBlock(source) else
                        Text(source, color = palette.text.toComposeColor(), fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp, modifier = Modifier.fillMaxWidth().background(palette.surfaceHi.toComposeColor())
                                .padding(9.dp))
                }
                paragraph.rule -> {
                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp)
                        .background(palette.border.toComposeColor()))
                    index++
                }
                else -> {
                    if (paragraph.list == ListKind.ORDERED) ordered = (paragraph.listStart ?: ordered + 1)
                    else if (paragraph.list == ListKind.NONE) ordered = 0
                    val marker = when (paragraph.list) {
                        ListKind.BULLET -> "•"
                        ListKind.ORDERED -> "$ordered."
                        ListKind.CHECK -> if (paragraph.checked) "☑" else "☐"
                        else -> null
                    }
                    val size = when (paragraph.headingLevel) {
                        1 -> 22.sp; 2 -> 19.sp; 3 -> 17.sp; else -> 14.sp
                    }
                    Row(Modifier.fillMaxWidth().then(if (paragraph.quote != null)
                        Modifier.border(1.dp, palette.border.toComposeColor()).padding(8.dp) else Modifier)) {
                        if (marker != null) Text(marker, color = palette.accent.toComposeColor(),
                            modifier = Modifier.width(26.dp))
                        MarkdownText(paragraph, size.value.toInt(),
                            modifier = Modifier.fillMaxWidth().padding(start = (paragraph.indent * 8).dp),
                            fontWeight = if (paragraph.headingLevel > 0) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                    index++
                }
            }
        }
    }
}

/** Graphs and diagrams supplied as fenced SVG remain visible in saved answers. */
@Composable
private fun SvgBlock(source: String) {
    val palette = LocalPalette.current
    val bitmap = produceState<android.graphics.Bitmap?>(null, source) {
        value = withContext(Dispatchers.Default) {
            if (source.length > 100_000) null else runCatching {
                val svg = SVG.getFromString(source)
                val view = svg.documentViewBox
                val ratio = if (view != null && view.width() > 0 && view.height() > 0)
                    view.width() / view.height() else 1f
                val width = 900
                val height = (width / ratio).toInt().coerceIn(120, 900)
                android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888).also {
                    svg.renderToCanvas(android.graphics.Canvas(it), android.graphics.RectF(0f, 0f,
                        width.toFloat(), height.toFloat()))
                }
            }.getOrNull()
        }
    }.value
    if (bitmap == null) {
        Text(source, color = palette.text.toComposeColor(), fontFamily = FontFamily.Monospace,
            fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(9.dp))
    } else {
        Image(bitmap.asImageBitmap(), contentDescription = "AI graph or diagram",
            contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().sizeIn(maxHeight = 320.dp))
    }
}

@Composable
private fun MarkdownText(paragraph: Paragraph, fontSize: Int, modifier: Modifier = Modifier,
                         fontWeight: FontWeight = FontWeight.Normal) {
    val palette = LocalPalette.current
    val density = LocalDensity.current
    val formulas = produceState<Map<Int, Pair<android.graphics.Bitmap, MathBox>>>(
        emptyMap(), paragraph, palette.text, fontSize) {
        value = withContext(Dispatchers.Default) {
            paragraph.runs.withIndex().mapNotNull { (index, run) ->
                if (!run.style.math) null else MathRendering.formulaBitmap(
                    run.text, fontSize.toDouble(), palette.text, false)?.let { index to it }
            }.toMap()
        }
    }.value
    val inline = formulas.map { (index, rendered) ->
        val (bitmap, box) = rendered
        val width = with(density) { box.width.toFloat().toSp() }
        val height = with(density) { (box.ascent + box.descent).toFloat().toSp() }
        "math-$index" to InlineTextContent(Placeholder(width, height, PlaceholderVerticalAlign.Center)) {
            Image(bitmap.asImageBitmap(), contentDescription = paragraph.runs[index].text)
        }
    }.toMap()
    Text(markdownRuns(paragraph, palette.text.toComposeColor(), palette.accent.toComposeColor(), formulas.keys),
        inlineContent = inline, color = palette.text.toComposeColor(), fontSize = fontSize.sp,
        fontWeight = fontWeight, modifier = modifier)
}

private fun markdownRuns(paragraph: Paragraph, foreground: Color, accent: Color,
                         renderedMath: Set<Int>) = buildAnnotatedString {
    for ((index, run) in paragraph.runs.withIndex()) {
        val style = run.style
        pushStyle(SpanStyle(
            color = if (style.link != null) accent else style.color?.toComposeColor() ?: foreground,
            fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (style.italic) FontStyle.Italic else FontStyle.Normal,
            fontFamily = if (style.code || style.math) FontFamily.Monospace else null,
            textDecoration = when {
                style.strike && (style.underline || style.link != null) -> TextDecoration.combine(
                    listOf(TextDecoration.LineThrough, TextDecoration.Underline))
                style.strike -> TextDecoration.LineThrough
                style.underline || style.link != null -> TextDecoration.Underline
                else -> null
            },
            background = style.highlight?.toComposeColor() ?: if (style.code) Color.Gray.copy(alpha = 0.18f) else Color.Unspecified,
        ))
        if (style.math && index in renderedMath) {
            appendInlineContent("math-$index", "\$${run.text}\$")
            pop()
            continue
        }
        val shown = if (style.math) "\$${run.text}\$" else run.text
        val destination = style.link?.let(MarkdownParser::linkTarget)
        if (destination == null) append(shown) else withLink(LinkAnnotation.Url(destination)) { append(shown) }
        pop()
    }
}
