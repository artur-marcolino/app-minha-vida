package app.minhavida.novo

import android.content.Context
import app.minhavida.dados.Mv
import app.minhavida.novo.agenda.AgendaViva
import app.minhavida.novo.agenda.HORA_DE_FOTO
import app.minhavida.nucleo.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.*
import java.io.File
import java.time.LocalDate

/** A Agenda do protótipo (~/Documentos/maquetes-minha-vida/prototipo/agenda/dados.js), para comparar foto com foto: terça, 12/1/2027, 11h20. Tudo inventado. */
object AgendaExemplo {
    const val HOJE = "2027-01-12"; const val AGORA = "11:20"
    private const val MEET = "https://meet.exemplo/abc-defg-hij"
    val agendas: JsonArray = lerJson("""[{"id":"pessoal","nome":"teste@exemplo","conta":"teste@exemplo","cor":"#6E4C60","principal":true,"escreve":true,"avisos":[30]},{"id":"trabalho","nome":"Trabalho","conta":"teste@exemplo","cor":"#2F5F94","escreve":true,"avisos":[10]},
        {"id":"curso","nome":"Curso","conta":"teste@exemplo","cor":"#6B4BB0","escreve":true,"avisos":[30]},{"id":"feriados","nome":"Feriados no Brasil","conta":"","cor":"#A8442F","escreve":false,"feriados":true,"avisos":[]}]""") as JsonArray
    private fun ev(id: String, t: String, d: String, h: String = "", f: String = "", ag: String = "pessoal", df: String = d, local: String = "", nota: String = "", video: String = "", conv: Int = 0, av: Int? = null, ro: String = "") =
        objeto("id" to id, "agenda" to ag, "titulo" to t, "nota" to nota, "local" to local, "link" to "https://calendar.google.com/x", "video" to video, "dia" to d, "hora" to h, "fim" to f, "diaFim" to df, "organizo" to ro.isEmpty(), "organizador" to ro, "convidados" to conv).let { if (av == null) it else it.com("avisos" to JsonArray(listOf(JsonPrimitive(av)))) }
    private fun serie(base: JsonObject, r: Repeticao): List<JsonObject> { val d0 = LocalDate.parse(base.txt("dia")); return (0L..150L).map { d0.plusDays(it) }.filter { x -> if (r.f == "ano") x.dayOfYear == d0.dayOfYear else x.dayOfWeek.value % 7 in r.dias }.map { x -> val dia = x.toString(); base.com("id" to "${base.id}_${dia.replace("-", "")}", "dia" to dia, "diaFim" to dia, "serie" to base.id, "original" to dia, "repete" to r.json()) } }
    private fun sem(vararg d: Int) = Repeticao("semana", d.toList())
    fun eventos(): List<JsonObject> = serie(ev("natacao", "Natação", "2026-11-02", "07:30", "08:20", "trabalho", local = "Clube da praça", av = 10), sem(1, 2, 5)) + serie(ev("projseg", "Reunião do projeto", "2026-11-02", "10:00", "11:00", "trabalho", video = MEET, conv = 4, av = 5), sem(1, 5)) +
        serie(ev("projter", "Reunião do projeto", "2026-11-03", "09:30", "10:30", "trabalho", video = MEET, conv = 4, av = 5), sem(2)) + serie(ev("projqua", "Reunião do projeto", "2026-11-04", "15:00", "16:00", "trabalho", video = MEET, conv = 4, av = 5), sem(3)) +
        serie(ev("series", "Aula de violão", "2026-11-02", "19:00", "20:40", "curso", local = "Sala 3", av = 30), sem(1)) + serie(ev("feira", "Feira", "2026-11-01", "09:00", "10:00"), sem(0)) + serie(ev("niver", "Aniversário da Júlia", "2027-01-16"), Repeticao("ano")) + listOf(
        ev("filme", "Filme em casa", "2027-01-10", "16:00", "17:30"), ev("rafa", "Almoço com o Rafa", HOJE, "12:30", "13:20", local = "Cantina da esquina", av = 15),
        ev("dentista", "Dentista", HOJE, "14:30", "15:30", local = "Rua das Acácias, 120", av = 30, nota = "Perguntar do dente de trás. Pagar na saída, 180 no cartão."), ev("facul", "Ligar para o curso", HOJE, "17:00", "17:30", "curso", nota = "Perguntar do prazo da matrícula."),
        ev("julia", "Jantar com a Júlia", HOJE, "19:00", "21:00", local = "Rua do Sol, 48"), ev("carro", "Revisão do carro", "2027-01-13", "08:00", "09:00", local = "Oficina do Beto"),
        ev("coral", "Ensaio do coral", "2027-01-13", "11:00", "12:00", "curso", video = MEET, conv = 1, av = 10, nota = "Levar a partitura com as entradas marcadas."), ev("cinema", "Cinema com o Rafa", "2027-01-13", "20:00", "21:30"),
        ev("mercado", "Mercado", "2027-01-15", "18:30", "19:30"), ev("mae", "Almoço na casa da mãe", "2027-01-16", "11:00", "13:00"), ev("tios", "Tios em casa", "2027-01-22", df = "2027-01-24", nota = "Chegam na sexta à noite."),
        ev("prova", "Entrega do relatório", "2027-01-20", "14:00", "15:00", "curso"), ev("exame", "Exame de sangue", "2027-01-21", "07:00", "07:30", local = "Laboratório central", av = 60), ev("show", "Show no parque", "2027-01-30", "17:00", "20:00"),
        ev("fer1", "Confraternização Universal", "2027-01-01", ag = "feriados", ro = "Google"), ev("fer2", "Aniversário de São Paulo", "2027-01-25", ag = "feriados", ro = "Google"), ev("fer3", "Carnaval", "2027-02-09", ag = "feriados", ro = "Google"),
        ev("paraty", "Paraty", "2027-02-11", df = "2027-02-15", local = "Pousada do Cais"), ev("onibus", "Ônibus para Paraty", "2027-02-11", "22:00", "23:59", local = "Tietê"),
        ev("c1", "Revisar o relatório", "2027-01-19", "10:30", "11:30", "trabalho"), ev("c2", "Dúvidas da turma", "2027-01-19", "11:00", "12:00", "curso", video = MEET), ev("c3", "Almoço com a equipe", "2027-01-19", "12:30", "13:30", "trabalho", conv = 6, ro = "Bia"),
        ev("c4", "Apresentação para a diretoria", "2027-01-19", "14:00", "15:00", "trabalho", video = MEET, conv = 9, av = 15), ev("c5", "Entrega da geladeira", "2027-01-19", "14:00", "16:00"), ev("c6", "Ensaio extra", "2027-01-19", "14:30", "15:30", "curso"),
        ev("c7", "Café com a Bia", "2027-01-19", "16:15", "16:45", "trabalho"), ev("c8", "Consulta do convênio", "2027-01-19", "17:30", "18:10"), ev("c9", "Academia", "2027-01-19", "18:30", "19:30"), ev("c10", "Aula de reposição de violão, com exercício para entregar", "2027-01-19", "20:00", "21:40", "curso"))
    val dados = """{"events":[],"lembretes":[{"id":"l1","title":"Levar o exame antigo","date":"2027-01-12"},{"id":"l2","title":"Comprar pilha","date":"2027-01-12"},{"id":"l3","title":"Renovar a natação","date":"2027-01-12"},{"id":"l4","title":"Mandar o comprovante para a Bia","date":"2027-01-13","time":"18:00"},
        {"id":"l5","title":"Separar os documentos da matrícula","date":"2027-01-15"},{"id":"l6","title":"Pagar o condomínio do salão","date":"2027-01-19","time":"09:00"},{"id":"l7","title":"Comprar o presente da Júlia","date":"2027-01-15"}],
        "bills":[{"id":"k1","name":"Internet","amount":99.9,"day":13},{"id":"k0","name":"Celular","amount":54.9,"day":11,"paid":{"2027-01":true}},{"id":"k2","name":"Energia","amount":142.3,"day":15},{"id":"k3","name":"Academia","amount":89.9,"day":20}],"fixos":[],"ajustes":[],"tx":[]}"""

