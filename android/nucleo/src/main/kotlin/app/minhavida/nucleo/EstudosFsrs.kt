package app.minhavida.nucleo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * Repetição espaçada: tradução de estudos-fsrs.js e do núcleo de fsrs-opt.ts (FSRS-5).
 * Um item de "cards" é a nota; os cards dela ficam em c: st 0 novo, 1 aprendendo, 2 revisão, 3 reaprendendo;
 * s estabilidade (dias), d dificuldade (1 a 10), due em ms. As contas usam StrictMath, que dá o mesmo resultado
 * no computador (onde a paridade é provada) e no celular.
 */

val FSRS_PADRAO = doubleArrayOf(0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046, 1.54575, 0.1192, 1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621)
internal const val FDEC = -0.5
internal const val FFAC = 19.0 / 81
/** Revisões completas para poder ajustar o FSRS. */
const val MINIMO_AJUSTE = 300
const val MINUTO = 60_000L
private const val QUATRO_HORAS = 4 * 3_600_000L

internal fun exp(x: Double) = StrictMath.exp(x)
internal fun pot(a: Double, b: Double) = StrictMath.pow(a, b)

/** Chance de lembrar depois de t dias, com estabilidade s. */
fun fR(t: Double, s: Double): Double = pot(1 + (FFAC * t) / s, FDEC)
fun fI(s: Double, r: Double): Double = (s / FFAC) * (pot(r, 1 / FDEC) - 1)
internal fun fCl(d: Double) = minOf(10.0, maxOf(1.0, d))
internal fun fD0(g: Int, w: DoubleArray) = w[4] - exp(w[5] * (g - 1)) + 1
internal fun fDn(d: Double, g: Int, w: DoubleArray) = fCl(w[7] * fD0(4, w) + (1 - w[7]) * (d - (w[6] * (g - 3) * (10 - d)) / 9))
internal fun fSr(d: Double, s: Double, r: Double, g: Int, w: DoubleArray) =
    s * (exp(w[8]) * (11 - d) * pot(s, -w[9]) * (exp(w[10] * (1 - r)) - 1) * (if (g == 2) w[15] else 1.0) * (if (g == 4) w[16] else 1.0) + 1)
internal fun fSf(d: Double, s: Double, r: Double, w: DoubleArray) =
    minOf(s, w[11] * pot(d, -w[12]) * (pot(s + 1, w[13]) - 1) * exp(w[14] * (1 - r)))
internal fun fSs(s: Double, g: Int, w: DoubleArray) = s * exp(w[17] * (g - 3 + w[18]))

