package app.minhavida.novo.financas

import androidx.compose.runtime.*
import app.minhavida.dados.Mv
import app.minhavida.novo.base.LocalMv
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.max

/** Onde as contas correm. Os testes trocam por uma que responde na hora. */
internal var CONTAS_FIN: CoroutineDispatcher = Dispatchers.Default

internal enum class Aba { CUSTO, FUTURO, VR }
/** De onde vem o quanto se guarda por mês, no Futuro. LIVRE: ele pôs a régua onde quis. */
internal enum class Cena { HOJE, TETO, PLANO, LIVRE }

private fun itensDe(d: Map<String, JsonObject>, mod: String): List<JsonObject> = d[mod].objetos("items")
/** Os dados e as contas de um momento. Não muda: dado novo faz outro. */
@Immutable internal class Quadro(
    val hoje: LocalDate, val docs: Map<String, JsonObject>, val tx: List<JsonObject>, val bills: List<JsonObject>, val fixos: List<JsonObject>, val contas: List<JsonObject>, val mesa: Mesa, val custo: Custo, val fecha: Fechamento,
    val vr: List<JsonObject>, val regraVr: AjustesVr, val vale: Vale?, val ajustes: AjustesFinancas, val banco: JsonObject?, val inv: List<Investimento>, mesesDeAntes: List<MesDaVida>? = null,
) {
    val dia = hoje.iso; val mes = hoje.mes
    /** Ainda não chegou nada do servidor neste aparelho. */
    val nunca get() = docs.isEmpty()
    val vazio = tx.none { !it.sim("ex") } && contas.none { !it.sim("ex") }
    val sugestoes by lazy { acharRepetidos(tx.filter { !it.sim("ex") }, contas, ajustes.dispensadas, dia) }
    /** Os meses do gráfico pequeno: os inteiros, o primeiro (que começou no meio) e o de agora, em previsão. Seis no máximo. */
    val meses: List<MesDaVida> by lazy { mesesDeAntes ?: (listOfNotNull(custo.parcial?.let { MesDaVida(it.mes!!, it.total, it.eventual, parcial = true) }) + custo.hist.map { MesDaVida(it.mes!!, it.total, it.eventual) } + MesDaVida(mes, fecha.meio, custo.porMes(mes).eventual, previsto = true, ja = fecha.saiu)).takeLast(6) }
    fun tx(id: String) = tx.find { it.id == id }; fun conta(id: String) = contas.find { it.id == id }; fun gasto(id: String) = mesa.gastos.find { it.id == id }
}
@Immutable internal class MesDaVida(val mes: String, val valor: Double, val ev: Double, val parcial: Boolean = false, val previsto: Boolean = false, val ja: Double = 0.0)

/** Só refaz o que o dado novo toca: mexer no VR não refaz o custo de vida. */
internal fun montaQuadro(d: Map<String, JsonObject>, hoje: LocalDate, antes: Quadro?): Quadro {
    if (antes != null && antes.hoje == hoje && antes.docs === d) return antes
    fun igual(vararg m: String) = antes != null && antes.hoje == hoje && m.all { antes.docs[it] === d[it] }
    val tx = if (igual("tx")) antes!!.tx else itensDe(d, "tx"); val bills = if (igual("bills")) antes!!.bills else itensDe(d, "bills"); val fixos = if (igual("fixos")) antes!!.fixos else itensDe(d, "fixos")
    val aj = if (igual("ajustes")) antes!!.ajustes else ajustesFinancas(itensDe(d, "ajustes")); val h = hoje.iso
    val mesmo = igual("tx", "bills", "fixos") && antes!!.ajustes.renda == aj.renda
    val contas = if (mesmo) antes!!.contas else contasFixas(bills, fixos); val mesa = if (mesmo) antes!!.mesa else montarMesa(tx, contas, h, aj.renda); val custo = if (mesmo) antes!!.custo else Custo(mesa); val fecha = if (mesmo) antes!!.fecha else fechamento(mesa)
    val vr = if (igual("vr")) antes!!.vr else itensDe(d, "vr"); val regra = if (igual("vr")) antes!!.regraVr else ajustesVr(vr, h); val v = if (mesmo && igual("vr")) antes!!.vale else vale(vr, mesa.gastos, h)
    val banco = d["bank"]; val inv = if (igual("bank")) antes!!.inv else banco.objetos("inv").map(::Investimento)
    return Quadro(hoje, d, tx, bills, fixos, contas, mesa, custo, fecha, vr, regra, v, aj, banco, inv, if (mesmo) antes!!.meses else null)
}

