package app.minhavida.ui.kobo

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay

/** Letra de base do texto. Na conversa é a do terminal, e então títulos, listas, tabelas e código seguem a mesma letra. */
private val LocalLetraMd = staticCompositionLocalOf<TextStyle?> { null }

/** As cores saem da cor do texto: letra clara é fundo escuro (conversa), letra escura é janela. */
private class Tinta(val cor: Color) {
    val escuro = cor.luminance() > .5f
    val link = if (escuro) Cor.ciano else Cor.azul
    val caixa = if (escuro) Cor.tela else Cor.campo
    val linha = if (escuro) Cor.azulClaro else Cor.apagado
    val fraco = if (escuro) Cor.lilas else Cor.apagado
}

/**
 * Texto em markdown (GFM), selecionável. O interpretador é o do núcleo (NotasMarkdown.kt): só abre links http, https e mailto.
 * aoMarcar liga as caixas de marcar: recebe a ordem da caixa no texto; use marcarCaixa(texto, indice, marcado) para gravar.
 * aoTocarLink troca o que acontece ao tocar num link; sem ele, abre no Android.
 */
@Composable fun Markdown(texto: String, modifier: Modifier = Modifier, cor: Color = LocalCor.current, letra: TextStyle? = null, aoMarcar: ((indice: Int, marcado: Boolean) -> Unit)? = null, aoTocarLink: ((String) -> Unit)? = null) {
    val blocos = remember(texto) { lerMarkdown(texto) }
    val c = LocalContext.current; val mv = LocalMv.current
    val tocar by rememberUpdatedState(aoTocarLink); val marcar by rememberUpdatedState(aoMarcar)
    val abrir = remember(c) { { u: String ->
        val t = tocar
        if (t != null) t(u) else try { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: android.content.ActivityNotFoundException) { mv.avisar("Nenhum app deste aparelho abre esse link.") }
    } }
    val t = remember(cor) { Tinta(cor) }
    SelectionContainer(modifier) { CompositionLocalProvider(LocalCor provides cor, LocalLetraMd provides letra) { Blocos(blocos, t, abrir, if (aoMarcar == null) null else { i, m -> marcar?.invoke(i, m) }) } }
}

@Composable private fun Blocos(l: List<Bloco>, t: Tinta, abrir: (String) -> Unit, marcar: ((Int, Boolean) -> Unit)?) {
    val base = LocalLetraMd.current
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        for (b in l) when (b) {
            is Paragrafo -> Rico(b.texto, t, abrir)
            is Titulo -> Rico(b.texto, t, abrir, Modifier.semantics { heading() }, if (base != null) base.copy(fontWeight = FontWeight.Bold, fontSize = base.fontSize * (if (b.nivel == 1) 1.25f else if (b.nivel == 2) 1.12f else 1f), lineHeight = base.lineHeight * (if (b.nivel == 1) 1.2f else if (b.nivel == 2) 1.1f else 1f)) else when (b.nivel) { 1 -> Letra.titulo.copy(fontSize = 22.sp, lineHeight = 28.sp); 2 -> Letra.titulo.copy(fontSize = 19.sp, lineHeight = 25.sp); 3 -> Letra.barra.copy(fontSize = 17.sp, lineHeight = 22.sp); else -> Letra.barra.copy(lineHeight = 20.sp) })
            is Codigo -> BlocoCodigo(b, t)
            is Divisoria -> Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(2.dp).background(t.linha))
            is Citacao -> Box(Modifier.fillMaxWidth().drawBehind { drawRect(t.link, Offset.Zero, Size(3.dp.toPx(), size.height)) }.padding(start = 13.dp)) { Blocos(b.blocos, t, abrir, marcar) }
            is Lista -> ListaMd(b, t, abrir, marcar)
            is Tabela -> TabelaMd(b, t, abrir)
        }
    }
}

@Composable private fun Rico(l: List<Trecho>, t: Tinta, abrir: (String) -> Unit, modifier: Modifier = Modifier, estilo: TextStyle = LocalLetraMd.current ?: Letra.leitura, alinhar: TextAlign = TextAlign.Unspecified) {
    val terminal = LocalLetraMd.current != null
    val a = remember(l, t, terminal) {
        buildAnnotatedString {
            for (x in l) {
                val s = SpanStyle(fontWeight = if (x.negrito) FontWeight.Bold else null, fontStyle = if (x.italico) FontStyle.Italic else null, textDecoration = if (x.riscado) TextDecoration.LineThrough else null,
                    fontFamily = if (x.codigo && !terminal) Letra.plex else null, background = if (x.codigo) t.caixa else Color.Unspecified)
                val u = x.link
                if (u == null) withStyle(s) { append(x.texto) }
                else withLink(LinkAnnotation.Clickable(u, TextLinkStyles(SpanStyle(t.link, textDecoration = TextDecoration.Underline), pressedStyle = SpanStyle(background = Cor.azulClaro))) { abrir(u) }) { withStyle(s) { append(x.texto) } }
            }
        }
    }
    BasicText(a, modifier, estilo.copy(color = t.cor, textAlign = alinhar))
}

