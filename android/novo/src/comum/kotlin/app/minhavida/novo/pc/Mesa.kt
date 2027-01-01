package app.minhavida.novo.pc

import android.content.SharedPreferences
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import java.util.WeakHashMap
import kotlin.math.abs

/*
 * A mesa do computador (prototipo/pc/CASCA.md): menu, colunas lado a lado, coluna da direita, balões, avisos.
 * Cada coluna é uma Casca inteira da base, com a sua pilha: a tela chama t.ir, t.voltar, c.folha e c.aviso como no celular, sem saber que está numa coluna. A mesa olha as cascas e arruma tudo em volta.
 */

internal fun areaDe(id: String) = id.substringBefore('/')
/** Chat vazio e conversa são a mesma tela: ficam lado a lado e uma conversa nunca abre duas vezes. */
internal fun ehConversa(id: String) = id == "chat/inicio" || id == "chat/conversa"
/** Áreas com menu próprio: abaixo de 2300 o menu grande recolhe sozinho. */
private val COM_MENU = setOf("controle")

/** muda(), da base, com outro nome: aqui muda { } é outra coisa. */
private fun desloca(ms: Int = Tempo.T3) = app.minhavida.novo.base.muda<Float>(ms)
/** A borda que uma parte segue quando a coluna muda de lugar. */
enum class Ancora { ESQ, CENTRO, DIR }
/** Uma mudança de lugar em andamento: tudo já está no lugar novo, e o desenho vai do antigo até ele. */
internal class Mov(private val esq: Float, private val centro: Float, private val dir: Float) { val falta = Animatable(1f); fun de(a: Ancora) = falta.value * when (a) { Ancora.ESQ -> esq; Ancora.CENTRO -> centro; Ancora.DIR -> dir }; val parado get() = abs(esq) < 1 && abs(centro) < 1 && abs(dir) < 1 }
/** O que uma tela faz com arquivo arrastado para cima dela (RecebeArquivos). */
class Recebe(val texto: String, val apoio: String, val icone: Ph, val fn: (List<android.net.Uri>) -> Unit)

@Stable class Coluna internal constructor(val n: Int, val casca: Casca) {
    var peso by mutableFloatStateOf(1f); internal var vez = 0
    /** Lugar e largura finais, em dp, a partir da borda da janela. */
    var x by mutableFloatStateOf(0f); internal set
    var w by mutableFloatStateOf(0f); internal set
    /** O que está desenhado. Fica um passo atrás de casca.topo, para a mesa levar a outro lugar o que não é desta coluna antes de aparecer aqui. */
    var tela by mutableStateOf(casca.topo); internal set
    internal var pilha = casca.pilha.toList()
    internal var mov by mutableStateOf<Mov?>(null); internal val nasce = Animatable(1f)
    internal val recebe = mutableStateMapOf<String, Recebe>()
    /** O alto da caixa de escrever, em dp a partir do alto da mesa: os avisos ficam acima dela. */
    internal var altoDaCaixa by mutableStateOf<Float?>(null)
    val conversa get() = ehConversa(tela.id)
    val idDaConversa get() = if (conversa) tela.txt("id") else ""
    val area get() = areaDe(tela.id)
    internal fun fora(a: Ancora) = mov?.de(a) ?: 0f
}

/** A coluna da direita: um detalhe que a tela desenha (folha) ou uma tela inteira, com a própria pilha (casca). */
@Stable class Painel internal constructor(titulo: String, larg: Float, internal val folha: FolhaViva?, internal val dono: Casca, internal val coluna: Coluna?) {
    var titulo by mutableStateOf(titulo); internal var larg by mutableFloatStateOf(larg)
    var w by mutableFloatStateOf(larg); internal set
    /** Passa por cima do centro, com sombra, porque os dois não cabem. */
    var solto by mutableStateOf(false); internal set
    internal val abre = Animatable(0f)
}
class ItemDeMenu(val icone: Ph?, val texto: String, val tecla: String = "", val perigo: Boolean = false, val marcado: Boolean = false, val separa: Boolean = false, /** no lugar do ícone */ val sinal: (@Composable () -> Unit)? = null, val acao: () -> Unit)
internal class MenuAberto(val itens: List<ItemDeMenu>, val em: Rect)
internal class AvisoDaMesa(val a: AvisoVivo, val casca: Casca) { var saindo by mutableStateOf(false) }
internal class DicaViva(val texto: String, val tecla: String, val em: Rect, val doMenu: Boolean)
/** A conversa que ele está levando da lista para o lado. */
internal class Levando(val id: String, val titulo: String) { var em by mutableStateOf(Offset.Zero); var alvo by mutableStateOf<Coluna?>(null); var direita by mutableStateOf(true) }

