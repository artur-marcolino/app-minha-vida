package android.graphics

object Color {
    const val BLACK = -0x1000000; const val TRANSPARENT = 0
    fun parseColor(s: String): Int { val h = s.removePrefix("#"); return (if (h.length == 6) "FF$h" else h).toLong(16).toInt() }
}
