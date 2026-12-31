package app.minhavida.novo.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import app.minhavida.dados.ConversaAberta
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlin.math.max

/** Onde a conversa vira linhas. Os testes põem na mesma linha da tela. */
internal var CONTAS: CoroutineDispatcher = Dispatchers.Default

/** A mensagem que sai da caixa e vira balão. */
@Stable internal class Voo(val texto: String, val de: Rect) { var k by mutableStateOf(""); var balao: LayoutCoordinates? = null; val x = Animatable(0f) }

/** A lista da conversa: o que ela mostra, onde está e como se mexe. Vive enquanto a tela vive, mesmo quando o chat vazio vira conversa. */
@Stable internal class EstadoDoFio(val lista: LazyListState, private val densidade: Float) {
    private val montador = Montador(); val chegada = Chegada()
    var montado by mutableStateOf(Montado.NADA); private set
    var voo by mutableStateOf<Voo?>(null)
    /** A mensagem cuja conversa ainda está nascendo no servidor. A que não saiu vem do caderno (ConversaAberta.saindo). */
    var local by mutableStateOf<Turno?>(null)
    /** O balão da mensagem que ainda não saiu: é debaixo dele que vai o estado dela. */
    var presa by mutableStateOf(""); private set
    /**
     * O vão depois da resposta: é ele que deixa a última pergunta parar no alto. Só se sabe o tamanho dele um quadro depois do conteúdo; se o conteúdo encolhe nesse meio-tempo, a
     * lista bate no fim e a pergunta desce. Por isso, enquanto algo muda de tamanho o vão sobra (folga), e quem segura o dedo no lugar certo é Limite.
     */
    var resto by mutableIntStateOf(0); private set
    private var exato = 0; private var conteudo = -1; private var mexeuEm = 0L; private var folga = false
    /** Algo da conversa vai mudar de tamanho (abrir passos, responder a um pedido). */
    fun mexe() { mexeuEm = System.nanoTime() / 1_000_000; if (!folga) { folga = true; resto = exato + altura } }
    private var altura = 0
    /** Uma corrotina da tela: tira a folga quando tudo parou. */
    suspend fun assentar() { while (true) { snapshotFlow { resto }.first { folga }; while (montado.viva || voando || local != null || System.nanoTime() / 1_000_000 - mexeuEm < 420) delay(120); folga = false; resto = exato } }
    /** Descer além da última linha (ou da pergunta no alto) não é permitido enquanto há folga. */
    val limite = object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
            if (!folga || available.y >= 0f) return androidx.compose.ui.geometry.Offset.Zero
            val i = lista.layoutInfo; val fim = i.visibleItemsInfo.lastOrNull { it.key == RESTO } ?: return androidx.compose.ui.geometry.Offset.Zero
            val k = montado.antes.getOrNull(montado.pergunta)?.k; val per = i.visibleItemsInfo.find { it.key == k }?.offset ?: -1_000_000; val pode = max(0, max(per, fim.offset - (i.viewportEndOffset - i.afterContentPadding)))
            return androidx.compose.ui.geometry.Offset(0f, kotlin.math.min(0f, available.y + pode))
        }
    }
    /** Longe do fim: aparece o botão de descer. */
    var longe by mutableStateOf(false); private set
    var pronto by mutableStateOf(false)
    /** O espaço que o teclado tomou embaixo, em pixels. */
    var teclado by mutableIntStateOf(0)
    private var subiu = 0f; var voando = false; private set

    private data class Segue(val turnos: List<Turno>, val viva: Turno?, val ja: Boolean, val espera: Boolean)
    /** Segue a conversa: cada mudança vira linhas prontas, de uma vez, sem a tela ver um meio do caminho. */
    suspend fun seguir(c: ConversaAberta) = snapshotFlow {
        val x = c.saindo?.takeIf { it.aparece }; val l = x?.let { Turno("u-" + it.id, "dono", texto = it.completo.ifEmpty { it.anexos.joinToString(", ") { a -> if (a.voz) "Mensagem de voz" else a.nome } }, em = it.em) } ?: local; val ja = l != null && x == null && c.turnos.lastOrNull { it.dono }?.let { (it.em ?: 0) >= l.em!! - 1000 } == true
        val t = if (l != null && !ja) c.turnos + l else c.turnos
        Segue(t, c.viva ?: if (l != null && !ja && x == null) Turno("run-local", "hermes", viva = true) else null, ja, x != null)
    }.conflate().collect { (t, viva, ja, espera) ->
        val m = withContext(CONTAS) { montador.montar(t, viva) }
        Snapshot.withMutableSnapshot { if (ja) local = null; chegada.mudou(m); montado = m; presa = if (espera) m.antes.getOrNull(m.pergunta)?.k.orEmpty() else "" }
    }

    /** Depois de cada medida da lista. */
    fun mediu(i: LazyListLayoutInfo) {
        val fim = i.visibleItemsInfo.lastOrNull { it.key == RESTO }; val k = montado.antes.getOrNull(montado.pergunta)?.k; val per = i.visibleItemsInfo.find { it.key == k }
        val livre = i.viewportEndOffset - i.afterContentPadding
        altura = i.viewportSize.height
        if (fim != null) { val c = if (per != null) fim.offset - per.offset else 1_000_000; if (c != conteudo) { if (conteudo >= 0 && pronto) mexe(); conteudo = c }; exato = max(0, livre + teclado - c); resto = if (folga) exato + altura else exato }
        longe = i.totalItemsCount > 1 && (fim == null || fim.offset - livre > 90 * densidade)
    }
    /** Abre no fim: a resposta curta com a pergunta no alto, a comprida na última linha. */
    suspend fun abrirNoFim() {
        lista.scrollToItem(max(0, lista.layoutInfo.totalItemsCount - 1)); // sem folga no número: um salto enorme faz a lista montar a conversa inteira
        withFrameNanos { }; mediu(lista.layoutInfo); withFrameNanos { }
        if (resto > 0) { lista.scrollToItem(max(0, montado.pergunta)); withFrameNanos { }; mediu(lista.layoutInfo) }
    }
    private suspend fun desliza(quanto: Float, velocidade: Float = 0f) { if (quanto == 0f) return; lista.scroll { var ja = 0f; Animatable(0f).animateTo(quanto, Mola.tela(), velocidade * quanto) { scrollBy(value - ja); ja = value } } }
    suspend fun irAoFim() {
        val f = lista.layoutInfo.visibleItemsInfo.find { it.key == RESTO }; if (f == null) lista.scrollToItem(max(0, lista.layoutInfo.totalItemsCount - 3)); withFrameNanos { }
        val i = lista.layoutInfo; val g = i.visibleItemsInfo.find { it.key == RESTO }; if (g != null) desliza((g.offset - (i.viewportEndOffset - i.afterContentPadding)).toFloat()) else lista.animateScrollToItem(i.totalItemsCount - 1)
        colado = true
    }
    /** Ele tocou na seta: a tela acompanha o texto que chega, até a resposta acabar ou ele mexer na conversa. */
    private var colado by mutableStateOf(false)
    private fun falta(i: LazyListLayoutInfo): Float { val g = i.visibleItemsInfo.find { it.key == RESTO } ?: return i.viewportSize.height * .5f; return (g.offset - (i.viewportEndOffset - i.afterContentPadding)).toFloat() }
    suspend fun acompanhar(calmo: Boolean): Unit = snapshotFlow { colado }.collect { if (it) try {
        lista.scroll {
            while (colado) {
                // nada cresceu: espera sem gastar quadro. Resposta pronta e mais de um segundo parado: acabou
                if (falta(lista.layoutInfo) <= .5f) { withTimeoutOrNull(1200) { snapshotFlow { lista.layoutInfo }.first { x -> falta(x) > .5f } } ?: if (montado.viva) continue else break }
                withFrameNanos { }; val f = falta(lista.layoutInfo); if (f > .5f) scrollBy(if (calmo) f else max(1f, f * .16f))
            }
        }
    } catch (e: CancellationException) { currentCoroutineContext().ensureActive() } finally { colado = false } } // o dedo dele tem prioridade e interrompe
    /** Ele mandou: a conversa sobe até a pergunta parar logo abaixo dos botões, e o texto vai da caixa até lá. */
    suspend fun mandou(v: Voo?, k: String) = coroutineScope {
        voando = true; colado = false
        try {
            mexe(); teclado = 0; subiu = 0f; v?.k = k
            var alvo = lista.layoutInfo.visibleItemsInfo.find { it.key == k }
            repeat(3) { if (alvo == null) { withFrameNanos { }; alvo = lista.layoutInfo.visibleItemsInfo.find { it.key == k } } }
            if (alvo == null) { lista.scrollToItem(max(0, montado.pergunta - 1)); withFrameNanos { }; alvo = lista.layoutInfo.visibleItemsInfo.find { it.key == k } }
            if (v != null) launch { v.x.animateTo(1f, Mola.tela(), 2f); voo = null }
            alvo?.let { desliza(it.offset.toFloat(), 2f) }
        } finally { voando = false; if (voo === v) { withContext(NonCancellable) { v?.x?.snapTo(1f) }; voo = null } }
    }
    /** O teclado vai abrir ou fechar (altura final). Se ele estava no fim, o fim continua logo acima da caixa; se lia mais acima, nada se mexe. */
    suspend fun teclado(alturaFinal: Int, folga: Float) {
        val i = lista.layoutInfo; val fim = i.visibleItemsInfo.find { it.key == RESTO }
        if (alturaFinal > 0) {
            val livre = i.viewportEndOffset - i.afterContentPadding + teclado; if (fim == null || fim.offset > livre + 90 * densidade) { teclado = alturaFinal; return }
            teclado = alturaFinal; withFrameNanos { }; val falta = fim.offset - (livre - alturaFinal) + folga; if (falta > 0) { subiu += falta; desliza(falta) }
        } else if (teclado > 0) { val volta = subiu; subiu = 0f; try { if (volta > 0 && !voando) desliza(-volta) } finally { teclado = 0 } } // um toque na lista interrompe a volta: o espaço do teclado sai do mesmo jeito
    }
    companion object { const val RESTO = "resto" }
}

/** O balão no caminho entre a caixa e o lugar dele. Desenhado por cima de tudo, porque sai de dentro da caixa. */
@Composable internal fun BoxScope.VooDaMensagem(v: Voo) = Balao(v.texto, Modifier.graphicsLayer {
    val x = v.x.value; val b = v.balao?.takeIf { it.isAttached }?.positionInWindow(); val dx = v.de.left - 18 * density; val dy = v.de.top - 12 * density
    translationX = if (b == null) dx else entre(dx, b.x, x); translationY = if (b == null) dy else entre(dy, b.y, x)
}) { (v.x.value * 1.6f).coerceIn(0f, 1f) }
