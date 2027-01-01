package app.minhavida.novo.mesa

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.*
import app.minhavida.novo.quadro.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*
import androidx.compose.foundation.lazy.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.minhavida.novo.pc.*
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.font.FontWeight
import kotlinx.serialization.json.JsonObject

internal enum class Larga { FALAR, POR, JUNTA, GUARDAR }
/** O que acontece se ele soltar agora. */
internal class AlvoDaMao(val o: Larga, val id: String = "", val k: Int = 0, val nome: String? = null) { override fun equals(other: Any?) = other is AlvoDaMao && other.o == o && other.id == id && other.k == k && other.nome == nome; override fun hashCode() = o.ordinal * 31 + id.hashCode() + k }

/** O mouse na Mesa do computador: leva uma peça ou uma linha da lista. Tudo em px a partir do canto da tela da Mesa. A mão do celular e a da grade antiga ficam em SegurarELevar.kt e Mao.kt. */
@Stable internal class MaoNoPc(val b: Bancada) {
    var id by mutableStateOf<String?>(null); private set
    var dedo by mutableStateOf(Offset.Zero); private set
    var alvo by mutableStateOf<AlvoDaMao?>(null); private set
    /** A ordem da mesa como fica se ele soltar agora; só de peça que já está nela. */
    var previa by mutableStateOf<List<String>?>(null); private set
    var daLista by mutableStateOf(false); private set
    var agarra = Offset.Zero; private set; var largura = 0f; private set
    /** Peças "p:id", linhas "l:id", e as partes: caixa, lista, mesa, rola, solta. */
    val onde = HashMap<String, LayoutCoordinates>(); var raiz: LayoutCoordinates? = null; val corpos = HashMap<String, Corpo>(); val alturas = mutableStateMapOf<String, Int>()
    val rola = ScrollState(0); private var rolaEra = 0; private var antes = emptyList<String>(); private var base = emptyList<Pair<String, Rect>>()
    /** O que está com o foco do teclado. */ var foco: String? = null
    internal var densidade = 1f; internal var fantasma = 330f; /** a tela já se desenhou uma vez */ internal var desenhou = false

    fun rect(k: String): Rect? = rect(onde[k])
    fun rect(c: LayoutCoordinates?): Rect? { val r = raiz ?: return null; return if (c?.isAttached == true && r.isAttached) r.localBoundingBoxOf(c, false).takeIf { it.width > 1 && it.height > 1 } else null }
    fun daRaiz(c: LayoutCoordinates?, p: Offset): Offset? { val r = raiz ?: return null; return if (c?.isAttached == true && r.isAttached) r.localPositionOf(c, p) else null }

    fun comeca(i: String, chave: String, linha: Boolean, em: Offset) { val r = rect(chave) ?: return; daLista = linha; dedo = em; largura = min(r.width, fantasma * densidade); agarra = Offset((em.x - r.left).coerceIn(20f, largura - 20f), (em.y - r.top).coerceIn(10f, 90f * densidade))
        antes = b.naMesa; rolaEra = rola.value; base = antes.mapNotNull { x -> rect("p:$x")?.let { x to it } }; alvo = null; previa = null; id = i; leva(em) }
    private fun meio(r: Rect, p: Offset) = r.width > 0 && (p.x - r.left) / r.width in .24f..(.76f) && (p.y - r.top) / r.height in .24f..(.76f)
    private fun junta(i: String, com: String) = AlvoDaMao(Larga.JUNTA, com, nome = b.lei.nomeDeJuntar(listOf(i, com)))
    /** Na mesa vale o lugar em que cada peça estava quando ele pegou: a prévia anda, o alvo não foge do ponteiro. */
    private fun acha(i: String, p: Offset): AlvoDaMao? {
        fun em(k: String) = rect(k)?.contains(p) == true
        val nela = i in antes
        if (em("caixa")) return AlvoDaMao(Larga.FALAR, nome = "Falar disto"); if (em("solta")) return AlvoDaMao(Larga.POR, k = 0, nome = "Deixar na mesa"); val naParte = if (em("lista")) true else em("mesa")
        if (naParte) for ((k, c) in onde) if (k.startsWith("l:")) { val x = k.drop(2); if (x != i && !ehFala(x) && !(x in antes) && rect(c)?.let { meio(it, p) } == true) return junta(i, x) }
        if (em("rola") && base.isNotEmpty()) { val q = p.copy(y = p.y + rola.value - rolaEra); val (x, r) = base.minBy { (_, r) -> hypot(max(max(r.left - q.x, 0f), q.x - r.right), max(max(r.top - q.y, 0f), q.y - r.bottom)) }; val fica = if (nela) null else "Deixar na mesa"; if (x == i) return AlvoDaMao(Larga.POR, k = antes.indexOf(i), nome = fica)
            if (r.contains(q) && meio(r, q)) return junta(i, x); val depois = if ((b.modo?.colunas ?: 1) > 1) (q.x - r.left) / r.width > .5f else (q.y - r.top) / r.height > .5f; return AlvoDaMao(Larga.POR, k = (antes - i).indexOf(x) + if (depois) 1 else 0, nome = fica) }
        if (em("lista") && nela) return AlvoDaMao(Larga.GUARDAR, nome = "Guardar"); if (em("mesa") && !(b.pequena && daLista)) return AlvoDaMao(Larga.POR, k = (antes - i).size, nome = if (nela) null else "Deixar na mesa"); return null }
    fun leva(p: Offset) { val i = id ?: return; dedo = p; val a = acha(i, p); if (a != alvo) alvo = a; if (i in antes) { val l = if (a?.o == Larga.POR) (antes - i).toMutableList().also { it.add(a.k.coerceIn(0, it.size), i) } else antes; if (l != previa) previa = l } }
    fun larga(ok: Boolean) { val i = id ?: return; val a = alvo; id = null; alvo = null; previa = null; if (!ok || a == null) return
        when (a.o) { Larga.FALAR -> b.fala(i); Larga.JUNTA -> b.junta(i, a.id); Larga.GUARDAR -> b.guarda(listOf(i)); Larga.POR -> if (i in antes) b.reordena((antes - i).toMutableList().also { it.add(a.k.coerceIn(0, it.size), i) }) else b.poe(i, a.k) } }

