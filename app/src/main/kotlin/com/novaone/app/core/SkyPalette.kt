package com.novaone.app.core

/** Sky colours (ARGB ints) shared by the animated Home background and the widget artwork. */
object SkyPalette {
    private fun lerp(a: Int, b: Int, t: Float): Int {
        val tt = t.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val x = (a ushr shift) and 0xFF
            val y = (b ushr shift) and 0xFF
            return (x + (y - x) * tt).toInt().coerceIn(0, 255)
        }
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun base(sky: Sky, night: Boolean): IntArray = if (!night) when (sky) {
        Sky.CLEAR -> intArrayOf(0xFF2B7BE0.toInt(), 0xFF8FD0F8.toInt())
        Sky.PARTLY -> intArrayOf(0xFF3D86D6.toInt(), 0xFFA4CBEA.toInt())
        Sky.CLOUDY -> intArrayOf(0xFF6B7F94.toInt(), 0xFFA9B8C6.toInt())
        Sky.DRIZZLE -> intArrayOf(0xFF58697B.toInt(), 0xFF8FA0B0.toInt())
        Sky.RAIN -> intArrayOf(0xFF45566A.toInt(), 0xFF7A8C9E.toInt())
        Sky.HEAVY_RAIN -> intArrayOf(0xFF2E3B4A.toInt(), 0xFF5B6B7C.toInt())
        Sky.STORM -> intArrayOf(0xFF1C2330.toInt(), 0xFF454F5E.toInt())
        Sky.FOG -> intArrayOf(0xFF8E9BA6.toInt(), 0xFFC9D1D8.toInt())
        Sky.HAZE -> intArrayOf(0xFFA89B7E.toInt(), 0xFFE6D3A0.toInt())
        Sky.SNOW -> intArrayOf(0xFF8FA3B8.toInt(), 0xFFDDE6EE.toInt())
    } else when (sky) {
        Sky.CLEAR -> intArrayOf(0xFF050B24.toInt(), 0xFF1B2B5E.toInt())
        Sky.PARTLY -> intArrayOf(0xFF0B1330.toInt(), 0xFF27365F.toInt())
        Sky.CLOUDY -> intArrayOf(0xFF161C28.toInt(), 0xFF2E3848.toInt())
        Sky.DRIZZLE -> intArrayOf(0xFF121822.toInt(), 0xFF2A3341.toInt())
        Sky.RAIN -> intArrayOf(0xFF0F141C.toInt(), 0xFF262F3C.toInt())
        Sky.HEAVY_RAIN -> intArrayOf(0xFF0A0E14.toInt(), 0xFF1D2530.toInt())
        Sky.STORM -> intArrayOf(0xFF07090D.toInt(), 0xFF1A202A.toInt())
        Sky.FOG -> intArrayOf(0xFF262E38.toInt(), 0xFF4A5560.toInt())
        Sky.HAZE -> intArrayOf(0xFF2A2619.toInt(), 0xFF55492F.toInt())
        Sky.SNOW -> intArrayOf(0xFF1F2A38.toInt(), 0xFF4A5A6C.toInt())
    }

    /** [twilight] 0..1: blends toward warm orange/pink/gold dusk or dawn tones. */
    fun colors(sky: Sky, night: Boolean, twilight: Float): IntArray {
        val b = base(sky, night)
        if (twilight <= 0f) return b
        val k = when (sky) {
            Sky.CLEAR, Sky.PARTLY, Sky.HAZE -> 0.85f
            Sky.STORM, Sky.HEAVY_RAIN -> 0.25f
            else -> 0.45f
        } * twilight
        return intArrayOf(lerp(b[0], 0xFF3A4A8F.toInt(), k), lerp(b[1], 0xFFFFA566.toInt(), k))
    }

    fun mid(sky: Sky, night: Boolean, twilight: Float): Int {
        if (twilight <= 0f) return lerp(colors(sky, night, 0f)[0], colors(sky, night, 0f)[1], 0.5f)
        return lerp(colors(sky, night, twilight)[0], 0xFFE8758F.toInt(), 0.55f * twilight)
    }
}
