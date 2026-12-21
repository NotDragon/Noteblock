package com.xnotes.core.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BasicMathEngineTest {
    @Test fun exactFractionsAndPrecedence() {
        assertEquals(MathResult.Success("5/6", "0.833333333333"),
            BasicMathEngine.evaluate("1/2 + 1/3"))
        assertEquals("-4", (BasicMathEngine.evaluate("-2^2") as MathResult.Success).exact)
        assertEquals("1/8", (BasicMathEngine.evaluate("2^-3") as MathResult.Success).exact)
    }

    @Test fun scientificAndFailureTaxonomy() {
        assertEquals("1001", (BasicMathEngine.evaluate("1e3 + 1") as MathResult.Success).exact)
        assertTrue(BasicMathEngine.evaluate("sin(pi/2)") is MathResult.Success)
        assertTrue(BasicMathEngine.evaluate("1/0") is MathResult.Error)
        assertTrue(BasicMathEngine.evaluate("x+1") is MathResult.Unsupported)
        assertTrue(BasicMathEngine.evaluate("2+)") is MathResult.Invalid)
    }

    @Test fun latexArithmeticInput() {
        assertEquals("3/4", (BasicMathEngine.evaluate("\\frac{1}{2}+\\frac{1}{4}") as MathResult.Success).exact)
        assertEquals("2", (BasicMathEngine.evaluate("\\sqrt{4}") as MathResult.Success).numerical)
        assertTrue(BasicMathEngine.evaluate("\\int x dx") is MathResult.Unsupported)
    }

    @Test fun handwrittenEquationSystemInput() {
        val normalized = MathInput.normalize("\\begin{cases}2x+y=3 \\\\ x-y=1\\end{cases}")
        assertEquals(listOf("2*x+y=3", "x-y=1"), normalized.lines().map(String::trim))
    }

    @Test fun screenshotAlignedEquationSystemInput() {
        val recognized = "\\begin{aligned}\nx+7&=y-6\\\\\ny^2&=x-5\n\\end{aligned}"
        val expected = "x+7=y-6\ny^2=x-5"
        assertEquals(expected, MathInput.normalize(recognized))
        assertEquals(expected, MathInput.normalize("\\[$recognized\\]"))
        assertEquals(expected, MathInput.normalize(MathInput.normalize(recognized)))
    }

    @Test fun equationRowBackslashesAreRemoved() {
        val expected = "x+7=y-6\ny^2=x-5"
        for (count in 1..4) {
            val recognized = "x+7=y-6" + "\\".repeat(count) + "  \r\ny^2=x-5"
            val normalized = MathInput.normalize(recognized)
            assertEquals(expected, normalized)
            assertEquals(expected, MathInput.normalize(normalized))
        }
        assertEquals("sqrt(4)", MathInput.normalize("\\sqrt{4}"))
        assertEquals("\\unknown(x)", MathInput.normalize("\\unknown(x)"))
    }
}
