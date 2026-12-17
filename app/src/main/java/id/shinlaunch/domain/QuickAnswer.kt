package id.shinlaunch.domain

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.sqrt

data class QuickResult(val expression: String, val answer: String)

/**
 * Jawaban cepat untuk kolom pencarian: kalkulator (+ - * / ^ %, kurung, sqrt, abs, pi, e) dan konversi satuan
 * ("5 km to mi", "100 c ke f"). Murni Kotlin tanpa Android; mengembalikan null bila kueri bukan hitungan/konversi.
 */
object QuickAnswer {
    fun evaluate(query: String): QuickResult? {
        val q = query.trim()
        if (q.isEmpty() || q.length > 80) return null
        return convert(q) ?: calculate(q)
    }

    fun format(v: Double): String =
        BigDecimal(v).round(MathContext(10)).stripTrailingZeros().toPlainString()

    // ---------- Kalkulator ----------

    private class Parser(private val s: String) {
        var pos = 0
        var usedOp = false
        var bad = false

        fun parseAll(): Double? {
            val v = expr()
            skip()
            if (bad || pos != s.length || v.isNaN() || v.isInfinite()) return null
            return v
        }

        private fun skip() { while (pos < s.length && s[pos] == ' ') pos++ }
        private fun peek(): Char = if (pos < s.length) s[pos] else '\u0000'

        private fun expr(): Double {
            var v = term()
            while (true) {
                skip()
                when (peek()) {
                    '+' -> { pos++; usedOp = true; v += term() }
                    '-' -> { pos++; usedOp = true; v -= term() }
                    else -> return v
                }
            }
        }

        private fun term(): Double {
            var v = power()
            while (true) {
                skip()
                when (peek()) {
                    '*' -> { pos++; usedOp = true; v *= power() }
                    '/' -> { pos++; usedOp = true; val d = power(); if (d == 0.0) bad = true; v = if (d == 0.0) 0.0 else v / d }
                    else -> return v
                }
            }
        }

        private fun power(): Double {
            val base = unary()
            skip()
            if (peek() == '^') {
                pos++; usedOp = true
                val e = power()
                val r = Math.pow(base, e)
                if (r.isNaN() || r.isInfinite()) bad = true
                return r
            }
            return base
        }

        private fun unary(): Double {
            skip()
            return when (peek()) {
                '-' -> { pos++; -unary() }
                '+' -> { pos++; unary() }
                else -> postfix()
            }
        }

        private fun postfix(): Double {
            var v = primary()
            skip()
            while (peek() == '%') { pos++; usedOp = true; v /= 100.0; skip() }
            return v
        }

        private fun primary(): Double {
            skip()
            val c = peek()
            if (c == '(') {
                pos++
                val v = expr()
                skip()
                if (peek() == ')') pos++ else bad = true
                return v
            }
            if (c.isDigit() || c == '.') return number()
            if (c.isLetter()) {
                val start = pos
                while (pos < s.length && s[pos].isLetter()) pos++
                val name = s.substring(start, pos)
                return when (name) {
                    "pi" -> Math.PI
                    "e" -> Math.E
                    "sqrt", "akar", "abs" -> {
                        skip()
                        if (peek() != '(') { bad = true; return 0.0 }
                        pos++
                        val v = expr()
                        skip()
                        if (peek() == ')') pos++ else bad = true
                        usedOp = true
                        if (name == "abs") abs(v) else { if (v < 0) bad = true; sqrt(abs(v)) }
                    }
                    else -> { bad = true; 0.0 }
                }
            }
            bad = true
            return 0.0
        }

        private fun number(): Double {
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            val t = s.substring(start, pos)
            // angka berawalan nol seperti nomor telepon (0812) bukan hitungan
            if (t.length > 1 && t[0] == '0' && t[1].isDigit()) bad = true
            return t.toDoubleOrNull() ?: run { bad = true; 0.0 }
        }
    }

