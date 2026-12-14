package com.example.core

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Pure-Kotlin recursive-descent math evaluator with zero code execution / eval risk.
 * Supports +, -, *, /, %, ^, parentheses, pi, e, and common scientific functions.
 */
object SafeMathEvaluator {
    fun evaluate(expression: String): Result<Double> {
        val input = expression.trim()
        if (input.isEmpty()) return Result.failure(IllegalArgumentException("Expression is empty."))
        if (input.length > 200) return Result.failure(IllegalArgumentException("Expression too long (max 200 chars)."))
        return try {
            val parser = Parser(input)
            val value = parser.parseExpression()
            parser.skipWhitespace()
            if (!parser.isAtEnd()) {
                throw IllegalArgumentException("Unexpected character '${parser.peek()}' at position ${parser.pos}.")
            }
            if (value.isNaN() || value.isInfinite()) {
                throw IllegalArgumentException("Result is undefined or infinite.")
            }
            Result.success(value)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun formatValue(value: Double): String {
        val roundedLong = value.toLong()
        return if (abs(value - roundedLong.toDouble()) < 1e-10 && abs(value) < 1e15) {
            roundedLong.toString()
        } else {
            String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
        }
    }

    private class Parser(private val s: String) {
        var pos = 0

        fun isAtEnd(): Boolean = pos >= s.length
        fun peek(): Char = s[pos]

        fun skipWhitespace() {
            while (!isAtEnd() && s[pos].isWhitespace()) pos++
        }

        private fun match(ch: Char): Boolean {
            skipWhitespace()
            if (!isAtEnd() && s[pos] == ch) {
                pos++
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    match('+') -> x + parseTerm()
                    match('-') -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                x = when {
                    match('*') -> x * parseFactor()
                    match('/') -> {
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("Division by zero.")
                        x / d
                    }
                    match('%') -> {
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("Modulo by zero.")
                        x % d
                    }
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (match('+')) return parseFactor()
            if (match('-')) return -parseFactor()

            var x: Double
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of expression.")

            val ch = peek()
            x = when {
                match('(') -> {
                    val inner = parseExpression()
                    if (!match(')')) throw IllegalArgumentException("Missing closing ')'.")
                    inner
                }
                ch in '0'..'9' || ch == '.' -> parseNumber()
                ch.isLetter() -> parseIdentifierOrFunction()
                else -> throw IllegalArgumentException("Unexpected character '$ch' at position $pos.")
            }

            if (match('^')) {
                x = x.pow(parseFactor())
            }
            return x
        }

        private fun parseNumber(): Double {
            val start = pos
            while (!isAtEnd() && (s[pos] in '0'..'9' || s[pos] == '.')) pos++
            return s.substring(start, pos).toDoubleOrNull()
                ?: throw IllegalArgumentException("Invalid number near position $start.")
        }

        private fun parseIdentifierOrFunction(): Double {
            val start = pos
            while (!isAtEnd() && (s[pos].isLetterOrDigit() || s[pos] == '_')) pos++
            val name = s.substring(start, pos).lowercase(Locale.US)
            return when (name) {
                "pi" -> PI
                "e" -> kotlin.math.E
                else -> {
                    if (!match('(')) throw IllegalArgumentException("Unknown identifier '$name'.")
                    val arg = parseExpression()
                    if (!match(')')) throw IllegalArgumentException("Missing ')' after $name(...).")
                    when (name) {
                        "sqrt" -> sqrt(arg)
                        "abs" -> abs(arg)
                        "sin" -> sin(arg)
                        "cos" -> cos(arg)
                        "tan" -> tan(arg)
                        "ln" -> ln(arg)
                        "log" -> log10(arg)
                        "floor" -> floor(arg)
                        "ceil" -> ceil(arg)
                        else -> throw IllegalArgumentException("Unsupported function '$name'.")
                    }
                }
            }
        }
    }
}
