package com.xnotes.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AiInsertionBlocksTest {
    @Test fun keepsFencedContentTogether() {
        val answer = "Intro\n\n```text\na\n\nb\n```\n\n\$\$\nx+y\n\nz\n\$\$"
        assertEquals(3, AiInsertionBlocks.split(answer).size)
    }

    @Test fun omitsEmptyBlocks() {
        assertEquals(listOf("one", "two"), AiInsertionBlocks.split("\n\none\n\n\n two\n"))
    }
}
