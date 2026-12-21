package com.xnotes.core.math

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import kotlin.math.*

/** A deterministic, offline calculator boundary. Unsupported algebra is reported explicitly. */
interface MathEngine {
    fun evaluate(input: String): MathResult
}

sealed interface MathResult {
    data class Success(val exact: String?, val numerical: String) : MathResult
    data class Invalid(val reason: String) : MathResult
    data class Unsupported(val reason: String) : MathResult
    data class Error(val reason: String) : MathResult
}

object BasicMathEngine : MathEngine {
    override fun evaluate(input: String): MathResult {
        if (input.length > 300) return MathResult.Invalid("Expression is too long")
        return try {
            val parser = Parser(MathInput.normalize(input).replace('−', '-').replace('×', '*').replace('÷', '/'))
            val value = parser.parse()
            val number = value.number()
            if (!number.isFinite()) MathResult.Error("Result is not finite")
            else MathResult.Success(value.exact(), BigDecimal.valueOf(number)
                .round(MathContext(12)).stripTrailingZeros().toPlainString())
        } catch (e: MathFailure) {
            when (e.kind) {
                FailureKind.INVALID -> MathResult.Invalid(e.message ?: "Invalid expression")
                FailureKind.UNSUPPORTED -> MathResult.Unsupported(e.message ?: "Unsupported operation")
                FailureKind.ERROR -> MathResult.Error(e.message ?: "Calculation failed")
            }
        } catch (_: ArithmeticException) {
            MathResult.Error("Calculation overflow")
        }
    }

    private enum class FailureKind { INVALID, UNSUPPORTED, ERROR }
    private class MathFailure(val kind: FailureKind, message: String) : RuntimeException(message)
    private fun invalid(message: String): Nothing = throw MathFailure(FailureKind.INVALID, message)
    private fun unsupported(message: String): Nothing = throw MathFailure(FailureKind.UNSUPPORTED, message)
    private fun error(message: String): Nothing = throw MathFailure(FailureKind.ERROR, message)

    private class Rational private constructor(val n: BigInteger, val d: BigInteger) {
        companion object {
            fun of(n: BigInteger, d: BigInteger = BigInteger.ONE): Rational {
                if (d == BigInteger.ZERO) error("Division by zero")
                val sign = if (d.signum() < 0) BigInteger.valueOf(-1) else BigInteger.ONE
                val top = n * sign
                val bottom = d * sign
                val gcd = top.gcd(bottom)
                return Rational(top / gcd, bottom / gcd)
            }
            fun decimal(text: String): Rational {
                val value = BigDecimal(text)
                val scale = value.scale()
                if (kotlin.math.abs(scale) > 1000) invalid("Exponent is too large")
                return if (scale >= 0) of(value.unscaledValue(), BigInteger.TEN.pow(scale))
                else of(value.unscaledValue() * BigInteger.TEN.pow(-scale))
            }
        }
        operator fun plus(other: Rational) = of(n * other.d + other.n * d, d * other.d)
        operator fun minus(other: Rational) = of(n * other.d - other.n * d, d * other.d)
        operator fun times(other: Rational) = of(n * other.n, d * other.d)
        operator fun div(other: Rational) = of(n * other.d, d * other.n)
        fun pow(exponent: Int): Rational = if (exponent >= 0) of(n.pow(exponent), d.pow(exponent))
            else of(d.pow(-exponent), n.pow(-exponent))
        fun number(): Double = n.toDouble() / d.toDouble()
        override fun toString(): String = if (d == BigInteger.ONE) n.toString() else "$n/$d"
    }

    private sealed interface Value {
        fun number(): Double
        fun exact(): String?
        data class Exact(val value: Rational) : Value {
            override fun number() = value.number()
            override fun exact() = value.toString()
        }
        data class Approx(val value: Double) : Value {
            override fun number() = value
            override fun exact(): String? = null
        }
    }

