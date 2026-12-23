package android.graphics.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/** PDF simples: cada folha é uma imagem nítida (3x). Basta para imprimir o relatório. */
class PdfDocument {
    class PageInfo(val l: Int, val a: Int) { class Builder(private val l: Int, private val a: Int, n: Int) { fun create() = PageInfo(l, a) } }
    class Page(val info: PageInfo) {
        internal val img = BufferedImage(info.l * 3, info.a * 3, BufferedImage.TYPE_INT_RGB)
        private val g = img.createGraphics().apply { color = java.awt.Color.WHITE; fillRect(0, 0, img.width, img.height); scale(3.0, 3.0); setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC) }
        val canvas = Canvas(g)
    }
    private val folhas = ArrayList<Page>()
    fun startPage(i: PageInfo) = Page(i); fun finishPage(p: Page) { folhas += p }; fun close() {}
    fun writeTo(s: OutputStream) {
        val o = ByteArrayOutputStream(); val onde = ArrayList<Int>(); fun t(x: String) = o.write(x.toByteArray(Charsets.ISO_8859_1))
        fun obj(corpo: () -> Unit) { onde += o.size(); t("${onde.size} 0 obj\n"); corpo(); t("\nendobj\n") }
        t("%PDF-1.4\n")
        obj { t("<< /Type /Catalog /Pages 2 0 R >>") }
        obj { t("<< /Type /Pages /Count ${folhas.size} /Kids [${folhas.indices.joinToString(" ") { "${3 + it * 3} 0 R" }}] >>") }
        folhas.forEachIndexed { n, p ->
            val b = 3 + n * 3; val jpg = ByteArrayOutputStream().also { Bitmap(p.img).compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray(); val c = "q ${p.info.l} 0 0 ${p.info.a} 0 0 cm /I Do Q"
            obj { t("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${p.info.l} ${p.info.a}] /Resources << /XObject << /I ${b + 1} 0 R >> >> /Contents ${b + 2} 0 R >>") }
            obj { t("<< /Type /XObject /Subtype /Image /Width ${p.img.width} /Height ${p.img.height} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpg.size} >>\nstream\n"); o.write(jpg); t("\nendstream") }
            obj { t("<< /Length ${c.length} >>\nstream\n$c\nendstream") }
        }
        val x = o.size(); t("xref\n0 ${onde.size + 1}\n0000000000 65535 f \n"); onde.forEach { t("%010d 00000 n \n".format(it)) }; t("trailer\n<< /Size ${onde.size + 1} /Root 1 0 R >>\nstartxref\n$x\n%%EOF\n")
        o.writeTo(s)
    }
}