private val MESAS = WeakHashMap<Casca, MesaPc>()
/** A mesa em que esta casca está; nulo no celular. */
val Casca.mesa: MesaPc? get() = MESAS[this]

@Stable class MesaPc internal constructor(val raiz: Casca, internal val app: android.content.Context, internal val prefs: SharedPreferences, internal val escopo: CoroutineScope) {
    private var seq = 0; private var vez = 0
    val colunas = mutableStateListOf<Coluna>()
    /** As que cabem, na ordem da tela. As outras viram abas. */
    var vistas by mutableStateOf<List<Coluna>>(emptyList()); private set
    internal val saindo = mutableStateListOf<Coluna>()
    var uso by mutableStateOf(nova(raiz.topo.id, raiz.topo.p)); private set
    /** As conversas que estavam lado a lado quando ele foi para uma área: voltam como estavam. */
    private var guarda by mutableStateOf<List<Coluna>?>(null); private var usoDaGuarda: Coluna? = null

    var larg by mutableFloatStateOf(0f); private set
    var alt by mutableFloatStateOf(0f); private set
    private var menuDele: Boolean? = if (prefs.contains(MENU)) prefs.getBoolean(MENU, false) else null
    /** A Mesa usa a largura toda: o menu só abre nela se ele pedir, e isso não muda o das outras telas. */
    private var menuNaMesa: Boolean? = null
    var recolhido by mutableStateOf(false); private set
    val menuCheio get() = larguraDoMenu(larg); val menuW get() = if (recolhido) TRILHO else menuCheio

    var painel by mutableStateOf<Painel?>(null); private set
    internal var painelSaindo by mutableStateOf<Painel?>(null); private set
    private var painelDele = prefs.getFloat(PAINEL, PAINEL_LARG).coerceIn(PAINEL_MIN, PAINEL_MAX)

    internal var menu by mutableStateOf<MenuAberto?>(null); private set
    internal var paleta by mutableStateOf<PaletaViva?>(null)
    internal var aviso by mutableStateOf<AvisoDaMesa?>(null); private set
    internal var dica by mutableStateOf<DicaViva?>(null)
    internal var levando by mutableStateOf<Levando?>(null)
    /** Uma imagem aberta em tela cheia, ou nulo. */
    internal var porCima by mutableStateOf<(@Composable () -> Unit)?>(null)

    /** O que vem do teclado não anima. */
    var porTecla by mutableStateOf(false); internal set
    internal var calmo = false; internal var ponteiro = Offset.Zero
    internal var comAlt = false; internal var comCtrl = false; internal var ultimaTecla: Any? = null; internal var escPreso = false
    internal val foco = FocusRequester(); internal var caixaComFoco: TelaViva? = null
    /** O botão da caixa que acabou de ser tocado: menu e balão nascem dele. */
    internal var botao: Rect? = null
    /** A conversa mais recente da lista: é a que abre ao lado de uma área. */
    internal var ultimaConversa: String? = null; internal var sincroniza: () -> Unit = {}; internal var paineisNoNavegador: () -> Unit = {}; internal var procurandoPaineis = false
    internal var renomeando by mutableStateOf<String?>(null); internal var renomeandoEm = "menu"
    /** A tela de conversa que deve abrir já no modo de voz. */
    internal var vozPedida by mutableStateOf<String?>(null)
    internal var esquecer: (String) -> Unit = {}

    init { MESAS[raiz] = this; if (raiz.topo.id == "chat/inicio" && raiz.pilha.size == 1) restaurar(); if (colunas.isEmpty()) { colunas += uso; usar(uso) }; esvaziaRaiz() }

