package com.novaone.app.core

/** Small recursive-descent calculator: + − × ÷ % ^ ( ) and decimals. */
object Calc {
    fun eval(src: String): Double {
        val s = src.replace('×', '*').replace('÷', '/').replace('−', '-').replace(" ", "")
        val p = Parser(s)
        val v = p.expr()
        if (p.pos != s.length) throw IllegalArgumentException("Unexpected '${s[p.pos]}'")
        if (v.isNaN() || v.isInfinite()) throw ArithmeticException("Math error")
        return v
    }

    fun format(v: Double): String {
        if (v == Math.rint(v) && kotlin.math.abs(v) < 1e15) return v.toLong().toString()
        var t = String.format(java.util.Locale.US, "%.10f", v).trimEnd('0').trimEnd('.')
        if (t.isEmpty()) t = "0"
        return t
    }

    private class Parser(val s: String) {
        var pos = 0
        fun expr(): Double {
            var v = term()
            while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                val op = s[pos++]
                val r = term()
                v = if (op == '+') v + r else v - r
            }
            return v
        }

        fun term(): Double {
            var v = power()
            while (pos < s.length && (s[pos] == '*' || s[pos] == '/')) {
                val op = s[pos++]
                val r = power()
                if (op == '/' && r == 0.0) throw ArithmeticException("Cannot divide by zero")
                v = if (op == '*') v * r else v / r
            }
            return v
        }

        fun power(): Double {
            val b = unary()
            if (pos < s.length && s[pos] == '^') {
                pos++
                return Math.pow(b, power())
            }
            return b
        }

        fun unary(): Double {
            if (pos < s.length && s[pos] == '-') { pos++; return -unary() }
            if (pos < s.length && s[pos] == '+') { pos++; return unary() }
            var v = primary()
            while (pos < s.length && s[pos] == '%') { pos++; v /= 100.0 }
            return v
        }

        fun primary(): Double {
            if (pos >= s.length) throw IllegalArgumentException("Incomplete expression")
            if (s[pos] == '(') {
                pos++
                val v = expr()
                if (pos >= s.length || s[pos] != ')') throw IllegalArgumentException("Missing )")
                pos++
                return v
            }
            val st = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (st == pos) throw IllegalArgumentException("Unexpected '${s[pos]}'")
            return s.substring(st, pos).toDoubleOrNull() ?: throw IllegalArgumentException("Bad number")
        }
    }
}

data class UnitDef(val id: String, val en: String, val bn: String, val toBase: Double)

data class UnitCategory(val id: String, val en: String, val bn: String, val units: List<UnitDef>)

object Units {
    // factors convert to the base unit of the category (metre, kilogram, square metre, litre, m/s, byte)
    val categories: List<UnitCategory> = listOf(
        UnitCategory("length", "Length", "দৈর্ঘ্য", listOf(
            UnitDef("m", "Metre", "মিটার", 1.0), UnitDef("km", "Kilometre", "কিলোমিটার", 1000.0),
            UnitDef("cm", "Centimetre", "সেন্টিমিটার", 0.01), UnitDef("mm", "Millimetre", "মিলিমিটার", 0.001),
            UnitDef("in", "Inch", "ইঞ্চি", 0.0254), UnitDef("ft", "Foot", "ফুট", 0.3048),
            UnitDef("yd", "Yard", "গজ", 0.9144), UnitDef("mi", "Mile", "মাইল", 1609.344))),
        UnitCategory("weight", "Weight", "ওজন", listOf(
            UnitDef("kg", "Kilogram", "কেজি", 1.0), UnitDef("g", "Gram", "গ্রাম", 0.001),
            UnitDef("mg", "Milligram", "মিলিগ্রাম", 0.000001), UnitDef("lb", "Pound", "পাউন্ড", 0.45359237),
            UnitDef("oz", "Ounce", "আউন্স", 0.028349523125), UnitDef("bhori", "Bhori / Tola (11.664 g)", "ভরি (১১.৬৬৪ গ্রাম)", 0.011664),
            UnitDef("maund", "Maund (37.3242 kg)", "মণ (৩৭.৩২৪২ কেজি)", 37.3242))),
        UnitCategory("area", "Area", "ক্ষেত্রফল", listOf(
            UnitDef("sqm", "Square metre", "বর্গমিটার", 1.0), UnitDef("sqft", "Square foot", "বর্গফুট", 0.09290304),
            UnitDef("sqin", "Square inch", "বর্গইঞ্চি", 0.00064516), UnitDef("acre", "Acre", "একর", 4046.8564224),
            UnitDef("decimal", "Decimal / শতাংশ (435.6 sq ft)", "শতাংশ (৪৩৫.৬ বর্গফুট)", 40.4685642),
            UnitDef("ha", "Hectare", "হেক্টর", 10000.0))),
        UnitCategory("volume", "Volume", "আয়তন", listOf(
            UnitDef("l", "Litre", "লিটার", 1.0), UnitDef("ml", "Millilitre", "মিলিলিটার", 0.001),
            UnitDef("gal", "US gallon", "মার্কিন গ্যালন", 3.785411784), UnitDef("cup", "US cup", "কাপ (মার্কিন)", 0.2365882365))),
        UnitCategory("speed", "Speed", "গতি", listOf(
            UnitDef("kmh", "km/h", "কিমি/ঘণ্টা", 1.0 / 3.6), UnitDef("ms", "m/s", "মি/সেকেন্ড", 1.0),
            UnitDef("mph", "mph", "মাইল/ঘণ্টা", 0.44704), UnitDef("kn", "Knot", "নট", 0.514444))),
        UnitCategory("data", "Data", "ডেটা", listOf(
            UnitDef("b", "Byte", "বাইট", 1.0), UnitDef("kb", "KB", "কেবি", 1024.0),
            UnitDef("mb", "MB", "এমবি", 1048576.0), UnitDef("gb", "GB", "জিবি", 1073741824.0),
            UnitDef("tb", "TB", "টিবি", 1099511627776.0))),
        UnitCategory("temp", "Temperature", "তাপমাত্রা", listOf(
            UnitDef("c", "°C", "°সে", 1.0), UnitDef("f", "°F", "°ফা", 1.0), UnitDef("k", "Kelvin", "কেলভিন", 1.0)))
    )

    fun convert(cat: UnitCategory, from: UnitDef, to: UnitDef, v: Double): Double {
        if (cat.id == "temp") {
            val c = when (from.id) { "f" -> (v - 32.0) * 5.0 / 9.0; "k" -> v - 273.15; else -> v }
            return when (to.id) { "f" -> c * 9.0 / 5.0 + 32.0; "k" -> c + 273.15; else -> c }
        }
        return v * from.toBase / to.toBase
    }
}
