package app.minhavida.novo.base

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.net.URLDecoder
import java.net.URLEncoder

/* ================= registro: áreas e telas ================= */

/** O botão do alto, à esquerda, quando a tela é a raiz da pilha. Aberta por cima de outra, toda tela ganha o voltar sozinha. */
enum class Alto { MENU, VOLTAR, FECHAR }
/** O que a busca (e o Ctrl K do PC) mostra de uma área. */
class Achado(val icone: Ph, val titulo: String, val apoio: String = "", val quando: String = "", val abrir: (Casca) -> Unit)

/**
 * Uma área do app. ordem: o lugar no menu (Agenda 10, Finanças 20, Notas 30, Agentes 40, Controle 50). icone nulo: não aparece no menu.
 * novo: Ctrl N no computador. busca: o que a busca do app acha aqui. destino: um aviso ou atalho pediu "AGENDA|evento:x"; chega aqui "evento:x" (vazio: só abrir a área).
 * construida = false: aparece no menu como "em construção" e não abre nada.
 */
class Area(val id: String, val nome: String, val icone: Ph?, val inicio: String, val ordem: Int = 50, val telas: List<Tela> = emptyList(), val construida: Boolean = true, val novo: ((Casca) -> Unit)? = null, val busca: ((String) -> List<Achado>)? = null, val destino: ((Casca, String) -> Unit)? = null)

/**
 * Uma tela, "area/nome". celular desenha no celular (e na coluna estreita do PC); pc é a mesma tela no computador, outra composição (sem ela, vale a do celular, no meio).
 * larguraMin: abaixo disso, em dp, o computador não a põe lado a lado. lado: a composição da coluna da direita do computador (sem ela, vale a do celular).
 */
class Tela(val id: String, val alto: Alto = Alto.MENU, val larguraMin: Int = 440, val pc: (@Composable (TelaViva) -> Unit)? = null, val lado: (@Composable (TelaViva) -> Unit)? = null, val celular: @Composable (TelaViva) -> Unit)

/* ================= o que a tela diz à casca ================= */

/** Botão redondo do alto, à direita. */
class BotaoAlto(val icone: Ph, val nome: String, val acao: () -> Unit)
/** ponto: false esconde o ponto rosa do menu nesta tela (ela já mostra o pedido). esquerda: troca o ícone e o que ele faz. */
class AltoDaTela(val direita: List<BotaoAlto> = emptyList(), val ponto: Boolean = true, val esquerda: BotaoAlto? = null, /** celular: o que fica entre o botão da esquerda e os da direita */ val meio: (@Composable RowScope.() -> Unit)? = null)

/** Botão dentro da caixa, à direita: age sobre a tela (parar o agente, opções da nota). */
class BotaoCaixa(val icone: Ph, val nome: String, val acao: () -> Unit)
/** A linha a mais, por cima do texto. fechar: um x no fim dela. */
class LinhaCaixa(val texto: String, val botao: String? = null, val cor: Boolean = false, val fechar: (() -> Unit)? = null, /** depois do texto: o sinal e o nome da frente */ val sinal: (@Composable () -> Unit)? = null, val acao: () -> Unit = {})
/** O círculo do plano, com o texto que aparece com a caixa aberta ("Opus 5.6, Inteligente"). */
class PlanoCaixa(val porcento: Int?, val texto: String, val acao: () -> Unit)
/** Toma a caixa inteira (gravar, ditar, confirmar um lançamento). chave: trocou, o conteúdo troca com esmaecido. */
class ModoCaixa(val chave: String, val altura: Dp, val conteudo: @Composable () -> Unit)

/**
 * O que a caixa de escrever faz nesta tela. Sem ela, a tela não tem caixa.
 * enviar devolve false para manter o texto. previa desenha, a cada letra, o que o app entendeu (vazio = nada). extra: anexos por cima do texto; pode: há o que mandar mesmo sem texto.
 * simples: uma linha só, com x para limpar (busca). rotulo: texto no botão em vez da seta. parar: o botão principal vira parar enquanto não há texto.
 */
