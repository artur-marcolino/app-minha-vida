package app.minhavida.novo.agenda

import androidx.compose.animation.core.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*

/** Um compromisso na régua. r = onde ele está agora, em px do conteúdo que rola. */
@Stable internal class Bloco(e: Evento, r: Rect, escopo: kotlinx.coroutines.CoroutineScope) { var e by mutableStateOf(e); var r by mutableStateOf(r); var cx = r; var de: Rect? = null; var livre by mutableStateOf(false); private var a = r; private var b = r
    private val m = Movel(1f, escopo) { k -> this.r = lerRect(a, b, k) }
    fun vai(para: Rect) { a = r; b = para; if (a == b) return; m.poe(0f); m.vai(1f, 0f, Mola.firme()) }; fun para() = m.para() }
private fun lerRect(a: Rect, b: Rect, k: Float) = Rect(entre(a.left, b.left, k), entre(a.top, b.top, k), entre(a.right, b.right, k), entre(a.bottom, b.bottom, k))

/**
 * Por horas: segurar um compromisso transforma a lista em régua. Arrasta, estica pelas duas bolinhas, leva para outro dia pela semana, e a lista volta.
 * O dedo que segurou a linha continua mandando. Tudo aqui em px; x e y da raiz.
 */
@Stable internal class Regua(private val s: DiaNoCelular, private val c: Casca, private val dens: Density, private val vibra: (Vibra) -> Unit) {
    /** O tamanho da tela, em px: a tela preenche a cada desenho. */
    var larg = 1f; var alt = 1f
    var d by mutableStateOf(""); private set; var aberta by mutableStateOf(false); private set; private var saindo = false; val eM = Movel(0f, s.escopo)
    private val u = dens.density; val hora = 66 * u; val x0 = 44 * u; val margem = 24 * u; var h0 = 6; var topo by mutableFloatStateOf(0f); val blocos = mutableStateListOf<Bloco>(); var sel by mutableStateOf<String?>(null); var rol = ScrollState(0); var mesa: Mesa? = null
    class Arrasto(val o: Bloco, val lado: Int, val y0: Float, val x0: Float, val s0: Float) { var ini by mutableIntStateOf(minDe(o.e.hora)); var fim by mutableIntStateOf(o.e.fimMinutos); var dia: Int? = null; val a = o.cx; var dedo = Offset(x0, y0) }
    var arr by mutableStateOf<Arrasto?>(null); private set; private var beira: Job? = null
    val altura get() = (24 - h0) * hora + 150 * u
    fun y(m: Int) = (m / 60f - h0) * hora + 14 * u
    private fun evs(m: Mesa) = m.dia(d).filter { !it.noAlto }
    private fun caixa(e: Evento, l: Map<String, LadoALado>): Rect { val g = l[e.id] ?: LadoALado(0, 1, 1); val w = (larg - 2 * margem - x0) / g.de; val x = x0 + g.coluna * w; val y = y(minDe(e.hora)); return Rect(x, y, x + w * g.largura - 4 * u, y + max(26 * u, (e.fimMinutos - minDe(e.hora)) / 60f * hora - 3 * u)) }

