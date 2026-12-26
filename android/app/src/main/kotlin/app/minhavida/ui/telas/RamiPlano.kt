package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import app.minhavida.dados.Conversas
import app.minhavida.nucleo.*
import app.minhavida.ui.minutoAgora
import app.minhavida.ui.naPagina
import app.minhavida.ui.kobo.*

/** Um pedaço da linha: texto, ou a barrinha de blocos quando parte não é nula. junto = espaço curto antes dele. */
private class Pedaco(val texto: String, val cor: androidx.compose.ui.graphics.Color, val parte: Float? = null, val junto: Boolean = true)
private val BARRA = 42.dp; private val CURTO = 6.dp; private val LONGO = 16.dp; private val SETA = 12.dp

/**
 * Quanto do plano já foi, logo abaixo do título da conversa. Uma linha só: quando não cabe (celular estreito, letra grande), saem
 * primeiro as palavras, depois as barras e por fim a semana. Tocar abre a tela Planos.
 */
@Composable internal fun LinhaDoPlano(cs: Conversas, abrir: () -> Unit) {
    minutoAgora() // a renovação e a idade da leitura andam com o relógio
    val m = mostradorDoPlano(cs.status?.get("uso").obj(), System.currentTimeMillis())
    val regua = rememberTextMeasurer(); val d = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().background(Cor.tela).drawBehind { drawRect(Cor.apagado, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.naPagina()
        .clickable(role = Role.Button, onClickLabel = "Abrir Planos", onClick = abrir).semantics { contentDescription = m.descricao }.heightIn(min = 34.dp).padding(horizontal = 14.dp), Alignment.CenterStart) {
        fun largura(l: List<Pedaco>) = with(d) { l.foldIndexed(SETA + CURTO) { i, s, p -> s + (if (i == 0) 0.dp else if (p.junto) CURTO else LONGO) + (if (p.parte != null) BARRA else regua.measure(p.texto, Vt, softWrap = false, maxLines = 1).size.width.toDp() + 1.dp) } }
        val linhas = remember(m.descricao) { linhasDoPlano(m) }
        val l = linhas.firstOrNull { largura(it) <= maxWidth } ?: linhas.last()
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                l.forEachIndexed { i, p ->
                    if (i > 0) Spacer(Modifier.width(if (p.junto) CURTO else LONGO))
                    if (p.parte != null) Blocos(p.parte, p.cor) else T(p.texto, estilo = Vt, cor = p.cor, linhas = 1)
                }
            }
            Pixel(Icone.left, SETA, Cor.lilas, Giro.DIREITA)
        }
    }
}
/** Da mais completa para a mais curta. */
private fun linhasDoPlano(m: MostradorDoPlano): List<List<Pedaco>> {
    if (m.marcas.isEmpty()) return listOf(listOf(Pedaco("plano sem leitura", Cor.lilas)), listOf(Pedaco("sem leitura", Cor.lilas)))
    fun linha(barras: Boolean, quando: Int, marcas: List<MarcaDoPlano> = m.marcas) = marcas.flatMapIndexed { i, j ->
        val pct = j.pct; val cor = if (j.alto) Cor.ambar else Cor.ciano
        listOfNotNull(Pedaco(if (quando == 2) j.nome else j.curto, Cor.lilas, junto = i == 0), if (barras && pct != null) Pedaco("", cor, pct / 100f) else null, Pedaco(if (pct != null) "$pct%" else "--", if (pct != null) cor else Cor.lilas),
            when (quando) { 2 -> j.renova; 1 -> j.ate; else -> "" }.takeIf { it.isNotEmpty() }?.let { Pedaco(it, Cor.lilas) })
    } + if (m.idade.isEmpty()) emptyList() else listOf(Pedaco(m.idade, Cor.ambar, junto = false))
    return listOf(linha(true, 2), linha(true, 1), linha(false, 1), linha(false, 0), linha(false, 0, m.marcas.filter { it.pct != null }.take(1)))
}
@Composable private fun Blocos(parte: Float, cor: androidx.compose.ui.graphics.Color) = Box(Modifier.size(BARRA, 10.dp).border(1.dp, Cor.apagado).padding(2.dp).drawBehind {
    val b = 3.dp.toPx(); val v = 1.dp.toPx(); val fim = size.width * parte.coerceIn(0f, 1f); var x = 0f
    while (x < fim) { drawRect(cor, Offset(x, 0f), Size(minOf(b, fim - x), size.height)); x += b + v }
})
