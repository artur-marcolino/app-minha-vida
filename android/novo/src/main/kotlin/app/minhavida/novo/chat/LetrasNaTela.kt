package app.minhavida.novo.chat

import android.content.Context
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import app.minhavida.R

/** Uma grade de letras de largura igual, escrita linha a linha: 33 chamadas por desenho, sem criar objeto nenhum. O par do computador não desenha: a voz é só do celular. */
internal class LetrasNaTela(c: Context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = c.resources.getFont(R.font.plexmono_700) }
    /** letras: nx por linha, ny linhas; cw e ch: a célula, em pixels. */
    fun DrawScope.escrever(letras: CharArray, nx: Int, ny: Int, cw: Float, ch: Float, cor: Color) = drawIntoCanvas { cv ->
        val corpo = ch * 1.12f; p.textSize = corpo; p.letterSpacing = (cw - corpo * .6f) / corpo; p.color = cor.toArgb(); val n = cv.nativeCanvas; val meio = corpo * .34f
        for (j in 0 until ny) { var a = j * nx; var b = a + nx; while (a < b && letras[a] == ' ') a++; while (b > a && letras[b - 1] == ' ') b--; if (b > a) n.drawText(letras, a, b - a, (a - j * nx) * cw, (j + .5f) * ch + meio, p) }
    }
}
