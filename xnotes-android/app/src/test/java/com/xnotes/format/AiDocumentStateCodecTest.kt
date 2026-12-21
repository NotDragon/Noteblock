package com.xnotes.format

import com.xnotes.core.FakeImageCodec
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.model.AiBubble
import com.xnotes.core.model.AiButtonPosition
import com.xnotes.core.model.AiConversationMessage
import com.xnotes.core.model.AiConversationRole
import com.xnotes.core.model.AiDocumentState
import com.xnotes.core.model.AiRegionAnchor
import com.xnotes.core.model.AiSourceRef
import com.xnotes.core.model.Document
import com.xnotes.core.model.snapshot
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class AiDocumentStateCodecTest {
    @Test
    fun bubblesSurviveAnAutosaveSnapshotAndReopen() {
        val bubble = AiBubble(
            id = "answer-1",
            position = AiButtonPosition(0, 120.0, 80.0),
            anchor = AiRegionAnchor(0, 10.0, 20.0, 100.0, 60.0),
            imageBase64 = "c25hcHNob3Q=",
            title = "Algebra help",
            messages = listOf(AiConversationMessage(AiConversationRole.ASSISTANT, "x = 2")),
        )
        val document = Document.blank().apply { aiState = AiDocumentState(bubbles = listOf(bubble)) }
        val saved = ByteArrayOutputStream()
        val codec = DocumentCodec(FakeImageCodec(), FakeTextMeasurer())
        codec.write(document.snapshot(), saved)

        val reopened = codec.read(ByteArrayInputStream(saved.toByteArray()))
        assertEquals(listOf(bubble), reopened.aiState?.bubbles)
    }

    @Test
    fun keepsTitleAndEveryChatTurnAcrossSave() {
        val bubble = AiBubble(
            id = "answer-1",
            position = AiButtonPosition(2, 120.0, 80.0),
            anchor = AiRegionAnchor(2, 10.0, 20.0, 100.0, 60.0),
            imageBase64 = "c25hcHNob3Q=",
            title = "Algebra help",
            messages = listOf(
                AiConversationMessage(AiConversationRole.USER, "Solve this"),
                AiConversationMessage(AiConversationRole.ASSISTANT, "**x = 2**"),
                AiConversationMessage(AiConversationRole.USER, "Why?"),
                AiConversationMessage(AiConversationRole.ASSISTANT, "Because **2 + 2 = 4**."),
            ),
            sourceRefs = listOf(AiSourceRef(2, 3, "fingerprint")),
        )
        val decoded = AiDocumentStateCodec.read(AiDocumentStateCodec.write(AiDocumentState(bubbles = listOf(bubble))))
        assertEquals(listOf(bubble), decoded.bubbles)
    }
}
