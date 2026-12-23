package app.minhavida.dados

import app.minhavida.nucleo.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

enum class EstadoGoogle { CARREGANDO, OK, CONECTAR, FALHOU }

/** Google Agenda: a última resposta fica no aparelho, então a agenda abre sem internet. */
class AgendaGoogle(private val http: Http, private val arquivo: File, private val hoje: () -> LocalDate) {
    private val _eventos = MutableStateFlow(runCatching { eventosGoogle(lerJson(arquivo.readText()).obj()!!) }.getOrDefault(emptyList()))
    val eventos = _eventos.asStateFlow()
    private val _estado = MutableStateFlow(EstadoGoogle.CARREGANDO)
    val estado = _estado.asStateFlow()
    private var de = hoje().minusDays(45); private var ate = hoje().plusDays(75); private var em = 0L
    private val trava = Mutex()

    /** Busca de novo se passou do tempo ou se o período pedido não está carregado. */
    suspend fun atualizar(forcar: Boolean = false, incluir: LocalDate? = null) = trava.withLock {
        var maior = false
        if (incluir != null && incluir < de.plusDays(10)) { de = incluir.minusDays(45); maior = true }
        if (incluir != null && incluir > ate.minusDays(10)) { ate = incluir.plusDays(75); maior = true }
        if (!forcar && !maior && System.currentTimeMillis() - em < 240_000) return@withLock
        try {
            val r = http.api("POST", "/api/tool/gcal/list_events", objeto("startTime" to "${de}T00:00:00", "endTime" to "${ate}T00:00:00"))
            withContext(Dispatchers.IO) { runCatching { arquivo.writeText(r.toString()) } }
            _eventos.value = eventosGoogle(r); em = System.currentTimeMillis(); _estado.value = EstadoGoogle.OK
        } catch (e: CancellationException) { throw e }
        catch (e: ErroServidor) { if (e.codigo == "needs_reauth") { _eventos.value = emptyList(); _estado.value = EstadoGoogle.CONECTAR } else _estado.value = EstadoGoogle.FALHOU }
        catch (e: Exception) { _estado.value = EstadoGoogle.FALHOU }
    }
    suspend fun criar(titulo: String, dia: LocalDate, hora: String, fim: String, nota: String): String =
        http.api("POST", "/api/tool/gcal/create_event", objeto("summary" to titulo, "description" to nota.ifEmpty { null }) .com(*quando(dia, hora, fim))).txt("id").also { atualizar(true) }
    suspend fun editar(gid: String, titulo: String, dia: LocalDate, hora: String, fim: String, nota: String) {
        http.api("POST", "/api/tool/gcal/update_event", objeto("eventId" to gid, "summary" to titulo, "description" to nota).com(*quando(dia, hora, fim))); atualizar(true)
    }
    suspend fun apagar(gid: String) { http.api("POST", "/api/tool/gcal/delete_event", objeto("eventId" to gid)); atualizar(true) }
    fun limpar() { arquivo.delete(); _eventos.value = emptyList(); em = 0; _estado.value = EstadoGoogle.CARREGANDO }

    private fun quando(dia: LocalDate, hora: String, fim: String): Array<Pair<String, Any?>> = if (hora.isEmpty())
        arrayOf("startTime" to "${dia}T00:00:00", "endTime" to "${dia.plusDays(1)}T00:00:00", "allDay" to true)
    else {
        val h = hora.substringBefore(':').toInt()
        val f = fim.takeIf { it > hora } ?: if (h >= 23) "23:59" else "%02d:%s".format(h + 1, hora.substringAfter(':'))
        arrayOf("startTime" to "${dia}T$hora:00", "endTime" to "${dia}T$f:00")
    }
}