@Composable private fun ListaMd(l: Lista, t: Tinta, abrir: (String) -> Unit, marcar: ((Int, Boolean) -> Unit)?) {
    Column(Modifier.fillMaxWidth()) {
        l.itens.forEachIndexed { n, i ->
            val c = i.caixa
            Row(Modifier.fillMaxWidth()) {
                if (c != null) {
                    val nome = i.texto.joinToString("") { it.texto }
                    val quadro: @Composable (Modifier) -> Unit = { m -> Box(m.size(20.dp).background(Cor.campo).relevo(true).drawBehind { if (c) drawRect(Cor.azul, Offset(5.dp.toPx(), 5.dp.toPx()), Size(size.width - 10.dp.toPx(), size.height - 10.dp.toPx())) }) }
                    // a linha toda é o alvo; o texto continua com links que abrem
                    Row(Modifier.weight(1f).then(if (marcar != null) Modifier.heightIn(min = 48.dp).toggleable(c, role = Role.Checkbox) { marcar(i.indice, it) } else Modifier.padding(vertical = 3.dp)).semantics { contentDescription = nome }, verticalAlignment = Alignment.CenterVertically) {
                        quadro(Modifier.padding(end = 0.dp)); Spacer(Modifier.width(10.dp))
                        Rico(if (c) i.texto.map { it.copy(riscado = true) } else i.texto, if (c) remember(t) { Tinta(t.fraco) }.let { x -> if (x.escuro == t.escuro) x else t } else t, abrir, Modifier.weight(1f))
                    }
                } else {
                    BasicText(if (l.numerada) "${l.inicio + n}." else "•", Modifier.widthIn(min = 20.dp).padding(end = 6.dp), (LocalLetraMd.current ?: Letra.leitura).copy(color = t.link))
                    Rico(i.texto, t, abrir, Modifier.weight(1f))
                }
            }
            for (f in i.filhas) Box(Modifier.padding(start = 20.dp)) { ListaMd(f, t, abrir, marcar) }
        }
    }
}

@Composable private fun BlocoCodigo(b: Codigo, t: Tinta) {
    val c = LocalContext.current; var copiado by remember { mutableStateOf(false) }
    LaunchedEffect(copiado) { if (copiado) { delay(1600); copiado = false } }
    Column(Modifier.fillMaxWidth().background(Cor.tela).border(1.dp, if (t.escuro) Cor.azul else Color.Black)) {
        DisableSelection {
            Row(Modifier.fillMaxWidth().background(Cor.azulFundo).padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                T(b.lingua, Modifier.weight(1f), Letra.miudo, Color.White, 1)
                Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Copiar código") { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("código", b.texto)); copiado = true }.padding(horizontal = 14.dp), Alignment.Center) { T(if (copiado) "Copiado" else "Copiar", estilo = Letra.rotulo, cor = Color.White) }
            }
        }
        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(10.dp)) { BasicText(b.texto.ifEmpty { " " }, style = (LocalLetraMd.current ?: Letra.corpo).copy(color = Cor.janela, shadow = null), softWrap = false) }
    }
}

/** Colunas na largura do conteúdo, até 220 dp; tabela larga rola de lado. */
@Composable private fun TabelaMd(b: Tabela, t: Tinta, abrir: (String) -> Unit) {
    val n = b.cabeca.size; val filas = remember(b) { listOf(b.cabeca) + b.linhas }
    Box(Modifier.horizontalScroll(rememberScrollState())) {
        Layout({
            filas.forEachIndexed { y, f -> f.forEachIndexed { x, cel ->
                Box(Modifier.border(.5.dp, t.linha).background(if (y == 0) (if (t.escuro) Cor.azulFundo else Cor.lilasClaro) else if (t.escuro) Color.Transparent else Cor.campo).padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Rico(if (y == 0) cel.map { it.copy(negrito = true) } else cel, t, abrir, Modifier.fillMaxWidth(), LocalLetraMd.current ?: Letra.corpo, when (b.alinhar[x]) { Alinhar.CENTRO -> TextAlign.Center; Alinhar.DIREITA -> TextAlign.End; else -> TextAlign.Unspecified })
                }
            } }
        }) { m, _ ->
            val teto = 220.dp.roundToPx()
            val larg = IntArray(n) { x -> filas.indices.maxOf { y -> m[y * n + x].maxIntrinsicWidth(Constraints.Infinity) }.coerceIn(40.dp.roundToPx(), teto) }
            val alt = IntArray(filas.size) { y -> (0 until n).maxOf { x -> m[y * n + x].minIntrinsicHeight(larg[x]) } }
            val p = m.mapIndexed { i, q -> q.measure(Constraints.fixed(larg[i % n], alt[i / n])) }
            layout(larg.sum(), alt.sum()) { var y = 0; for (f in filas.indices) { var x = 0; for (c in 0 until n) { p[f * n + c].place(x, y); x += larg[c] }; y += alt[f] } }
        }
    }
}