    /* ================= colunas ================= */
    private fun nova(id: String, p: Map<String, String>, noPc: Boolean = true): Coluna {
        val n = ++seq; val c = Casca(raiz.areas, listOf(id to p), escopo, noPc); c.bichinhoLigado = raiz.bichinhoLigado; MESAS[c] = this
        c.aoSairDeVez = { esquecer("$n|$it") }; return Coluna(n, c)
    }
    /** A casca que veio de fora não mostra tela nenhuma. Vazia entre um pedido e outro, o mesmo aviso tocado duas vezes abre as duas. */
    private fun esvaziaRaiz() { raiz.pilha.clear(); raiz.pilha += TelaViva(Tela(VAZIA) { }, emptyMap(), raiz, "$VAZIA#${++seq}", null) }
    private fun larga(c: Coluna) { c.casca.avisoAtual?.let { if (!it.saindo) adota(c.casca, it) }; for (e in c.casca.pilha) esquecer("${c.n}|${e.chave}"); MESAS.remove(c.casca) }
    internal fun cascas(): List<Casca> = listOf(raiz) + colunas.map { it.casca } + listOfNotNull(painel?.coluna?.casca)
    /** Também as guardadas: um recado que nasce lá depois que ele saiu ainda aparece. */
    internal fun todas(): List<Casca> = cascas() + guarda.orEmpty().map { it.casca }
    private fun minDe(c: Coluna) = c.tela.def.larguraMin.toFloat()
    fun usar(c: Coluna) { if (c !in colunas || uso === c && c.vez > 0) return; uso = c; c.vez = ++vez }
    /** Dá o teclado à caixa da coluna, quando ela existir. */
    internal fun foca(c: Coluna = uso) { val e = c.tela; escopo.launch { repeat(30) { if (e.lugarDoCampo() != null) { e.focaCaixa(); return@launch }; withFrameNanos { } } } }
    /** Nada tem o foco: a mesa fica com ele, para os atalhos continuarem valendo. */
    internal var semFoco by mutableStateOf(true)

    /** Mais uma na tela, à direita da em uso. A mesma conversa não abre duas vezes: vai até ela. */
    fun aoLado(id: String, p: Map<String, String> = emptyMap(), onde: Int? = null): Coluna? {
        if (!raiz.existe(id)) { raiz.trocar(id); return null }
        if (id == "chat/conversa") colunas.find { it.idDaConversa == p["id"] }?.let { muda { usar(it) }; foca(it); return it }
        if (colunas.size >= MAX_COLUNAS) { raiz.aviso("São seis ao mesmo tempo, no máximo. Tire uma da tela para abrir outra."); return null }
        fechaCamadas(); val c = nova(id, p); c.peso = colunas.map { it.peso }.average().toFloat(); val anima = !porTecla && !calmo
        muda { colunas.add((onde ?: (colunas.indexOf(uso) + 1)).coerceIn(0, colunas.size), c); usar(c) }
        if (anima) { escopo.launch { c.nasce.snapTo(0f); c.nasce.animateTo(1f, some(240)) } }; if (c.conversa) foca(c); return c
    }
    /** Sai da tela e mais nada: a conversa continua na lista, com o rascunho, e o que ela faz segue. */
    fun fecha(c: Coluna) {
        val i = colunas.indexOf(c); if (colunas.size < 2 || i < 0) return
        if (c in vistas && !porTecla && !calmo) { saindo += c; escopo.launch { try { c.nasce.animateTo(0f, some(120)) } finally { saindo -= c; larga(c) } } } else larga(c)
        muda { colunas.removeAt(i); if (uso === c) usar(colunas[minOf(i, colunas.lastIndex)]) }
    }

