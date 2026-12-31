package app.minhavida.novo.mesa

import org.jetbrains.skia.*

/** Uma imagem alta com uma linha fina a cada 8 pontos e um quadrado por centena: dá para saber, em qualquer ponto, se o que está na tela é nítido e de onde veio. */
internal object PranchaDeProva {
    fun png(w: Int, h: Int): ByteArray { val b = Bitmap().apply { allocN32Pixels(w, h, true) }; val c = Canvas(b); c.clear(0xFFF6F2EC.toInt()); val p = Paint().apply { color = 0xFF221C2A.toInt(); isAntiAlias = false }
        for (y in 0 until h step 8) c.drawRect(Rect.makeXYWH(200f, y.toFloat(), w - 240f, 1f), p)
        for (y in 0 until h step 100) { val q = Paint().apply { color = 0xFF000000.toInt() or ((y / 100 * 37 % 256) shl 16) or ((y / 100 * 91 % 256) shl 8) or 160 }; c.drawRect(Rect.makeXYWH(60f, y + 20f, 120f, 60f), q) }
        return Image.makeFromBitmap(b).encodeToData(EncodedImageFormat.PNG)!!.bytes.also { b.close() } }
}
