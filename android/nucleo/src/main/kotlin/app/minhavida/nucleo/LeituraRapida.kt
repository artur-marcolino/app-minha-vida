package app.minhavida.nucleo

import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth

/** Resultado de "pagar luz sexta !alta": título, prazo ("" sem prazo), prioridade 1 a 3 e a hora citada, se houver. */
data class TarefaRapida(val titulo: String, val prazo: String, val prioridade: Int, val hora: String? = null)

// Tradução de src/client/app/quickparse.js; LeituraRapidaTest compara as duas.
private const val A = "(?<![\\p{L}\\p{N}])"
private const val Z = "(?![\\p{L}\\p{N}])"
private const val DIA = "(domingo|segunda(?:(?:-|\\s+)feira)?|terca(?:(?:-|\\s+)feira)?|quarta(?:(?:-|\\s+)feira)?|quinta(?:(?:-|\\s+)feira)?|sexta(?:(?:-|\\s+)feira)?|sabado)"
private val FEIRA = Regex("(?:-|\\s+)feira$")
private val DOW = mapOf("domingo" to 0, "segunda" to 1, "terca" to 2, "quarta" to 3, "quinta" to 4, "sexta" to 5, "sabado" to 6)
private val PRIO = Regex("(?<![\\p{L}\\p{N}!])!(alta|1|baixa|3)$Z")
private val PRIO_FIM = Regex("(?<!!)!!\\s*$")
private val NUMERICA = Regex("(?<![\\p{L}\\p{N}/])(?:(?:ate|no\\s+dia|dia|em)\\s+)?(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}))?(?![\\p{L}\\p{N}/])")
private val COM_PREP = Regex("^(?:ate|no\\s+dia|dia|em)\\s")
private val DEPOIS = Regex("$A(?:ate\\s+)?depois\\s+de\\s+amanha$Z")
private val AMANHA = Regex("$A(?:ate\\s+)?amanha$Z")
private val HOJE = Regex("$A(?:ate\\s+)?hoje$Z")
private val DIA_SEMANA_QUE_VEM = Regex("$A(?:(?:na|no|ate)\\s+)?$DIA\\s+(?:da|na)\\s+(?:semana\\s+que\\s+vem|proxima\\s+semana)$Z")
private val SEMANA_QUE_VEM = Regex("$A(?:(?:na|ate)\\s+)?(?:semana\\s+que\\s+vem|proxima\\s+semana)$Z")
private val EM_DIAS = Regex("${A}em\\s+(\\d{1,3})\\s+dias?$Z")
private val DIA_SEMANA = Regex("$A(?:(?:na|no|ate)\\s+)?$DIA$Z")
private val MARCADO = Regex("^(?:na|no|ate)\\s")
private val DIA_N = Regex("$A(?:(?:no|ate)\\s+)?dia\\s+(\\d{1,2})(?![\\p{L}\\p{N}/]|:\\d)")
private val HORA = Regex("(?<![\\p{L}\\p{N}:])(?:[01]?\\d|2[0-3])(?:h(?:[0-5]\\d)?|:[0-5]\\d)(?![\\p{L}\\p{N}:])", RegexOption.IGNORE_CASE)
private val ESPACOS = Regex("\\s+")
private val FRACOES = setOf("1/2", "1/3", "1/4", "2/3", "3/4")
private val ACENTO = Regex("[\\u0300-\\u036f]")

private class Dobrado(val texto: String, val ini: IntArray, val fim: IntArray)

/** Sem acento e em minúsculas, lembrando de onde veio cada letra. */
private fun dobrar(s: String): Dobrado {
    val sb = StringBuilder(); val i0 = ArrayList<Int>(); val i1 = ArrayList<Int>()
    s.forEachIndexed { i, c ->
        val f = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).replace(ACENTO, "").lowercase()
        if (f.isEmpty()) { if (i1.isNotEmpty()) i1[i1.size - 1] = i + 1 } else for (x in f) { sb.append(x); i0.add(i); i1.add(i + 1) }
    }
    return Dobrado(sb.toString(), i0.toIntArray(), i1.toIntArray())
}