    /* ---------- o segundo clique no mesmo lugar recolhe, mesmo que um botão tenha ido parar embaixo do mouse ---------- */
    private var abriuEm: Pair<String, Offset>? = null
    fun clicou(i: String, em: Offset?) { val abre = !b.aberta(i); b.alterna(i); abriuEm = if (abre && em != null) i to em else null }
    /** O aperto é de recolher? A foto dentro dela fica com o próprio clique: abre grande. */
    fun recolheAqui(p: Offset): String? { val (i, em) = abriuEm ?: return null; if ((p - em).getDistance() > 6 * densidade || !b.aberta(i)) { abriuEm = null; return null }; if (onde.any { (k, c) -> k.startsWith("foto:$i:") && rect(c)?.contains(p) == true }) return null; return i }
    fun esqueceClique() { abriuEm = null }
}
/** Em volta da mesa e da lista: o segundo clique parado vale antes de qualquer botão. */
internal fun Modifier.recolheNoSegundo(m: MaoNoPc): Modifier { var onde: LayoutCoordinates? = null
    return onPlaced { onde = it }.pointerInput(m) { awaitEachGesture { val d = awaitFirstDown(false, PointerEventPass.Initial); val k = currentEvent.keyboardModifiers; if (currentEvent.buttons.isSecondaryPressed || k.isShiftPressed || k.isCtrlPressed) return@awaitEachGesture
        val i = m.daRaiz(onde, d.position)?.let(m::recolheAqui) ?: return@awaitEachGesture; d.consume(); var perto = true
        while (true) { val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == d.id } ?: break; if ((c.position - d.position).getDistance() > 6.dp.toPx()) perto = false; c.consume(); if (!c.pressed) { m.esqueceClique(); if (perto) m.b.fecha(i); break } } } } }

/** Clicar, arrastar mais de 6, Shift ou Ctrl com clique para apontar, botão direito para o menu. Botão e campo de dentro ficam com o próprio clique. aoClicar recebe o lugar do mouse. */
@Composable internal fun Modifier.pegaNoPc(m: MaoNoPc, id: String, chave: String, linha: Boolean, leva: Boolean = true, aoClicar: (Offset?) -> Unit): Modifier { var onde by remember { mutableStateOf<LayoutCoordinates?>(null) }; val clica = rememberUpdatedState(aoClicar); val mp = LocalCasca.current.mesa; val ctx = LocalContext.current
    return onPlaced { onde = it }.aoBotaoDireito { mp?.let { menuDaCoisa(m.b, it, ctx, id) } }.pointerInput(m, id, chave, leva) { awaitEachGesture {
        val d = awaitFirstDown(requireUnconsumed = false); if (d.isConsumed || currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture
        val soma = currentEvent.keyboardModifiers.let { it.isShiftPressed || it.isCtrlPressed }; var andou = false
        while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
            if (!andou) { if (c.changedToUp()) { if (!c.isConsumed) { c.consume(); if (soma) m.b.aponta(id) else clica.value(m.daRaiz(onde, c.position)) }; return@awaitEachGesture }; if (!leva || (c.position - d.position).getDistance() < 6.dp.toPx()) continue; m.comeca(id, chave, linha, m.daRaiz(onde, d.position) ?: return@awaitEachGesture); andou = true }
            c.consume(); if (m.id == null) return@awaitEachGesture /* o Esc cancelou */; m.daRaiz(onde, c.position)?.let(m::leva); if (!c.pressed) { m.larga(true); return@awaitEachGesture } }
        m.larga(false) } } }