class Caixa(
    val texto: String, val enviar: ((String) -> Boolean)? = null, val rotulo: String? = null, val previa: (@Composable (String) -> Unit)? = null, val mais: (() -> Unit)? = null, val mic: (() -> Unit)? = null, val voz: (() -> Unit)? = null,
    val parar: (() -> Unit)? = null, val plano: PlanoCaixa? = null, val botoes: List<BotaoCaixa> = emptyList(), val linha: LinhaCaixa? = null, val extra: (@Composable () -> Unit)? = null, val pode: Boolean = false, val simples: Boolean = false, /** com a lupa no lugar do "mais" */ val lupa: Boolean = false,
    val modo: ModoCaixa? = null, val campo: TextFieldState? = null, val iconeEnviar: Ph = Icone.arrowUp,
    /** Celular: recebe imagem e arquivo colados na caixa. Nulo: só texto. No computador quem recebe é RecebeArquivos. */ val cola: ((List<android.net.Uri>) -> Unit)? = null,
    /** no computador, na mesma linha, antes do texto: as peças apontadas da Mesa */ val comeco: (@Composable () -> Unit)? = null, /** Apagar com a caixa vazia. Devolve true se usou a tecla */ val apagaVazia: (() -> Boolean)? = null,
)

/* ================= de onde a tela nasce ================= */

/** O elemento de onde uma tela se abre e para onde volta. Crie com rememberOrigem() e ponha Modifier.origem(o) nele. */
@Stable class Origem(val canto: Dp) {
    internal var lugar: LayoutCoordinates? = null; internal var visto: Rect? = null
    /** Enquanto a tela sai de dentro dele, o elemento não aparece duas vezes. */
    internal var fora by mutableStateOf(false)
    internal fun agora(): Rect? { lugar?.takeIf { it.isAttached }?.boundsInWindow()?.takeIf { it.width > 1 && it.height > 1 }?.let { visto = it }; return visto }
}
@Composable fun rememberOrigem(canto: Dp = 20.dp) = remember { Origem(canto) }
fun Modifier.origem(o: Origem): Modifier = onPlaced { o.lugar = it }.drawWithContent { if (!o.fora) drawContent() }
/** Linha ou cartão que abre uma tela saindo dele mesmo. fora = 0 em cartão. */
@Composable fun Modifier.abre(id: String, vararg p: Pair<String, Any?>, canto: Dp = 20.dp, fora: Dp = 12.dp, nome: String? = null, aoSegurar: (() -> Unit)? = null): Modifier {
    val c = LocalCasca.current; val o = rememberOrigem(canto)
    return origem(o).toqueLinha(nome, fora, canto, aoSegurar = aoSegurar) { c.ir(id, *p, de = o) }
}

/* ================= a tela viva ================= */

/** Uma tela aberta. As telas recebem esta peça e só falam com a casca por ela (ou por LocalCasca). */
@Stable class TelaViva internal constructor(def: Tela, p: Map<String, String>, val casca: Casca, internal val chave: String, internal val origem: Origem?) {
    var def by mutableStateOf(def); private set
    var p by mutableStateOf(p); private set
    /** A mesma tela passa a ter outro endereço, sem se refazer: o chat vazio que virou conversa. As duas telas precisam ter o mesmo conteúdo (a mesma lambda). */
    fun virar(id: String, vararg p: Pair<String, Any?>) { val d = casca.telaDe(id) ?: return; Snapshot.withMutableSnapshot { def = d; this.p = p.filter { it.second != null }.associate { it.first to it.second.toString() } } }
    internal var campo: LayoutCoordinates? = null
    /** Onde está agora o campo da caixa, na janela: de onde sai o que foi escrito. */
    fun lugarDoCampo(): Rect? = campo?.takeIf { it.isAttached }?.boundsInWindow()?.takeIf { it.width > 1 }
    val id get() = def.id
    fun txt(k: String): String = p[k].orEmpty()
    /** O que está escrito na caixa desta tela. Sobrevive a ir e voltar. */
    val escrito = TextFieldState()
    internal val foco = FocusRequester()
    /** Computador: Ctrl V com o cursor fora da caixa. A imagem copiada entra; texto não, porque ninguém viu onde. */
    internal var cola: (suspend () -> Unit)? = null
    /** A abertura terminou: hora de começar o que é pesado ou enfeite. */
    var assentada by mutableStateOf(false); internal set
    val naFrente get() = casca.pilha.lastOrNull() === this
    /** Teclas que são desta tela no computador. antes: antes de quem tem o foco. Devolva true se usou. */
    internal var tecla: ((androidx.compose.ui.input.key.KeyEvent, antes: Boolean) -> Boolean)? = null
    /** Rolar aqui não esconde os botões nem a caixa. */
    internal var firme = false
    /** Largura e altura que a tela tem, em dp. No PC mudam enquanto ele puxa uma divisória. */
    var largura by mutableStateOf(0.dp); internal set
    var altura by mutableStateOf(0.dp); internal set

