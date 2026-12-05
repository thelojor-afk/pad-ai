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

    /** Converts common units locally; no network or external service is used. */
    fun convert(request: String): String {
        val match = Regex("""^(-?\\d+(?:\\.\\d+)?)\\s+([a-z]+)\\s+(?:ke|menjadi)\\s+([a-z]+)$""")
            .matchEntire(request.trim().lowercase(Locale.US))
            ?: return "Format konversi belum dikenali. Contoh: konversi 5 km ke meter."
        val value = match.groupValues[1].toDoubleOrNull()
            ?: return "Angka konversi tidak valid."
        val from = unit(match.groupValues[2]) ?: return "Satuan asal belum didukung: ${match.groupValues[2]}."
        val to = unit(match.groupValues[3]) ?: return "Satuan tujuan belum didukung: ${match.groupValues[3]}."
        if (from.dimension != to.dimension) return "Kedua satuan harus berasal dari jenis yang sama."
        val result = if (from.dimension == "temperature") {
            val celsius = when (from.name) {
                "c" -> value
                "f" -> (value - 32.0) * 5.0 / 9.0
                else -> value - 273.15
            }
            when (to.name) {
                "c" -> celsius
                "f" -> celsius * 9.0 / 5.0 + 32.0
                else -> celsius + 273.15
            }
        } else value * from.factor / to.factor
        if (!result.isFinite()) return "Hasil konversi di luar batas angka."
        val formatted = if (result == result.toLong().toDouble()) result.toLong().toString()
            else String.format(Locale.US, "%.6f", result).trimEnd('0').trimEnd('.')
        return "$value ${from.label} = $formatted ${to.label}."
    }

    private data class Unit(val dimension: String, val name: String, val label: String, val factor: Double)

    private fun unit(raw: String): Unit? {
        val key = raw.lowercase(Locale.US)
        val units = mapOf(
            "mm" to Unit("length", "mm", "mm", 0.001), "milimeter" to Unit("length", "mm", "milimeter", 0.001),
            "cm" to Unit("length", "cm", "cm", 0.01), "sentimeter" to Unit("length", "cm", "sentimeter", 0.01),
            "m" to Unit("length", "m", "meter", 1.0), "meter" to Unit("length", "m", "meter", 1.0),
            "km" to Unit("length", "km", "km", 1000.0), "kilometer" to Unit("length", "km", "kilometer", 1000.0),
            "inci" to Unit("length", "in", "inci", 0.0254), "in" to Unit("length", "in", "inci", 0.0254),
            "ft" to Unit("length", "ft", "kaki", 0.3048), "kaki" to Unit("length", "ft", "kaki", 0.3048),
            "mg" to Unit("mass", "mg", "mg", 0.001), "g" to Unit("mass", "g", "gram", 1.0),
            "gram" to Unit("mass", "g", "gram", 1.0), "kg" to Unit("mass", "kg", "kg", 1000.0),
            "kilogram" to Unit("mass", "kg", "kilogram", 1000.0), "ton" to Unit("mass", "ton", "ton", 1000000.0),
            "ml" to Unit("volume", "ml", "ml", 0.001), "mililiter" to Unit("volume", "ml", "mililiter", 0.001),
            "l" to Unit("volume", "l", "liter", 1.0), "liter" to Unit("volume", "l", "liter", 1.0),
            "detik" to Unit("time", "s", "detik", 1.0), "sekon" to Unit("time", "s", "detik", 1.0),
            "menit" to Unit("time", "min", "menit", 60.0), "jam" to Unit("time", "h", "jam", 3600.0),
            "hari" to Unit("time", "d", "hari", 86400.0),
            "byte" to Unit("data", "b", "byte", 1.0), "kb" to Unit("data", "kb", "KB", 1000.0),
            "mb" to Unit("data", "mb", "MB", 1000000.0), "gb" to Unit("data", "gb", "GB", 1000000000.0),
            "c" to Unit("temperature", "c", "Celsius", 1.0), "celsius" to Unit("temperature", "c", "Celsius", 1.0),
            "f" to Unit("temperature", "f", "Fahrenheit", 1.0), "fahrenheit" to Unit("temperature", "f", "Fahrenheit", 1.0),
            "k" to Unit("temperature", "k", "Kelvin", 1.0), "kelvin" to Unit("temperature", "k", "Kelvin", 1.0)
        )
        return units[key]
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