    fun abre(m: Mesa, dia: String, pega: Evento?, dedo: Offset?) {
        if (aberta) return; mesa = m; d = dia; saindo = false; val l = evs(m); h0 = min(6, l.minOfOrNull { minDe(it.hora) / 60 } ?: 6); topo = min(s.topoDaLista(), 420 * u); val cols = ladoALado(l); blocos.clear()
        for (e in l) { val r = s.lugares.linha(e.id)?.daLinha(); val cx = caixa(e, cols); blocos += Bloco(e, cx, s.escopo).also { it.de = r } }
        val alvo = pega?.let { p -> blocos.find { it.e.id == p.id } }; val teto = max(0f, altura - (alt - topo)); val rolar = if (alvo != null && dedo != null) alvo.cx.top + min(alvo.cx.height / 2, 26 * u) - (dedo.y - topo) else y(if (d == m.hoje) minDe(m.agora) else l.firstOrNull()?.let { minDe(it.hora) } ?: 540) - 90 * u
        rol = ScrollState(rolar.coerceIn(0f, teto).roundToInt()); for (b in blocos) b.de = b.de?.let { Rect(it.left + 48 * u - margem, it.top - topo + rol.value, it.right - margem - 4 * u, it.bottom - topo + rol.value) }
        sel = alvo?.e?.id; aberta = true; for (b in blocos) s.lugares.linha(b.e.id)?.fora = true; s.escopo.launch { s.rolagem.scrollTo(0) }; eM.poe(0f); eM.vai(1f, 0f, Mola.folha())
        if (alvo != null && dedo != null) comeca(alvo, dedo, 0)
    }
    /** A lista mudou por baixo (Google, desfazer): os blocos andam até o lugar novo. */
    fun arruma(m: Mesa) { if (!aberta || saindo) return; mesa = m; val l = evs(m); val cols = ladoALado(l); blocos.removeAll { b -> l.none { it.id == b.e.id } && arr?.o !== b }; for (e in l) { val cx = caixa(e, cols); val b = blocos.find { it.e.id == e.id }; if (b == null) blocos += Bloco(e, cx, s.escopo).also { it.livre = true } else if (arr?.o !== b) { b.e = e; if (b.cx != cx) { b.cx = cx; b.livre = true; b.vai(cx) } } } }
    fun rect(b: Bloco): Rect { val de = b.de; return if (arr?.o === b || b.livre || de == null) b.r else lerRect(de, b.cx, eM.x).let { r -> val k = eM.x.coerceIn(0f, 1f); Rect(r.left, r.top, r.left + entre(de.width, b.cx.width, k), r.top + max(20 * u, entre(de.height, b.cx.height, k))) } }