    /** Celular: uma linha presa por cima da caixa, que fica na tela mesmo quando a caixa sai (Mesa: o que precisa dele). */
    internal var linhaPresa by mutableStateOf<(@Composable () -> Unit)?>(null)
    @Composable fun UsaLinhaPresa(f: (@Composable () -> Unit)?) { SideEffect { linhaPresa = f } }
    internal var cx by mutableStateOf<Caixa?>(null); internal var al by mutableStateOf(AltoDaTela())
    internal val abre = Animatable(0f); internal val previa = Animatable(0f); internal var lado by mutableFloatStateOf(1f); internal var fechando by mutableStateOf(false); internal var surge = false
    /** Já foi desenhada uma vez: antes disso, a caixa da tela anterior fica onde está. */
    internal var pronta by mutableStateOf(false)
    internal var tratar: (() -> Boolean)? = null; internal var temTratar by mutableStateOf(false); internal var recebeu: ((Any?) -> Unit)? = null; internal var esperando: Any? = null; internal var temEspera = false

    @Composable internal fun GuardaEscrito() { rememberSaveable(saver = Saver<TextFieldState, String>({ escrito.text.toString() }, { t -> if (escrito.text.isEmpty() && t.isNotEmpty()) escrito.setTextAndPlaceCursorAtEnd(t); escrito })) { escrito } }
    /** Diz o que a caixa faz. Chame no corpo da tela; muda sozinha quando o que ela usa muda. */
    @Composable fun UsaCaixa(c: Caixa?) { SideEffect { cx = c } }
    /** Diz os botões do alto. */
    @Composable fun UsaAlto(a: AltoDaTela) { SideEffect { al = a } }
    @Composable fun UsaAlto(vararg direita: BotaoAlto) = UsaAlto(AltoDaTela(direita.toList()))
    /** O Voltar desta tela: devolva true se tratou (fechar uma seleção, sair da edição). */
    @Composable fun AoVoltar(ligado: Boolean = true, f: () -> Boolean) { val g = rememberUpdatedState(f); DisposableEffect(ligado) { tratar = if (ligado) ({ g.value() }) else null; temTratar = ligado; onDispose { tratar = null; temTratar = false } } }
    /** O que a tela que se abriu por cima devolveu em voltar(res). */
    @Composable fun AoReceber(f: (Any?) -> Unit) { val g = rememberUpdatedState(f); DisposableEffect(Unit) { recebeu = { g.value(it) }; if (temEspera) { temEspera = false; val r = esperando; esperando = null; g.value(r) }; onDispose { recebeu = null } } }
    internal val temVoltar get() = temTratar
    fun escreve(t: String) = escrito.setTextAndPlaceCursorAtEnd(t)
    fun focaCaixa() { runCatching { foco.requestFocus() } }

    fun ir(id: String, vararg p: Pair<String, Any?>, de: Origem? = null) = casca.ir(id, *p, de = de)
    fun voltar(res: Any? = null) = casca.voltar(res)
}

/* ================= folha, aviso, painel ================= */

/** Onde a folha aparece no computador: no meio, presa num elemento ou na coluna da direita. No celular é sempre a folha de baixo. */
enum class NoPc { JANELA, BALAO, LADO }
@Stable class FolhaViva internal constructor(val nome: String, val noPc: NoPc, internal val de: Origem?, internal val rola: Boolean, internal val larguraPc: Dp, internal val casca: Casca, internal val aoFechar: () -> Unit, internal val conteudo: @Composable ColumnScope.(FolhaViva) -> Unit) {
    internal val abre = Animatable(0f); internal var alturaPx = 0f; internal var fechando by mutableStateOf(false); internal var velocidade = 0f
    val aberta get() = !fechando
    fun fechar() = casca.fecharFolha(this)
}
class AvisoVivo internal constructor(val texto: String, val botao: String?, internal val acao: (() -> Unit)?, internal val aoSair: (() -> Unit)?, internal val ms: Long) { internal var feito = false; internal var saindo by mutableStateOf(false) }
/** Uma linha de um menu de opções. perigo: apaga ou para algo. */
class Opcao(val icone: Ph?, val nome: String, val apoio: String = "", val perigo: Boolean = false, val tecla: String = "", val acao: () -> Unit)

