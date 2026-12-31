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
    var semRede by mutableStateOf(false); private set
    var maos by mutableStateOf(false); private set
    /** Posto pela Mesa logo antes de abrir a conversa por voz, e levado por ela. */
    var juntoDaVoz: (() -> JsonObject?)? = null
    private var marca = ""; private var telaLida = ""
    /** O que ele mudou e ainda não subiu: por peça, os campos do PATCH. */
    private val porSubir = LinkedHashMap<String, JsonObject>().apply { prefs.getString("mesa.subir", null)?.let { t -> runCatching { lerJson(t).obj() }.getOrNull()?.forEach { (k, v) -> v.obj()?.let { put(k, it) } } } }
    private var lugaresPorSubir: Pair<String, List<LugarNaMesa>>? = null; private var sobe: Job? = null

    private fun marcar(l: Boolean, e: Boolean = true) { if (ligada != l || existe != e) { ligada = l; existe = e; prefs.edit { putBoolean("mesa.ligada", l); putBoolean("mesa.existe", e) } } }
    internal fun esquecer() { pecas = emptyMap(); falas = emptyList(); lida = false; marca = ""; porSubir.clear(); lugaresPorSubir = null; prefs.edit { remove("mesa.subir"); for (t in listOf("celular", "pc", "largo")) { remove("mesa.copia.$t"); remove("mesa.lugares.$t") } } }

    /** A arrumação guardada aqui. Nula = nunca houve: vale a do servidor. */
    fun lugaresDaqui(tela: String): List<LugarNaMesa>? = prefs.getString("mesa.lugares.$tela", null)?.let { runCatching { lerJson(it).lista()?.mapNotNull { x -> x.obj()?.let(::lugarDe) } }.getOrNull() }
    private fun entra(r: JsonObject) {
        val ps = r["pecas"].lista().orEmpty().mapNotNull { it.obj()?.let(::pecaDaMesa) }
        // o que ele mudou aqui e ainda não subiu continua valendo por cima do que veio; versão menor que a daqui é resposta atrasada
        pecas = ps.associate { p -> p.id to (porSubir[p.id]?.let { p.com(it) } ?: pecas[p.id]?.takeIf { it.versao > p.versao } ?: p) }
        falas = r["falas"].lista().orEmpty().mapNotNull { it.obj()?.let(::falaDaMesa) }; maos = r.sim("maos")
    }
    private fun PecaDaMesa.com(m: JsonObject) = copy(guardada = if ("guardada" in m) m.sim("guardada") else guardada, edicao = if ("edicao" in m) m["edicao"].obj() else edicao)
    /** Uma leitura. Devolve a arrumação do servidor quando esta tela ainda não tem a sua. */
    suspend fun ler(tela: String): List<LugarNaMesa>? {
        if (telaLida != tela) { telaLida = tela; marca = ""; if (!lida) prefs.getString("mesa.copia.$tela", null)?.let { t -> runCatching { entra(lerJson(t).obj()!!); lida = true } } }
        try {
            val r = http.api("GET", "/api/hermes/mesa?tela=$tela&marca=$marca"); semRede = false; marcar(r.sim("ligada")); if (!r.sim("ligada") || r.sim("igual")) return null
            marca = r.txt("marca"); entra(r); lida = true; prefs.edit { putString("mesa.copia.$tela", r.toString()) }
            return if (lugaresDaqui(tela) == null) r["lugares"].lista().orEmpty().mapNotNull { it.obj()?.let(::lugarDe) } else null
        } catch (e: CancellationException) { throw e } catch (e: ErroServidor) { if (e.status == 404) marcar(false, false) } catch (_: Exception) { semRede = true }
        return null
    }
    /** Enquanto a Mesa está à vista: depressa quando algo anda, devagar quando não. */
    suspend fun vigiar(tela: String, aoChegar: (List<LugarNaMesa>?) -> Unit) { var falhas = 0; while (true) { aoChegar(ler(tela)); if (semRede) falhas++ else { falhas = 0; if (porSubir.isNotEmpty() || lugaresPorSubir != null) subir(0) }
        Ritmo.pausa(if (falhas > 0) esperaDe(falhas + 1) else if (pecas.values.any { it.fazendo } || falas.any { it.andando }) 3000 else 9000) } }
    /** Logo depois de uma resposta: a peça que ela trouxe não espera a próxima volta. */
    fun jaMudou() { marca = ""; val t = telaLida; if (t.isNotEmpty()) cs.mv.escopo.launch { ler(t) } }

    /** O interruptor de Ajustes. Vale para todos os aparelhos. Devolve o que dizer se não deu. */
    suspend fun mudar(v: Boolean): String? = try { http.api("PUT", "/api/controle/ajuste/app.mesa", objeto("valor" to v)); marcar(v); null } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "Não consegui mudar." }
    /** Só pergunta se ela está ligada, para o app saber em que tela abrir. */
    suspend fun conferirLigada() { ler(telaLida.ifEmpty { if (NO_COMPUTADOR) "pc" else "celular" }) }

    /* ---------- a mão dele ---------- */
    fun guardar(id: String, sim: Boolean) { val p = pecas[id] ?: return; if (p.guardada != sim) mexe(p.copy(guardada = sim), objeto("guardada" to sim)) }
    fun editar(id: String, e: JsonObject?) { val p = pecas[id] ?: return; if (p.edicao != e) mexe(p.copy(edicao = e), JsonObject(mapOf("edicao" to (e ?: JsonNull)))) }
    private fun mexe(p: PecaDaMesa, m: JsonObject) { pecas = pecas + (p.id to p); porSubir[p.id] = JsonObject(porSubir[p.id].orEmpty() + m); anota(); subir(500) }
    private fun anota() = prefs.edit { if (porSubir.isEmpty()) remove("mesa.subir") else putString("mesa.subir", JsonObject(porSubir).toString()) }
    fun arrumar(tela: String, l: List<LugarNaMesa>) { prefs.edit { putString("mesa.lugares.$tela", json(l.map { it.json() }).toString()) }; lugaresPorSubir = tela to l; subir(900) }
    private fun subir(ms: Long) { sobe?.cancel(); sobe = cs.mv.escopo.launch { delay(ms)
        try {
            for ((id, m) in porSubir.toList()) { try { val r = http.api("PATCH", "/api/hermes/mesa/pecas/$id", m); pecas[id]?.let { pecas = pecas + (id to it.copy(versao = maxOf(it.versao, r.longo("versao").toInt()))) } } catch (e: ErroServidor) { if (e.status >= 500) throw e } /* a peça não existe mais: não há o que guardar */; if (porSubir[id] === m) porSubir.remove(id); anota() }
            lugaresPorSubir?.let { x -> try { http.api("PUT", "/api/hermes/mesa/telas/${x.first}", objeto("lugares" to x.second.map { it.json() })) } catch (e: ErroServidor) { if (e.status >= 500) throw e }; if (lugaresPorSubir === x) lugaresPorSubir = null }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { semRede = true } } }
    /** A versão de antes da peça e a de agora trocam de lugar. */
    suspend fun voltarVersao(id: String): Boolean = try { http.api("PATCH", "/api/hermes/mesa/pecas/$id", objeto("voltar" to true)); jaMudou(); true } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
    /** O sim ou o não de um pedido da própria Rami, pelo mesmo caminho do cartão da conversa. Devolve o que dizer se não deu. */
    suspend fun responder(run: String, pedido: String, sim: Boolean): String? = try { http.api("POST", "/api/hermes/execucoes/$run/aprovacao", objeto("request_id" to pedido, "escolha" to if (sim) "once" else "deny")); app.minhavida.avisos.Avisos.limparPedido(cs.app, pedido); null } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "Não consegui enviar sua resposta." }
    suspend fun pararMaos(): Boolean = try { http.api("POST", "/api/hermes/mesa/maos/parar", objeto()); true } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
}
