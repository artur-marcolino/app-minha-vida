package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.*
import java.time.temporal.ChronoUnit
import kotlin.math.floor
import kotlin.math.roundToInt

/* Uso dos planos de IA, como em src/client/app/planos.js (paridade em tools/paridade-zzz.mjs). */

private const val CINCO_H = 5 * 3_600_000L
private val DIAS = listOf("dom.", "seg.", "ter.", "qua.", "qui.", "sex.", "sáb.")
private val SEMANAL = Regex("seman|week|7\\s*d"); private val CURTA = Regex("5\\s*h|5\\s*hora|sess[aã]o|session"); private val DIARIA = Regex("dia|day|24\\s*h|di[aá]ri"); private val MENSAL = Regex("m[eê]s|month|30\\s*d"); private val HORA = Regex("hora|hour|1\\s*h")
private val I = RegexOption.IGNORE_CASE
private val PAUSA = Regex("cool|disabled|rate.?limit|429|quota|exhaust", I)
private fun hm(t: ZonedDateTime) = "%02d:%02d".format(t.hour, t.minute)
/** Math.round do JavaScript. */
private fun redondo(d: Double) = floor(d + .5).toInt()

class PlanoJanela(o: JsonObject) {
    val id = o.txt("id"); val nome = o.txt("nome"); val usado = (o.num("usado") ?: 0.0).coerceIn(0.0, 100.0); val temUso = o.num("usado") != null
    val renova: Long? = zzzInstante(o.txt("renova")); val pct = redondo(usado)
    private val s = "$id $nome".lowercase()
    val semanal = SEMANAL.containsMatchIn(s); val cincoHoras = CURTA.containsMatchIn(s)
    val curto = when { semanal -> "sem."; cincoHoras -> "5h"; DIARIA.containsMatchIn(s) -> "dia"; MENSAL.containsMatchIn(s) -> "mês"; HORA.containsMatchIn(s) -> "1h"; else -> nome.ifEmpty { id }.trim().take(12).ifEmpty { "uso" } }
    val longo = when (curto) { "5h" -> "5 horas"; "sem." -> "semana"; else -> curto }
    /** Se o ritmo continuar, quanto terá gastado quando renovar. */
    fun projecao(agora: Long): Double {
        val r = renova ?: return usado; if (r <= agora) return usado
        val passou = agora - (r - CINCO_H)
        return if (passou > 0 && usado > 0) maxOf(usado, usado * (CINCO_H.toDouble() / passou)) else usado
    }
    fun quandoRenova(agora: Long, fuso: ZoneId = ZoneId.systemDefault()): String {
        val r = renova ?: return if (usado > 0) "" else "sem uso"
        val t = Instant.ofEpochMilli(r).atZone(fuso); val dias = ChronoUnit.DAYS.between(Instant.ofEpochMilli(agora).atZone(fuso).toLocalDate(), t.toLocalDate())
        val q = when { dias <= 0 -> (if (!cincoHoras && r > agora) "hoje " else "") + hm(t); dias < 7 -> "${DIAS[t.dayOfWeek.value % 7]} ${hm(t)}"; else -> "%02d/%02d ${hm(t)}".format(t.dayOfMonth, t.monthValue) }
        return "renova $q"
    }
}
class PlanoIa(o: JsonObject) {
    private val completo = o.txt("nome").ifEmpty { o.txt("id") }.ifEmpty { "Plano" }.trim().take(200)
    val erro: String? = o["erro"]?.takeIf { verdadeiro(it) }?.let { e -> val t = (e as? JsonPrimitive)?.takeIf { it.isString }?.content ?: e.obj()?.txt("message") ?: ""; if (PAUSA.containsMatchIn(t)) "Conta em pausa agora" else "Leitura indisponível" }
    val erroDetalhe = o.txt("erro")
    private val antigravity = Regex("antigravity", I).containsMatchIn(completo) && !Regex("^\\s*gemini\\b", I).containsMatchIn(completo)
    private val semOrigem = completo.replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").trim()
    val nome = when { antigravity -> "Claude no Antigravity"; Regex("^\\s*claude\\b", I).containsMatchIn(completo) -> "Claude"; Regex("^\\s*(chatgpt|gpt|openai|codex)\\b", I).containsMatchIn(completo) -> "ChatGPT"; Regex("^\\s*gemini\\b", I).containsMatchIn(completo) -> "Gemini"; else -> semOrigem.ifEmpty { completo } }
    val detalhe = if (antigravity) "Conta conectada" else listOf(semOrigem.replace(Regex("^(claude|chatgpt|gpt|openai|codex|gemini)\\b", I), "").trim(), Regex("\\(([^)]+)\\)\\s*$").find(completo)?.groupValues?.get(1) ?: "").filter { it.isNotEmpty() }.joinToString(" · ")
    val janelas = o["janelas"].lista().orEmpty().filterIsInstance<JsonObject>().map(::PlanoJanela)
    val cincoHoras = janelas.find { it.cincoHoras }
    /** As que a tela mostra: 5 horas e semana; sem elas, as duas primeiras. */
    val visiveis: List<PlanoJanela> = listOfNotNull(cincoHoras, janelas.find { it.semanal } ?: janelas.find { it !== cincoHoras }).ifEmpty { janelas.take(2) }
    val semUso = erro == null && janelas.all { it.usado <= 0 }
    val noLimite = erro == null && visiveis.any { it.usado >= 90 }
    val sugerivel = (Regex("^\\s*claude\\b", I).containsMatchIn(completo) || Regex("(chatgpt|\\bgpt\\b|openai)", I).containsMatchIn(completo)) && !Regex("antigravity", I).containsMatchIn(completo)
}
class PlanosUso(uso: JsonObject?) {
    val planos = uso?.get("planos").lista().orEmpty().filterIsInstance<JsonObject>().map(::PlanoIa)
    val coletado: Long? = zzzInstante(uso?.txt("coletado") ?: "")

