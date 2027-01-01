package app.minhavida.novo.chat

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import org.jetbrains.skia.Data
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.Paint
import org.jetbrains.skia.TextBlobBuilder

/** O par de novo/src/main/kotlin/.../chat/LetrasNaTela.kt: a mesma letra, na mesma grade. Usada pela forma da voz da Mesa. */
@Suppress("UNUSED_PARAMETER")
internal class LetrasNaTela(c: Context) {
    private val letra by lazy { LetrasNaTela::class.java.getResourceAsStream("/plexmono_700.ttf")?.use { FontMgr.default.makeFromData(Data.makeFromBytes(it.readBytes())) } }
    private val p = Paint().apply { isAntiAlias = true }; private var fonte: Font? = null
    /** letras: nx por linha, ny linhas; cw e ch: a célula, em pixels. */
    fun DrawScope.escrever(letras: CharArray, nx: Int, ny: Int, cw: Float, ch: Float, cor: Color) = drawIntoCanvas { cv ->
        val corpo = ch * 1.12f; val f = fonte?.takeIf { it.size == corpo } ?: Font(letra ?: return@drawIntoCanvas, corpo).also { fonte?.close(); fonte = it }; p.color = cor.toArgb(); val meio = corpo * .34f; val b = TextBlobBuilder(); var tem = false
        for (j in 0 until ny) { val l = (j * nx until j * nx + nx).filter { letras[it] != ' ' }; if (l.isEmpty()) continue; tem = true
            b.appendRunPosH(f, f.getStringGlyphs(String(CharArray(l.size) { letras[l[it]] })), FloatArray(l.size) { (l[it] - j * nx) * cw }, (j + .5f) * ch + meio) }
        if (tem) b.build()?.use { cv.nativeCanvas.drawTextBlob(it, 0f, 0f, p) }; b.close()
    }
}
