package app.minhavida.dados

import androidx.compose.runtime.*
import androidx.core.content.edit
import app.minhavida.nucleo.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull

/**
 * A Mesa neste aparelho: as peças que o servidor mandou, as últimas falas de todos os assuntos e a arrumação desta tela (src/pecas.js, docs/nativo/MESA.md).
 * O que ele faz com a mão vale na hora e sobe depois: sem rede, fica guardado aqui e vai quando ela voltar. Nada disto chama o Claude.
 */
class MesaUnica internal constructor(private val cs: Conversas) {
    private val prefs get() = cs.mv.prefs; private val http get() = cs.mv.http
    var ligada by mutableStateOf(prefs.getBoolean("mesa.ligada", false)); private set
    /** O servidor conhece a Mesa. Um antigo responde 404, e o interruptor nem aparece. */
    var existe by mutableStateOf(prefs.getBoolean("mesa.existe", false)); private set
    var pecas by mutableStateOf<Map<String, PecaDaMesa>>(emptyMap()); private set
    var falas by mutableStateOf<List<FalaDaMesa>>(emptyList()); private set
    /** Já veio do servidor, ou da última vez neste aparelho. */
    var lida by mutableStateOf(false); private set
    /** O que está na tela já é do servidor, e não a cópia da última vez. */
    var fresca by mutableStateOf(false); private set
    var semRede by mutableStateOf(false); private set
    var maos by mutableStateOf(false); private set
    /** Só na Mesa do celular (nucleo/MesaCelular.kt). */
    var frentes by mutableStateOf<Map<String, Frente>>(emptyMap()); private set
    var pede by mutableStateOf<List<EsperaEle>>(emptyList()); private set
    var destaques by mutableStateOf<List<Destaque>>(emptyList()); private set
    /** O que ele leu, dispensou ou guardou e ainda não subiu: por coisa, o campo e o valor. */
    private val porMarcar = LinkedHashMap<String, JsonObject>().apply { prefs.getString("mesa.marcas", null)?.let { t -> runCatching { lerJson(t).obj() }.getOrNull()?.forEach { (k, v) -> v.obj()?.let { put(k, it) } } } }
    /** Só as peças que ele guardou ou apontou ficam: o resto é do servidor. */ private fun marcada(id: String, campo: String) = porMarcar[id]?.get(campo)?.let { porMarcar[id]!!.sim(campo) }
    /** Posto pela Mesa logo antes de abrir a conversa por voz, e levado por ela. */
    var juntoDaVoz: (() -> JsonObject?)? = null
    private var marca = ""; private var telaLida = ""
    /** O que ele mudou e ainda não subiu: por peça, os campos do PATCH. */
    private val porSubir = LinkedHashMap<String, JsonObject>().apply { prefs.getString("mesa.subir", null)?.let { t -> runCatching { lerJson(t).obj() }.getOrNull()?.forEach { (k, v) -> v.obj()?.let { put(k, it) } } } }
    /** Lembrada no disco: feita sem rede e com o app fechado logo depois, sobe quando ele voltar. */
    private var lugaresPorSubir: Pair<String, List<LugarNaMesa>>? = prefs.getString("mesa.lugares.falta", null)?.let { t -> lugaresDaqui(t)?.let { t to it } }; private var sobe: Job? = null

    private fun marcar(l: Boolean, e: Boolean = true) { if (ligada != l || existe != e) { ligada = l; existe = e; prefs.edit { putBoolean("mesa.ligada", l); putBoolean("mesa.existe", e) } } }
    internal fun esquecer() { pecas = emptyMap(); falas = emptyList(); lida = false; fresca = false; marca = ""; porSubir.clear(); porMarcar.clear(); frentes = emptyMap(); pede = emptyList(); destaques = emptyList(); lugaresPorSubir = null; prefs.edit { remove("mesa.subir"); remove("mesa.marcas"); remove("mesa.lugares.falta"); for (t in listOf("celular", "pc", "largo", "leitura", "bancada")) { remove("mesa.copia.$t"); remove("mesa.lugares.$t") } } }

