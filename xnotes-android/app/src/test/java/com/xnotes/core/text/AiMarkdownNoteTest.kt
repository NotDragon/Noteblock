package com.xnotes.core.text

import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Pt
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TextItem
import com.xnotes.core.pal.FontFace
import org.junit.Assert.assertTrue
import org.junit.Test

class AiMarkdownNoteTest {
    @Test
    fun richAnswerFitsInEditableNoteBox() {
        val flow = TextItem.boxFlow(Rgba(20, 20, 20, 255), 12.0, FontFace.SANS).apply {
            paragraphs.addAll(MarkdownParser.parse(
                "# Result\n\n- **Bold** answer\n\n| Part | Value |\n| --- | --- |\n| A | 42 |\n\n```kotlin\nval n = 42\n```",
            ))
        }
        val item = TextItem(Pt(20.0, 30.0), 360.0, false, flow, FakeTextMeasurer())
        assertTrue(item.content.h > 0.0)
        assertTrue(flow.paragraphs.any { it.headingLevel == 1 })
        assertTrue(flow.paragraphs.any { it.list == ListKind.BULLET })
        assertTrue(flow.paragraphs.any { it.table != null })
        assertTrue(flow.paragraphs.any { it.codeLang == "kotlin" })
        assertTrue(!item.content.plain.contains("**Bold**"))
    }
}
