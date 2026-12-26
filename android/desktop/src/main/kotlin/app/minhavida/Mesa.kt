package app.minhavida

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import kotlinx.coroutines.flow.first

/* As conversas abertas ao mesmo tempo na tela do computador: quais são, qual está em uso e quanto espaço cada uma tem. */

const val MAX_CONVERSAS = 6
/** Menos que isto, em dp, e a conversa vira uma tira ruim de ler. */
const val LARGURA_MINIMA = 440f
const val VAO_CONVERSAS = 16f
const val LARGURA_AGENTES = 424f

/** Quantas conversas aparecem e se a coluna dos agentes cabe com elas. */
data class Arrumacao(val conversas: Int, val agentes: Boolean)
fun arrumar(largura: Float, abertas: Int): Arrumacao {
    if (abertas <= 1) return Arrumacao(1, largura >= 980f)
    val cada = LARGURA_MINIMA + VAO_CONVERSAS
    return Arrumacao(((largura - VAO_CONVERSAS) / cada).toInt().coerceIn(1, abertas), largura - LARGURA_AGENTES - VAO_CONVERSAS >= abertas * cada)
}
/** Divide o espaço pelo peso de cada uma, sem deixar nenhuma abaixo do mínimo. */
fun larguras(espaco: Float, pesos: List<Float>, min: Float = LARGURA_MINIMA): List<Float> {
    if (espaco <= min * pesos.size) return pesos.map { espaco / pesos.size }
    val presas = mutableSetOf<Int>()
    while (true) {
        val sobra = espaco - presas.size * min; val soma = pesos.filterIndexed { i, _ -> i !in presas }.sum()
        val l = pesos.mapIndexed { i, p -> if (i in presas) min else sobra * p / soma }; val novas = l.indices.filter { it !in presas && l[it] < min }
        if (novas.isEmpty()) return l else presas += novas
    }
}
/** Puxou a divisa entre i e a seguinte: só as duas mudam. */
fun puxar(l: List<Float>, i: Int, dx: Float, min: Float = LARGURA_MINIMA): List<Float> {
    val d = dx.coerceIn(minOf(0f, min - l[i]), maxOf(0f, l[i + 1] - min)); return l.mapIndexed { k, x -> if (k == i) x + d else if (k == i + 1) x - d else x }
}

/** Um lugar na tela: a conversa que está nele, o caminho de volta dela e a gaveta do rascunho novo. */
class Vaga(val n: Int, arg: String = "") {
    val nav = Navegador(listOf(Rota(Area.RAMI), Rota(Area.RAMI, arg)).distinct(), Rota(Area.RAMI))
    var peso by mutableFloatStateOf(1f)
    /** Ordem de uso: quando não cabem todas, aparecem as últimas usadas. */
    var vez by mutableIntStateOf(0); internal set
    var chamada by mutableIntStateOf(0); internal set
    val meio = mutableFloatStateOf(0f)
    var temFoco = false; var apertado by mutableStateOf(false)
    /** O último aperto soltou no mesmo lugar: foi um clique, não uma seleção de texto. */
    var clicou = false; internal var onde = Offset.Zero
    val arg get() = nav.atual.arg
    /** Espera soltar o botão: clicar no meio da conversa e digitar escreve nela, mas quem arrasta para selecionar um texto não perde a seleção. */
    suspend fun livre(): Boolean { snapshotFlow { apertado }.first { !it }; return clicou || !temFoco }
}

class Mesa(private val cs: Conversas, private val nav: Navegador, private val mv: Mv) {
    val vagas = mutableStateListOf<Vaga>()
    var emUso by mutableStateOf(Vaga(0)); private set
    private var vez = 0

    init {
        restaurar(); if (vagas.isEmpty()) vagas += emUso
        vagas.forEach(::ligar)
        // o programa abriu já indo para uma conversa (toque num aviso)
        nav.atual.takeIf { it.area == Area.RAMI && it.arg.isNotEmpty() }?.let { r -> nav.trocar(Area.RAMI, ""); emUso.nav.ir(Area.RAMI, r.arg) }
        nav.desvio = ::desviar; cs.aoApagar = { id -> for (v in vagas) if (v !== emUso) { if (v.arg == "conversa:$id") v.nav.voltar(); v.nav.pilha.removeAll { it.arg == "conversa:$id" } } }
    }
    fun desligar() { nav.desvio = null; cs.aoApagar = null }

