package app.minhavida.avisos

import app.minhavida.dados.ErroServidor
import app.minhavida.dados.Mv
import app.minhavida.nucleo.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.ConcurrentHashMap

/** Um pedido de aprovação dentro de uma notificação. O texto já vem do servidor sem segredos e cortado (src/avisos.js). */
data class PedidoNoAviso(val id: String, val run: String, val conversa: String, val titulo: String, val quem: String, val motivo: String, val comando: String) {
    val nome get() = "Precisa do seu OK: " + quem.ifEmpty { titulo }.ifEmpty { "Rami" }
    val resumo get() = motivo.ifEmpty { comando }.ifEmpty { "Abra a conversa para ver o que será feito." }
    val tudo get() = listOf(motivo, comando).filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { resumo }
    companion object {
        private val CONVERSA = Regex("^[A-Za-z0-9_-]{6,80}$"); private val RUN = Regex("^run_[A-Za-z0-9_-]{1,80}$")
        fun limpar(t: String, max: Int) = t.replace(Regex("[\\p{Cntrl}&&[^\n]]+"), " ").trim().take(max)
        /** o: { conversa, titulo, pedido: {...} } como chega no push. null = não é um pedido que dê para responder. */
        fun de(o: JsonObject, p: JsonObject = o["pedido"].obj() ?: JsonObject(emptyMap())): PedidoNoAviso? {
            val id = p.txt("id"); if (id.isEmpty() || id.length > 200 || id.any { it.isISOControl() } || !RUN.matches(p.txt("run")) || !CONVERSA.matches(o.txt("conversa"))) return null
            return PedidoNoAviso(id, p.txt("run"), o.txt("conversa"), limpar(o.txt("titulo"), 60), limpar(p.txt("quem"), 60), limpar(p.txt("motivo"), 200), limpar(p.txt("comando"), 600))
        }
    }
}

/** Um aviso do próprio app: o VR que não chega à recarga, um lembrete, um compromisso que só existe aqui (src/avisos-app.js). destino: para onde o toque leva; vazio = só abre o app. */
data class AvisoDoApp(val id: String, val titulo: String, val texto: String, val destino: String) {
    companion object {
        private val DIA = Regex("^dia:\\d{4}-\\d{2}-\\d{2}$")
        fun de(o: JsonObject): AvisoDoApp? {
            val id = o.txt("id"); if (id.isEmpty() || id.length > 300 || id.any { it.isISOControl() }) return null
            val abrir = o.txt("abrir")
            return AvisoDoApp(id, PedidoNoAviso.limpar(o.txt("titulo").replace('\n', ' '), 120).ifEmpty { "Minha Vida" }, PedidoNoAviso.limpar(o.txt("texto"), 700), when { abrir == "vr" -> "FINANCAS|vr"; DIA.matches(abrir) -> "AGENDA|$abrir"; else -> "" })
        }
    }
}

enum class Volta { FOI, ACABOU, NAO_FOI, REPETIDO }

/** Resposta dada pelo botão da notificação. Vale para aquele pedido, uma vez, com a sessão deste aparelho; quem decide se ele ainda está aberto é o servidor. */
object Pedidos {
    private val indo = ConcurrentHashMap.newKeySet<String>(); private val feitos = ConcurrentHashMap.newKeySet<String>()
    fun respondido(id: String) = id in feitos

    suspend fun responder(mv: Mv, p: PedidoNoAviso, sim: Boolean, prazo: Long = 9000): Pair<Volta, String> {
        if (p.id in feitos || !indo.add(p.id)) return Volta.REPETIDO to "" // toque duplo
        return try {
            withTimeout(prazo) { mv.http.api("POST", "/api/hermes/execucoes/${p.run}/aprovacao", objeto("request_id" to p.id, "escolha" to if (sim) "once" else "deny")) }
            feitos += p.id; mv.chegouResposta(p.conversa); Volta.FOI to if (sim) "Aprovado." else "Recusado."
        } catch (e: TimeoutCancellationException) { Volta.NAO_FOI to "O servidor demorou e não confirmou. Tente de novo." }
        catch (e: CancellationException) { throw e }
        catch (e: ErroServidor) { if (e.status == 409) Volta.ACABOU to (e.message ?: "Esse pedido já foi respondido.") + " Nada foi enviado agora." else Volta.NAO_FOI to "Não foi enviado. " + e.message }
        catch (e: SemRede) { Volta.NAO_FOI to if (e.cause.let { it is java.net.UnknownHostException || it is java.net.ConnectException || it is java.net.NoRouteToHostException }) "Não foi enviado: sem conexão. Tente de novo." else "Não consegui confirmar o envio. Tente de novo." }
        catch (e: Exception) { Volta.NAO_FOI to "Não foi enviado. " + e.message.orEmpty() }
        finally { indo -= p.id }
    }
}