    private fun calculate(raw: String): QuickResult? {
        var t = raw.lowercase().replace('×', '*').replace('÷', '/').replace('−', '-')
        if (t.startsWith("+") && !t.contains(' ')) return null
        t = Regex("(?<=[\\d)\\s])x(?=[\\d(\\s.])").replace(t, "*")
        if (!t.contains('.')) t = t.replace(',', '.')
        if (!Regex("^[0-9a-z+\\-*/^%().\\s]+$").matches(t)) return null
        val p = Parser(t)
        val v = p.parseAll() ?: return null
        if (!p.usedOp || abs(v) > 1e15) return null
        return QuickResult(raw.trim(), format(v))
    }

    // ---------- Konversi satuan ----------

    private class QUnit(val category: String, val factor: Double)

    private val units: Map<String, QUnit> = buildMap {
        fun add(category: String, factor: Double, vararg names: String) { for (n in names) put(n, QUnit(category, factor)) }
        add("panjang", 0.001, "mm"); add("panjang", 0.01, "cm"); add("panjang", 1.0, "m", "meter")
        add("panjang", 1000.0, "km"); add("panjang", 0.0254, "in", "inch", "inci"); add("panjang", 0.3048, "ft", "feet", "kaki")
        add("panjang", 0.9144, "yd"); add("panjang", 1609.344, "mi", "mil", "mile", "miles")
        add("massa", 0.001, "mg"); add("massa", 1.0, "g", "gram"); add("massa", 1000.0, "kg")
        add("massa", 1_000_000.0, "ton"); add("massa", 28.349523125, "oz"); add("massa", 453.59237, "lb", "lbs")
        add("volume", 1.0, "ml"); add("volume", 1000.0, "l", "liter"); add("volume", 4.92892159375, "tsp")
        add("volume", 14.78676478125, "tbsp"); add("volume", 236.5882365, "cup"); add("volume", 3785.411784, "gal"); add("volume", 29.5735295625, "floz")
        add("kecepatan", 1.0, "m/s", "ms"); add("kecepatan", 1000.0 / 3600.0, "km/h", "kmh", "kph")
        add("kecepatan", 0.44704, "mph"); add("kecepatan", 0.514444444, "knot", "kn")
        add("data", 1.0, "byte"); add("data", 1024.0, "kb"); add("data", 1024.0 * 1024, "mb")
        add("data", 1024.0 * 1024 * 1024, "gb"); add("data", 1024.0 * 1024 * 1024 * 1024, "tb")
        add("waktu", 1.0, "s", "detik"); add("waktu", 60.0, "min", "menit"); add("waktu", 3600.0, "h", "jam")
        add("waktu", 86400.0, "hari", "day", "d"); add("waktu", 604800.0, "minggu", "week")
    }

    private val temps = mapOf("c" to 'C', "°c" to 'C', "celsius" to 'C', "f" to 'F', "°f" to 'F', "fahrenheit" to 'F', "k" to 'K', "kelvin" to 'K')

    private val convRegex = Regex("^([-+]?\\d+(?:[.,]\\d+)?)\\s*([a-z°/]+)\\s*(?:to|ke|in|=|->|=>)\\s*([a-z°/]+)$")

    private fun convert(raw: String): QuickResult? {
        val m = convRegex.matchEntire(raw.lowercase()) ?: return null
        val value = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val from = m.groupValues[2]
        val to = m.groupValues[3]
        val tf = temps[from]
        val tt = temps[to]
        if (tf != null && tt != null) {
            val celsius = when (tf) { 'C' -> value; 'F' -> (value - 32) * 5 / 9; else -> value - 273.15 }
            val out = when (tt) { 'C' -> celsius; 'F' -> celsius * 9 / 5 + 32; else -> celsius + 273.15 }
            return QuickResult(raw.trim(), format(out))
        }
        val uf = units[from] ?: return null
        val ut = units[to] ?: return null
        if (uf.category != ut.category) return null
        return QuickResult(raw.trim(), format(value * uf.factor / ut.factor))
    }
}
