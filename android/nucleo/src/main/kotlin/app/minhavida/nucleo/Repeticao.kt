package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import kotlin.math.max

/**
 * f: "dia", "semana", "mes", "ano" ou "outra" (regra do Google que o app não sabe mudar). dias: 0 domingo a 6 sábado. vezes: só o Google conta.
 * O servidor faz a mesma conta em src/shared/repeticao.ts.
 */
data class Repeticao(val f: String, val dias: List<Int> = emptyList(), val cada: Int = 1, val ate: String = "", val vezes: Int = 0) {
    fun json(): JsonObject = objeto("f" to f, "dias" to dias.ifEmpty { null }, "cada" to cada.takeIf { it > 1 }, "ate" to ate.ifEmpty { null }, "vezes" to vezes.takeIf { it > 0 })
    /** O dia d é um dos dias da repetição que começou em inicio? Mês sem o dia 31 pula, como no Google. */
    fun cai(d: String, inicio: String): Boolean {
        if (d < inicio || (ate.isNotEmpty() && d > ate)) return false
        val c = max(1, cada); val meses = mesesEntre(inicio.take(7), d.take(7))
        return when (f) {
            "dia" -> diasEntre(inicio, d) % c == 0
            "semana" -> dowDe(d) in dias.ifEmpty { listOf(dowDe(inicio)) } && diasEntre(domingoDe(inicio), d) / 7 % c == 0
            "mes" -> d.drop(8) == inicio.drop(8) && meses % c == 0
            "ano" -> d.drop(5) == inicio.drop(5) && meses / 12 % c == 0
            else -> d == inicio
        }
    }
    /** "Toda seg e sex", "Todo dia 5", "A cada 2 semanas, seg". */
    fun texto(inicio: String): String {
        val base = when (f) {
            "dia" -> if (cada > 1) "A cada $cada dias" else "Todo dia"
            "semana" -> { val l = dias.ifEmpty { listOf(dowDe(inicio)) }.map { SEMANA[it].take(3) }; val ds = if (l.size > 1) l.dropLast(1).joinToString(", ") + " e " + l.last() else l[0]; if (cada > 1) "A cada $cada semanas, $ds" else "Toda $ds" }
            "mes" -> if (cada > 1) "A cada $cada meses, dia ${inicio.drop(8).toInt()}" else "Todo dia ${inicio.drop(8).toInt()}"
            "ano" -> if (cada > 1) "A cada $cada anos" else "Todo ano"
            else -> return "Repete"
        }
        return base + if (ate.isNotEmpty()) ", até ${ate.drop(8).toInt()} de ${MESES[ate.substring(5, 7).toInt() - 1]}" else if (vezes > 0) ", $vezes vezes" else ""
    }
    companion object {
        fun de(o: JsonObject?): Repeticao? = o?.txt("f")?.takeIf { it.isNotEmpty() }?.let { f -> Repeticao(f, o["dias"].lista().orEmpty().mapNotNull { it.txtOuVazio().toIntOrNull() }, o.int("cada", 1).coerceAtLeast(1), o.txt("ate"), o.int("vezes")) }
    }
}
internal fun dowDe(d: String): Int = java.time.LocalDate.parse(d).dow
internal fun domingoDe(d: String): String = somaDias(d, -dowDe(d))

/** Leva uma série de lugar: ele passou a ocorrência do dia o para o dia d. Só troca o dia da semana mexido. dia(x) = para onde vai o dia x da série. */
internal class Levada(val repete: Repeticao, val dia: (String) -> String)
internal fun levar(o: String, d: String, r: Repeticao, inicio: String): Levada {
    if (d == o || r.f == "dia" || r.f == "outra") return Levada(r) { it }
    if (r.f == "semana") {
        val a = dowDe(o); val b = dowDe(d); val semanas = if (r.cada > 1) diasEntre(domingoDe(o), domingoDe(d)) / 7 else 0
        return Levada(r.copy(dias = r.dias.ifEmpty { listOf(dowDe(inicio)) }.map { if (it == a) b else it }.distinct().sorted())) { x -> somaDias(x, (if (dowDe(x) == a) b - a else 0) + 7 * semanas) }
    }
    return Levada(r) { x -> val y = somaDias(x, diasEntre(o, d)); diaNoMes(y.take(7), d.drop(8).toInt()) }
}
