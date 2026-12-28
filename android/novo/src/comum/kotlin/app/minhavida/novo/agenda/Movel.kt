package app.minhavida.novo.agenda

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import app.minhavida.novo.base.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.*

/* Movimento que obedece ao dedo, usado pela Agenda e pelas Notas: um número que se arrasta e que uma mola leva, as páginas que passam de lado e a lista em que as linhas andam até o lugar novo. */

/** Um número que o dedo põe onde quer e uma mola leva ao destino. Mudar de destino no meio guarda a velocidade. */
@Stable internal class Movel(inicio: Float, private val escopo: CoroutineScope, private val aoMudar: (Float) -> Unit = {}) {
    var x by mutableFloatStateOf(inicio); private set
    var v = 0f; private set
    private var job: Job? = null
    var andando by mutableStateOf(false); private set
    private fun por(n: Float) { x = n; aoMudar(n) }
    fun para() { job?.cancel(); job = null; andando = false }
    fun poe(n: Float) { para(); v = 0f; por(n) }
    fun vai(alvo: Float, velocidade: Float? = null, mola: AnimationSpec<Float> = Mola.tela(), fim: () -> Unit = {}) {
        val v0 = velocidade ?: if (andando) v else 0f; job?.cancel(); andando = true; val eu = Any(); dono = eu
        job = escopo.launch { animate(x, alvo, v0, mola) { a, b -> v = b; por(a) }; if (dono === eu) { andando = false; v = 0f; fim() } }
    }
    private var dono: Any? = null
}

/**
 * Páginas lado a lado, sem começo nem fim: a posição é um número só, então o dedo pode pegar no meio do caminho e puxões seguidos somam.
 * aoAlvo(novo): já se sabe para onde vai (mude título e textos). aoPassar(posição): a cada quadro. aoChegar: parou.
 */
@Stable internal class Passador(inicio: Int, escopo: CoroutineScope, private val calmo: Boolean, private val aoAlvo: (Int) -> Unit = {}, private val aoPassar: (Float) -> Unit = {}, private val aoChegar: (Int) -> Unit = {}) {
    private val m = Movel(inicio.toFloat(), escopo) { aoPassar(it) }
    var alvo by mutableIntStateOf(inicio); private set
    val pos get() = m.x; val andando get() = m.andando
    /** Salto longo: a página k mostra, até chegar, o que estava na tela. Só uma página passa, não todas. */
    var empresta by mutableStateOf<Pair<Int, Int>?>(null); private set
    /** De onde e para onde, durante um salto longo. */
    var salto by mutableStateOf<Pair<Int, Int>?>(null); private set
    internal var largura = 1f
    fun mostra(k: Int) = empresta?.let { if (it.first == k) it.second else k } ?: k
    fun poe(n: Int) { empresta = null; salto = null; alvo = n; m.poe(n.toFloat()) }
    fun para() = m.para()
    internal fun segue(p: Float) = m.poe(p)
    fun vai(n: Int, velocidade: Float? = null, seguido: Boolean = false) {
        if (n == alvo && !m.andando && m.x == n.toFloat()) return
        val longe = abs(n - m.x) > 1.9f && !seguido; val de = m.x.roundToInt()
        val s = if (n > m.x) 1 else -1
        if (longe) { empresta = n - s to mostra(de); salto = de to n } else if (empresta?.first == n) { empresta = null; salto = null } // voltou no meio do salto: a página passa a ser ela mesma
        alvo = n; aoAlvo(n); if (longe) m.poe((n - s).toFloat())
        fun chegou() { empresta = null; salto = null; aoChegar(n) }
        if (calmo) { m.poe(n.toFloat()); chegou() } else m.vai(n.toFloat(), if (longe) 0f else velocidade, fim = ::chegou)
    }
}

/** Desenha o Passador. A página que chega já está montada: a vizinha se monta quando a tela sossega. pode: false deixa o gesto para outro. pegou: ele começou a arrastar. */
@Composable internal fun Paginas(p: Passador, modifier: Modifier = Modifier, vizinhas: Boolean = true, pode: () -> Boolean = { true }, pegou: () -> Unit = {}, conteudo: @Composable (Int) -> Unit) {
    val a by remember(p) { derivedStateOf { floor(p.pos + 1e-4f).toInt() } }; val b by remember(p) { derivedStateOf { ceil(p.pos - 1e-4f).toInt() } }; var prontas by remember(p) { mutableIntStateOf(0) }
    LaunchedEffect(p.alvo, p.andando) { if (!p.andando && vizinhas) { prontas = 0; repeat(4) { withFrameNanos { } }; prontas = 1; repeat(2) { withFrameNanos { } }; prontas = 2 } }
    val quais = buildSet { add(a); add(b); add(p.alvo); if (!p.andando && prontas > 0) add(p.alvo + 1); if (!p.andando && prontas > 1) add(p.alvo - 1) }.sorted()
    Layout({ for (k in quais) { val i = p.mostra(k); key(i) { Box(Modifier.layoutId(k).then(if (k == p.alvo) Modifier else Modifier.clearAndSetSemantics { })) { conteudo(i) } } } }, modifier.clipToBounds().naoPuxaMenu().puxaPaginas(p, pode, pegou)) { med, k ->
        p.largura = k.maxWidth.toFloat().coerceAtLeast(1f); val ps = med.map { it.layoutId as Int to it.measure(Constraints(k.maxWidth, k.maxWidth, k.minHeight, k.maxHeight)) }
        val h = ps.filter { it.first == a || it.first == b }.maxOfOrNull { it.second.height } ?: 0
        layout(k.maxWidth, h) { for ((n, q) in ps) q.placeWithLayer(0, 0) { translationX = (n - p.pos) * size.width; alpha = if (abs(n - p.pos) >= 1f) 0f else 1f } }
    }
}