/* ================= a casca ================= */

val LocalCasca = staticCompositionLocalOf<Casca> { error("sem Casca") }

/**
 * O estado da casca: pilha de telas, menu, folha, avisos, barras. Uma só por janela. Quem desenha é CascaCelular ou CascaPc.
 * As telas chamam ir, voltar, trocar, folha, confirma, aviso, opcoes e espia.
 */
@Stable class Casca(val areas: List<Area>, inicio: List<Pair<String, Map<String, String>>>, internal val escopo: CoroutineScope, val noPc: Boolean) {
    private val telas = areas.flatMap { it.telas }.associateBy { it.id }
    private var vezes = 0
    val pilha = mutableStateListOf<TelaViva>(); internal val saindo = mutableStateListOf<TelaViva>()
    val topo: TelaViva get() = pilha.last()
    init { require(telas.size == areas.sumOf { it.telas.size }) { "duas telas com o mesmo nome" }; for ((id, p) in inicio) if (id in telas) pilha += nova(id, p, null); if (pilha.isEmpty()) pilha += nova(areas.first().inicio, emptyMap(), null); for (e in pilha) { e.assentada = true; escopo.launch { e.abre.snapTo(1f) } } }
    private fun nova(id: String, p: Map<String, String>, de: Origem?) = TelaViva(telas[id] ?: error("tela que não existe: $id"), p, this, "$id#${vezes++}", de)
    fun existe(id: String) = id in telas
    internal fun telaDe(id: String) = telas[id]
    /** Desenho passageiro por cima de tudo, do tamanho da janela, sem receber toque: a mensagem que sai da caixa e vira balão. Quem põe, tira. */
    var porCima by mutableStateOf<(@Composable BoxScope.() -> Unit)?>(null)
    /** Nome errado ou área que ainda não chegou: um aviso, nunca uma queda. */
    private fun falta(id: String): Boolean { if (id in telas) return false; android.util.Log.e("Casca", "tela que não existe: $id"); aviso("Esta parte ainda está em construção."); return true }
    private fun limpos(p: Array<out Pair<String, Any?>>) = p.filter { it.second != null }.associate { it.first to it.second.toString() }