    /** Pedido de fora (ícone, busca, aviso, Ctrl N): abre na conversa em uso. Vindo de outra área pelo ícone, elas aparecem como estavam. */
    private fun desviar(area: Area, arg: String): Boolean {
        if (area != Area.RAMI || arg.isEmpty() && nav.atual.area != Area.RAMI) return false
        if (nav.atual.area != Area.RAMI) nav.ir(Area.RAMI)
        emUso.nav.ir(Area.RAMI, arg); return true
    }
    private fun ligar(v: Vaga) {
        v.nav.desvio = { area, arg ->
            if (area != Area.RAMI) { nav.ir(area, arg); true }
            else ondeEsta(arg, v)?.let { usar(it, true); true } ?: run { if (unica(arg)) for (o in vagas) if (o !== v) o.nav.pilha.removeAll { it.arg == arg }; false }
        }
    }
    private fun unica(arg: String) = arg.startsWith("conversa:") || arg.startsWith("agente:")
    private fun ondeEsta(arg: String, menos: Vaga?) = if (unica(arg)) vagas.find { it !== menos && it.arg == arg } else null

    fun usar(v: Vaga, chamar: Boolean = false) { if (emUso !== v || v.vez == 0) { v.vez = ++vez; emUso = v }; if (chamar) v.chamada++ }
    /** Mais uma na tela, à direita da que está em uso. A mesma conversa não abre duas vezes: vai até ela. */
    fun abrirAoLado(arg: String = "") {
        ondeEsta(arg, null)?.let { return usar(it, true) }
        if (vagas.size >= MAX_CONVERSAS) return mv.avisar("São $MAX_CONVERSAS conversas ao mesmo tempo, no máximo. Tire uma da tela para abrir outra.")
        cs.semRetomar(); val v = Vaga((0 until MAX_CONVERSAS).first { k -> vagas.none { it.n == k } }, arg); v.peso = vagas.map { it.peso }.average().toFloat(); ligar(v)
        for (o in vagas) if (unica(arg)) o.nav.pilha.removeAll { it.arg == arg }
        vagas.add(vagas.indexOf(emUso) + 1, v); usar(v, true); if (nav.atual.area != Area.RAMI) nav.ir(Area.RAMI)
    }
    /** Sai da tela e mais nada: a conversa continua na lista, com o rascunho, e o que ela faz segue. */
    fun fechar(v: Vaga) { val i = vagas.indexOf(v); if (vagas.size == 1 || i < 0) return; vagas.removeAt(i); if (emUso === v) usar(vagas[minOf(i, vagas.lastIndex)], true) }
    fun aVista(cabem: Int): List<Vaga> { val s = (listOf(emUso) + vagas.filter { it !== emUso }.sortedByDescending { it.vez }).take(cabem); return vagas.filter { it in s } }

    fun titulo(v: Vaga) = when {
        v.arg.startsWith("conversa:") -> v.arg.substringAfter(':').let { id -> cs.lista?.find { it.id == id }?.titulo ?: cs.aberta(id).titulo }
        v.arg.startsWith("agente:") -> cs.agentes.agente(v.arg.substringAfter(':'))?.titulo ?: "Agente"
        v.arg == "lista" -> "Conversas"; v.arg == "agentes" -> "Agentes"; else -> "Nova conversa"
    }

    /* ---------- a arrumação volta ao abrir o programa ---------- */
    /** Com uma só, vazio: a Rami abre como sempre abriu. */
    fun guardada(): String = if (vagas.size < 2) "" else objeto("uso" to vagas.indexOf(emUso), "vagas" to vagas.map { objeto("n" to it.n, "peso" to it.peso.toDouble(), "arg" to if (it.arg in PASSAGEIRAS) "" else it.arg) }).toString()
    fun guardar(t: String) { mv.prefs.edit().apply { if (t.isEmpty()) remove(CHAVE) else putString(CHAVE, t) }.apply() }
    private fun restaurar() {
        val o = mv.prefs.getString(CHAVE, null)?.let { runCatching { lerJson(it).obj() }.getOrNull() } ?: return
        val l = o["vagas"].lista().orEmpty().mapNotNull { it.obj() }.map { x -> Vaga(x.int("n"), x.txt("arg")).also { it.peso = (x.num("peso") ?: 1.0).toFloat().coerceIn(.05f, 20f) } }.distinctBy { it.n }.filter { it.n in 0 until MAX_CONVERSAS }
        if (l.size < 2) return
        vagas += l; cs.semRetomar(); usar(l.getOrElse(o.int("uso")) { l[0] })
    }
    private companion object { const val CHAVE = "pc.conversas"; val PASSAGEIRAS = setOf("nova", "voz") }
}