/** Corpo de peça aberta: clicar no vazio ou no texto recolhe; arrastar marca o texto para copiar, e o clique seguinte só desmarca. */
@Composable internal fun Modifier.recolheNoClique(m: MaoNoPc, id: String): Modifier { val e = rememberCoroutineScope(); val b = m.b; var marcou by remember(id) { mutableStateOf(false) }
    return pointerInput(m, id) { awaitEachGesture { val d = awaitFirstDown(false, PointerEventPass.Final); if (currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture; val soma = currentEvent.keyboardModifiers.let { it.isShiftPressed || it.isCtrlPressed }; var andou = false; val editava = b.est.editando
        while (true) { val c = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == d.id } ?: break; if ((c.position - d.position).getDistance() > 6.dp.toPx()) andou = true
            if (!c.pressed) { if (andou) marcou = true else if (marcou) marcou = false else if (!c.isConsumed && editava == null) { if (soma) b.aponta(id) else e.launch { withFrameNanos { }; if (b.est.editando == null) b.fecha(id) } }; break } } } } }

/** O que se faz com uma coisa: botão direito, os três pontos da resposta e o pé da peça aberta. */
internal class Acao(val icone: Ph, val nome: String, val faz: () -> Unit)
internal fun acoesDa(b: Bancada, ctx: android.content.Context, id: String): List<Acao> = listOfNotNull(Acao(Icone.chatCircle, "Falar") { b.fala(id) }, if (ehGrupo(id)) null else Acao(Icone.arrowUUpLeft, "Refazer") { b.refaz(id) }, if (ehFala(id)) Acao(Icone.copy, "Copiar") { b.copia(ctx, id) } else null,
    if (id in b.naMesa) Acao(Icone.archive, "Guardar") { b.guarda(listOf(id)) } else Acao(Icone.pushPin, "Fixar") { b.poe(id, 0) })
internal fun menuDaCoisa(b: Bancada, mp: MesaPc, ctx: android.content.Context, id: String) { if (ehConversaAberta(id) || id == b.destaque?.id) return; mp.abreMenu(acoesDa(b, ctx, id).map { a -> ItemDeMenu(a.icone, a.nome, acao = a.faz) }) }

/** A peça na mão, por cima de tudo, e o nome do que acontece se ele soltar. */
@Composable internal fun NaMaoDoPc(m: MaoNoPc) { val i = m.id ?: return; val calmo = LocalCalmo.current; val s by animateFloatAsState(when (m.alvo?.o) { Larga.FALAR, Larga.GUARDAR -> .6f; Larga.JUNTA -> .94f; else -> 1.025f }, if (calmo) snap() else spring(.92f, 360f), label = "na mão"); val d = LocalDensity.current
    Box(Modifier.zIndex(60f).layout { me, k -> val p = me.measure(Constraints(maxWidth = m.largura.roundToInt().coerceAtLeast(1), minWidth = m.largura.roundToInt().coerceAtLeast(1))); layout(0, 0) { p.placeWithLayer(0, 0) { translationX = m.dedo.x - m.agarra.x; translationY = m.dedo.y - m.agarra.y; scaleX = s; scaleY = s; transformOrigin = TransformOrigin((m.agarra.x / p.width).coerceIn(0f, 1f), (m.agarra.y / p.height).coerceIn(0f, 1f)) } } }.solta(RoundedCornerShape(24.dp), altura = 26.dp).clearAndSetSemantics { }) { PecaFechada(m.b, i) }
    val nome = m.alvo?.nome ?: return
    Box(Modifier.zIndex(61f).layout { me, k -> val p = me.measure(k.copy(minWidth = 0, minHeight = 0)); layout(0, 0) { val f = 8.dp.roundToPx(); p.place((m.dedo.x + 16.dp.toPx()).roundToInt().coerceIn(f, max(f, k.maxWidth - p.width - f)), max(f, (m.dedo.y - 54.dp.toPx()).roundToInt())) } }.background(Cor.tx, CircleShape).padding(horizontal = 16.dp, vertical = 7.dp).semantics { liveRegion = LiveRegionMode.Polite }) { T(nome, estilo = F16, cor = Cor.bg, linhas = 1) }
    // perto da borda, a mesa rola
    fun passo(): Float { val r = m.rect("rola") ?: return 0f; return if (m.dedo.x < r.left || m.dedo.x > r.right) 0f else if (m.dedo.y > r.bottom - 40 * d.density && m.dedo.y < r.bottom + 10 * d.density) 8f else if (m.dedo.y < r.top + 30 * d.density && m.dedo.y > r.top - 10 * d.density) -8f else 0f }
    LaunchedEffect(m) { snapshotFlow { passo() }.collectLatest { v -> while (v != 0f) { withFrameNanos { }; if (m.rola.scrollBy(v * d.density) == 0f) break; m.leva(m.dedo) } } } // só gira perto da borda: parado no meio, nada redesenha
}