    /** A arrumação guardada aqui. Nula = nunca houve: vale a do servidor. */
    fun lugaresDaqui(tela: String): List<LugarNaMesa>? = prefs.getString("mesa.lugares.$tela", null)?.let { runCatching { lerJson(it).lista()?.mapNotNull { x -> x.obj()?.let(::lugarDe) } }.getOrNull() }
    private fun entra(r: JsonObject) {
        val ps = r["pecas"].lista().orEmpty().mapNotNull { it.obj()?.let(::pecaDaMesa) }
        // o que ele mudou aqui e ainda não subiu continua valendo por cima do que veio; versão menor que a daqui é resposta atrasada
        pecas = ps.associate { p -> p.id to (porSubir[p.id]?.let { p.com(it) } ?: pecas[p.id]?.takeIf { it.versao > p.versao } ?: p) }
        falas = r["falas"].lista().orEmpty().mapNotNull { it.obj()?.let(::falaDaMesa) }; maos = r.sim("maos")
        frentes = r["frentes"].lista().orEmpty().mapNotNull { it.obj()?.let(::frenteDe) }.associateBy { it.id }; destaques = r["destaques"].lista().orEmpty().mapNotNull { it.obj()?.let(::destaqueDe) }.filter { it.estado != "recolhido" }.map { d -> respostasDoDestaque[d.id]?.let { d.copy(estado = it) } ?: d }; pede = r["pede"].lista().orEmpty().mapNotNull { it.obj()?.let(::pedeDe) }.filter { p -> respostasDoDestaque[p.id].isNullOrEmpty() }
        comMarcas()
    }
    private fun comMarcas() { if (porMarcar.isEmpty()) return
        for ((id, m) in porMarcar) if ("estado" in m) { val fora = m.txt("estado").isNotEmpty(); if (fora) { destaques = destaques.filter { it.id != id }; pede = pede.filter { it.id != id } } else tirados[id]?.let { (d, p) -> if (destaques.none { it.id == id }) destaques = (destaques + d).sortedBy { it.em }; if (p != null && pede.none { it.id == id }) pede = (pede + p).sortedByDescending { it.em } } }
        falas = falas.map { f -> f.copy(vista = marcada(f.peca, "vista") ?: f.vista, guardada = marcada(f.peca, "guardada") ?: f.guardada) }; pecas = pecas.mapValues { (id, p) -> marcada(id, "vista")?.let { p.copy(vista = it) } ?: p }; pede = pede.filter { marcada(it.id, "fora") != true } }
    /** Ele falou naquela conversa: a pergunta que ela tinha deixado já não espera. */
    fun respondeuEm(conversa: String) { pede = pede.filterNot { it.tipo == "pergunta" && it.conversa == conversa } }
    /** campo: vista, fora ("Não precisa") ou guardada. Vale na hora e sobe depois, mesmo sem rede. */
    fun marcar(ids: Collection<String>, campo: String, v: Boolean) { if (ids.isEmpty()) return; for (i in ids) porMarcar[i] = JsonObject(porMarcar[i].orEmpty() + objeto(campo to v)); comMarcas(); anotaMarcas(); subir(400) }
    private fun anotaMarcas() = prefs.edit { if (porMarcar.isEmpty()) remove("mesa.marcas") else putString("mesa.marcas", JsonObject(porMarcar).toString()) }
    private suspend fun subirMarcas() { while (porMarcar.isNotEmpty()) { val foi = porMarcar.toMap(); for (campo in listOf("vista", "fora", "guardada")) for (v in listOf(true, false)) { val ids = foi.filterValues { campo in it && it.sim(campo) == v }.keys; for (l in ids.chunked(150)) try { http.api("POST", "/api/hermes/mesa/marcas", objeto("ids" to l, campo to v)) } catch (e: ErroServidor) { if (e.status >= 500) throw e } }
        for ((id, m) in foi) if ("estado" in m) { try { http.api("PATCH", "/api/hermes/mesa/destaques/$id", JsonObject(mapOf("estado" to (m.txt("estado").ifEmpty { null }?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)))) } catch (e: ErroServidor) { if (e.status >= 500) throw e } }
        for ((k, x) in foi) if (porMarcar[k] === x) porMarcar.remove(k); anotaMarcas(); if (foi.values.any { "estado" in it }) jaMudou() } }
    /** O destaque que ele tirou, com o que pedia: o servidor já não o manda, e é esta cópia que o Desfazer devolve na hora. */
    private val tirados = HashMap<String, Pair<Destaque, EsperaEle?>>()
    /** "Já falei disso": some de todos os aparelhos, sem mensagem. Vale na hora e sobe depois, mesmo sem rede, na mesma fila das marcas: desfazer logo em seguida não chega antes. */
    fun tirarDestaque(id: String, sim: Boolean) { if (sim) destaques.find { it.id == id }?.let { d -> tirados[id] = d to pede.find { it.id == id } }; porMarcar[id] = objeto("estado" to if (sim) "recolhido" else ""); comMarcas(); anotaMarcas(); subir(400) }
    private val respostasDoDestaque = HashMap<String, String>()
    /** estado: aprovado, mudar, ou nulo para voltar atrás. */
    fun responderDestaque(id: String, estado: String?, aoErrar: (String) -> Unit) { val era = destaques; val eraPede = pede; respostasDoDestaque[id] = estado.orEmpty(); destaques = destaques.map { if (it.id == id) it.copy(estado = estado.orEmpty()) else it }; if (!estado.isNullOrEmpty()) pede = pede.filter { it.id != id }
        cs.mv.escopo.launch { try { http.api("PATCH", "/api/hermes/mesa/destaques/$id", JsonObject(mapOf("estado" to (estado?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: JsonNull)))); marca = "" } catch (e: CancellationException) { throw e } catch (e: Exception) { destaques = era; pede = eraPede; aoErrar(e.message ?: "Não consegui guardar a resposta.") } finally { respostasDoDestaque.remove(id) }; jaMudou() } }
    private fun PecaDaMesa.com(m: JsonObject) = copy(guardada = if ("guardada" in m) m.sim("guardada") else guardada, edicao = if ("edicao" in m) m["edicao"].obj() else edicao)
    /** Uma leitura. Devolve a arrumação do servidor quando esta tela ainda não tem a sua. */
    suspend fun ler(tela: String): List<LugarNaMesa>? {
        if (telaLida != tela) { telaLida = tela; marca = ""; if (!lida) prefs.getString("mesa.copia.$tela", null)?.let { t -> runCatching { entra(lerJson(t).obj()!!); lida = true } } }
        try {
            val r = http.api("GET", "/api/hermes/mesa?tela=$tela&marca=$marca" + if (tela == "leitura" || tela == "bancada") "&v=2" else ""); semRede = false; marcar(r.sim("ligada")); if (!r.sim("ligada") || r.sim("igual")) return null
            marca = r.txt("marca"); entra(r); lida = true; fresca = true; prefs.edit { putString("mesa.copia.$tela", r.toString()) }
            return if (lugaresDaqui(tela) == null) r["lugares"].lista().orEmpty().mapNotNull { it.obj()?.let(::lugarDe) } else null
        } catch (e: CancellationException) { throw e } catch (e: ErroServidor) { if (e.status == 404) marcar(false, false) } catch (_: Exception) { semRede = true }
        return null
    }
    /** Enquanto a Mesa está à vista: depressa quando algo anda, devagar quando não. */
    suspend fun vigiar(tela: String, aoChegar: (List<LugarNaMesa>?) -> Unit) { var falhas = 0; while (true) { aoChegar(ler(tela)); if (semRede) falhas++ else { falhas = 0; if (porSubir.isNotEmpty() || porMarcar.isNotEmpty() || lugaresPorSubir != null) subir(0) }
        Ritmo.pausa(if (falhas > 0) esperaDe(falhas + 1) else if (pecas.values.any { it.fazendo } || falas.any { it.andando }) 3000 else 9000) } }
    /** Logo depois de uma resposta: a peça que ela trouxe não espera a próxima volta. */
    fun jaMudou() { marca = ""; val t = telaLida; if (t.isNotEmpty()) cs.mv.escopo.launch { ler(t) } }