    fun comeca(b: Bloco, dedo: Offset, lado: Int) { if (!b.e.podeEditar) { vibra(Vibra.ERRO); c.aviso("Só quem organizou pode mudar"); return }; b.para(); b.livre = true; b.r = b.cx; sel = b.e.id; arr = Arrasto(b, lado, dedo.y, dedo.x, rol.value.toFloat())
        // perto da beira a régua anda sozinha: só depois de o dedo ir para lá e ficar um instante, porque a primeira e a última linha já nascem na beira
        beira?.cancel(); beira = s.escopo.launch { var antesT = withFrameNanos { it }; var parado = 0f; while (arr != null) { val t = withFrameNanos { it }; val dt = ((t - antesT) / 1e6f).coerceIn(0f, 50f); antesT = t; val a = arr ?: break; val y = a.dedo.y; val q = if (y > alt - 120 * u && y > a.y0 + 8 * u) (y - alt + 120 * u) / 9 else if (y < topo + 46 * u && y > topo - 6 * u && y < a.y0 - 8 * u) -(topo + 46 * u - y) / 6 else 0f
            parado = if (q == 0f) 0f else parado + dt; val forca = ((parado - 300) / 400).coerceIn(0f, 1f); if (forca > 0f) { val antes = rol.value; rol.dispatchRawDelta(q.coerceIn(-12 * u, 12 * u) * forca * dt / 16.7f); if (rol.value != antes) segue(a.dedo) } } } }
    fun segue(dedo: Offset) { val a = arr ?: return; a.dedo = dedo; val dy = dedo.y - a.y0 + rol.value - a.s0; val dx = dedo.x - a.x0; val e = a.o.e; val i0 = minDe(e.hora); val f0 = e.fimMinutos; val antes = a.ini to a.fim; val passo = (dy / hora * 4).roundToInt() * 15
        val dia = if (a.lado == 0) s.diaEm(dedo) else null; if (dia != a.dia) { a.dia = dia; s.alvoDia = dia?.takeIf { s.dn(it) != d }; if (s.alvoDia != null) vibra(Vibra.LEVE) }
        when (a.lado) { 1 -> { a.fim = (f0 + passo).coerceIn(i0 + 15, 1439); a.o.r = Rect(a.a.left, a.a.top, a.a.right, a.a.top + max(20 * u, a.a.height + dy)) }
            -1 -> { a.ini = (i0 + passo).coerceIn(h0 * 60, f0 - 15); val t = min(a.a.top + dy, a.a.bottom - 18 * u); a.o.r = Rect(a.a.left, t, a.a.right, max(t + 20 * u, a.a.bottom)) }
            else -> { a.ini = (i0 + passo).coerceIn(h0 * 60, max(h0 * 60, 1439 - (f0 - i0))); a.fim = a.ini + f0 - i0; a.o.r = a.a.translate(if (s.alvoDia != null) dx * .5f else dx * .12f, dy) } }
        if (antes != a.ini to a.fim) vibra(Vibra.LEVE) }
    fun solta(cancelado: Boolean) { val a = arr ?: return; arr = null; beira?.cancel(); val dia = s.alvoDia; s.alvoDia = null; val b = a.o; val e = b.e; val m = mesa ?: return; val hi = hm(a.ini); val hf = hm(a.fim)
        if (cancelado || dia == null && hi == e.hora && a.fim == e.fimMinutos) { b.vai(b.cx); return }
        vibra(Vibra.MEDIO); val nd = dia?.let { s.dn(it) } ?: e.dia; val campos = if (dia != null) objeto("dia" to nd, "hora" to e.hora, "fim" to e.fimOu, "diaFim" to somaDias(nd, diasEntre(e.diaInicio, e.diaFim))) else objeto("dia" to e.dia, "hora" to hi, "fim" to if (e.diaFim > e.diaInicio && a.lado != 1) e.fimOu else hf, "diaFim" to if (e.diaFim > e.diaInicio && a.lado != 1) somaDias(e.dia, 1) else e.dia)
        if (dia == null) { val y0 = y(a.ini); b.cx = Rect(b.cx.left, y0, b.cx.right, y0 + max(26 * u, (a.fim - a.ini) / 60f * hora - 3 * u)); b.vai(b.cx) }
        c.quaisDias(m, e, "mudar", desistiu = { b.cx = caixa(e, ladoALado(evs(m))); b.vai(b.cx) }) { al -> if (dia != null) sel = null; val f = m.viva.mudar(e, campos, al); c.aviso(if (dia != null) "Foi para ${emQue(nd).drop(3)}" else "$hi às $hf", desfazer = f.volta) } }
    fun toqueNoVazio(y: Float) { if (sel != null) { sel = null; return }; val m = mesa ?: return; val min = (floor((y - 14 * u) / hora * 2).toInt() * 30 + h0 * 60).coerceIn(0, 1380); val dia = d; sai(); s.escopo.launch { delay(260); c.abrirForm(m.viva, FormAgenda.novo(m, dia, hm(min))) } }
    /** Volta à lista: cada bloco vira a linha dele. */
    fun sai() { if (!aberta || saindo) return; saindo = true; arr = null; vibra(Vibra.LEVE); for (b in blocos) { b.para(); b.cx = b.r; b.livre = false; b.de = s.lugares.linha(b.e.id)?.also { it.fora = true }?.daLinha()?.let { Rect(it.left + 48 * u - margem, it.top - topo + rol.value, it.right - margem - 4 * u, it.bottom - topo + rol.value) } }; sel = null
        eM.vai(0f, 0f, Mola.folha()) { aberta = false; saindo = false; for (l in s.lugares.de.values) l.fora = false; blocos.clear() } }
    /** Quanto da lista ainda se vê por baixo. */
    fun listaAlfa() = if (!aberta) 1f else eM.x.coerceIn(0f, 1f).let { if (saindo) 1 - (it * 1.6f).coerceAtMost(1f) else (1 - it * 3).coerceAtLeast(0f) }
    fun texto(): String { val a = arr; val o = blocos.find { it.e.id == sel }; return if (a != null) "${hm(a.ini)} às ${hm(a.fim)}" else if (o != null) "${o.e.hora} às ${o.e.fimOu}" else "Segure e arraste" }
}