/** O estado de Finanças, um só para as telas e colunas. Vive enquanto o app viver: o mês escolhido e o plano no meio continuam lá ao voltar. */
@Stable internal class Financas private constructor(val mv: Mv) {
    var quadro by mutableStateOf<Quadro?>(null); private set

    /* ---------- o que ele escolhe. Guardado em ajustes; enquanto o dedo arrasta, só aqui ---------- */
    var teto by mutableDoubleStateOf(TETO_PADRAO); var meta by mutableDoubleStateOf(100_000.0); var anos by mutableIntStateOf(10); var plano by mutableStateOf<Map<String, Double>?>(null)
    var cena by mutableStateOf(Cena.HOJE); private var livre by mutableDoubleStateOf(0.0)
    /** O dedo está em cima de um deles: o que chega dos dados espera. */ var pegou = false
    var aba by mutableStateOf(Aba.CUSTO)
    /** AAAA-MM, ou nulo no mês típico. */ var mes by mutableStateOf<String?>(null)
    /** Fazer caber: o valor de cada categoria enquanto ele simula. */ var sim by mutableStateOf<Map<String, Double>?>(null)
    /** Os jeitos de caber que ele ligou. */ var ligadas by mutableStateOf<Set<String>>(emptySet())
    /** No computador a simulação já mexe no futuro, sem guardar. */ var simNoFuturo by mutableStateOf(false)
    val cenaVista: Cena get() = if (simNoFuturo && sim != null) Cena.PLANO else cena
    val planoVisto: Map<String, Double>? get() = if (simNoFuturo) sim ?: plano else plano
    fun simular() { val c = quadro?.custo ?: return; mes = null; ligadas = emptySet(); sim = c.categorias.associate { it.nome to (plano?.get(it.nome) ?: it.total) } }
    fun pararDeSimular() { sim = null; ligadas = emptySet() }
    /** Juro acima da inflação, em fração; nulo é o que o mercado prevê. */ var juro by mutableStateOf<Double?>(null)
    var real by mutableStateOf(mv.prefs.getBoolean("fin.real", true)); private set
    fun descontar(v: Boolean) { real = v; mv.prefs.edit().putBoolean("fin.real", v).apply() }
    /** Em que mês do gráfico do futuro o dedo parou; nulo é o fim. */ var cursor by mutableStateOf<Double?>(null)
    /** Destino escolhido na prévia da caixa: true = VR. */ var destino by mutableStateOf<Boolean?>(null)
    /** Já cresceram uma vez nesta sessão. */ var viuColuna = false; var viuFechamento = false

    private val vez = Mutex()
    /** Refaz as contas com os dados de agora e devolve o quadro novo. Quem grava e quer dizer o efeito espera por aqui. */
    suspend fun emDia(): Quadro = vez.withLock {
        val d = mv.sincronia.docs.value; val h = mv.hoje.value; val antes = quadro; val n = withContext(CONTAS_FIN) { montaQuadro(d, h, antes).also { it.meses; it.sugestoes } }
        if (n !== antes) { quadro = n; if (antes == null || antes.docs["ajustes"] !== d["ajustes"]) adota(n, d); if (mes != null && n.meses.none { it.mes == mes }) mes = null; pedeProjecao() }
        n
    }
    private fun soAjustes(d: Map<String, JsonObject>): Boolean { val a = quadro?.docs ?: return false; return a["ajustes"] !== d["ajustes"] && a.keys == d.keys && d.all { (k, x) -> k == "ajustes" || a[k] === x } }
    private fun adota(n: Quadro, d: Map<String, JsonObject>) { if (pegou || mv.sincronia.docs.value["ajustes"] !== d["ajustes"]) return
        val a = n.ajustes; teto = a.teto; meta = a.meta; anos = a.prazo; if (sim == null) plano = a.plano; if (a.aporte != null) { livre = a.aporte!!; cena = Cena.LIVRE } else if (cena == Cena.LIVRE || cena == Cena.PLANO && a.plano == null) cena = Cena.HOJE }

