package app.minhavida.novo.pc

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.Conversas
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.marcado
import app.minhavida.nucleo.norm
import app.minhavida.nucleo.quandoConversa

enum class SoNaPaleta { CONVERSAS, AJUSTES }
internal class PaletaViva(texto: String, val so: SoNaPaleta?) { val campo = TextFieldState(texto); var em by mutableIntStateOf(0) }
/** fica: tocar não fecha a busca (um ajuste que muda ali mesmo). direita: o que a linha tem no fim, como um interruptor. lado: abrir ao lado (Ctrl Enter ou Alt e clique). */
class LinhaDaPaleta(val icone: Ph, val titulo: String, val apoio: String = "", val quando: String = "", val tecla: String = "", val lado: (() -> Unit)? = null, val direita: (@Composable () -> Unit)? = null, val fica: Boolean = false, val acao: () -> Unit)
class GrupoDaPaleta(val titulo: String, val linhas: List<LinhaDaPaleta>)
/** Quem põe os ajustes do Controle na busca: (o que ele escreveu, só ajustes?, a mesa). */
var ajustesNaPaleta: ((String, Boolean, MesaPc) -> List<GrupoDaPaleta>)? = null

private fun MesaPc.daConversa(cs: Conversas, x: app.minhavida.nucleo.Conversa, hoje: java.time.LocalDate) = LinhaDaPaleta(Icone.chatCircle, x.titulo, quando = if (x.ativa) x.frase else quandoConversa(x.quando, hoje), lado = { aoLado("chat/conversa", mapOf("id" to x.id)) }) { abreConversa(x.id) }
private fun MesaPc.achar(texto: String, so: SoNaPaleta?, cs: Conversas, hoje: java.time.LocalDate): List<GrupoDaPaleta> {
    val q = texto.trim(); val n = norm(q); val l = cs.lista.orEmpty(); fun conversas(max: Int) = l.filter { n.isEmpty() || norm(it.titulo).contains(n) }.take(max).map { daConversa(cs, it, hoje) }
    if (so == SoNaPaleta.CONVERSAS) return listOf(GrupoDaPaleta("", conversas(200))); if (so == SoNaPaleta.AJUSTES) return ajustesNaPaleta?.invoke(q, true, this).orEmpty()
    val ir = noMenu().filter { it.construida }.mapIndexed { i, x -> LinhaDaPaleta(x.icone, x.nome, tecla = "Ctrl+${i + 2}", lado = { aoLado(x.tela) }) { trocar(x.tela) } } + LinhaDaPaleta(Icone.gauge, "Planos e uso") { trocar("chat/planos") } + LinhaDaPaleta(Icone.chartBar, "Painéis", quando = "no navegador") { paineisNoNavegador() } + LinhaDaPaleta(Icone.gearSix, "Ajustes", tecla = "Ctrl+,") { trocar("chat/ajustes") }
    if (q.isEmpty()) return listOf(GrupoDaPaleta("Conversas de agora", conversas(4)), GrupoDaPaleta("Ir para", ir), GrupoDaPaleta("Criar", listOf(LinhaDaPaleta(Icone.notePencil, "Conversa nova", tecla = "Ctrl+N") { abreConversa(null) })))
    val coisas = raiz.areas.filter { it.construida && it.id != "controle" }.flatMap { a -> runCatching { a.busca?.invoke(q) }.getOrNull().orEmpty().take(4).map { x -> LinhaDaPaleta(x.icone, x.titulo, x.apoio, x.quando, lado = { aoLado(a.inicio)?.let { c -> x.abrir(c.casca) } }) { if (uso.area == a.id) x.abrir(uso.casca) else { trocar(a.inicio); x.abrir(uso.casca) } } } }
    val agentes = cs.agentes.lista.orEmpty().filter { norm(it.titulo).contains(n) }.take(2).map { a -> LinhaDaPaleta(Icone.usersThree, a.titulo, if (a.vivo) "trabalhando" else "terminado") { trocar("chat/agentes", mapOf("id" to a.id)) } }
    return listOf(GrupoDaPaleta("", ir.filter { norm(it.titulo).contains(n) }.take(3) + conversas(4) + agentes), GrupoDaPaleta("Nas suas coisas", coisas.take(6))) + ajustesNaPaleta?.invoke(q, false, this).orEmpty() + GrupoDaPaleta("Criar", listOf(LinhaDaPaleta(Icone.notePencil, "Conversa nova: “$q”") { pergunta(q) }))
}
/** Abre uma conversa nova com o texto já na caixa. */
internal fun MesaPc.pergunta(q: String) { if (uso.tela.id == "chat/inicio") { uso.tela.escreve(q); foca() } else abreConversa(null, mapOf("pede" to q)) }