@Composable internal fun DesenhoDaRegua(g: Regua, m: Mesa) {
    if (!g.aberta) return; LaunchedEffect(m) { g.arruma(m) }
    val bg = Cor.bg; val ln = Cor.ln; val tx = Cor.tx; val sf = Cor.sf; val eu = remember { arrayOf<LayoutCoordinates?>(null) }; val dens = androidx.compose.ui.platform.LocalDensity.current
    Box(Modifier.fillMaxSize().padding(top = with(dens) { g.topo.toDp() }).clipToBounds().drawBehind { drawRect(bg, alpha = (g.eM.x * 2.2f).coerceIn(0f, 1f)) }.verticalScroll(g.rol, enabled = g.arr == null).padding(horizontal = 24.dp)) {
        Box(Modifier.fillMaxWidth().height(with(dens) { g.altura.toDp() }).onPlaced { eu[0] = it }.pointerInput(g) { awaitEachGesture {
            val raiz = { p: Offset -> eu[0]?.takeIf { it.isAttached }?.localToRoot(p) ?: p }
            val d = awaitFirstDown(); val p = d.position; val ps = g.blocos.find { it.e.id == g.sel }; val px = 48.dp.toPx(); val lado = ps?.r?.let { r -> if (Rect(r.left + 6.dp.toPx(), r.top - 18.dp.toPx(), r.left + 6.dp.toPx() + px, r.top + 18.dp.toPx()).contains(p)) -1 else if (Rect(r.right - 6.dp.toPx() - px, r.bottom - 18.dp.toPx(), r.right - 6.dp.toPx(), r.bottom + 18.dp.toPx()).contains(p)) 1 else 0 } ?: 0
            val b = if (lado != 0) ps else g.blocos.lastOrNull { it.r.contains(p) }
            if (b == null) { val up = esperaSoltar(d.id); if (up) g.toqueNoVazio(p.y); return@awaitEachGesture }
            val ja = lado != 0 || b === ps
            if (!ja) { val r = withTimeoutOrNull(260) { esperaSoltar(d.id) }; if (r != null) { if (r) { g.sel = b.e.id }; return@awaitEachGesture } } else d.consume()
            g.comeca(b, raiz(p), lado); if (g.arr == null) return@awaitEachGesture; var solto = false; var andou = false
            try { while (true) { val ev = awaitPointerEvent(); val ch = ev.changes.find { it.id == d.id } ?: break; if (ch.positionChanged()) andou = true; ch.consume(); if (!ch.pressed) { solto = true; break }; g.segue(raiz(ch.position)) } } finally { g.solta(!solto || !andou) }
        } }) {
            for (k in g.h0..23) S("%02d".format(k), Modifier.offset { IntOffset(0, (g.y(k * 60) - 10.dp.toPx()).roundToInt()) }.graphicsLayer { alpha = ((g.eM.x - .3f) / .5f).coerceIn(0f, 1f) }.clearAndSetSemantics { }, estilo = Letra.s.coluna())
            Spacer(Modifier.fillMaxSize().drawBehind { val a = ((g.eM.x - .3f) / .5f).coerceIn(0f, 1f); for (k in g.h0..23) drawRect(ln, Offset(g.x0, g.y(k * 60)), Size(size.width - g.x0, 1.dp.toPx()), a) })
            for (b in g.blocos) key(b.e.id) { BlocoNaRegua(g, b, m, sf) }
            if (g.d == m.hoje) Spacer(Modifier.fillMaxSize().zIndex(6f).semantics { contentDescription = "Agora, ${m.agora}" }.drawBehind { val y = g.y(minDe(m.agora)); val a = g.eM.x.coerceIn(0f, 1f); drawRect(tx, Offset(g.x0, y - 1.dp.toPx()), Size(size.width - g.x0, 2.dp.toPx()), a); drawCircle(tx, 5.dp.toPx(), Offset(g.x0, y), a) })
            g.arr?.let { a -> val q = if (a.lado == 1) a.fim else a.ini; S(hm(q), Modifier.zIndex(8f).offset { IntOffset(0, (g.y(q) - 10.dp.toPx()).roundToInt()) }.drawBehind { drawRect(bg) }.padding(end = 4.dp), cor = tx, estilo = Letra.sForte.coluna()) }
        }
    }
}
private suspend fun AwaitPointerEventScope.esperaSoltar(id: PointerId): Boolean { val folga = viewConfiguration.touchSlop; var ini: Offset? = null; while (true) { val e = awaitPointerEvent(PointerEventPass.Final); val c = e.changes.find { it.id == id } ?: return false; val i = ini ?: c.position.also { ini = it }; if (!c.pressed) return true; if ((c.position - i).getDistance() > folga || c.isConsumed) return false } }