    /** Troca o centro inteiro. As conversas ficam guardadas como estavam. */
    fun trocar(id: String, p: Map<String, String> = emptyMap()) {
        if (!raiz.existe(id)) { raiz.trocar(id); return }
        if (ehConversa(id)) return abreConversa(p["id"], p)
        if (desvia(id, p, null)) return
        fechaCamadas(); if (colunas.size == 1 && uso.tela.id == id && uso.tela.p == p && uso.casca.pilha.size == 1) return
        val velhas = colunas.toList(); if (velhas.any { it.conversa }) { guarda?.forEach(::larga); guarda = velhas; usoDaGuarda = uso } else velhas.forEach(::larga)
        fechaPainel(ja = true); poe(listOf(nova(id, p)))
    }
    /** Se a conversa já está na tela, vai até ela; se ele vem de outra área, elas voltam como estavam. id nulo: conversa nova. */
    fun abreConversa(id: String?, mais: Map<String, String> = emptyMap()) {
        val p = if (id.isNullOrEmpty()) mais - "id" else mais + ("id" to id)
        val alvo = if (id.isNullOrEmpty()) "chat/inicio" else "chat/conversa"; if (!raiz.existe(alvo)) return; fechaCamadas()
        fun ja() = if (id.isNullOrEmpty()) null else colunas.find { it.idDaConversa == id }
        ja()?.let { muda { usar(it) }; foca(it); return }
        val g = guarda; if (!uso.conversa && g != null && (g.size > 1 || g[0].idDaConversa == id.orEmpty())) {
            guarda = null; val velhas = colunas.toList(); fechaPainel(ja = true); poe(g, usoDaGuarda ?: g[0]); velhas.forEach(::larga); ja()?.let { muda(false) { usar(it) }; foca(it); return }
        }
        if (uso.conversa) { val c = uso; c.casca.trocar(alvo, *p.toList().toTypedArray()); c.pilha = c.casca.pilha.toList(); c.tela = c.casca.topo; muda(false) { } }
        else { guarda?.forEach(::larga); guarda = null; val velhas = colunas.toList(); fechaPainel(ja = true); poe(listOf(nova(alvo, p))); velhas.forEach(::larga) }
        foca()
    }
    private fun poe(l: List<Coluna>, qual: Coluna = l[0]) = muda(false) { colunas.clear(); colunas += l; usar(qual); if (uso !== qual) uso = qual }

    /** A tela desta coluna mudou por conta própria (t.ir, c.trocar, t.voltar). O que é de outra área, ou outra conversa, vai para o lugar certo. */
    internal fun conferir(c: Coluna) {
        val e = c.casca.topo; if (e === c.tela && c.pilha.size == c.casca.pilha.size) return
        val era = c.tela; val porCima = c.casca.pilha.size > 1 && c.casca.pilha[c.casca.pilha.size - 2] === era; val volta = e in c.pilha
        fun devolve() { c.casca.pilha.clear(); c.casca.pilha += c.pilha }
        if (!volta) {
            if (c in colunas && porCima && comAlt && !porTecla) { devolve(); aoLado(e.id, e.p); return }
            if (desvia(e.id, e.p, c)) return devolve()
            if (c !in colunas && ehConversa(e.id) && !ehConversa(era.id)) { devolve(); return abreConversa(e.txt("id"), e.p) } // da coluna da direita para o centro
            val outra = areaDe(e.id) != areaDe(era.id); val conversaNova = ehConversa(e.id) && (porCima || colunas.any { it !== c && it.idDaConversa.isNotEmpty() && it.idDaConversa == e.txt("id") })
            if (c in colunas && (outra || conversaNova || porCima && ehConversa(era.id))) { devolve(); usar(c); return trocar(e.id, e.p) }
        }
        c.pilha = c.casca.pilha.toList(); c.tela = e; if (c === painel?.coluna) painel?.titulo = nomeDe(e.id) else muda(false) { }
    }
    /** O que vem de fora (aviso, atalho, menu): a casca raiz não tem tela, só recebe pedidos. */
    internal fun vemDeFora() { val e = raiz.topo; if (e.id == VAZIA) return; esvaziaRaiz(); trocar(e.id, e.p) }
    private fun desvia(id: String, p: Map<String, String>, de: Coluna?) = desviosDaMesa(this, id, p, de)

