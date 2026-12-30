package app.minhavida.nucleo

import java.text.Normalizer

/**
 * "dentista quinta às 15h na Rua das Acácias avisa 30 min antes" vira os campos. Tradução de regras.js do protótipo.
 * partes = pedaços entendidos (começo, fim, tipo), para a tela marcar. entendeu = false: nada além do título.
 */
data class CompromissoLido(
    val titulo: String, val dia: String, val hora: String = "", val fim: String = "", val repete: Repeticao? = null, val local: String = "", /** minutos antes */ val aviso: Int? = null,
    val diaInteiro: Boolean = false, val lembrete: Boolean = false, val partes: List<Triple<Int, Int, String>> = emptyList(),
) { val entendeu get() = partes.isNotEmpty() }

private const val B = "(?:^|\\s)"
private const val E = "(?=$|[\\s,.!?])"
private val NOME = listOf("domingo", "segunda", "terca", "quarta", "quinta", "sexta", "sabado")
private val MES_RE = MESES.joinToString("|") { norm(it) }
private val R_LEMBRA = Regex("^\\s*(me lembra(r)?( de)?|lembrar?( de)?|lembrete( de)?:?)(?=\\s)")
private val R_TODA = Regex("${B}tod[oa]s? (?:as |os )?(domingo|segunda|terca|quarta|quinta|sexta|sabado)s?(?:-feiras?)?$E"); private val R_TODODIA = Regex("$B(?:todo dia|todos os dias|diariamente)$E(?! \\d)"); private val R_TODOMES = Regex("$B(?:todo mes|mensalmente)$E")
private val R_FAIXA = Regex("$B(?:das |de )(\\d{1,2})(?:h|:)?(\\d{2})?h? (?:as|ate|a) (\\d{1,2})(?:h|:)?(\\d{2})?h?$E|$B(\\d{1,2})(?:h|:)(\\d{2})? (?:as|ate|a) (\\d{1,2})(?:h|:)(\\d{2})?$E")
private val R_HORA = Regex("$B(?:as |a )?([01]?\\d|2[0-3])(?:h([0-5]\\d)?|:([0-5]\\d))$E"); private val R_AS = Regex("$B(?:as |a )([01]?\\d|2[0-3])(?: horas?)?$E"); private val R_MEIO = Regex("$B(?:ao )?meio[- ]dia$E")
private val R_POR = Regex("${B}por (\\d{1,3}) ?(min(?:utos)?|h(?:oras?)?)(\\d{2})?$E")
private val R_PERTO = Regex("$B(hoje|amanha|depois de amanha)$E"); private val R_SEMANA = Regex("$B(?:n[ao] |para |pra )?(?:proxim[ao] )?(domingo|segunda|terca|quarta|quinta|sexta|sabado)(?:-feira)?(?:,? (?:dia )?(\\d{1,2})(?![h:\\d]))?$E")
private val R_DIA = Regex("$B(?:no )?dia (\\d{1,2})(?:(?:/| de )(\\d{1,2}|$MES_RE))?$E"); private val R_DATA = Regex("$B(\\d{1,2})(?:/| de )(\\d{1,2}|$MES_RE)$E")
private val R_INTEIRO = Regex("$B(?:o )?dia (?:todo|inteiro)$E"); private val R_AVISA = Regex("$B(?:me )?avis[ae](?:r)?(?:-me)? (\\d{1,3}) ?(min(?:utos)?|h(?:oras?)?) antes$E")
private val R_LOCAL = Regex("(?:^|\\s)(?:na|no|em|nas|nos) ((?:[A-ZÀ-Ú][\\p{L}\\d.]*)(?:,? (?:[A-ZÀ-Ú\\d][\\p{L}\\d.]*|d[aeo]s?|e))*)")
private val ESPACOS = Regex("\\s+"); private val SOLTO = Regex("\\s+([,.])"); private val PONTAS = Regex("^[\\s,.]+|[\\s,]+$"); private val RESTO = Regex("\\s(?:às?|as|na|no|em|de|das|para|pra)$", RegexOption.IGNORE_CASE)