    /* ---------- a sobra e o futuro ---------- */
    fun valorDoPlano(c: Custo): Double = c.categorias.sumOf { planoVisto?.get(it.nome) ?: it.total }
    fun sobraEm(c: Cena): Double { val q = quadro ?: return 0.0; if (q.mesa.renda <= 0) return 0.0; return max(0.0, when (c) { Cena.TETO -> q.mesa.renda - teto - q.custo.eventual; Cena.PLANO -> q.mesa.renda - valorDoPlano(q.custo) - q.custo.eventual; else -> q.custo.sobra }) }
    val aporte: Double get() = if (cenaVista == Cena.LIVRE) livre else Math.round(sobraEm(cenaVista)).toDouble()
    fun guardarPorMes(v: Double) { livre = v }
    val maiorAporte: Double get() = max(3000.0, ceil(max(max(sobraEm(Cena.HOJE), sobraEm(Cena.TETO)), if (cenaVista == Cena.LIVRE) livre / 1.5 else 0.0) * 1.5 / 1000) * 1000)
    /** O outro caminho, em tracejado: o do teto (ou do plano) quando se olha o de hoje, e o de hoje quando se olha outro. */
    val outra: Cena? get() { val q = quadro ?: return null; return if (cenaVista != Cena.HOJE) Cena.HOJE else if (q.custo.total > teto + .5) Cena.TETO else if (plano != null) Cena.PLANO else null }

    var taxas by mutableStateOf(mv.prefs.getString("taxas", null)?.let { runCatching { lerJson(it).obj() }.getOrNull() }?.let(::Taxas)?.takeIf { it.validas }); private set
    var semTaxas by mutableStateOf(false); private set; var buscandoTaxas by mutableStateOf(false); private set
    private var taxasEm = mv.prefs.getString("taxas", null)?.let { runCatching { lerJson(it).obj()?.longo("em") }.getOrNull() } ?: 0L
    /** CDI, IPCA e o que o mercado espera. A última resposta fica guardada e vale 12 horas. */
    suspend fun lerTaxas() { if (buscandoTaxas || taxas != null && System.currentTimeMillis() - taxasEm < 12 * 3600_000L) return; buscandoTaxas = true
        try { val r = mv.http.api("GET", "/api/rates"); val t = Taxas(r); if (t.validas) { mv.prefs.edit().putString("taxas", r.toString()).apply(); taxas = t; taxasEm = System.currentTimeMillis(); semTaxas = false; pedeProjecao() } else semTaxas = taxas == null }
        catch (e: CancellationException) { throw e } catch (_: Exception) { semTaxas = taxas == null } finally { buscandoTaxas = false } }
    val juroMercado: Double by derivedStateOf { taxas?.let { juroReal(it, quadro?.hoje ?: LocalDate.now()) } ?: 0.0 }
    val juroDeHoje: Double by derivedStateOf { taxas?.let { juroReal(it, quadro?.hoje ?: LocalDate.now(), false) } ?: 0.0 }

    /** A que a tela mostra; com o dedo na régua do juro, um rascunho de 60 caminhos até o prazo. */
    var projecao by mutableStateOf<Projecao?>(null); private set
    /** Com o juro que o mercado prevê: é dela que sai o "em 10 anos". */ var base by mutableStateOf<Projecao?>(null); private set
    private data class Pedido(val taxas: Taxas, val inv: List<Investimento>, val hoje: LocalDate, val oscila: Double, val juro: Double?, val ate: Int)
    private val pedidos = MutableStateFlow<Pedido?>(null); private var daBase: Pedido? = null
    fun pedeProjecao(rascunho: Boolean = false) { val q = quadro ?: return; val t = taxas ?: return; pedidos.value = Pedido(t, q.inv, q.hoje, q.custo.oscilacao, juro, if (rascunho) anos * 12 else PROJECAO_MESES) }
    private fun conta(p: Pedido) = Projecao(p.taxas, p.inv, p.hoje, p.juro, p.oscila, p.ate, if (p.ate < PROJECAO_MESES) 60 else 200)
    fun emDezAnos(aMais: Double): Double = base?.emDezAnos(aMais) ?: 0.0