    fun voltar(): Boolean {
        camadaDeCima()?.let { it(); return true }; if (painel?.solto == true) { fechaPainel(); return true }
        val c = uso; if (c.tela.tratar?.invoke() == true) return true
        if (c.casca.pilha.size > 1) { c.casca.voltar(); conferir(c); return true }; return false
    }

    /* ================= lugar de cada coisa ================= */
    internal fun mede(w: Float, h: Float) { if (w == larg && h == alt) return; larg = w; alt = h; arruma() }
    /** Põe tudo no lugar final. Quem anima é muda(). */
    private fun arruma() {
        if (larg <= 0f) return; recolhido = if (uso.tela.id == "chat/mesa") menuNaMesa ?: true else menuRecolhe(larg, menuDele, uso.area in COM_MENU); val centro = larg - menuW; val p = painel
        if (p != null) { p.solto = painelSolto(centro - p.larg, minDe(uso)); p.w = minOf(p.larg, larg - TRILHO - 40f) }
        val livre = centro - if (p != null && !p.solto) p.w else 0f; val min = colunas.map(::minDe)
        val ordem = colunas.indices.sortedWith(compareByDescending<Int> { colunas[it] === uso }.thenByDescending { colunas[it].vez }); val v = cabem(livre, min, ordem)
        val l = larguras(livre, v.map { min[it] }, v.map { colunas[it].peso }); var x = menuW; vistas = v.map { colunas[it] }
        vistas.forEachIndexed { i, c -> c.x = x; c.w = l[i]; x += l[i] }
    }
    /** Mede, muda e leva cada coluna do lugar antigo ao novo em 260 ms. Interromper recomeça de onde o olho está. */
    internal fun muda(anima: Boolean = true, f: () -> Unit) {
        val antes = vistas.associateWith { floatArrayOf(it.x + it.fora(Ancora.ESQ), it.x + it.w / 2 + it.fora(Ancora.CENTRO), it.x + it.w + it.fora(Ancora.DIR)) }
        f(); arruma()
        for (c in vistas) { val a = antes[c]; val m = if (a == null || !anima || porTecla || calmo) null else Mov(a[0] - c.x, a[1] - c.x - c.w / 2, a[2] - c.x - c.w).takeIf { !it.parado }; c.mov = m
            if (m != null) escopo.launch { m.falta.animateTo(0f, desloca(260)); if (c.mov === m) c.mov = null } }
    }
    fun recolhe(v: Boolean = !recolhido) = muda { if (uso.tela.id == "chat/mesa") { menuNaMesa = v; return@muda }; menuDele = if (v && uso.area in COM_MENU && larg < 2300f) null else v; prefs.edit().apply { menuDele?.let { putBoolean(MENU, it) } ?: remove(MENU) }.apply() }

    /** As divisórias: entre colunas (i de 1 em diante) e a borda do painel (0). */
    internal fun larguraDe(i: Int): List<Float> = if (i == 0) listOf(painel?.w ?: 0f) else vistas.map { it.w }
    internal fun puxa(i: Int, de: List<Float>, dx: Float) {
        val min = vistas.map(::minDe)
        if (i == 0) { val p = painel ?: return; p.larg = larguraDoPainel(de[0] - dx, larg - menuW, min.sum()); painelDele = p.larg }
        else if (de.size == vistas.size) { val n = puxar(de, min, i - 1, dx); val s = n.sum(); vistas.forEachIndexed { k, c -> c.peso = n[k] / s * n.size } }
        for (c in vistas) c.mov = null; arruma()
    }
    internal fun soltou() { prefs.edit().putFloat(PAINEL, painelDele).apply() }
    internal fun iguala(i: Int) { muda { if (i == 0) { painelDele = PAINEL_LARG; painel?.larg = PAINEL_LARG } else for (c in colunas) c.peso = 1f }; soltou() }

