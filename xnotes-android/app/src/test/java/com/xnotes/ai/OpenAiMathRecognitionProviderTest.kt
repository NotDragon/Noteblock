package com.xnotes.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class OpenAiMathRecognitionProviderTest {
    @Test fun removesResponseWrappersWithoutChangingSource() {
        assertEquals("\\frac{1}{2}", OpenAiMathRecognitionProvider.cleanLatex("```latex\n\\frac{1}{2}\n```"))
        assertEquals("x^2 + 1", OpenAiMathRecognitionProvider.cleanLatex("\$\$x^2 + 1\$\$"))
        assertEquals("x+1", OpenAiMathRecognitionProvider.cleanLatex("\$x+1\$"))
    }
}
