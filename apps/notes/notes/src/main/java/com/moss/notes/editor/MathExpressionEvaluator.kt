package com.moss.notes.editor

import com.moss.notes.data.MathResultsMode
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow

data class MathDetection(
    val expression: String,
    val expressionStart: Int,
    val equalsIndex: Int,
    val value: Double,
    val formattedResult: String,
)

data class MathApplyResult(
    val detection: MathDetection,
    val autoInserted: Boolean,
    val updatedText: String,
    val updatedCursorOffset: Int,
)

/**
 * Inline arithmetic expression evaluator for Apple Notes "数学结果" (Math Results):
 * recognizes expressions ending in `=` (e.g., `12+34=`, `(4.5 * 2) - 1 =`, `2^8=`)
 * and supports INSERT / SUGGEST / OFF modes.
 */
object MathExpressionEvaluator {

    private val allowedExprChar = setOf(
        '0', '1', '2', '3', '4', '5', '6', '7', '8', '9',
        '.', ' ', '\t',
        '+', '-', '*', '/', '%', '^', '(', ')',
        '×', '÷', '−', '＋',
    )

    private val operatorChar = setOf('+', '-', '*', '/', '%', '^', '×', '÷', '−', '＋')

    /**
     * Evaluates a standalone arithmetic expression string.
     * Returns null if syntax is invalid, division by zero occurs, or result is non-finite.
     */
    fun evaluateExpression(rawExpr: String): Double? {
        val normalized = rawExpr
            .replace('×', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace('＋', '+')
            .trim()
        if (normalized.isEmpty()) return null

        return try {
            val parser = RecursiveDescentParser(normalized)
            val result = parser.parseExpression()
            parser.skipWhitespace()
            if (!parser.isAtEnd()) return null
            if (!result.isFinite()) return null
            result
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Formats a numeric evaluation result cleanly without trailing `.0` noise. */
    fun formatNumber(value: Double): String {
        if (!value.isFinite()) return ""
        val cleaned = if (value == -0.0) 0.0 else value
        val bd = BigDecimal.valueOf(cleaned)
            .setScale(8, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        return bd.toPlainString()
    }

    /**
     * Scans backwards from [cursorOffset] on the current line to detect an inline
     * arithmetic expression terminated by `=` (or full-width `＝`).
     */
    fun detectTrailingExpression(text: String, cursorOffset: Int): MathDetection? {
        if (text.isEmpty()) return null
        val safeCursor = cursorOffset.coerceIn(0, text.length)
        if (safeCursor == 0) return null

        val lastChar = text[safeCursor - 1]
        if (lastChar != '=' && lastChar != '＝') return null
        val equalsIndex = safeCursor - 1

        // Find start of current line.
        var lineStart = equalsIndex
        while (lineStart > 0 && text[lineStart - 1] != '\n') {
            lineStart--
        }

        // Scan backwards over valid math characters on this line.
        var exprStart = equalsIndex
        while (exprStart > lineStart && text[exprStart - 1] in allowedExprChar) {
            exprStart--
        }
        // Trim leading whitespace from expression start.
        while (exprStart < equalsIndex && text[exprStart].isWhitespace()) {
            exprStart++
        }
        if (exprStart >= equalsIndex) return null

        val rawExpr = text.substring(exprStart, equalsIndex).trim()
        // Require at least one operator so plain numbers like `42=` don't trigger noise.
        if (rawExpr.none { it in operatorChar }) return null
        if (rawExpr.none { it.isDigit() }) return null

        val value = evaluateExpression(rawExpr) ?: return null
        val formatted = formatNumber(value)
        if (formatted.isEmpty()) return null

        return MathDetection(
            expression = rawExpr,
            expressionStart = exprStart,
            equalsIndex = equalsIndex,
            value = value,
            formattedResult = formatted,
        )
    }

    /**
     * Applies [MathResultsMode] at [cursorOffset].
     * - [MathResultsMode.OFF]: returns null.
     * - [MathResultsMode.SUGGEST]: returns detection without modifying text (`autoInserted = false`).
     * - [MathResultsMode.INSERT]: inserts the computed result immediately after `=`.
     */
    fun applyMathResult(
        text: String,
        cursorOffset: Int,
        mode: MathResultsMode,
    ): MathApplyResult? {
        if (mode == MathResultsMode.OFF) return null
        val detection = detectTrailingExpression(text, cursorOffset) ?: return null
        if (mode == MathResultsMode.SUGGEST) {
            return MathApplyResult(
                detection = detection,
                autoInserted = false,
                updatedText = text,
                updatedCursorOffset = cursorOffset,
            )
        }
        return acceptSuggestion(text, detection)
    }

    /** Accepts a previously suggested [MathDetection] and inserts its formatted result after `=`. */
    fun acceptSuggestion(text: String, detection: MathDetection): MathApplyResult {
        val insertPos = (detection.equalsIndex + 1).coerceIn(0, text.length)
        val hasSpaceBeforeEquals = detection.equalsIndex > 0 && text[detection.equalsIndex - 1] == ' '
        val insertion = if (hasSpaceBeforeEquals) " ${detection.formattedResult}" else detection.formattedResult
        val updatedText = text.substring(0, insertPos) + insertion + text.substring(insertPos)
        return MathApplyResult(
            detection = detection,
            autoInserted = true,
            updatedText = updatedText,
            updatedCursorOffset = insertPos + insertion.length,
        )
    }

    private class RecursiveDescentParser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                skipWhitespace()
                if (isAtEnd()) break
                when (input[pos]) {
                    '+' -> {
                        pos++
                        left += parseTerm()
                    }
                    '-' -> {
                        pos++
                        left -= parseTerm()
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parsePower()
            while (true) {
                skipWhitespace()
                if (isAtEnd()) break
                when (input[pos]) {
                    '*' -> {
                        pos++
                        left *= parsePower()
                    }
                    '/' -> {
                        pos++
                        val right = parsePower()
                        if (right == 0.0) throw IllegalArgumentException("Division by zero")
                        left /= right
                    }
                    '%' -> {
                        pos++
                        val right = parsePower()
                        if (right == 0.0) throw IllegalArgumentException("Modulo by zero")
                        left %= right
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            skipWhitespace()
            if (!isAtEnd() && input[pos] == '^') {
                pos++
                val exponent = parsePower() // Right-associative
                return base.pow(exponent)
            }
            return base
        }

        private fun parseUnary(): Double {
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of expression")
            return when (input[pos]) {
                '+' -> {
                    pos++
                    parseUnary()
                }
                '-' -> {
                    pos++
                    -parseUnary()
                }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double {
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of expression")
            if (input[pos] == '(') {
                pos++
                val value = parseExpression()
                skipWhitespace()
                if (isAtEnd() || input[pos] != ')') {
                    throw IllegalArgumentException("Unmatched parenthesis")
                }
                pos++
                return value
            }
            return parseNumber()
        }

        private fun parseNumber(): Double {
            val start = pos
            var dotCount = 0
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) {
                if (input[pos] == '.') {
                    dotCount++
                    if (dotCount > 1) throw IllegalArgumentException("Invalid number")
                }
                pos++
            }
            if (pos == start) throw IllegalArgumentException("Expected number at $pos")
            val token = input.substring(start, pos)
            if (token == ".") throw IllegalArgumentException("Invalid number '.'")
            return token.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid number $token")
        }
    }
}