    /* ================= coluna da direita ================= */
    private fun mostra(p: Painel) {
        val era = painel; val novo = era == null
        if (era != null) solta(era); if (novo) muda { painel = p } else muda { painel = p }
        escopo.launch { if (!novo || porTecla || calmo) p.abre.snapTo(1f) else p.abre.animateTo(1f, desloca(260)) }
    }
    private fun solta(p: Painel) { p.folha?.fechar(); p.coluna?.let(::larga) }
    /** O detalhe que uma tela põe ao lado (c.painel). Chamar de novo troca o conteúdo sem fechar. */
    internal fun painelDaFolha(f: FolhaViva) { fechaCamadas(); val l = f.larguraPc.value; mostra(Painel(f.nome, if (l == PAINEL_LARG) painelDele else l, f, f.casca, null)) }
    /** Uma tela na coluna da direita, com a composição do celular e volta própria. */
    fun telaNoPainel(id: String, p: Map<String, String> = emptyMap(), /** A largura que a tela prefere, enquanto ele não puxou a divisória. */ larg: Float = 0f) {
        if (!raiz.existe(id)) return; fechaCamadas(); val k = painel?.coluna; if (k != null && k.casca.topo.id == id && k.casca.topo.p == p) return
        val c = nova(id, p, noPc = ehConversa(id)); mostra(Painel(nomeDe(id), if (larg > 0f && !prefs.contains(PAINEL)) larg else painelDele, null, c.casca, c)); if (c.conversa) foca(c)
    }
    fun fechaPainel(ja: Boolean = false) {
        val p = painel ?: return; val anda = !ja && !porTecla && !calmo
        muda(anda) { painel = null; if (anda) painelSaindo = p }
        if (anda) escopo.launch { try { p.abre.animateTo(0f, desloca()) } finally { if (painelSaindo === p) painelSaindo = null; solta(p) } } else solta(p)
    }
    /** Uma conversa ao lado de outra área: a mais recente, ou a que estava aberta. */
    fun conversaAoLado(id: String?) = if (id == null) telaNoPainel("chat/inicio") else telaNoPainel("chat/conversa", mapOf("id" to id))

    /* ================= o que fica por cima ================= */
    fun abreMenu(itens: List<ItemDeMenu>, em: Rect = Rect(ponteiro, 0f)) { fechaCamadas(); menu = MenuAberto(itens, em) }
    internal fun fechaMenu() { menu = null; devolveFoco() }
    fun abrePaleta(texto: String = "", so: SoNaPaleta? = null) { if (paleta != null) return; fechaCamadas(); paleta = PaletaViva(texto, so) }
    internal fun fechaPaleta() { paleta = null; devolveFoco() }
    internal fun folhas(): List<FolhaViva> = cascas().flatMap { it.folhas }.filter { it.noPc != NoPc.LADO }
    /** Como fechar o que está por cima de tudo; nulo: não há nada. */
    private fun camadaDeCima(): (() -> Unit)? = if (porCima != null) ({ porCima = null; devolveFoco() }) else if (menu != null) ::fechaMenu else if (paleta != null) ::fechaPaleta else folhas().lastOrNull { !it.fechando }?.let { f -> { f.fechar(); devolveFoco() } }
    val temCamada get() = camadaDeCima() != null
    internal fun fechaCamadas() { porCima = null; menu = null; paleta = null; folhas().forEach { it.fechar() }; dica = null }
    /** O teclado volta para onde estava: a caixa em que ele escrevia, ou a mesa, que ouve os atalhos. */
    internal fun devolveFoco() { val e = caixaComFoco; if (e != null && e.lugarDoCampo() != null) e.focaCaixa() else runCatching { foco.requestFocus() } }

    /* ---------- avisos: um por vez, 6 s, param com o mouse em cima ---------- */
    private var relogio: Job? = null
    internal fun adota(c: Casca, a: AvisoVivo) { aviso?.let { termina(it) }; a.saindo = true /* o relógio da base não o toca mais: quem conta é a mesa */; val m = AvisoDaMesa(a, c); aviso = m; conta() }
    internal fun conta() { val m = aviso ?: return; relogio?.cancel(); relogio = escopo.launch { delay(if (m.a.ms == 5000L) 6000L else m.a.ms); some(m) } }
    internal fun segura() { relogio?.cancel() }
    private fun termina(m: AvisoDaMesa) { if (m.saindo) return; m.saindo = true; relogio?.cancel(); if (m.casca.avisoAtual === m.a) m.casca.avisoAtual = null; if (!m.a.feito) m.a.aoSair?.invoke() }
    private fun some(m: AvisoDaMesa) { termina(m); escopo.launch { delay(Tempo.T3.toLong()); if (aviso === m) aviso = null } }
    internal fun toca(m: AvisoDaMesa) { if (m.saindo) return; m.a.feito = true; some(m); m.a.acao?.invoke() }
    /** Ctrl Z: desfaz a última mudança que ainda tem aviso na tela. */
    internal fun desfaz(): Boolean { val m = aviso?.takeIf { !it.saindo && it.a.botao == "Desfazer" } ?: return false; toca(m); return true }