    /** O interruptor de Ajustes. Vale para todos os aparelhos. Devolve o que dizer se não deu. */
    suspend fun mudar(v: Boolean): String? = try { http.api("PUT", "/api/controle/ajuste/app.mesa", objeto("valor" to v)); marcar(v); null } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "Não consegui mudar." }
    /** Só pergunta se ela está ligada, para o app saber em que tela abrir. */
    suspend fun conferirLigada() { ler(telaLida.ifEmpty { if (NO_COMPUTADOR) "bancada" else "leitura" }) }

    /* ---------- a mão dele ---------- */
    fun guardar(id: String, sim: Boolean) { val p = pecas[id] ?: return; if (p.guardada != sim) mexe(p.copy(guardada = sim), objeto("guardada" to sim)) }
    fun editar(id: String, e: JsonObject?) { val p = pecas[id] ?: return; if (p.edicao != e) mexe(p.copy(edicao = e), JsonObject(mapOf("edicao" to (e ?: JsonNull)))) }
    private fun mexe(p: PecaDaMesa, m: JsonObject) { pecas = pecas + (p.id to p); porSubir[p.id] = JsonObject(porSubir[p.id].orEmpty() + m); anota(); subir(500) }
    private fun anota() = prefs.edit { if (porSubir.isEmpty()) remove("mesa.subir") else putString("mesa.subir", JsonObject(porSubir).toString()) }
    fun arrumar(tela: String, l: List<LugarNaMesa>) { prefs.edit { putString("mesa.lugares.$tela", json(l.map { it.json() }).toString()); putString("mesa.lugares.falta", tela) }; lugaresPorSubir = tela to l; subir(900) }
    private fun subir(ms: Long) { sobe?.cancel(); sobe = cs.mv.escopo.launch { delay(ms)
        try {
            for ((id, m) in porSubir.toList()) { try { val r = http.api("PATCH", "/api/hermes/mesa/pecas/$id", m); pecas[id]?.let { pecas = pecas + (id to it.copy(versao = maxOf(it.versao, r.longo("versao").toInt()))) } } catch (e: ErroServidor) { if (e.status >= 500) throw e } /* a peça não existe mais: não há o que guardar */; if (porSubir[id] === m) porSubir.remove(id); anota() }
            subirMarcas()
            lugaresPorSubir?.let { x -> try { http.api("PUT", "/api/hermes/mesa/telas/${x.first}", objeto("lugares" to x.second.map { it.json() })) } catch (e: ErroServidor) { if (e.status >= 500) throw e }; if (lugaresPorSubir === x) { lugaresPorSubir = null; prefs.edit { remove("mesa.lugares.falta") } } }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { semRede = true } } }
    /** A versão de antes da peça e a de agora trocam de lugar. */
    suspend fun voltarVersao(id: String): Boolean = try { http.api("PATCH", "/api/hermes/mesa/pecas/$id", objeto("voltar" to true)); jaMudou(); true } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
    /** O sim ou o não de um pedido da própria Rami, pelo mesmo caminho do cartão da conversa. Devolve o que dizer se não deu. */
    suspend fun responder(run: String, pedido: String, sim: Boolean): String? = try { http.api("POST", "/api/hermes/execucoes/$run/aprovacao", objeto("request_id" to pedido, "escolha" to if (sim) "once" else "deny")); app.minhavida.avisos.Avisos.limparPedido(cs.app, pedido); null } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "Não consegui enviar sua resposta." }
    suspend fun pararMaos(): Boolean = try { http.api("POST", "/api/hermes/mesa/maos/parar", objeto()); true } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
}