    private class Parser(private val source: String) {
        private var at = 0
        fun parse(): Value {
            val value = sum()
            skip()
            if (at != source.length) invalid("Unexpected character at ${at + 1}")
            return value
        }
        private fun skip() { while (at < source.length && source[at].isWhitespace()) at++ }
        private fun take(c: Char): Boolean {
            skip()
            if (at < source.length && source[at] == c) { at++; return true }
            return false
        }
        private fun sum(): Value {
            var value = product()
            while (true) value = when {
                take('+') -> combine(value, product(), { a, b -> a + b }, { a, b -> a + b })
                take('-') -> combine(value, product(), { a, b -> a - b }, { a, b -> a - b })
                else -> return value
            }
        }
        private fun product(): Value {
            var value = unary()
            while (true) value = when {
                take('*') -> combine(value, unary(), { a, b -> a * b }, { a, b -> a * b })
                take('/') -> {
                    val right = unary()
                    if (right.number() == 0.0) error("Division by zero")
                    combine(value, right, { a, b -> a / b }, { a, b -> a / b })
                }
                else -> return value
            }
        }
        private fun unary(): Value = when {
            take('+') -> unary()
            take('-') -> combine(Value.Exact(Rational.of(BigInteger.ZERO)), power(),
                { a, b -> a - b }, { a, b -> a - b })
            else -> power()
        }
        private fun power(): Value {
            val base = primary()
            if (!take('^')) return base
            val exponent = unary()
            val integer = (exponent as? Value.Exact)?.value?.takeIf { it.d == BigInteger.ONE }?.n
            if (base is Value.Exact && integer != null && integer.abs() <= BigInteger.valueOf(100))
                return Value.Exact(base.value.pow(integer.toInt()))
            return Value.Approx(base.number().pow(exponent.number()))
        }
        private fun primary(): Value {
            if (take('(')) {
                val value = sum()
                if (!take(')')) invalid("Missing closing parenthesis")
                return value
            }
            skip()
            if (at >= source.length) invalid("Expected a number")
            if (source[at] == '\\') unsupported("Unsupported LaTeX command")
            if (source[at].isLetter()) {
                val start = at
                while (at < source.length && source[at].isLetter()) at++
                val name = source.substring(start, at).lowercase()
                if (!take('(')) return when (name) {
                    "pi" -> Value.Approx(PI)
                    "e" -> Value.Approx(E)
                    else -> unsupported("Unknown variable or function: $name")
                }
                val arg = sum()
                if (!take(')')) invalid("Missing closing parenthesis")
                val x = arg.number()
                return when (name) {
                    "sqrt" -> Value.Approx(sqrt(x))
                    "sin" -> Value.Approx(sin(x))
                    "cos" -> Value.Approx(cos(x))
                    "tan" -> Value.Approx(tan(x))
                    "ln" -> Value.Approx(ln(x))
                    "log" -> Value.Approx(log10(x))
                    "exp" -> Value.Approx(exp(x))
                    "abs" -> if (arg is Value.Exact) Value.Exact(Rational.of(arg.value.n.abs(), arg.value.d))
                        else Value.Approx(abs(x))
                    else -> unsupported("Unsupported function: $name")
                }
            }
            val start = at
            while (at < source.length && (source[at].isDigit() || source[at] == '.')) at++
            if (at == start) invalid("Expected a number at ${at + 1}")
            if (at < source.length && (source[at] == 'e' || source[at] == 'E')) {
                val exponentStart = at++
                if (at < source.length && (source[at] == '+' || source[at] == '-')) at++
                val digits = at
                while (at < source.length && source[at].isDigit()) at++
                if (digits == at) at = exponentStart
            }
            return try { Value.Exact(Rational.decimal(source.substring(start, at))) }
            catch (_: NumberFormatException) { invalid("Invalid number") }
        }
        private fun combine(left: Value, right: Value, exact: (Rational, Rational) -> Rational,
                            approximate: (Double, Double) -> Double): Value =
            if (left is Value.Exact && right is Value.Exact) Value.Exact(exact(left.value, right.value))
            else Value.Approx(approximate(left.number(), right.number()))
    }
}