    /* ================= áreas ================= */
    fun areas() = raiz.areas.filter { it.icone != null }.sortedBy { it.ordem }
    /** Ctrl N: conversa nova, ou item novo da área. */
    fun novo() { val a = raiz.areas.find { it.id == uso.area }; if (!uso.conversa && a?.novo != null) a.novo.invoke(uso.casca) else abreConversa(null) }

    /* ================= volta como estava ao abrir o programa ================= */
    /** Com uma só, vazio: o app abre no chat vazio, como sempre abriu. */
    internal fun guardada(): String {
        val l = if (colunas.any { it.conversa }) colunas.toList() else guarda ?: colunas.toList(); if (l.size < 2) return ""
        return objeto("uso" to l.indexOf(if (uso in l) uso else usoDaGuarda).coerceAtLeast(0), "colunas" to l.map { c -> objeto("id" to c.tela.id, "p" to objeto(*c.tela.p.filterKeys { it != "pede" }.toList().toTypedArray()), "peso" to c.peso.toDouble()) }).toString()
    }
    internal fun guardar(t: String) { prefs.edit().apply { if (t.isEmpty()) remove(CHAVE) else putString(CHAVE, t) }.apply() }
    private fun restaurar() {
        val o = prefs.getString(CHAVE, null)?.let { runCatching { lerJson(it).obj() }.getOrNull() } ?: return
        val l = o["colunas"].lista().orEmpty().mapNotNull { it.obj() }.filter { raiz.existe(it.txt("id")) }.take(MAX_COLUNAS).map { x -> nova(x.txt("id"), x["p"].obj()?.let { p -> p.keys.associateWith { k -> p.txt(k) } }.orEmpty()).also { it.peso = (x.num("peso") ?: 1.0).toFloat().coerceIn(.05f, 20f) } }
        if (l.size < 2) return; larga(uso); colunas += l; val u = l.getOrElse(o.int("uso")) { l[0] }; uso = u; u.vez = ++vez
    }
    internal fun recebeEm(t: TelaViva): Recebe? = (colunas + listOfNotNull(painel?.coluna)).find { it.casca === t.casca }?.recebe?.get(t.chave)
    internal fun nomeDe(id: String) = NOMES[id] ?: raiz.areas.find { it.id == areaDe(id) }?.nome.orEmpty()
    /* ---------- dica: espera 500 ms; a vizinha abre na hora ---------- */
    private var esperaDica: Job? = null; private var dicaSaiu = 0L
    internal fun dicaEntra(d: DicaViva) { esperaDica?.cancel(); if (d.doMenu && !recolhido) return; esperaDica = escopo.launch { delay(if (agoraMs() - dicaSaiu < 300) 0 else 500); if (!temCamada && levando == null) dica = d } }
    internal fun dicaSai() { esperaDica?.cancel(); if (dica != null) { dica = null; dicaSaiu = agoraMs() } }
    private fun agoraMs() = System.nanoTime() / 1_000_000

    internal companion object { const val VAZIA = "mesa/vazia"; private const val CHAVE = "novo.pc.mesa"; private const val MENU = "novo.pc.menu"; private const val PAINEL = "novo.pc.painel"
        private val NOMES = mapOf("chat/mesa" to "Mesa", "chat/inicio" to "Conversa nova", "chat/conversa" to "Conversa", "chat/agentes" to "Agentes", "chat/agente" to "Agente", "chat/planos" to "Planos e uso", "chat/ajustes" to "Ajustes", "chat/arquivo" to "Arquivo") }
}