@Composable internal fun PaletaNaTela(m: MesaPc, p: PaletaViva) {
    val cs = Conversas.de(LocalContext.current); val hoje = hojeAgora(); val foco = remember { FocusRequester() }; val a = remember { Animatable(if (m.porTecla || m.calmo) 1f else 0f) }; LaunchedEffect(Unit) { foco.requestFocus(); a.animateTo(1f, some(Tempo.T2)) }; LaunchedEffect(cs) { if (cs.lista == null) cs.carregarLista() }
    val texto = p.campo.text.toString(); val grupos = remember(texto, cs.lista, cs.agentes.lista, ajustesNaPaleta) { m.achar(texto, p.so, cs, hoje).filter { it.linhas.isNotEmpty() } }; val linhas = remember(grupos) { grupos.flatMap { it.linhas } }; LaunchedEffect(texto) { p.em = 0 }
    fun vai(x: LinhaDaPaleta, lado: Boolean) { if (x.fica) { x.acao(); return }; m.fechaPaleta(); if (lado && x.lado != null) x.lado.invoke() else x.acao() }
    Fora({ a.value }) { m.fechaPaleta() }
    BoxWithConstraints(Modifier.fillMaxSize()) { val alto = maxHeight; val larg = minOf(760.dp, maxWidth - 48.dp); val rola = rememberScrollState(); val lugares = remember(linhas) { IntArray(linhas.size * 2) }
        LaunchedEffect(p.em, linhas) { if (linhas.isNotEmpty() && m.porTecla) { val i = p.em.coerceIn(linhas.indices); val y = lugares[i * 2]; val h = lugares[i * 2 + 1]; if (p.em == 0) rola.scrollTo(0) else if (y < rola.value) rola.scrollTo(y) else if (y + h > rola.value + rola.viewportSize) rola.scrollTo(y + h - rola.viewportSize) } }
        Column(Modifier.align(Alignment.TopCenter).padding(top = max(56.dp, alto * .16f)).width(larg).graphicsLayer { val x = a.value; alpha = x; val e = .97f + .03f * x; scaleX = e; scaleY = e; transformOrigin = TransformOrigin(.5f, 0f) }.solta(Forma.balao, altura = 24.dp).clip(Forma.balao).semantics { paneTitle = "Buscar"; isTraversalGroup = true }.seguraAperto().padding(10.dp)) {
            Row(Modifier.height(60.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Ic(Icone.magnifyingGlass, 24.dp, Cor.t2); val estilo = Letra.texto.copy(fontSize = 20.sp, color = Cor.tx)
                BasicTextField(p.campo, Modifier.weight(1f).focusRequester(foco).focusProperties { onExit = { if (m.paleta === p) cancelFocusChange() } }.semantics { contentDescription = "Buscar" }.onPreviewKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.DirectionDown -> { if (linhas.isNotEmpty()) p.em = (p.em + 1) % linhas.size; true }; Key.DirectionUp -> { if (linhas.isNotEmpty()) p.em = (p.em - 1 + linhas.size) % linhas.size; true }
                    Key.Enter, Key.NumPadEnter -> { linhas.getOrNull(p.em)?.let { vai(it, e.isCtrlPressed || e.isAltPressed) }; true }; else -> false } }, textStyle = estilo, cursorBrush = SolidColor(Cor.ac), lineLimits = TextFieldLineLimits.SingleLine,
                    decorator = { d -> if (p.campo.text.isEmpty()) T(when (p.so) { SoNaPaleta.CONVERSAS -> "Procurar conversa"; SoNaPaleta.AJUSTES -> "O que você quer mudar?"; null -> "Buscar ou criar" }, estilo = estilo, cor = Cor.t2, linhas = 1); d() }); Teclas("Esc") }
            Column(Modifier.heightIn(max = minOf(560.dp, alto * .62f)).verticalScroll(rola)) { var i = 0
                if (linhas.isEmpty()) T(if (p.so == SoNaPaleta.CONVERSAS && cs.lista == null) cs.erroLista.ifEmpty { "Lendo as conversas" } else "Nada com “${texto.trim()}”.", Modifier.padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 26.dp), cor = Cor.t2)
                grupos.forEachIndexed { g, grupo -> if (grupo.titulo.isNotEmpty()) S(grupo.titulo, Modifier.padding(start = 18.dp, end = 18.dp, top = if (g > 0) 16.dp else 8.dp, bottom = 4.dp), estilo = Letra.sForte) else Spacer(Modifier.height(6.dp))
                    for (x in grupo.linhas) { val k = i++; LinhaNaPaleta(x, texto.trim(), p.em == k, { y, h -> if (k * 2 + 1 < lugares.size) { lugares[k * 2] = y; lugares[k * 2 + 1] = h } }, { if (!m.porTecla) p.em = k }) { vai(x, m.comAlt || m.comCtrl) } } }
                Spacer(Modifier.height(8.dp)) }
        } }
}
@Composable private fun LinhaNaPaleta(x: LinhaDaPaleta, q: String, on: Boolean, onde: (Int, Int) -> Unit, passou: () -> Unit, aoTocar: () -> Unit) = Row(Modifier.fillMaxWidth().onPlaced { val p = it.parentLayoutCoordinates; if (p != null) onde(p.localPositionOf(it, Offset.Zero).y.toInt(), it.size.height) }.then(if (on) Modifier.background(Cor.bu, RoundedCornerShape(18.dp)) else Modifier).pointerInput(x) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Move || e.type == PointerEventType.Enter) passou() } } }
    .clickable(null, null, role = Role.Button, onClick = aoTocar).semantics { selected = on }.heightIn(min = if (x.apoio.isNotEmpty()) 62.dp else 46.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Ic(x.icone, 22.dp, Cor.t2); Column(Modifier.weight(1f)) { T(marcado(x.titulo, q), linhas = 1); if (x.apoio.isNotEmpty()) S(x.apoio, linhas = 1) }; x.direita?.invoke(); if (x.quando.isNotEmpty()) S(x.quando, linhas = 1); if (x.tecla.isNotEmpty()) Teclas(x.tecla, if (on) Cor.sf else Cor.bu)
}