    /* ---------- navegar ---------- */
    private var ultimaIda = 0L
    /** Abre por cima. de: o elemento tocado, de onde a tela sai; sem ele, ela vem do lado. */
    fun ir(id: String, vararg p: Pair<String, Any?>, de: Origem? = null) {
        if (falta(id)) return; val x = limpos(p); val agora = System.nanoTime() / 1_000_000
        if (topo.id == id && topo.p == x) { folhaAtual?.fechar(); if (menuAberto) menu(false); return }
        if (agora - ultimaIda < 250 && de != null) return // dois toques seguidos no mesmo lugar
        ultimaIda = agora
        if (menuAberto) return trocar(id, *p)
        folhaAtual?.fechar(); barras(true); val e = nova(id, x, de?.takeIf { it.agora() != null && !noPc }); pilha += e
    }
    /** Troca a raiz, sem pilha: é o que o menu faz. */
    fun trocar(id: String, vararg p: Pair<String, Any?>) {
        if (falta(id)) return; val x = limpos(p); folhaAtual?.fechar(); barras(true)
        if (pilha.size == 1 && topo.id == id && topo.p == x) { menu(false); return }
        val e = nova(id, x, null); e.surge = !menuAberto; val velhas = pilha.toList(); Snapshot.withMutableSnapshot { pilha.clear(); pilha += e }; velhas.forEach { fora(it) }
        escopo.launch { e.abre.snapTo(1f); if (menuAberto) { repeat(2) { withFrameNanos { } }; menu(false) }; e.assentada = true }
    }
    /** Troca a tela da frente por outra, no lugar (a conversa vazia que ganhou nome). O que está escrito não vai junto. */
    fun substituir(id: String, vararg p: Pair<String, Any?>) { if (falta(id)) return; val v = pilha.removeAt(pilha.lastIndex); val e = nova(id, limpos(p), v.origem); pilha += e; fora(v); escopo.launch { e.abre.snapTo(1f); e.assentada = true } }
    /** O Voltar. res chega em AoReceber da tela de baixo. false = não havia o que voltar. */
    fun voltar(res: Any? = null): Boolean {
        folhaAtual?.let { it.fechar(); return true }; if (menuAberto) { menu(false); return true }
        val e = topo; if (e.tratar?.invoke() == true) return true
        if (pilha.size < 2) return false
        pilha.removeAt(pilha.lastIndex); barras(true); topo.let { b -> val r = b.recebeu; if (res != null) { if (r != null) r(res) else { b.esperando = res; b.temEspera = true } } }
        if (noPc) { fora(e); return true }
        e.fechando = true; saindo += e; if (e.origem?.agora() != null) e.origem.fora = true
        escopo.launch { try { launch { e.previa.animateTo(0f, Mola.tela()) }; e.abre.animateTo(0f, Mola.tela()) } finally { saindo -= e; e.origem?.fora = false; fora(e) } }
        return true
    }
    internal var aoSairDeVez: (String) -> Unit = {}
    private fun fora(e: TelaViva) { e.origem?.fora = false; aoSairDeVez(e.chave) }

    /* ---------- menu ---------- */
    internal val menuX = Animatable(0f); var menuAberto by mutableStateOf(false); private set
    fun menu(abrir: Boolean = !menuAberto, velocidade: Float = 0f) { menuAberto = abrir; if (abrir) barras(true); escopo.launch { menuX.animateTo(if (abrir) 1f else 0f, Mola.folha(), velocidade) } }
    /** Quantos pedidos esperam por ele: acende o ponto rosa no botão do menu. */
    var pendentes by mutableIntStateOf(0)

    /* ---------- folha ---------- */
    internal val folhas = mutableStateListOf<FolhaViva>()
    /** A folha aberta, ou null. */
    val folhaAtual: FolhaViva? get() = folhas.lastOrNull { !it.fechando }
    /**
     * Abre uma folha; se havia outra, ela sai. O conteúdo já rola sozinho; com lista própria (LazyColumn), passe rola = false.
     * O fechar (alto, à esquerda), o véu, puxar para baixo e o gesto de voltar são da casca.
     */
    fun folha(nome: String, noPc: NoPc = NoPc.JANELA, de: Origem? = null, rola: Boolean = true, larguraPc: Dp = 480.dp, aoFechar: () -> Unit = {}, conteudo: @Composable ColumnScope.(FolhaViva) -> Unit): FolhaViva {
        folhaAtual?.fechar(); if (menuAberto) menu(false)
        return FolhaViva(nome, noPc, de, rola, larguraPc, this, aoFechar, conteudo).also { folhas += it }
    }
    internal fun fecharFolha(f: FolhaViva) {
        if (f.fechando) return; f.fechando = true; f.aoFechar()
        escopo.launch { try { if (!noPc) f.abre.animateTo(0f, Mola.folha(), f.velocidade.coerceAtMost(0f)) else f.abre.animateTo(0f, some(120)) } finally { folhas -= f } }
    }
    /** Pergunta antes de fazer. Prefira fazer e oferecer desfazer; isto é para o que não tem volta. */
    fun confirma(titulo: String, texto: String = "", sim: String = "Confirmar", nao: String = "Cancelar", perigo: Boolean = false, aoConfirmar: () -> Unit) { folha(titulo, larguraPc = 420.dp) { f ->
        val v = vibrador(); T(titulo, estilo = Letra.t1); if (texto.isNotEmpty()) T(texto, Modifier.padding(top = 6.dp), cor = Cor.t2)
        Row(Modifier.padding(top = 22.dp), Arrangement.spacedBy(8.dp)) { Botao(sim, { v(Vibra.MEDIO); f.fechar(); aoConfirmar() }, Modifier.weight(1f), if (perigo) Tom.TINTA else Tom.PRINCIPAL); Botao(nao, { f.fechar() }, Modifier.weight(1f)) }
    } }
    /** Menu de opções de uma coisa: folha no celular, balão no computador. */
    fun opcoes(titulo: String, l: List<Opcao>, de: Origem? = null) { folha(titulo, NoPc.BALAO, de, larguraPc = 280.dp) { f ->
        if (titulo.isNotEmpty()) T(titulo, Modifier.padding(bottom = 8.dp), Letra.t1, linhas = 2)
        for (o in l) LinhaLista(o.nome, apoio = o.apoio, icone = o.icone, corDoTitulo = if (o.perigo) Cor.ac else androidx.compose.ui.graphics.Color.Unspecified) { f.fechar(); o.acao() }
    } }