@Composable private fun BlocoNaRegua(g: Regua, b: Bloco, m: Mesa, sf: Color) {
    val e = b.e; val cor = m.cor(e.agenda); val fundo = Cor.mistura(cor, Cor.bg, m.forca); val sel = g.sel == e.id; val pega = g.arr?.o === b; val ido = g.d < m.hoje || (g.d == m.hoje && e.fimOu <= m.agora && e.diaFim <= e.dia); val a = g.arr?.takeIf { pega }; val texto = if (a != null) "${hm(a.ini)} às ${hm(a.fim)}" else "${e.hora} às ${e.fimOu}"; val sombra = Color(0xFF3C142A)
    val anel by animateFloatAsState(if (sel || pega) 1f else 0f, some(), label = "anel")
    Layout({ Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "${e.titulo}, das $texto"; selected = sel; onClick { g.sel = if (sel) null else e.id; true } }) {
        T(e.titulo, Modifier.clearAndSetSemantics { }, Letra.texto.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, lineHeight = 22.sp), if (ido) Cor.t2 else Cor.tx, 3); if (b.cx.height > 58 * androidx.compose.ui.platform.LocalDensity.current.density || pega) S(texto, Modifier.clearAndSetSemantics { }, cor = if (ido) Cor.t2 else Cor.tx, linhas = 1, estilo = Letra.s.coluna()) } },
        Modifier.zIndex(if (pega) 9f else if (sel) 2f else 1f).drawWithBloco(g, b, cor, fundo, sf, sombra) { anel }) { med, k ->
        val r = g.rect(b); val w = r.width.roundToInt().coerceAtLeast(1); val h = r.height.roundToInt().coerceAtLeast(1); val curto = b.cx.height < 44.dp.toPx(); val p = med[0].measure(Constraints(0, (w - 24.dp.roundToPx()).coerceAtLeast(0), 0, (h - (if (curto) 3 else 8).dp.roundToPx()).coerceAtLeast(0)))
        layout(w, h) { p.place(14.dp.roundToPx(), if (curto) 3.dp.roundToPx() else 8.dp.roundToPx()) }
    }
}
private fun Modifier.drawWithBloco(g: Regua, b: Bloco, cor: Color, fundo: Color, sf: Color, sombra: Color, anel: () -> Float): Modifier = this.offset { val r = g.rect(b); IntOffset(r.left.roundToInt(), r.top.roundToInt()) }.drawBehind {
    val k = if (b.livre || g.arr?.o === b) 1f else (g.eM.x * 1.8f).coerceIn(0f, 1f); val c = CornerRadius(14.dp.toPx()); if (g.arr?.o === b) for (i in 1..4) drawRoundRect(sombra, Offset(-i * 4.dp.toPx(), 10.dp.toPx() - i * 2.dp.toPx()), Size(size.width + i * 8.dp.toPx(), size.height + i * 5.dp.toPx()), CornerRadius(20.dp.toPx()), alpha = .035f)
    drawRoundRect(fundo, cornerRadius = c, alpha = k); val an = anel(); if (an > 0f) { val o = 1.dp.toPx(); drawRoundRect(cor, Offset(-o, -o), Size(size.width + 2 * o, size.height + 2 * o), CornerRadius(15.dp.toPx()), Stroke(2.dp.toPx()), an)
        for (q in listOf(Offset(30.dp.toPx(), 0f), Offset(size.width - 30.dp.toPx(), size.height))) { drawCircle(sf, 7.dp.toPx(), q, an); drawCircle(cor, 8.dp.toPx(), q, an, Stroke(2.5.dp.toPx())) } } }

/** A caixa enquanto ele ajusta: a hora do que está na mão e Pronto. */
internal fun modoDaRegua(g: Regua): ModoCaixa = ModoCaixa("regua", 56.dp) { Row(Modifier.fillMaxSize().padding(start = 22.dp, end = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(g.texto(), Modifier.weight(1f), Letra.texto.coluna(), linhas = 1); Botao("Pronto", { g.sai() }, tom = Tom.PRINCIPAL) } }
