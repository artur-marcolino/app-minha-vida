package app.minhavida.dados

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.*
import androidx.core.content.edit
import app.minhavida.avisos.Avisos
import app.minhavida.nucleo.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Todos os agentes, de qualquer conversa: a lista, a ficha de cada um e o que o dono faz com eles. Lê só enquanto há uma tela olhando. */
class Agentes(private val cs: Conversas) {
    private val http get() = cs.mv.http; private val prefs get() = cs.mv.prefs
    var lista by mutableStateOf<List<Agente>?>(null); private set
    /** Vazio = a última leitura deu certo. Com a lista já lida, ela continua na tela. */
    var erro by mutableStateOf(""); private set
    private val fichas = mutableStateMapOf<String, Agente>()
    /** Agentes que o servidor não tem mais. */
    val sumidos = mutableStateMapOf<String, Boolean>()
    private val _respondidos = mutableStateMapOf<String, Boolean>()
    /** Pedidos já respondidos neste aparelho, na lista ou na conversa: somem na hora dos dois lugares. */
    val respondidos: Set<String> get() = _respondidos.keys
    /** Ligado enquanto uma resposta segue e um instante depois: o segundo toque de um toque duplo cairia no pedido do agente de baixo. */
    var respondendo by mutableStateOf(false); private set
    private val ocupados = mutableStateMapOf<String, String>()
    private val recados = mutableStateMapOf<String, Recado>()
    private val rascunhos = mutableStateMapOf<String, String>()
    /** A coluna do computador não volta ao topo quando se abre um agente. */
    val rolagem = ScrollState(0)
    private var mudancas = 0 // uma leitura pedida antes de uma ação chega velha: é descartada

    fun agente(id: String): Agente? = fichas[id] ?: lista?.find { it.id == id }
    fun recado(id: String) = recados[id]
    fun esquecerRecado(id: String) { recados.remove(id) }
    fun ocupado(id: String) = id in ocupados
    fun parando(id: String) = ocupados[id] == PARAR
    fun rascunho(id: String) = rascunhos[id] ?: prefs.getString("rascunho.agente.$id", "").orEmpty()
    fun escrever(id: String, t: String) { rascunhos[id] = t; prefs.edit { if (t.isEmpty()) remove("rascunho.agente.$id") else putString("rascunho.agente.$id", t) } }
    internal fun limpar() { lista = null; erro = ""; fichas.clear(); sumidos.clear(); _respondidos.clear(); ocupados.clear(); recados.clear(); rascunhos.clear() }

    /* ---------- ler ---------- */
    private suspend fun ler() {
        val vez = mudancas
        val l = http.api("GET", "/api/hermes/agentes")["agentes"].lista().orEmpty().mapNotNull { it.obj() }.map { agenteDe(it) }
        if (vez != mudancas) return
        lista = l; erro = ""
    }
    private suspend fun lerFicha(id: String) {
        val vez = mudancas
        try {
            val a = http.api("GET", "/api/hermes/agentes/$id")["agente"].obj()?.let { agenteDe(it, true) } ?: return
            if (vez != mudancas) return
            fichas[id] = a; sumidos.remove(id); erro = ""
        } catch (e: ErroServidor) { if (e.status == 404) { sumidos[id] = true; fichas.remove(id) } else throw e }
    }
    /** Chame com a tela à vista (repeatOnLifecycle). Depois de uma falha espera cada vez mais. */
    suspend fun vigiar() = repetir({ if (lista.orEmpty().any { it.vivo }) 3000 else 7000 }) { ler() }
    suspend fun vigiar(id: String) = repetir({ if (agente(id)?.vivo == true) 2500 else 7000 }) { lerFicha(id) }
    private suspend fun repetir(espera: () -> Long, f: suspend () -> Unit) {
        var falhas = 0
        while (true) {
            try { f(); falhas = 0 } catch (e: CancellationException) { throw e } catch (e: Exception) { falhas++; erro = e.message ?: "Não consegui ver os agentes." }
            delay(if (falhas == 0) espera() else esperaDe(falhas))
        }
    }

    /* ---------- agir ---------- */
    /** Aprova uma vez ou nega. aoFalhar recebe a frase do erro; o pedido volta para a tela. */
    fun responder(agente: String, run: String, pedido: String, sim: Boolean, aoFalhar: (String) -> Unit) {
        if (respondendo || pedido in respondidos) return
        respondendo = true; _respondidos[pedido] = sim; mudancas++; recados.remove(agente)
        cs.mv.escopo.launch {
            try { http.api("POST", "/api/hermes/execucoes/$run/aprovacao", objeto("request_id" to pedido, "escolha" to if (sim) "once" else "deny")); Avisos.limparAgente(cs.app, agente) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { if ((e as? ErroServidor)?.codigo != "approval_not_pending") _respondidos.remove(pedido); aoFalhar(e.message ?: "Não consegui enviar sua resposta.") }
            finally { mudancas++; runCatching { ler() }; if (agente in fichas) runCatching { lerFicha(agente) }; delay(400); respondendo = false }
        }
    }
    fun responder(a: Agente, p: PedidoDeOk, sim: Boolean) = responder(a.id, a.run, p.id, sim) { recados[a.id] = Recado(it) }

    fun parar(id: String) = agir(id, PARAR, "Não consegui parar o agente.") {
        http.api("POST", "/api/hermes/agentes/$id/parar", objeto())
        val fim = System.currentTimeMillis(); fun para(a: Agente) = a.copy(estado = "parado", fim = fim, pedidos = emptyList())
        fichas[id]?.let { fichas[id] = para(it) }; lista = lista?.map { if (it.id == id) para(it) else it }
        Avisos.limparAgente(cs.app, id)
        Recado("Parado. O que ele já fez está guardado.", false)
    }
    /** Rodando: chega no meio do trabalho. Na fila: junta ao pedido. Terminou, falhou ou parou: ele continua de onde estava. */
    fun corrigir(id: String) {
        val bruto = rascunho(id); val texto = bruto.trim(); if (texto.isEmpty()) return
        agir(id, CORRIGIR, "Não consegui enviar a correção.") {
            val r = http.api("POST", "/api/hermes/agentes/$id/corrigir", objeto("texto" to texto))
            if (rascunho(id) == bruto) escrever(id, "") // o que ele escreveu depois de enviar fica
            Recado("Recado entregue" + r.txt("como").let { if (it.isEmpty()) "." else ": $it." }, false)
        }
    }
    private fun agir(id: String, o: String, falha: String, f: suspend () -> Recado) {
        if (id in ocupados) return
        ocupados[id] = o; recados.remove(id); mudancas++
        cs.mv.escopo.launch {
            try { recados[id] = f() } catch (e: CancellationException) { throw e } catch (e: Exception) { recados[id] = Recado(e.message ?: falha) }
            finally { ocupados.remove(id); mudancas++ }
            runCatching { lerFicha(id) }; runCatching { ler() }
        }
    }
    private companion object { const val PARAR = "parar"; const val CORRIGIR = "corrigir" }
}