fun lerTarefaRapida(texto: String, hoje: LocalDate): TarefaRapida {
    val orig = Normalizer.normalize(texto, Normalizer.Form.NFC).trim()
    if (orig.isEmpty()) return TarefaRapida("", "", 2)
    var cur = orig
    var prio = 2
    var prazo: LocalDate? = null
    fun tirar(r: IntRange, d: Dobrado) { cur = cur.substring(0, d.ini[r.first]) + " " + cur.substring(d.fim[r.last]) }

    val d0 = dobrar(cur)
    val p = PRIO.find(d0.texto)
    if (p != null) { prio = if (p.groupValues[1] in setOf("alta", "1")) 1 else 3; tirar(p.range, d0) }
    else PRIO_FIM.find(cur)?.let { prio = 1; cur = cur.substring(0, it.range.first) }

    fun tentar(re: Regex, f: (MatchResult, String) -> LocalDate?) {
        if (prazo != null) return
        val d = dobrar(cur)
        for (m in re.findAll(d.texto)) { val x = f(m, d.texto) ?: continue; prazo = x; tirar(m.range, d); return }
    }
    fun montar(a: Int, m: Int, d: Int): LocalDate? = if (m in 1..12 && d in 1..YearMonth.of(a, m).lengthOfMonth()) LocalDate.of(a, m, d) else null

    tentar(NUMERICA) { m, _ ->
        val (ds, ms, ano) = m.destructured
        val dia = ds.toInt(); val mes = ms.toInt()
        if (mes !in 1..12 || dia < 1) return@tentar null
        if (!COM_PREP.containsMatchIn(m.value) && ano.isEmpty() && ds.length == 1 && ms.length == 1 && "$ds/$ms" in FRACOES) return@tentar null
        if (ano.isNotEmpty()) return@tentar if (ano.toInt() in 1900..2999) montar(ano.toInt(), mes, dia) else null
        if (mes == 2 && dia == 29) return@tentar (hoje.year..hoje.year + 8).firstNotNullOfOrNull { a -> montar(a, 2, 29)?.takeIf { it >= hoje } }
        val c = montar(hoje.year, mes, dia) ?: return@tentar null
        if (c >= hoje) c else montar(hoje.year + 1, mes, dia)
    }
    tentar(DEPOIS) { _, _ -> hoje.plusDays(2) }
    tentar(AMANHA) { _, _ -> hoje.plusDays(1) }
    tentar(HOJE) { _, _ -> hoje }
    // a semana seguinte começa no próximo domingo
    tentar(DIA_SEMANA_QUE_VEM) { m, _ -> DOW[m.groupValues[1].replace(FEIRA, "")]?.let { hoje.plusDays((7 - hoje.dow + it).toLong()) } }
    tentar(SEMANA_QUE_VEM) { _, _ -> hoje.plusDays(7) }
    tentar(EM_DIAS) { m, _ -> hoje.plusDays(m.groupValues[1].toLong()) }
    tentar(DIA_SEMANA) { m, inteiro ->
        val alvo = DOW[m.groupValues[1].replace(FEIRA, "")] ?: return@tentar null
        // solto no meio da frase não é data ("segunda via do boleto", "quinta temporada")
        val marcado = MARCADO.containsMatchIn(m.value) || m.groupValues[1].endsWith("feira")
        if (!marcado && m.range.first > 0 && inteiro.substring(m.range.last + 1).isNotBlank()) return@tentar null
        hoje.plusDays(((alvo - hoje.dow + 7) % 7).toLong())
    }
    tentar(DIA_N) { m, _ ->
        val dia = m.groupValues[1].toInt()
        if (dia !in 1..31) return@tentar null
        var ym = YearMonth.from(hoje)
        if (dia < hoje.dayOfMonth) ym = ym.plusMonths(1)
        while (dia > ym.lengthOfMonth()) ym = ym.plusMonths(1)
        ym.atDay(dia)
    }

    val titulo = cur.replace(ESPACOS, " ").trim()
    if (titulo.isEmpty()) return TarefaRapida(orig, "", 2)
    return TarefaRapida(titulo, prazo?.iso ?: "", prio, HORA.find(titulo)?.value)
}
