package com.padseai.assistant

import java.util.Locale

/** Safe, limited arithmetic evaluator that runs entirely on the device. */
object OfflineCalculator {
    fun evaluate(expression: String): String {
        if (expression.length > 100) return "Perhitungan terlalu panjang."
        return runCatching {
            val parser = Parser(expression)
            val value = parser.parse()
            require(value.isFinite())
            val formatted = if (value == value.toLong().toDouble()) value.toLong().toString()
                else String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
            "Hasil perhitungan: $formatted."
        }.getOrElse { "Format hitungan tidak valid atau pembagian dengan nol. Contoh: 'hitung 12 tambah 5'." }
    }

    private class Parser(private val source: String) {
        private var index = 0
        private var numbers = 0

        fun parse(): Double {
            val result = expression()
            spaces()
            require(index == source.length)
            return result
        }

        private fun expression(): Double {
            var value = term()
            while (true) {
                spaces()
                value = when {
                    take('+') -> value + term()
                    take('-') -> value - term()
                    else -> return value
                }
            }
        }

        private fun term(): Double {
            var value = factor()
            while (true) {
                spaces()
                value = when {
                    take('*') -> value * factor()
                    take('/') -> {
                        val divisor = factor()
                        require(divisor != 0.0)
                        value / divisor
                    }
                    else -> return value
                }
            }
        }

        private fun factor(): Double {
            spaces()
            if (take('+')) return factor()
            if (take('-')) return -factor()
            if (take('(')) {
                val value = expression()
                spaces()
                require(take(')'))
                return value
            }
            val start = index
            while (index < source.length && (source[index].isDigit() || source[index] == '.')) index++
            require(index > start)
            numbers++
            require(numbers <= 100)
            return source.substring(start, index).toDouble()
        }

        private fun take(char: Char): Boolean {
            if (index < source.length && source[index] == char) {
                index++
                return true
            }
            return false
        }

        private fun spaces() {
            while (index < source.length && source[index].isWhitespace()) index++
        }
    }
}
