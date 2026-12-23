package android.graphics

import java.awt.BasicStroke
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Line2D
import java.awt.image.BufferedImage
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

object Color {
    const val BLACK = -0x1000000; const val TRANSPARENT = 0
    fun parseColor(s: String): Int { val h = s.removePrefix("#"); return (if (h.length == 6) "FF$h" else h).toLong(16).toInt() }
}
class Bitmap(val img: BufferedImage) {
    val width get() = img.width; val height get() = img.height
    fun recycle() {}
    enum class CompressFormat { JPEG, PNG }
    fun compress(f: CompressFormat, q: Int, s: OutputStream): Boolean {
        if (f == CompressFormat.PNG) return ImageIO.write(img, "png", s)
        val rgb = if (img.type == BufferedImage.TYPE_INT_RGB) img else BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).also { it.createGraphics().apply { color = java.awt.Color.WHITE; fillRect(0, 0, width, height); drawImage(img, 0, 0, null); dispose() } }
        val w = ImageIO.getImageWritersByFormatName("jpg").next(); val p = w.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = q / 100f }
        ImageIO.createImageOutputStream(s).use { w.output = it; w.write(null, IIOImage(rgb, null, null), p) }; w.dispose(); return true
    }
}
object BitmapFactory {
    /** Pelo Skia, que lê webp; o Java sozinho não lê. */
    fun decodeStream(s: InputStream): Bitmap? = decodeByteArray(s.readBytes())
    fun decodeByteArray(b: ByteArray): Bitmap? = runCatching {
        val i = org.jetbrains.skia.Image.makeFromEncoded(b); val m = org.jetbrains.skia.Bitmap().apply { allocN32Pixels(i.width, i.height); org.jetbrains.skia.Canvas(this).drawImage(i, 0f, 0f) }
        val o = BufferedImage(i.width, i.height, BufferedImage.TYPE_INT_ARGB); for (y in 0 until i.height) for (x in 0 until i.width) o.setRGB(x, y, m.getColor(x, y)); Bitmap(o)
    }.getOrNull()
}
class ImageDecoder private constructor() {
    class Medida(val width: Int, val height: Int); class Info(val size: Medida)
    var allocator = 0; internal var alvo: Medida? = null
    fun setTargetSize(l: Int, a: Int) { alvo = Medida(l, a) }
    class Source(val f: File)
    companion object {
        const val ALLOCATOR_SOFTWARE = 1
        fun createSource(f: File) = Source(f)
        fun decodeBitmap(s: Source, f: (ImageDecoder, Info, Source) -> Unit): Bitmap {
            val b = BitmapFactory.decodeByteArray(s.f.readBytes()) ?: throw java.io.IOException("imagem ilegível"); val d = ImageDecoder(); f(d, Info(Medida(b.width, b.height)), s)
            val a = d.alvo ?: return b
            return Bitmap(BufferedImage(a.width, a.height, BufferedImage.TYPE_INT_ARGB).also { it.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); drawImage(b.img, 0, 0, a.width, a.height, null); dispose() } })
        }
    }
}
class RectF(val left: Float, val top: Float, val right: Float, val bottom: Float)
class Paint(f: Int = 0) { var textSize = 12f; var isFakeBoldText = false; var color = Color.BLACK; companion object { const val ANTI_ALIAS_FLAG = 1; const val FILTER_BITMAP_FLAG = 2 } }
class Canvas(private val g: Graphics2D) {
    private fun cor(p: Paint) { g.color = java.awt.Color(p.color, true) }
    fun drawBitmap(b: Bitmap, de: Any?, r: RectF, p: Paint?) { g.drawImage(b.img, r.left.toInt(), r.top.toInt(), (r.right - r.left).toInt(), (r.bottom - r.top).toInt(), null) }
    fun drawText(s: String, x: Float, y: Float, p: Paint) { cor(p); g.font = Font(Font.SANS_SERIF, if (p.isFakeBoldText) Font.BOLD else Font.PLAIN, 1).deriveFont(p.textSize); g.drawString(s, x, y) }
    fun drawLine(a: Float, b: Float, c: Float, d: Float, p: Paint) { cor(p); g.stroke = BasicStroke(1f); g.draw(Line2D.Float(a, b, c, d)) }
}
