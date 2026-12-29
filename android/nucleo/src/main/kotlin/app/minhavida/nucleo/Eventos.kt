package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate

/**
 * Um compromisso num dia. Vem do app (módulo "events") ou do Google Agenda (google = true).
 * Evento do Google de vários dias aparece uma vez por dia, com o mesmo gid.
 */
data class Evento(
    val id: String, val titulo: String, val dia: String, val hora: String = "", val fim: String = "", val nota: String = "",
    val google: Boolean = false, val gid: String = "", val local: String = "", val link: String = "", val video: String = "",
    val podeEditar: Boolean = true, val convidados: Int = 0, val repetido: Boolean = false, val diaInicio: String = dia, val diaFim: String = dia,
    // o app novo (Compromissos.kt)
    /** "app" = só no app; "primary" = a principal do Google. */ val agenda: String = "", val serie: String = "", /** a ocorrência da série, como nasceu */ val original: String = "", val repete: Repeticao? = null,
    /** minutos antes; null = o padrão da agenda */ val avisos: List<Int>? = null, val organizador: String = "", /** ainda não chegou ao Google */ val pendente: Boolean = false,
) {
    val diaTodo: Boolean get() = hora.isEmpty()
    /** "dia 2 de 3"; zero quando é de um dia só. */ val diaN: Int get() = if (diaFim > diaInicio) diasEntre(diaInicio, dia) + 1 else 0
    val diaT: Int get() = if (diaFim > diaInicio) diasEntre(diaInicio, diaFim) + 1 else 0
}

fun eventoLocal(o: JsonObject) = Evento(o.id, o.txt("title"), o.txt("date"), o.txt("time"), nota = o.txt("note"))

private val BR = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val FECHA = Regex("</(p|div|li)>", RegexOption.IGNORE_CASE)
private val TAG = Regex("<[^>]+>")
private val LINHAS = Regex("\n{3,}")
fun semHtml(h: String) = h.replace(BR, "\n").replace(FECHA, "\n").replace(TAG, "").replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&").replace(LINHAS, "\n\n").trim()

/** Resposta de /api/tool/gcal/list_events. */
fun eventosGoogle(resposta: JsonObject): List<Evento> = buildList {
    for (e in resposta["events"].lista().orEmpty().filterIsInstance<JsonObject>()) {
        val ini = e["start"].obj() ?: continue
        if (e.txt("status") == "cancelled") continue
        val org = e["organizer"].obj(); val gid = e.id
        val base = Evento("g:$gid", e.txt("summary").ifEmpty { "(sem título)" }, "", nota = semHtml(e.txt("description")), google = true, gid = gid, local = e.txt("location"),
            link = e.txt("htmlLink").takeIf { it.startsWith("https://") } ?: "", video = e.txt("conferenceUrl").takeIf { it.startsWith("https://") } ?: "",
            podeEditar = org == null || org.sim("self"), convidados = e["attendees"].lista().orEmpty().filterIsInstance<JsonObject>().count { !it.sim("self") && !it.sim("resource") }, repetido = e.txt("recurringEventId").isNotEmpty())
        val s = ini.txt("dateTime")
        if (s.length >= 16) {
            val f = e["end"].obj()?.txt("dateTime")?.takeIf { it.length >= 16 } ?: s
            add(base.copy(dia = s.take(10), hora = s.substring(11, 16), fim = f.substring(11, 16), diaInicio = s.take(10), diaFim = f.take(10)))
        } else data(ini.txt("date"))?.let { d ->
            val ult = data(e["end"].obj()?.txt("date"))?.takeIf { it > d } ?: d.plusDays(1)
            var x = d; var n = 0
            while (x < ult && n++ < 60) { add(base.copy(id = "g:$gid:$x", dia = x.iso, diaInicio = d.iso, diaFim = ult.minusDays(1).iso)); x = x.plusDays(1) }
        }
    }
}
/** Dia todo primeiro, depois pela hora. */
fun List<Evento>.doDia(d: LocalDate): List<Evento> = filter { it.dia == d.iso }.sortedWith(compareBy({ it.hora }, { it.titulo }))