    /** Título e texto do resumo. */
    fun previsao(agora: Long, fuso: ZoneId = ZoneId.systemDefault()): Pair<String, String> {
        val com5 = planos.filter { it.erro == null && it.cincoHoras != null }
        if (com5.isEmpty()) return "Sem leitura de uso" to "Atualize para ver os planos."
        val pior = com5.map { it to it.cincoHoras!!.projecao(agora) }.filter { it.second >= 100 }.maxByOrNull { it.second }?.first
            ?: return "Folga até o fim do dia." to "No ritmo atual, nenhuma janela de 5 horas acaba antes de renovar."
        val j = pior.cincoHoras!!; val h = j.renova?.let { hm(Instant.ofEpochMilli(it).atZone(fuso)) }
        return (if (h != null) "Atenção: o ${pior.nome} pode acabar antes das $h." else "Atenção: o ${pior.nome} pode acabar antes de renovar.") to
            if (j.usado >= 100) (if (h != null) "A janela de 5 horas já atingiu o limite e renova às $h." else "A janela de 5 horas já atingiu o limite.")
            else "No ritmo atual (${j.pct}% usados), a projeção passa de 100% antes da renovação."
    }
    /** O plano de Claude ou GPT com mais folga nas próximas horas; vazio se nenhum. */
    fun dica(agora: Long, fuso: ZoneId = ZoneId.systemDefault()): String {
        val m = planos.filter { it.erro == null && it.sugerivel }.mapNotNull { p -> p.cincoHoras?.takeIf { it.temUso && it.usado < 50 && it.renova != null && it.renova - agora >= 1_800_000 }?.let { p to it } }
            .minWithOrNull(compareBy<Pair<PlanoIa, PlanoJanela>> { it.second.usado }.thenByDescending { it.second.renova!! }) ?: return ""
        return "Bom momento para revisões longas: o ${m.first.nome} tem folga até ${hm(Instant.ofEpochMilli(m.second.renova!!).atZone(fuso))}."
    }
    /** Leitura com mais de 30 minutos: o computador pode estar desligado. */
    fun velha(agora: Long) = coletado != null && (agora - coletado) / 60_000 > 30
}
/** "agora", "há 5 min", "há 2 h 10 min", "há 3 d". */
fun planosHa(t: Long?, agora: Long): String {
    t ?: return ""; val min = maxOf(0, (agora - t) / 60_000)
    return when { min < 1 -> "agora"; min < 60 -> "há $min min"; min < 1440 -> "há ${min / 60} h" + (if (min % 60 > 0) " ${min % 60} min" else ""); else -> "há ${min / 1440} d" }
}

/** Uma janela do plano na linha da conversa. pct nulo = a janela já renovou depois da leitura: o número antigo não vale mais. */
data class MarcaDoPlano(val nome: String, val curto: String, val longo: String, val pct: Int?, val renova: String, val ate: String) { val alto get() = pct != null && pct >= 90 }
/** O uso do plano do Claude, o que a Rami usa, numa linha. idade só vem quando a leitura é velha. Sem marcas = sem leitura que sirva. */
class MostradorDoPlano(val marcas: List<MarcaDoPlano>, val idade: String) {
    val descricao = if (marcas.isEmpty()) "Uso do plano Claude: sem leitura" else "Uso do plano Claude: " + marcas.joinToString("; ") { m -> m.longo + (if (m.pct != null) " em ${m.pct}%" else " sem leitura nova") + (if (m.renova.isEmpty()) "" else ", ${m.renova}") } + if (idade.isEmpty()) "" else ". Lido $idade"
}
fun mostradorDoPlano(uso: JsonObject?, agora: Long, fuso: ZoneId = ZoneId.systemDefault()): MostradorDoPlano {
    val u = PlanosUso(uso); val p = u.planos.find { it.nome == "Claude" && it.erro == null }
    val marcas = p?.visiveis.orEmpty().filter { it.temUso }.map { j ->
        val passou = j.renova != null && j.renova <= agora; val quando = j.quandoRenova(agora, fuso).takeIf { it.startsWith("renova ") }.orEmpty()
        // "renova hoje 20:00" → "até 20:00"; "renova seg. 04:00" → "até seg."; a de 5 horas sempre com a hora
        val q = quando.removePrefix("renova ").removePrefix("hoje ")
        MarcaDoPlano(if (j.semanal) "semana" else j.curto, j.curto, j.longo, j.pct.takeIf { !passou }, if (passou) quando.replaceFirst("renova", "renovou").replace("hoje ", "") else quando, if (passou || q.isEmpty()) "" else "até " + if (j.cincoHoras) q else q.substringBefore(' '))
    }
    return if (marcas.none { it.pct != null }) MostradorDoPlano(emptyList(), "") else MostradorDoPlano(marcas, if (u.velha(agora)) planosHa(u.coletado, agora) else "")
}
