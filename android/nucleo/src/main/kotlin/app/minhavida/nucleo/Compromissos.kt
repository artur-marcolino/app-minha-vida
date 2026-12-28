package app.minhavida.nucleo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.max
import kotlin.math.min

/*
 * O compromisso, venha do app ou do Google, numa forma só (a que o servidor devolve em /api/agenda/eventos):
 * { id, agenda, titulo, nota, local, link, video, dia, hora, fim, diaFim, serie?, original?, repete?, avisos?, organizo, organizador?, convidados }.
 * hora "" = dia inteiro. diaFim = último dia. "campos" é um pedaço disso: só o que muda; dia, hora, fim e diaFim vão sempre juntos.
 */
const val AGENDA_APP = "app"
internal fun JsonElement?.txtOuVazio(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.inteiros(k: String): List<Int>? = this[k].lista()?.mapNotNull { it.txtOuVazio().toIntOrNull() }

/* ---------- só no app: módulo events ---------- */
/** Os nomes de sempre do módulo (title, date, time, note) e os que o app novo soma. A 1.7.0 e a web mostram a primeira vez e guardam o resto. */
private val NO_APP = mapOf("titulo" to "title", "nota" to "note", "dia" to "date", "hora" to "time", "fim" to "fim", "diaFim" to "diaFim", "local" to "local", "avisos" to "avisos", "repete" to "repete")
private fun paraApp(campos: JsonObject): Array<Pair<String, Any?>> = NO_APP.mapNotNull { (de, para) -> if (de !in campos) null else para to campos[de].let { v ->
    if (v.txtOuVazio().isEmpty() && v !is JsonObject && v !is JsonArray) (if (para in setOf("title", "date", "time", "note")) "" else null) else if (de == "diaFim" && v.txtOuVazio() == campos.txt("dia")) null else v } }.toTypedArray()

/** Cada vez que os compromissos do app acontecem entre de e ate (dias, os dois incluídos). */
fun compromissosDoApp(events: List<JsonObject>, de: String, ate: String): List<JsonObject> = events.filter { it.txt("date").length == 10 }.flatMap { e ->
    val d0 = e.txt("date"); val dura = e.txt("diaFim").takeIf { it > d0 }?.let { diasEntre(d0, it) } ?: 0; val r = Repeticao.de(e["repete"].obj()); val exc = e["exc"].obj().orEmpty()
    fun um(x: JsonObject, dia: String, original: String): JsonObject {
        val h = x.txt("time"); val f = if (h.isEmpty()) "" else x.txt("fim").takeIf { it > h || x.txt("diaFim") > dia } ?: AgendaRegras.umaHoraDepois(h) // a 1.7.0 muda a hora sem saber do fim
        return objeto("id" to if (original.isEmpty()) e.id else "${e.id}@$original", "agenda" to AGENDA_APP, "titulo" to x.txt("title"), "nota" to x.txt("note"), "local" to x.txt("local"), "dia" to dia, "hora" to h, "fim" to f,
            "diaFim" to (x.txt("diaFim").takeIf { it > dia } ?: dia), "organizo" to true, "avisos" to (x["avisos"].lista() ?: JsonArray(emptyList())), "serie" to original.ifEmpty { null }?.let { e.id }, "original" to original.ifEmpty { null }, "repete" to r?.json())
    }
    if (r == null) return@flatMap if (d0 <= ate && max(d0, e.txt("diaFim")) >= de) listOf(um(e, d0, "")) else emptyList()
    buildList {
        var d = max(d0, somaDias(de, -dura)); while (d <= ate) { if (d !in exc && r.cai(d, d0)) add(um(if (dura > 0) e.com("diaFim" to somaDias(d, dura)) else e, d, d)); d = somaDias(d, 1) }
        for ((o, v) in exc) { val x = v.obj() ?: continue; if (x.sim("fora") || !r.cai(o, d0)) continue; val dia = x.txt("date").ifEmpty { o }
            val j = JsonObject((if (dura > 0) e.com("diaFim" to somaDias(o, dura)) else e) + x); if (dia <= ate && max(dia, j.txt("diaFim")) >= de) add(um(j, dia, o)) }
    }
}
private fun max(a: String, b: String) = if (a > b) a else b

enum class Alcance(val cod: String) { ESTE("este"), SEGUINTES("seguintes"), TODOS("todos") }

fun criarNoApp(events: List<JsonObject>, id: String, campos: JsonObject): List<JsonObject> = events + objeto("id" to id, "title" to "", "date" to "", "time" to "", "note" to "").com(*paraApp(campos))
/** novo = id da série que nasce com "este e os próximos". */
fun mudarNoApp(events: List<JsonObject>, e: Evento, campos: JsonObject, alcance: Alcance, novo: String): List<JsonObject> {
    val id = e.serie.ifEmpty { e.id }; val x = events.find { it.id == id } ?: return events; fun troca(y: JsonObject, mais: List<JsonObject> = emptyList()) = events.map { if (it.id == id) y else it } + mais
    val r = Repeticao.de(x["repete"].obj()); if (r == null || e.original.isEmpty()) return troca(x.com(*paraApp(campos), "ex" to null))
    val o = e.original; val ini = x.txt("date"); val exc = x["exc"].obj() ?: JsonObject(emptyMap())
    if (alcance == Alcance.ESTE) return troca(x.com("exc" to exc.com(o to JsonObject((exc[o].obj() ?: JsonObject(emptyMap())) + paraApp(campos).associate { (k, v) -> k to elemento(v) }))))
    val dia = campos.txt("dia"); val l = levar(o, dia.ifEmpty { o }, r, ini); val todos = alcance == Alcance.TODOS || o <= ini
    fun nova(base: JsonObject, comeca: String): JsonObject {
        val c = LinkedHashMap(campos); if (dia.isNotEmpty()) { c["dia"] = JsonPrimitive(comeca); c["diaFim"] = JsonPrimitive(somaDias(comeca, diasEntre(dia, campos.txt("diaFim").ifEmpty { dia }))) }
        val y = base.com(*paraApp(JsonObject(c))); return if ("repete" in campos) (if (Repeticao.de(campos["repete"].obj()) == null) y.com("repete" to null, "exc" to null) else y) else y.com("repete" to l.repete.json())
    }
    // dia que ele tinha tirado continua tirado, no lugar novo; o que mudou agora vale também para o dia que tinha mudança própria
    val mudou = paraApp(campos).map { it.first }.toSet()
    fun excecoes(fica: (String) -> Boolean) = JsonObject(exc.filterKeys(fica).mapNotNull { (k, v) -> JsonObject(v.obj().orEmpty() - mudou).takeIf { it.isNotEmpty() }?.let { l.dia(k) to it } }.toMap()).takeIf { it.isNotEmpty() }
    if (todos) return troca(nova(x.com("exc" to excecoes { true }), l.dia(ini)))
    val velha = x.com("repete" to r.copy(ate = somaDias(o, -1), vezes = 0).json(), "exc" to JsonObject(exc.filterKeys { it < o }).takeIf { it.isNotEmpty() })
    val dura = x.txt("diaFim").takeIf { it > ini }?.let { diasEntre(ini, it) } ?: 0
    // "segunda, terça" com a segunda indo para quarta: a terça vem antes e não pode sumir
    val comeca = if (dia.isEmpty()) o else if (r.f != "semana" || "repete" in campos) dia else (0 until 7 * r.cada).map { somaDias(o, it) }.filter { it == o || (r.cai(it, ini) && exc[it].obj()?.sim("fora") != true) }.minOf { l.dia(it) }
    return troca(velha, listOf(nova(x.com("id" to novo, "date" to o, "diaFim" to if (dura > 0) somaDias(o, dura) else null, "exc" to excecoes { it > o }), comeca)))
}
fun apagarNoApp(events: List<JsonObject>, e: Evento, alcance: Alcance): List<JsonObject> {
    val id = e.serie.ifEmpty { e.id }; val x = events.find { it.id == id } ?: return events; val r = Repeticao.de(x["repete"].obj())
    if (r == null || e.original.isEmpty() || alcance == Alcance.TODOS || (alcance == Alcance.SEGUINTES && e.original <= x.txt("date"))) return events.filter { it.id != id }
    return events.map { if (it.id != id) it else if (alcance == Alcance.ESTE) x.com("exc" to (x["exc"].obj() ?: JsonObject(emptyMap())).com(e.original to objeto("fora" to 1))) else x.com("repete" to r.copy(ate = somaDias(e.original, -1), vezes = 0).json()) }
}
/** Numa exceção, vazio tem de ficar escrito: "sem local neste dia" é diferente de "igual à série". */
private fun elemento(v: Any?): JsonElement = objeto("v" to (v ?: ""))["v"]!!

/* ---------- para a tela ---------- */
/** Um Evento por dia: o de vários dias aparece em cada um ("dia 2 de 3"). O que só atravessa a meia-noite fica no dia em que começa. */
fun eventos(compromissos: List<JsonObject>): List<Evento> = compromissos.flatMap { c ->
    val ini = c.txt("dia"); if (ini.length != 10) return@flatMap emptyList(); val ult = c.txt("diaFim").takeIf { it > ini } ?: ini; val h = c.txt("hora"); val r = Repeticao.de(c["repete"].obj()); val app = c.txt("agenda") == AGENDA_APP
    val e = Evento(c.id, c.txt("titulo").ifEmpty { "Sem título" }, ini, h, c.txt("fim"), if (app) c.txt("nota") else semHtml(c.txt("nota")), !app, if (app) "" else c.id, c.txt("local"), c.txt("link").takeIf { it.startsWith("https://") }.orEmpty(), c.txt("video").takeIf { it.startsWith("https://") }.orEmpty(),
        c["organizo"] == null || c.sim("organizo"), c.int("convidados"), r != null, ini, ult, c.txt("agenda"), c.txt("serie"), c.txt("original"), r, c.inteiros("avisos"), c.txt("organizador"), c.sim("pendente"))
    val dias = diasEntre(ini, ult); if (dias == 0 || (h.isNotEmpty() && dias == 1 && e.fim <= h)) listOf(e.copy(diaFim = if (dias == 0) ini else ult)) else (0..min(dias, 370)).map { e.copy(dia = somaDias(ini, it)) }
}
/** Os campos de um compromisso como estão: para guardar antes de mudar e poder desfazer. */
fun camposDe(e: Evento): JsonObject = objeto("titulo" to e.titulo, "nota" to e.nota, "local" to e.local, "dia" to e.diaInicio, "hora" to e.hora, "fim" to e.fim, "diaFim" to e.diaFim).let { JsonObject(it + ("avisos" to (e.avisos?.let { l -> JsonArray(l.map(::JsonPrimitive)) } ?: kotlinx.serialization.json.JsonNull))) }

/** Quem divide a largura quando os horários se cruzam: coluna, de quantas, e quantas ocupa. */
class LadoALado(val coluna: Int, val de: Int, val largura: Int)
private fun min(h: String) = h.substring(0, 2).toInt() * 60 + h.substring(3, 5).toInt()
private fun Evento.fimMin() = if (fim.isEmpty() || diaFim > diaInicio) (if (diaFim > diaInicio) 1439 else min(AgendaRegras.umaHoraDepois(hora))) else min(fim)
/** Só os que têm hora, de um dia. Chave = Evento.id. */
fun ladoALado(dia: List<Evento>): Map<String, LadoALado> {
    class G(val e: Evento, val a: Int, val b: Int, var c: Int = 0); val r = LinkedHashMap<String, LadoALado>(); val grupo = ArrayList<G>(); var fim = -1
    fun fecha() { val n = (grupo.maxOfOrNull { it.c } ?: 0) + 1; for (g in grupo) { var v = 1; while (g.c + v < n && grupo.none { it.c == g.c + v && it.a < g.b && it.b > g.a }) v++; r[g.e.id] = LadoALado(g.c, n, v) }; grupo.clear() }
    for (g in dia.filter { it.hora.isNotEmpty() }.map { G(it, min(it.hora), max(it.fimMin(), min(it.hora) + 25)) }.sortedWith(compareBy({ it.a }, { -it.b }))) {
        if (g.a >= fim) { fecha(); fim = -1 }; while (grupo.any { it.c == g.c && it.b > g.a }) g.c++; grupo += g; fim = max(fim, g.b) }
    fecha(); return r
}
fun cruzam(dia: List<Evento>, e: Evento): List<Evento> = if (e.hora.isEmpty()) emptyList() else dia.filter { it.id != e.id && it.hora.isNotEmpty() && min(it.hora) < e.fimMin() && it.fimMin() > min(e.hora) }
/** antes = o compromisso que vem depois do tempo livre. Minutos do dia. */
data class Livre(val de: Int, val ate: Int, val antes: String) { val minutos get() = ate - de }
/** Tempo livre entre dois compromissos, de 45 minutos para cima, a partir de agora. */
fun temposLivres(dia: List<Evento>, d: String, hoje: String, agora: String, minimo: Int = 45): List<Livre> {
    val out = ArrayList<Livre>(); var fim = -1; for (e in dia.filter { it.hora.isNotEmpty() && it.diaFim == it.diaInicio }.sortedBy { it.hora }) { if (fim >= 0 && min(e.hora) - fim >= minimo) out += Livre(fim, min(e.hora), e.id); fim = max(fim, e.fimMin()) }
    val m = if (d == hoje) min(agora) else if (d < hoje) 9999 else 0; return out.map { it.copy(de = max(it.de, m)) }.filter { it.ate - it.de >= minimo }
}
/** Qual dos tons calmos do app fica mais perto da cor do Google: pelo matiz, e a cor sem matiz vai para o último. cores em "#rrggbb". */
fun tomMaisProximo(cor: String, tons: List<String>): Int {
    fun hs(c: String): Pair<Double, Double>? { val n = c.removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16) ?: return null; val r = (n shr 16 and 255) / 255.0; val g = (n shr 8 and 255) / 255.0; val b = (n and 255) / 255.0; val mx = maxOf(r, g, b); val mn = minOf(r, g, b); val d = mx - mn
        if (d == 0.0) return 0.0 to 0.0; val h = when (mx) { r -> ((g - b) / d + 6) % 6; g -> (b - r) / d + 2; else -> (r - g) / d + 4 } * 60; return h to d / mx }
    val a = hs(cor) ?: return 0; if (a.second < .12) return tons.lastIndex; return tons.indices.minBy { i -> val t = hs(tons[i]); if (t == null) 999.0 else kotlin.math.abs(a.first - t.first).let { min(it, 360 - it) } }
}
private fun min(a: Double, b: Double) = if (a < b) a else b

/* ---------- lembretes: módulo próprio, sem as tarefas ---------- */
/** Item de "lembretes": { id, title, date, time?, done?, criado }. done = quando foi feito, em ms; ausente = aberto. */
fun novoLembrete(id: String, titulo: String, dia: String, hora: String = "", agora: Long): JsonObject = objeto("id" to id, "title" to titulo, "date" to dia, "time" to hora.ifEmpty { null }, "criado" to agora)
fun marcarLembrete(l: JsonObject, feito: Boolean, agora: Long): JsonObject = l.com("done" to if (feito) agora else null)
/** Os do dia; hoje também mostra os que ficaram para trás sem fazer, primeiro. */
fun lembretesDoDia(lembretes: List<JsonObject>, d: String, hoje: String): List<JsonObject> =
    lembretes.filter { it.txt("date") == d || (d == hoje && it.txt("date") < d && it["done"] == null) }.sortedWith(compareBy({ it.txt("date") >= d }, { it.txt("time") }))