/** base = o dia aberto na tela, que vale quando ele não diz o dia. */
fun lerCompromisso(escrito: String, base: String, hoje: String): CompromissoLido {
    val texto = Normalizer.normalize(escrito, Normalizer.Form.NFC); val s = norm(texto); val usa = ArrayList<Triple<Int, Int, String>>()
    var dia = base; var hora = ""; var fim = ""; var rep: Repeticao? = null; var local = ""; var aviso: Int? = null; var inteiro = false; var lembrete = false
    fun pega(re: Regex, tipo: String, fn: (MatchResult) -> Boolean): Boolean {
        val m = re.find(s) ?: return false; val i = m.range.first; val f = m.range.last + 1; if (usa.any { (a, b) -> i < b && f > a } || !fn(m)) return false
        usa += Triple(i + m.value.length - m.value.trimStart().length, i + m.value.trimEnd().length, tipo); return true
    }
    fun g(m: MatchResult, i: Int) = m.groupValues[i]
    fun num(a: String, b: String) = "%02d:%s".format(a.toInt(), b.ifEmpty { "00" })
    fun dataDe(d: Int, m: String): Boolean {
        if (d !in 1..31) return false; val x = if (m.isEmpty()) hoje.substring(5, 7).toInt() else m.toIntOrNull() ?: (MES_RE.split('|').indexOf(m) + 1); if (x !in 1..12) return false
        fun existe(ano: Int, mes: Int): String? = "%04d-%02d".format(ano, mes).let { if (d > diasDoMes(it)) null else "$it-%02d".format(d) }
        val ano = hoje.take(4).toInt(); var k = existe(ano, x) ?: if (m.isEmpty()) diaNoMes(hoje.take(7), d) else existe(ano + 1, x) ?: return false
        if (k < hoje) k = if (m.isNotEmpty()) existe(ano + 1, x) ?: return false else diaNoMes(somaMes(hoje.take(7), 1), d)
        dia = k; return true
    }
    pega(R_LEMBRA, "tipo") { lembrete = true; true }
    pega(R_TODA, "rep") { m -> val n = NOME.indexOf(g(m, 1)); rep = Repeticao("semana", listOf(n)); dia = somaDias(base, (n - dowDe(base) + 7) % 7); true } || pega(R_TODODIA, "rep") { rep = Repeticao("dia"); true } || pega(R_TODOMES, "rep") { rep = Repeticao("mes"); true }
    pega(R_FAIXA, "hora") { m -> val k = if (g(m, 1).isEmpty()) 4 else 0; if (g(m, k + 1).toInt() > 23 || g(m, k + 3).toInt() > 23) false else { hora = num(g(m, k + 1), g(m, k + 2)); fim = num(g(m, k + 3), g(m, k + 4)); if (fim <= hora) fim = ""; true } } ||
        pega(R_HORA, "hora") { m -> hora = num(g(m, 1), g(m, 2).ifEmpty { g(m, 3) }); true } || pega(R_AS, "hora") { m -> hora = num(g(m, 1), ""); true } || pega(R_MEIO, "hora") { hora = "12:00"; true }
    pega(R_POR, "dura") { m -> if (hora.isEmpty()) false else { val n = hora.substring(0, 2).toInt() * 60 + hora.substring(3).toInt() + if (g(m, 2)[0] == 'h') g(m, 1).toInt() * 60 + (g(m, 3).toIntOrNull() ?: 0) else g(m, 1).toInt(); fim = n.coerceAtMost(1439).let { "%02d:%02d".format(it / 60, it % 60) }; true } }
    if (rep?.f != "semana") pega(R_PERTO, "dia") { m -> dia = somaDias(hoje, when (g(m, 1)) { "hoje" -> 0; "amanha" -> 1; else -> 2 }); true } ||
        pega(R_SEMANA, "dia") { m -> dia = somaDias(hoje, (NOME.indexOf(g(m, 1)) - dowDe(hoje) + 7).let { if (it % 7 == 0) 7 else it % 7 }); true } || pega(R_DIA, "dia") { m -> dataDe(g(m, 1).toInt(), g(m, 2)) } || pega(R_DATA, "dia") { m -> dataDe(g(m, 1).toInt(), g(m, 2)) }
    pega(R_INTEIRO, "hora") { inteiro = true; hora = ""; fim = ""; true }
    pega(R_AVISA, "aviso") { m -> aviso = g(m, 1).toInt() * if (g(m, 2)[0] == 'h') 60 else 1; true }
    // o lugar só com maiúscula, para não comer o título
    R_LOCAL.find(texto)?.let { m -> val i = m.range.first; val f = m.range.last + 1; if (usa.none { (a, b) -> i < b && f > a }) { local = m.groupValues[1]; usa += Triple(i + if (m.value[0] == ' ') 1 else 0, f, "local") } }
    usa.sortBy { it.first }
    val t = buildString { var i = 0; for ((a, b) in usa) { append(texto, i, a).append(' '); i = b }; append(texto.substring(i)) }.replace(ESPACOS, " ").replace(SOLTO, "$1").replace(PONTAS, "").replace(RESTO, "")
    if (hora.isNotEmpty() && fim.isEmpty() && !lembrete) fim = AgendaRegras.umaHoraDepois(hora)
    return CompromissoLido(t.replaceFirstChar { it.uppercase(PT) }, dia, hora, fim, rep, local, aviso, inteiro, lembrete, usa)
}