    /** Chame antes de a tela nascer. estado: cheio, vazio, carregando, falhou, expirou, nunca. */
    fun antes(c: Context, estado: String = "cheio") {
        HORA_DE_FOTO = AGORA; val p = File(c.filesDir, "agenda").apply { mkdirs() }; if (estado == "carregando" || estado == "nunca") return
        File(p, "agenda-google.json").writeText(objeto("agendas" to agendas, "eventos" to JsonArray(if (estado == "vazio") emptyList() else eventos()), "de" to "2026-11-01", "ate" to "2027-04-30").toString())
    }
    /** E isto com a tela já de pé: o dia de hoje e como está o Google. */
    @Suppress("UNCHECKED_CAST") fun depois(c: Context, mv: Mv, estado: String = "cheio") {
        (mv.javaClass.getDeclaredField("_hoje").apply { isAccessible = true }.get(mv) as MutableStateFlow<LocalDate>).value = LocalDate.parse(HOJE)
        val con = when (estado) { "falhou" -> ConexaoAgenda.FALHOU; "expirou", "nunca" -> ConexaoAgenda.CONECTAR; "carregando" -> ConexaoAgenda.CARREGANDO; else -> return }
        if (estado == "nunca") (mv.javaClass.getDeclaredField("_eu").apply { isAccessible = true }.get(mv) as MutableStateFlow<JsonObject?>).value = lerJson("""{"name":"Artur Teste","email":"teste@local","calendar":false}""").obj()
        val v = AgendaViva.de(mv, c); val s = AgendaViva::class.java.getDeclaredField("sinc").apply { isAccessible = true }.get(v); s.javaClass.getDeclaredField("conexao").apply { isAccessible = true }.set(s, con); s.javaClass.getDeclaredMethod("mostra").apply { isAccessible = true }.invoke(s)
    }
}