/** Arrastar as páginas. Com a página ainda andando, encostar o dedo já a segura, e o toque não vale para o que está embaixo. */
private fun Modifier.puxaPaginas(p: Passador, pode: () -> Boolean, pegou: () -> Unit): Modifier = pointerInput(p) {
    awaitEachGesture {
        val d = awaitFirstDown(false, PointerEventPass.Initial); if (!pode() || d.type == PointerType.Mouse) return@awaitEachGesture
        val meio = p.andando; val vt = VelocityTracker(); vt.addPointerInputChange(d); val base: Int; val ini: Float; var andou = 0f; var solto = true; val id = d.id
        if (meio) { p.para(); d.consume(); ini = p.pos; base = p.alvo }
        else {
            awaitPointerEvent(PointerEventPass.Main); var sobra = 0f
            awaitHorizontalTouchSlopOrCancellation(id) { c, s -> c.consume(); sobra = s } ?: return@awaitEachGesture
            pegou(); ini = p.pos; base = ini.roundToInt(); andou = sobra; p.segue(ini - andou / size.width)
        }
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial); val c = e.changes.find { it.id == id } ?: run { solto = false; null } ?: break
            if (c.changedToUpIgnoreConsumed()) { c.consume(); break }
            vt.addPointerInputChange(c); andou += c.positionChange().x; c.consume(); p.segue(ini - andou / size.width)
        }
        // pegou no meio do caminho e puxou de novo: conta a partir de onde já ia, senão puxões seguidos se perdem
        val v = if (solto) vt.calculateVelocity().x else 0f; val pos = p.pos
        val n = if (abs(v) > 250 * density) { if (meio) base - sign(v).toInt() else if (v < 0) floor(pos).toInt() + 1 else ceil(pos).toInt() - 1 } else pos.roundToInt()
        p.vai(n.coerceIn(base - 1, base + 1), -v / size.width, true)
    }
}

/* ---------- a lista em que as linhas andam ---------- */
private class Lugar<X>(val chave: Any, x: X) { var item by mutableStateOf(x); val some = Animatable(1f); val desl = Animatable(0f); var y = -1; var saindo by mutableStateOf(false) }

/** Coluna curta em que a linha que entra surge, a que sai some no lugar e as outras andam até o lugar novo (260 ms). Para lista comprida, LazyColumn com animado(). */
@Composable internal fun <X> ColunaViva(itens: List<X>, chave: (X) -> Any, modifier: Modifier = Modifier, conteudo: @Composable (X) -> Unit) {
    val e = rememberCoroutineScope(); val calmo = LocalCalmo.current; val lugares = remember { mutableStateListOf<Lugar<X>>().apply { itens.distinctBy(chave).forEach { add(Lugar(chave(it), it)) } } }; val antes = remember { arrayOf<Any?>(itens) }
    if (antes[0] !== itens) { antes[0] = itens
        val novos = itens.distinctBy(chave); val ks = novos.map(chave); val velhos = lugares.associateBy { it.chave }; val fica = novos.map { x -> val k = chave(x); velhos[k]?.also { l -> l.item = x; if (l.saindo) { l.saindo = false; e.launch { l.some.animateTo(1f, some()) } } } ?: Lugar(k, x).also { l -> if (!calmo) e.launch { l.some.snapTo(0f); l.some.animateTo(1f, some(Tempo.T3)) } } }
        val r = ArrayList(fica); lugares.forEachIndexed { i, l -> if (l.chave !in ks && !calmo) { if (!l.saindo) { l.saindo = true; e.launch { l.some.animateTo(0f, some(Tempo.T2)); if (l.saindo) lugares.remove(l) } }; r.add(i.coerceAtMost(r.size), l) } }
        if (r.size != lugares.size || r.indices.any { r[it] !== lugares[it] }) { lugares.clear(); lugares.addAll(r) }
    }
    Layout({ for (l in lugares) key(l.chave) { Box(Modifier.layoutId(l).then(if (l.saindo) Modifier.clearAndSetSemantics { } else Modifier)) { conteudo(l.item) } } }, modifier) { med, k ->
        val ps = med.map { @Suppress("UNCHECKED_CAST") (it.layoutId as Lugar<X>) to it.measure(k.copy(minHeight = 0, maxHeight = Constraints.Infinity)) }; val alto = ps.sumOf { if (it.first.saindo) 0 else it.second.height }
        layout(k.maxWidth, max(alto, k.minHeight)) { var y = 0
            for ((l, p) in ps) { if (l.saindo) { p.placeWithLayer(0, l.y.coerceAtLeast(0), -1f) { alpha = l.some.value; translationY = l.desl.value }; continue }
                if (l.y >= 0 && l.y != y && !calmo) { val d = l.y - y + l.desl.value; e.launch { l.desl.snapTo(d); l.desl.animateTo(0f, muda(260)) } }; l.y = y
                p.placeWithLayer(0, y) { translationY = l.desl.value; alpha = l.some.value }; y += p.height } }
    }
}

/** No computador, texto marcado pelo teclado (Shift e setas) ganhava os puxadores de toque do celular. Aqui a marca fica, os puxadores não aparecem. */
@Composable internal fun SemPuxadores(conteudo: @Composable () -> Unit) { val s = androidx.compose.foundation.text.selection.LocalTextSelectionColors.current
    CompositionLocalProvider(androidx.compose.foundation.text.selection.LocalTextSelectionColors provides remember(s) { androidx.compose.foundation.text.selection.TextSelectionColors(androidx.compose.ui.graphics.Color.Transparent, s.backgroundColor) }, content = conteudo) }