/* ---------- o dia de estudo, que vira às 4h ---------- */
fun diaEstudo(ts: Long, zona: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(ts - QUATRO_HORAS).atZone(zona).toLocalDate()
fun inicioDoDia(d: LocalDate, zona: ZoneId = ZoneId.systemDefault()): Long = d.atTime(4, 0).atZone(zona).toInstant().toEpochMilli()
fun entreDias(a: LocalDate, b: LocalDate): Int = ChronoUnit.DAYS.between(a, b).toInt()

/* ---------- opções do baralho ---------- */
val RETENCOES = listOf(.8, .85, .9, .93, .95, .97)
val VOZES = listOf("en-US" to "Inglês (EUA)", "en-GB" to "Inglês (Reino Unido)", "es-ES" to "Espanhol", "fr-FR" to "Francês", "de-DE" to "Alemão", "it-IT" to "Italiano", "pt-BR" to "Português", "ja-JP" to "Japonês", "ko-KR" to "Coreano", "zh-CN" to "Chinês")
val TIPOS_CARD = listOf("b" to "Básico", "r" to "Ida e volta", "y" to "Digitar", "c" to "Omissão")
fun nomeTipo(t: String): String = TIPOS_CARD.find { it.first == t }?.second ?: "Básico"
val NOTAS_RESPOSTA = listOf("Errei", "Difícil", "Bom", "Fácil")
val SITUACOES = listOf("novo", "aprendendo", "revisão", "reaprendendo")

private val NUMERO_JS = Regex("[+-]?([0-9]+\\.?[0-9]*|\\.[0-9]+)([eE][+-]?[0-9]+)?")
/** Passos em lerMinutos: "1 10" vira [1, 10]. */
fun lerMinutos(s: String): List<Double> = s.split(Regex("[$BRANCO_JS,;]+")).mapNotNull { x -> x.takeIf(NUMERO_JS::matches)?.toDouble() }.filter { it > 0 && it <= 10080 }.take(8)

/** As opções de um baralho, com o padrão no que ele não define. */
class OpcoesBaralho(opt: JsonObject?) {
    val novos = opt?.num("nw")?.toInt() ?: 20
    val revisoes = opt?.num("rv")?.toInt() ?: 200
    val passosTexto = if (opt != null && "st" in opt) opt.txt("st") else "1 10"
    val reaprenderTexto = if (opt != null && "rs" in opt) opt.txt("rs") else "10"
    val passos = lerMinutos(passosTexto)
    val reaprender = lerMinutos(reaprenderTexto)
    val retencao = opt?.num("ret")?.takeIf { it != 0.0 } ?: .9
    val maximo = opt?.num("max")?.toInt()?.takeIf { it != 0 } ?: 36500
    val aleatorio = opt?.txt("ord") == "rnd"
    val separar = if (opt != null && "bury" in opt) opt.sim("bury") else true
    val voz = opt?.txt("tts") ?: ""
    val vozSozinha = opt?.sim("tta") ?: false
    val tolerancia = opt?.txt("tol")?.ifEmpty { null } ?: "n"
}
fun opcoesDe(baralho: JsonObject?) = OpcoesBaralho(baralho?.get("opt").obj())

/* ---------- agendamento ---------- */
private val FAIXAS = arrayOf(doubleArrayOf(2.5, 7.0, .15), doubleArrayOf(7.0, 20.0, .1), doubleArrayOf(20.0, 1e9, .05))
/** Espalha um pouco o intervalo, para os cards do mesmo dia não voltarem todos juntos. */
private fun espalhar(ivl: Int, acaso: () -> Double): Int {
    if (ivl < 2.5) return ivl
    var d = 1.0
    for ((a, b, f) in FAIXAS) d += f * maxOf(0.0, minOf(ivl.toDouble(), b) - a)
    val lo = maxOf(2L, Math.round(ivl - d)); val hi = Math.round(ivl + d)
    return (lo + Math.floor(acaso() * (hi - lo + 1)).toLong()).toInt()
}

/** Como o card fica depois da resposta g (1 Errei, 2 Difícil, 3 Bom, 4 Fácil). acaso = null: sem espalhar (previsão). */
fun agendar(c: JsonObject, g: Int, agora: Long, o: OpcoesBaralho, w: DoubleArray = FSRS_PADRAO, zona: ZoneId = ZoneId.systemDefault(), acaso: (() -> Double)? = null): JsonObject {
    val n = LinkedHashMap(c)
    fun por(k: String, v: Any) { n[k] = json(v) }
    val st = c.int("st"); val dia = diaEstudo(agora, zona)
    val ultima = c.longo("last"); val el = if (ultima != 0L) entreDias(diaEstudo(ultima, zona), dia) else 0
    val ret = minOf(.99, maxOf(.7, o.retencao)); val max = maxOf(1, o.maximo)
    val s0 = c.num("s") ?: 0.0; val d0 = c.num("d") ?: 0.0
    por("reps", c.int("reps") + 1); por("last", agora); por("lg", g); if (!c.sim("fr")) por("fr", agora)

    var s: Double; val d: Double
    if (st == 0 || s0 == 0.0) { s = maxOf(.1, w[g - 1]); d = fCl(fD0(g, w)) }
    else if (el < 1) { s = fSs(s0, g, w); d = fDn(d0, g, w) }
    else { val r = fR(el.toDouble(), s0); s = if (g == 1) fSf(d0, s0, r, w) else fSr(d0, s0, r, g, w); d = fDn(d0, g, w) }
    s = minOf(36500.0, maxOf(.05, s))
    por("s", s); por("d", d)

    fun intervalo(x: Double): Int = minOf(max.toDouble(), maxOf(1.0, Math.round(fI(x, ret)).toDouble())).toInt()
    fun formar(i: Int) {
        val ivl = minOf(max, maxOf(1, if (acaso != null) espalhar(i, acaso) else i))
        por("st", 2); por("step", 0); por("ivl", ivl); por("due", inicioDoDia(dia.plusDays(ivl.toLong()), zona))
    }
    fun aprender(passo: Int, min: Double) { por("st", if (st == 2 || st == 3) 3 else 1); por("step", passo); por("due", agora + Math.round(min * MINUTO)) }
    fun seguinte(i: Int) = when { el < 1 -> fSs(s0, i, w); else -> fSr(d0, s0, fR(el.toDouble(), s0), i, w) }

    val passos = o.passos; val re = o.reaprender; val passo = c.int("step")
    when (st) {
        0, 1 -> {
            val p = if (st == 0) 0 else passo
            when {
                passos.isEmpty() || g == 4 -> formar(intervalo(s))
                g == 1 -> aprender(0, passos[0])
                g == 2 -> aprender(p, when { p == 0 && passos.size > 1 -> (passos[0] + passos[1]) / 2; passos.size == 1 -> minOf(passos[0] * 1.5, passos[0] + 1440); else -> passos.getOrElse(p) { passos.last() } })
                p + 1 < passos.size -> aprender(p + 1, passos[p + 1])
                else -> formar(intervalo(s))
            }
        }
        2 -> if (g == 1) {
            val lap = c.int("lap") + 1; por("lap", lap)
            if (lap >= 8 && (lap - 8) % 4 == 0) por("leech", 1) // sanguessuga: esquecido vezes demais
            if (re.isNotEmpty()) aprender(0, re[0]) else formar(intervalo(s))
        } else {
            var h = intervalo(seguinte(2)); var b = intervalo(seguinte(3)); var f = intervalo(seguinte(4))
            h = minOf(h, b); b = maxOf(b, h + 1); f = maxOf(f, b + 1)
            formar(when (g) { 2 -> h; 3 -> b; else -> f })
        }
        else -> {
            val r0 = re.firstOrNull() ?: 10.0
            when {
                g == 1 -> aprender(0, r0)
                g == 2 -> aprender(passo, if (re.size > 1 && passo == 0) (re[0] + re[1]) / 2 else (re.getOrNull(passo) ?: r0) * 1.5)
                g == 3 -> if (passo + 1 < re.size) aprender(passo + 1, re[passo + 1]) else formar(intervalo(s))
                else -> formar(intervalo(s) + 1)
            }
        }
    }
    return JsonObject(n)
}

/** O que cada botão promete: em quanto tempo o card volta. */
fun previsoes(c: JsonObject, agora: Long, o: OpcoesBaralho, w: DoubleArray, zona: ZoneId = ZoneId.systemDefault()): List<String> = (1..4).map { g ->
    val n = agendar(c, g, agora, o, w, zona)
    if (n.int("st") == 2) rotuloDias(n.int("ivl").toDouble()) else rotuloMinutos((n.longo("due") - agora) / MINUTO.toDouble())
}

/** Número com vírgula e no máximo k casas. */
fun virgula(v: Double, k: Int = 1): String { val p = Math.pow(10.0, k.toDouble()); return numero(Math.round(v * p) / p).content.replace('.', ',') }
fun rotuloDias(d: Double): String = when {
    d < 30 -> "${Math.round(d)} d"
    d < 365 -> virgula(d / 30.4) + if (d / 30.4 < 2) " mês" else " meses"
    else -> virgula(d / 365) + if (d / 365 < 2) " ano" else " anos"
}
fun rotuloMinutos(m: Double): String = when { m < 1 -> "<1 min"; m < 60 -> "${Math.round(m)} min"; m < 1440 -> virgula(m / 60) + " h"; else -> rotuloDias(m / 1440) }

/* ---------- nota e seus cards ---------- */
val JsonObject.cards: List<JsonObject> get() = this["c"].lista().orEmpty().filterIsInstance<JsonObject>()
fun JsonObject.card(o: Int): JsonObject? = cards.find { it.int("o") == o }

/** Um card por lado: básico e digitar 1, ida e volta 2, omissão um por {{cN::}}. Mantém o progresso dos que continuam existindo. */
fun comCards(n: JsonObject): JsonObject {
    val quer = when (n.txt("t")) { "c" -> omissoes(n.txt("f")).ifEmpty { listOf(1) }; "r" -> listOf(0, 1); else -> listOf(0) }
    val tem = n.cards.associateBy { it.int("o") }
    return n.com("c" to JsonArray(quer.map { tem[it] ?: objeto("o" to it, "st" to 0, "due" to 0) }))
}