    /* ---------- aviso ---------- */
    internal var avisoAtual by mutableStateOf<AvisoVivo?>(null); private var relogio: Job? = null
    /** Aviso atrás da folha aberta depois dele. */
    internal var avisoAtras by mutableStateOf(false)
    /** Recado curto, um por vez, por 5 s. desfazer: põe o botão Desfazer. aoSair: quando some sem ter sido desfeito. */
    fun aviso(texto: String, botao: String? = null, ms: Long = 5000, aoSair: (() -> Unit)? = null, desfazer: (() -> Unit)? = null, acao: (() -> Unit)? = null) {
        avisoAtual?.let { sairAviso(it) }; val a = AvisoVivo(texto, botao ?: if (desfazer != null) "Desfazer" else null, desfazer ?: acao, aoSair, ms); avisoAtras = false; avisoAtual = a
        relogio?.cancel(); relogio = escopo.launch { delay(ms); sairAviso(a) }
    }
    internal fun sairAviso(a: AvisoVivo) { if (a.saindo) return; a.saindo = true; if (!a.feito) a.aoSair?.invoke(); escopo.launch { delay(Tempo.T3.toLong()); if (avisoAtual === a) avisoAtual = null } }
    internal fun tocarAviso(a: AvisoVivo) { if (a.saindo) return; a.feito = true; relogio?.cancel(); a.saindo = true; escopo.launch { delay(Tempo.T3.toLong()); if (avisoAtual === a) avisoAtual = null }; a.acao?.invoke() } // por último: o que ele faz pode pôr outro aviso

    /* ---------- bichinho ---------- */
    internal var espiando by mutableStateOf<Espia?>(null)
    /** Ele aprende a ficar quieto em Ajustes ("Rami na tela"). */
    var bichinhoLigado by mutableStateOf(true)
    /** A Rami espia por trás da caixa, com um balão curto (até umas 25 letras). fica = true: sem balão, continua até trocar de tela. */
    fun espia(humor: Humor, fala: String? = null, fica: Boolean = false) { if (bichinhoLigado) espiando = Espia(humor, fala, fica, topo.chave) }
    fun semBichinho() { espiando = null }

    /* ---------- barras que saem e voltam ---------- */
    internal var barraAlto by mutableStateOf(true); internal var barraCaixa by mutableStateOf(true)
    /** Algo novo na tela (pedido, erro) traz tudo de volta. */
    fun barras(mostrar: Boolean) { barraAlto = mostrar; barraCaixa = mostrar }
    /** Altura da caixa agora, em px: o conteúdo e o aviso ficam acima dela. */
    var caixaPx by mutableIntStateOf(0); internal set
    /** Altura da linha presa por cima da caixa, em px; 0 sem ela. */
    var presaPx by mutableIntStateOf(0); internal set
    internal var gestoPreso = false; internal var tecladoFechado = true

    /* ---------- guardar e reabrir ---------- */
    internal fun guardar(): List<String> = pilha.map { e -> (listOf(e.id) + e.p.map { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8") }).joinToString("&") }
    companion object { internal fun lerGuardado(l: List<String>) = l.map { s -> val p = s.split('&'); p[0] to p.drop(1).associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") } } }
}
class Espia internal constructor(val humor: Humor, val fala: String?, val fica: Boolean, internal val chave: String)

/** Quem rola ou arrasta de lado: o menu não se abre com o dedo aqui. */
fun Modifier.naoPuxaMenu(): Modifier = this then PrendeGesto
