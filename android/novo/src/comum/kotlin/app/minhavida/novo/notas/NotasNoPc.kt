package app.minhavida.novo.notas

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import app.minhavida.novo.base.*
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/* As Notas no computador, sem o desenho: que notas estão abertas, o que o mouse leva, a busca e o que cada tecla faz. O desenho está em NotasPc.kt. */

/** Uma nota aberta ao lado da lista. id nulo: nada aberto. */
@Stable internal class PainelPc(id: String?) {
    var id by mutableStateOf(id); var nova by mutableStateOf(false); var grupo = ""; var corpo = ""; var q by mutableStateOf(""); val campo = TextFieldState(); var folha by mutableStateOf<Folha?>(null); var semRede by mutableStateOf(false)
    /** O cursor está no título ou no texto; o cursor está na caixa. */
    var noPapel by mutableStateOf(false); var naCaixa by mutableStateOf(false)
    /** Chegando: 0 a 1. Ficando sozinho: o quanto anda, em dp, até o meio. */
    val entra = Animatable(1f); val anda = Animatable(0f)
}
/** O que o mouse leva: uma nota, até o nome de um grupo ou até o lado direito. */
@Stable internal class NotaNaMao(val id: String, val titulo: String) { var onde by mutableStateOf(Offset.Zero); var alvo by mutableStateOf<String?>(null); companion object { const val AO_LADO = "|lado" } }

@Stable internal class NotasNoPc(val t: TelaViva, val escopo: CoroutineScope) {
    val c = t.casca; lateinit var cad: Caderno; val viva get() = cad.viva; val paineis = mutableStateListOf<PainelPc>(); var em by mutableIntStateOf(0); var larg by mutableFloatStateOf(0f)
    /** Largura da lista, e se cabem duas notas ao lado dela. */
    val larguraDaLista get() = if (larg >= 2560) 420f else if (larg < 1000) 316f else 356f
    val cabe2 get() = larg >= 1480; val sel get() = paineis.getOrNull(em)?.id; val foco = FocusRequester(); val lista = LazyListState()
    fun seco() = c.mesa?.let { it.porTecla || it.calmo } == true
    fun foca() { runCatching { foco.requestFocus() } }

    /* ---------- busca ---------- */
    var buscando by mutableStateOf(false); val busca = TextFieldState(); var naBusca by mutableStateOf(false); val focoDaBusca = FocusRequester()
    val q get() = if (buscando) busca.text.toString().trim() else ""
    fun abreBusca() { buscando = true; escopo.launch { withFrameNanos { }; runCatching { focoDaBusca.requestFocus() } } }
    fun fechaBusca() { if (!buscando) return; viva.procurou(q); buscando = false; busca.clearText(); foca() }
    /** As notas na ordem em que aparecem, para as setas. */
    fun ordem(): List<String> = if (q.isNotEmpty()) procurarNotas(cad.notas, q).take(60).map { it.nota.id } else cad.vistas.map { it.id }

    /* ---------- abrir e fechar ---------- */
    fun abre(id: String, lado: Boolean = false, q: String = "") {
        val ja = paineis.indexOfFirst { it.id == id }; if (ja >= 0) { em = ja; paineis[ja].q = q; return }
        if (lado && cabe2) { if (paineis.size < 2) { val p = PainelPc(id); if (!seco()) escopo.launch { p.entra.snapTo(0f); p.entra.animateTo(1f, some(220)) }; paineis += p } else poe(paineis[1], id); em = 1; paineis[1].q = q; return }
        poe(paineis[em], id); paineis[em].q = q
    }
    private fun poe(p: PainelPc, id: String?, nova: Boolean = false, grupo: String = "", corpo: String = "") { p.nova = nova; p.grupo = grupo; p.corpo = corpo; p.semRede = false; p.id = id }
    fun nova(id: String = novoId(), grupo: String = cad.grupoNovo, corpo: String = "") { if (buscando) { buscando = false; busca.clearText() }; poe(paineis[em], id, true, grupo, corpo) }
    fun fecha(p: PainelPc) {
        val i = paineis.indexOf(p); if (paineis.size < 2 || i < 0) return; paineis.removeAt(i); em = 0; val fica = paineis[0]; val w = (larg - larguraDaLista) / 4
        if (!seco()) escopo.launch { fica.anda.snapTo(if (i == 0) w else -w); fica.anda.animateTo(0f, muda(240)) }
    }
    /** Ficou estreito: a segunda nota sai, já guardada. */
    fun aperta() { if (!cabe2 && paineis.size > 1) { paineis.removeAt(1); em = 0 } }
    /** A nota foi embora (apagada aqui ou em outro aparelho): vai para a vizinha. */
    fun apaga(id: String) {
        val l = ordem(); val i = l.indexOf(id); val prox = l.getOrNull(i + 1) ?: l.getOrNull(i - 1); val p = paineis.find { it.id == id }; val ed = p?.folha?.ed?.takeIf { it.id == id }
        val f = ed?.apaga() ?: viva.apaga(id); if (p != null) { if (paineis.size > 1) fecha(p) else poe(p, prox) }; c.aviso("Nota apagada", ms = 7000, desfazer = { f.volta(); abre(id) })
    }
    fun anda(d: Int) { val l = ordem(); if (l.isEmpty()) return; val i = l.indexOf(sel); val id = l[(if (i < 0) 0 else i + d).coerceIn(0, l.size - 1)]; abre(id, q = q); mostraNaLista(id) }
    fun mostraNaLista(id: String) { escopo.launch { val info = lista.layoutInfo; val x = info.visibleItemsInfo.find { it.key == id }; if (x != null && x.offset >= 0 && x.offset + x.size <= info.viewportEndOffset - 20) return@launch; val i = indices[id] ?: return@launch; lista.scrollToItem((i - 2).coerceAtLeast(0)) } }
    /** Onde cada nota está na lista desenhada. */
    var indices: Map<String, Int> = emptyMap()

