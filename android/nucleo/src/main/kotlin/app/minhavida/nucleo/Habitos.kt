package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.LocalDate
import kotlin.math.pow
import kotlin.math.sqrt

/*
 * As contas dos hábitos: tradução de src/client/app/habitos.js. HabitosTest confere com casos gerados pelo original.
 * Dia aqui é o número do dia (epochDay): a série inteira de um hábito sai sem montar texto de data.
 */
val PERIODOS = listOf("m" to "Manhã", "t" to "Tarde", "n" to "Noite", "" to "Qualquer hora")
private val DIAS_CURTOS = listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")
private val UNIDADE_TEMPO = Regex("^(min|mins|minuto|minutos|h|hr|hrs|hora|horas|seg|segs|segundo|segundos)$", RegexOption.IGNORE_CASE)
private fun dow(d: Long) = Math.floorMod(d + 4, 7L).toInt()
private fun domingo(d: Long) = d - dow(d)
/** Número como o JavaScript leria com +v || 0. */
private fun valor(v: JsonElement?): Double = (v as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { if (!it.isString && it.booleanOrNull != null) (if (it.boolean) 1.0 else 0.0) else it.content.trim().toDoubleOrNull() }?.takeIf { !it.isNaN() } ?: 0.0
private fun ehTrue(v: JsonElement?) = v is JsonPrimitive && !v.isString && v.booleanOrNull == true

/** Um hábito visto de hoje. O item original fica em o; nada aqui grava. */
class Habito(val o: JsonObject, val hoje: LocalDate) {
    private class Dia(val bruto: Double, val parte: Double)
    val id: String get() = o.id
    val nome: String = o.txt("name")
    val arquivado = o.sim("arch")
    /** 'd' todo dia, 's' dias fixos, 'w' vezes por semana. */
    val freq: Char = when (o.txt("freq")) { "w" -> 'w'; "s" -> 's'; else -> 'd' }
    val meta: Double = valor(o["goal"]).takeIf { it > 0 } ?: 0.0
    val unidade = o.txt("unit")
    val periodo = o.txt("part").takeIf { p -> PERIODOS.any { it.first == p } } ?: ""
    val vezes: Int = valor(o["n"]).let { if (it == 0.0) 3.0 else it }.toInt().coerceIn(1, 6)
    val dias: List<Int> = o["days"].lista()?.map { valor(it).toInt() }?.takeIf { it.isNotEmpty() } ?: listOf(1, 2, 3, 4, 5)
    /** Meta em minutos ou horas: não faz sentido somar de 1 em 1. */
    val ehTempo = meta > 0 && UNIDADE_TEMPO.matches(unidade.trim())
    private val h = hoje.toEpochDay()
    private val log = HashMap<Long, Dia>()
    private val ini: Long
    init {
        var i = (data(o.txt("start")) ?: hoje).toEpochDay()
        for ((k, v) in o["log"].obj().orEmpty()) {
            val d = data(k)?.toEpochDay() ?: continue
            val n = valor(v)
            log[d] = if (ehTrue(v)) Dia(if (meta > 0) meta else 1.0, 1.0) else Dia(n, if (meta > 0) minOf(1.0, n / meta) else if (n > 0) 1.0 else 0.0)
            if (verdadeiro(v) && d < i) i = d
        }
        ini = i
    }
    /** O primeiro dia do hábito: o início escolhido ou o registro mais antigo. */
    val inicio: LocalDate = LocalDate.ofEpochDay(ini)

    private fun parte(d: Long) = log[d]?.parte ?: 0.0
    private fun feito(d: Long) = parte(d) >= 1
    private fun previsto(d: Long) = freq != 's' || dow(d) in dias
    private fun naSemana(w: Long): Int { var n = 0; for (i in 0L..6L) if (feito(w + i)) n++; return n }
    fun bruto(d: LocalDate) = log[d.toEpochDay()]?.bruto ?: 0.0
    fun parte(d: LocalDate) = parte(d.toEpochDay())
    fun feito(d: LocalDate) = feito(d.toEpochDay())
    fun previsto(d: LocalDate) = previsto(d.toEpochDay())
    fun naSemana(d: LocalDate) = naSemana(domingo(d.toEpochDay()))
    /** Ainda falta fazer neste dia, ou já foi feito nele. */
    fun devido(d: LocalDate) = if (freq == 'w') naSemana(d) < vezes || feito(d) else previsto(d)
    /** Dá para registrar: nem antes do início, nem no futuro. */
    fun podeMarcar(d: LocalDate) = !arquivado && d >= inicio && d <= hoje

    /** Força de 0 a 1 em cada dia desde o início (fórmula do Loop Habit Tracker): sobe a cada vez feita e cai devagar quando falha. */
    val serie: DoubleArray by lazy {
        if (ini > h) return@lazy DoubleArray(0)
        val m = .5.pow(sqrt(if (freq == 'w') vezes / 7.0 else 1.0) / 13); var s = 0.0
        DoubleArray((h - ini + 1).toInt()) { i ->
            val d = ini + i
            if (previsto(d)) {
                var v = parte(d)
                if (freq == 'w' && v < 1 && (0L..6L).count { feito(d - it) } >= vezes) v = 1.0
                if (!(d == h && v < 1)) s = s * m + v * (1 - m)
            }
            s
        }
    }
    val forca: Double get() = serie.lastOrNull() ?: 0.0
    fun forcaEm(d: LocalDate): Double? = serie.getOrNull((d.toEpochDay() - ini).toInt())

    val sequencia: Int by lazy {
        var n = 0
        if (freq == 'w') {
            var w = domingo(h); if (naSemana(w) < vezes) w -= 7
            while (w >= domingo(ini) && naSemana(w) >= vezes) { n++; w -= 7 }
        } else {
            var d = if (feito(h)) h else h - 1
            while (d >= ini) { if (previsto(d)) { if (!feito(d)) break; n++ }; d-- }
        }
        n
    }
    val recorde: Int by lazy {
        var b = 0; var c = 0
        if (freq == 'w') { var w = domingo(ini); while (w <= h) { if (naSemana(w) >= vezes) b = maxOf(b, ++c) else if (w != domingo(h)) c = 0; w += 7 } }
        else for (d in ini..h) if (previsto(d)) { if (feito(d)) b = maxOf(b, ++c) else if (d != h) c = 0 }
        b
    }
    /** Aproveitamento dos últimos n dias, de 0 a 1. null = nada estava previsto. */
    fun constancia(n: Int = 30): Double? {
        val de = maxOf(h - (n - 1), ini); var due = 0; var ok = 0
        for (d in de..h) {
            val f = feito(d)
            if (freq == 'w') { if (f) ok++ } else if (previsto(d) && !(d == h && !f)) { due++; if (f) ok++ }
        }
        if (freq == 'w') due = maxOf(1, Math.floor(vezes * (h - de + 1) / 7.0 + .5).toInt())
        return if (due > 0) minOf(1.0, ok.toDouble() / due) else null
    }
    val repeticoes: Int get() = log.values.count { it.parte >= 1 }
    /** O último dia previsto ficou sem fazer e hoje ainda está em aberto. */
    val faltou: Boolean by lazy {
        if (freq == 'w' || !previsto(h) || feito(h)) return@lazy false
        for (i in 1L..7L) { val d = h - i; if (d < ini) break; if (previsto(d)) return@lazy !feito(d) }
        false
    }

    val frequencia: String get() {
        if (freq == 'w') return "$vezes× por semana"
        if (freq != 's') return "Todo dia"
        val d = dias.sorted()
        return when { d == listOf(1, 2, 3, 4, 5) -> "Dias úteis"; d == listOf(0, 6) -> "Fins de semana"; d.size == 7 -> "Todo dia"; else -> d.joinToString(", ") { DIAS_CURTOS.getOrElse(it) { "" } } }
    }
    /** "5 dias seguidos", "2 semanas seguidas". */
    fun emTexto(n: Int): String = "$n " + (when (freq) { 'w' -> plural(n, "semana"); 's' -> plural(n, "vez", "vezes"); else -> plural(n, "dia") }) + " " + (if (freq == 'd') "seguido" else "seguida") + if (n == 1) "" else "s"
}

/** "8", "2,5". */
fun quantia(v: Double): String = numero(v).content.replace('.', ',')

fun habitos(itens: List<JsonObject>, hoje: LocalDate): List<Habito> = itens.map { Habito(it, hoje) }

/** Registra v no dia (0 limpa). Com meta grava a quantidade; sem meta, true. Só o dia muda. */
fun registrar(o: JsonObject, d: LocalDate, v: Double, hoje: LocalDate): JsonObject {
    val h = Habito(o, hoje); val log = LinkedHashMap(o["log"].obj().orEmpty())
    if (v > 0) log[d.iso] = if (h.meta > 0) numero(v) else JsonPrimitive(true) else log.remove(d.iso)
    return o.com("log" to JsonObject(log), "ex" to null)
}
/** Desfaz um registro: devolve o que havia no dia. null = o dia mudou de novo depois disso, e não dá para voltar sem perder. */
fun desfazerRegistro(o: JsonObject, d: LocalDate, posto: JsonElement?, antes: JsonElement?): JsonObject? {
    val log = LinkedHashMap(o["log"].obj().orEmpty())
    if (!igual(log[d.iso], posto)) return null
    if (antes == null) log.remove(d.iso) else log[d.iso] = antes
    return o.com("log" to JsonObject(log))
}
/** Muda campos do formulário. Se a meta mudou, o que já estava feito continua feito. */
fun editarHabito(o: JsonObject, campos: Map<String, Any?>, hoje: LocalDate): JsonObject {
    val h = Habito(o, hoje); var novo = o.com("ex" to null, *campos.map { it.key to it.value }.toTypedArray())
    if (Habito(novo, hoje).meta != h.meta) novo = novo.com("log" to JsonObject(o["log"].obj().orEmpty().mapValues { (k, v) -> if (data(k)?.let(h::feito) == true) JsonPrimitive(true) else v }))
    return novo
}

fun diaCompleto(l: List<Habito>, hoje: LocalDate): Boolean = l.filter { !it.arquivado && it.devido(hoje) }.let { v -> v.isNotEmpty() && v.all { it.feito(hoje) } }

private val MARCOS = mapOf('w' to setOf(2, 4, 8, 12, 26, 52), 's' to setOf(5, 10, 20, 30, 50, 100), 'd' to setOf(3, 7, 14, 21, 30, 50, 66, 100, 200, 365))
/** O que há para comemorar depois de marcar hoje, ou null. */
fun marco(antes: List<Habito>, depois: List<Habito>, id: String, hoje: LocalDate): String? {
    val a = antes.find { it.id == id } ?: return null; val h = depois.find { it.id == id } ?: return null
    if (a.feito(hoje) || !h.feito(hoje)) return null
    val n = h.sequencia
    if ((h.freq != 'w' || h.naSemana(hoje) == h.vezes) && n in MARCOS.getValue(h.freq)) return "${h.emTexto(n)} de ${h.nome}."
    return if (!diaCompleto(antes, hoje) && diaCompleto(depois, hoje)) "Dia completo! Todos os hábitos de hoje feitos." else null
}

/** feitos e previstos somando os hábitos que já existiam no dia. */
fun contaDoDia(l: List<Habito>, d: LocalDate): Pair<Int, Int> {
    var due = 0; var ok = 0
    for (h in l) {
        if (d < h.inicio) continue
        val f = h.feito(d)
        if (h.freq == 'w') { if (f) { due++; ok++ } } else if (h.previsto(d)) { due++; if (f) ok++ }
    }
    return ok to due
}
/** Aproveitamento em cada dia da semana (0 = domingo) nas últimas semanas. null = sem dados. */
fun porDiaDaSemana(l: List<Habito>, hoje: LocalDate, semanas: Int = 12): List<Double?> {
    val due = IntArray(7); val ok = IntArray(7); val a = hoje.minusDays(semanas * 7L - 1)
    for (h in l) if (h.freq != 'w') {
        var d = maxOf(a, h.inicio)
        while (d <= hoje) { val f = h.feito(d); if (h.previsto(d) && !(d == hoje && !f)) { due[d.dow]++; if (f) ok[d.dow]++ }; d = d.plusDays(1) }
    }
    return due.indices.map { if (due[it] > 0) ok[it].toDouble() / due[it] else null }
}

/** Um quadradinho do mapa do ano. nivel: -1 antes do primeiro hábito, 0 nada feito, 4 tudo feito. */
class CelulaMapa(val dia: LocalDate, val nivel: Int, val feitos: Int, val previstos: Int)
/** Do domingo de 52 semanas atrás até hoje, em colunas de sete. */
fun mapaDoAno(l: List<Habito>, hoje: LocalDate): List<CelulaMapa> {
    val primeiro = l.minOfOrNull { it.inicio }?.let { minOf(it, hoje) } ?: hoje
    var d = LocalDate.ofEpochDay(domingo(hoje.toEpochDay()) - 52 * 7)
    return buildList {
        while (d <= hoje) {
            if (d < primeiro) add(CelulaMapa(d, -1, 0, 0)) else {
                val (ok, due) = contaDoDia(l, d); val r = if (due > 0) ok.toDouble() / due else 0.0
                add(CelulaMapa(d, if (ok == 0) 0 else if (r >= 1) 4 else if (r >= .67) 3 else if (r >= .34) 2 else 1, ok, due))
            }
            d = d.plusDays(1)
        }
    }
}
/** Força média por dia; só entram os hábitos que já existiam nele. */
fun forcaMedia(l: List<Habito>, hoje: LocalDate, n: Int = 90): List<Pair<LocalDate, Double>> =
    (n - 1 downTo 0).mapNotNull { k -> val d = hoje.minusDays(k.toLong()); l.mapNotNull { if (d >= it.inicio) it.forcaEm(d) else null }.takeIf { it.isNotEmpty() }?.let { d to it.average() } }

/** Ícones, modelos e palavras (assets/kobo/habitos.json, gerado por tools/android-habitos.mjs). */
class CatalogoHabitos(texto: String) {
    class Parte(val d: String, val tipo: String, val giro: List<Float>?)
    class Icone(val id: String, val nome: String, val categoria: String, val palavras: List<String>, val procura: String, val partes: List<Parte>) {
        internal val regra by lazy { Regex("\\b(" + palavras.joinToString("|") { if (it.length < 4) "$it\\b" else it } + ")") }
    }
    private val o = lerJson(texto).jsonObject
    private fun lista(k: String) = o[k].lista().orEmpty().map { it.jsonObject }
    val categorias: List<Pair<String, String>> = lista("categorias").map { it.id to it.txt("nome") }
    val icones: Map<String, Icone> = lista("icones").associate { i ->
        val cat = i.txt("cat")
        i.id to Icone(i.id, i.txt("nome"), cat, i.txt("busca").split(' '), norm("${i.txt("nome")} ${categorias.first { it.first == cat }.second} $cat ${i.txt("busca")}"),
            i["partes"].lista().orEmpty().map { it.jsonObject }.map { p -> Parte(p.txt("d"), p.txt("k"), p["r"].lista()?.map { it.jsonPrimitive.float }) })
    }
    val modelos: List<JsonObject> = lista("modelos")
    private val fracas = o["fracas"].lista().orEmpty().map { it.jsonPrimitive.content }.toSet()
    private val antigos = o["antigos"].obj().orEmpty()

    /** O ícone que combina com o nome, ou "". "Sem celular na cama" procura primeiro entre os de "sem". */
    fun automatico(nome: String): String {
        val n = norm(nome); if (n.isBlank()) return ""
        fun escolher(l: List<Icone>): String {
            var melhor = ""; var onde = Int.MAX_VALUE; var fraca = ""
            for (i in l) for (x in i.regra.findAll(n)) {
                if (x.groupValues[1] in fracas) { if (fraca.isEmpty()) fraca = i.id; continue }
                if (x.range.first < onde) { onde = x.range.first; melhor = i.id }
                break
            }
            return melhor.ifEmpty { fraca }
        }
        val (sem, com) = icones.values.partition { it.id.startsWith("sem") }
        return (if (NEGA.containsMatchIn(n)) escolher(sem) else "").ifEmpty { escolher(com) }
    }
    /** A chave guardada; "" se o hábito usa o automático. Dados antigos guardavam o símbolo no lugar da chave. */
    fun escolhido(o: JsonObject): String = o.txt("icon").let { if (it in icones) it else antigos[it]?.jsonPrimitive?.content ?: "" }
    fun de(o: JsonObject): String = escolhido(o).ifEmpty { automatico(o.txt("name")) }.ifEmpty { "estrela" }
    fun buscar(q: String): List<Icone> = norm(q).split(' ').filter { it.isNotBlank() }.let { p -> icones.values.filter { i -> p.all { it in i.procura } } }
    private companion object { val NEGA = Regex("\\b(sem|parar|menos|nao|evitar|largar|reduzir|cortar|zero)\\b") }
}