    init {
        // o que ele acabou de soltar (teto, meta, régua) já está na tela: a conta nova espera a mola pousar
        mv.escopo.launch { combine(mv.sincronia.docs, mv.hoje) { d, _ -> d }.collectLatest { d -> if (soAjustes(d)) delay(450); emDia() } }
        mv.escopo.launch { pedidos.collect { p -> if (p == null) return@collect; val b = p.copy(juro = null, ate = PROJECAO_MESES); if (b != daBase) { base = withContext(CONTAS_FIN) { conta(b) }; daBase = b }; projecao = if (p == b) base else withContext(CONTAS_FIN) { conta(p) } } }
        mv.escopo.launch { lerTaxas() }
    }

    companion object {
        private var viva: Financas? = null
        fun de(mv: Mv): Financas = viva?.takeIf { it.mv === mv } ?: Financas(mv).also { viva = it }
    }
}
@Composable internal fun financas(): Financas { val mv = LocalMv.current; return remember(mv) { Financas.de(mv) } }

/* ---------- o que a coluna mostra ---------- */
internal enum class TipoItem { CATEGORIA, EVENTUAIS, SOBRA }
@Immutable internal data class Item(val k: String, val nome: String, val tipo: TipoItem, /** cheio: fixo, ou o que já saiu */ val a: Double, /** claro: o que varia, ou o que falta */ val b: Double, val menor: Double = 0.0, val maior: Double = 0.0)
@Immutable internal class Visao(val mes: String?, val itens: List<Item>, val total: Double, val ev: Double, val renda: Double, /** o mês de agora: cheio é o que já saiu */ val saiu: Boolean, val parcial: Boolean, val simulando: Boolean, val fixo: Double, val vari: Double) {
    val sobra get() = renda - total - ev
}
internal const val EVENTUAIS = "Eventuais"; internal const val SOBRA = "Sobra"
internal fun visao(q: Quadro, mes: String?, sim: Map<String, Double>?): Visao {
    val c = coluna(q.mesa, q.custo, q.fecha, 0.0, if (sim != null) null else mes)
    val l = c.pedacos.map { p -> val fx = q.custo.categoria(p.cat)?.fixo ?: 0.0; val n = sim?.get(p.cat); if (n == null) Item(p.cat, nomeDaCat(p.cat), TipoItem.CATEGORIA, p.cheio, p.claro.takeIf { it.isFinite() } ?: 0.0, p.menor, p.maior) else Item(p.cat, nomeDaCat(p.cat), TipoItem.CATEGORIA, minOf(fx, n), max(0.0, n - fx), p.menor, p.maior) }
    val total = if (sim == null) c.total else l.sumOf { it.a + it.b }; val sobra = c.renda - total - c.eventual
    val nomeSobra = if (sobra < 0) "Faltou" else if (c.saiu) "Deve sobrar" else if (mes != null && sim == null) "Sobrou" else SOBRA
    // sem saber o salário não há sobra para mostrar
    return Visao(c.mes, l + Item(EVENTUAIS, EVENTUAIS, TipoItem.EVENTUAIS, 0.0, c.eventual) + listOfNotNull(if (c.renda > 0) Item(SOBRA, nomeSobra, TipoItem.SOBRA, 0.0, max(0.0, sobra)) else null), total, c.eventual, c.renda, c.saiu, c.parcial, sim != null, l.sumOf { it.a }, l.sumOf { it.b })
}
/** O que se diz em uma frase, sem bronca. */
internal fun frase(v: Visao, teto: Double, inicio: String, e: Escrita): String { val p = v.total - teto
    return if (e.oculto) { if (p > .5) "Passa do teto" else "Cabe no teto" } else if (v.parcial) "Só do dia ${inicio.takeLast(2).toInt()} em diante"
        else if (v.saiu) { if (p > .5) "Deve passar ${e.r(p)} do teto" else "Deve caber, com folga de ${e.r(-p)}" }
        else if (v.mes != null) { if (p > .5) "Passou ${e.r(p)} do teto" else "Coube, com folga de ${e.r(-p)}" }
        else if (p > .5) "Passa ${e.r(p)} do teto" else if (p > -.5) "Cabe, bem no teto" else "Cabe, com folga de ${e.r(-p)}" }