    /* ---------- menus ---------- */
    fun menu(l: List<ItemDeMenu>, de: Origem? = null) { val z = c.mesa ?: return; val r = de?.agora(); if (r != null) z.abreMenu(l, r) else z.abreMenu(l) }
    fun menuDaNota(n: JsonObject, aberta: Boolean = false, de: Origem? = null) = menu(listOfNotNull(
        if (aberta) null else ItemDeMenu(Icone.note, "Abrir", "Enter") { abre(n.id) }, if (!aberta && cabe2) ItemDeMenu(Icone.columns, "Abrir ao lado", "Alt+Enter") { abre(n.id, true) } else null,
        ItemDeMenu(if (n.sim("pinned")) Icone.pushPinSlash else Icone.pushPin, if (n.sim("pinned")) "Tirar das fixadas" else "Fixar", "P") { viva.fixa(n) }, ItemDeMenu(Icone.folderSimple, if (cad.grupo(n.txt("grp")) == null) "Pôr em um grupo" else "Mudar de grupo", "G") { c.escolheGrupo(viva, n.id) }, RISCO,
        ItemDeMenu(Icone.shareNetwork, "Compartilhar") { c.compartilhaNota(viva, n) }, ItemDeMenu(Icone.copy, "Copiar o texto") { c.copiaNota(viva, n) }, ItemDeMenu(Icone.noteBlank, "Duplicar") { val (id, f) = viva.duplica(n); abre(id); c.aviso("Nota duplicada", desfazer = f.volta) },
        if (aberta) ItemDeMenu(Icone.keyboard, "Atalhos", "?") { c.atalhosDasNotas() } else null, RISCO, ItemDeMenu(Icone.trash, "Apagar", "Del", perigo = true) { apaga(n.id) }), de)
    fun menuDoGrupo(g: JsonObject) = menu(listOf(ItemDeMenu(Icone.pencilSimple, "Mudar o nome") { c.renomeiaGrupo(viva, g) }, ItemDeMenu(Icone.dotsSixVertical, "Arrumar a ordem") { c.arrumaGrupos(viva) }, RISCO, ItemDeMenu(Icone.trash, "Apagar o grupo", perigo = true) { c.apagaGrupo(viva, g) }))
    fun menuDosGrupos(de: Origem) = menu(listOf(ItemDeMenu(Icone.folderPlus, "Novo grupo") { novoGrupo(true) }, ItemDeMenu(Icone.dotsSixVertical, "Arrumar os grupos") { c.arrumaGrupos(viva) }), de)
    fun menuDoVazio() = menu(listOf(ItemDeMenu(Icone.notePencil, "Nova nota", "N") { nova() }, ItemDeMenu(Icone.checkSquare, "Nova lista") { nova(corpo = "- [ ] ") }, ItemDeMenu(Icone.folderPlus, "Novo grupo") { novoGrupo(false) }))
    private fun novoGrupo(abre: Boolean) = c.nomeiaGrupo(viva, null) { val g = viva.criaGrupo(it); if (abre) viva.filtra(g) }

    /* ---------- o mouse leva a nota ---------- */
    var mao by mutableStateOf<NotaNaMao?>(null); private set; val linhas = HashMap<String, LayoutCoordinates>(); val nomes = HashMap<String, LayoutCoordinates>(); var direita: LayoutCoordinates? = null
    private fun LayoutCoordinates.tem(p: Offset) = isAttached && boundsInWindow().contains(p)
    fun notaEm(p: Offset): String? = linhas.entries.find { it.value.tem(p) }?.key
    fun pega(id: String) { val n = cad.nota(id) ?: return; mao = NotaNaMao(id, n.titulo) }
    fun leva(p: Offset) { val m = mao ?: return; m.onde = p; m.alvo = nomes.entries.find { it.key.isNotEmpty() && it.value.tem(p) }?.key ?: if (cabe2 && direita?.tem(p) == true) NotaNaMao.AO_LADO else null }
    fun larga() { mao = null }
    fun solta() {
        val m = mao ?: return; mao = null; val a = m.alvo ?: return; if (a == NotaNaMao.AO_LADO) { abre(m.id, true); return }
        val g = if (a == SEM_GRUPO) "" else a; if ((cad.grupo(cad.nota(m.id)?.txt("grp").orEmpty())?.id ?: "") == g) return; val f = viva.poeNoGrupo(m.id, g); c.aviso(if (g.isEmpty()) "Ficou sem grupo" else "Foi para ${cad.grupo(g)?.txt("name")}", desfazer = f.volta)
    }
    companion object { val RISCO = ItemDeMenu(null, "", separa = true) { } }
}
