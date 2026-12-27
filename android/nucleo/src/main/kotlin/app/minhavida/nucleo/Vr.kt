package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * VR: o segundo pote. Só comida, registrado à mão, fora do custo de vida e do teto. O ciclo vai de uma recarga até a véspera da outra.
 * Módulo "vr": o item "ajustes" guarda { valor, recarga, acumula, inicio, datas?, saldoEm? }; os outros são os registros. Tradução de motor.js; o servidor
 * faz a mesma conta em src/shared/vr.ts, e os dois passam pelos mesmos casos. recarga = 1 a 31, ou "util" (último dia útil do mês).
 * datas = { "2026-12": "2026-12-30" }: a recarga de dezembro caiu nesse dia, e a regra continua. saldoEm = quando ele conferiu o saldo.
 */
private const val AJUSTES = "ajustes"

/** valor = 0: ele ainda não disse quanto cai. recarga = o dia fixo, 1 a 31; 0 com util = último dia útil do mês; 0 sem util = ele ainda não disse. Sem um dos dois, sabeRecarga é falso. */
class AjustesVr(val valor: Double, val recarga: Int, val acumula: Boolean, val inicio: String, val util: Boolean = false, /** recargas que caíram fora da regra, pelo mês dela */ val datas: Map<String, String> = emptyMap(), val saldoEm: String = "") {
    val sabeRecarga get() = valor > 0 && (util || recarga > 0)
    /** "todo dia 5", "no último dia útil do mês" */
    fun texto(): String = if (util) "no último dia útil do mês" else if (recarga > 0) "todo dia $recarga" else ""
}
/** acerto = entrou pelo saldo do aplicativo do VR. valor negativo = o aplicativo tinha mais do que a lista. */
data class RegistroVr(val id: String, val dia: String, val desc: String, val valor: Double, val acerto: Boolean = false, val desdeDia: String = "", val origem: String = "")

fun registrosVr(vr: List<JsonObject>): List<RegistroVr> = vr.filter { it.id != AJUSTES && it.txt("dia").length == 10 && it.num("valor") != null }
    .map { RegistroVr(it.id, it.txt("dia"), it.txt("desc"), it.num("valor")!!, it.sim("acerto"), it.txt("desdeDia"), it.txt("origem")) }.sortedBy { it.dia }
fun ajustesVr(vr: List<JsonObject>, hoje: String): AjustesVr {
    val a = vr.find { it.id == AJUSTES } ?: JsonObject(emptyMap())
    return AjustesVr(a.num("valor")?.takeIf { it > 0 } ?: 0.0, a.int("recarga").takeIf { it in 1..31 } ?: 0, a["acumula"] == null || a.sim("acumula"), a.txt("inicio").ifEmpty { registrosVr(vr).firstOrNull()?.dia ?: hoje },
        a.txt("recarga") == "util", a["datas"].obj()?.let { d -> d.keys.associateWith { d.txt(it) } }.orEmpty(), a.txt("saldoEm"))
}
fun recargaEm(m: String, dia: Int): String = diaNoMes(m, dia)

/* ---------- quando recarrega. m = o mês em que a regra cai, AAAA-MM ---------- */
fun recargaDaRegra(a: AjustesVr, m: String): String = if (a.util) ultimoDiaUtil(m) else recargaEm(m, a.recarga)
// Até 15 dias antes (o de dezembro costuma sair antes do Natal) e até 8 depois: entre duas recargas há 24 dias ou mais, então as corrigidas nunca trocam de ordem.
private fun perto(a: AjustesVr, m: String, d: String) = data(d) != null && diasEntre(recargaDaRegra(a, m), d) in -15..8
/** O dia de verdade: o que ele corrigiu, ou o da regra. */
fun recargaReal(a: AjustesVr, m: String): String = a.datas[m]?.takeIf { perto(a, m, it) } ?: recargaDaRegra(a, m)
/** De qual recarga ele fala quando diz "caiu dia 30": o mês da regra, ou null se nenhuma cai perto desse dia. */
fun mesDaRecarga(a: AjustesVr, dia: String): String? = if (!a.sabeRecarga || data(dia) == null) null else listOf(-1, 0, 1).map { somaMes(dia.take(7), it) }.find { perto(a, it, dia) }
/** O mês que a recarga paga, que dá nome ao ciclo: a que cai na segunda metade do mês é do mês seguinte. A de 30/11 é o VR de dezembro. */
fun mesDoVr(a: AjustesVr, m: String): String = if (a.util || a.recarga > 15) somaMes(m, 1) else m
/** "VR de dezembro"; com o ano quando não é o de hoje. mes = Vale.mes ou CicloVr.mes. */
fun nomeDoVr(mes: String, hoje: String): String = "VR de ${MESES[mes.drop(5).toInt() - 1]}" + if (mes.take(4) != hoje.take(4)) " de ${mes.take(4)}" else ""

class CicloVr(val de: String, val ate: String, val credito: Double, val gasto: Double, val saldo: Double, /** dia em que zerou */ val fim: String?, val reg: List<RegistroVr>, /** o mês que ele paga, AAAA-MM: nomeDoVr(mes, hoje) */ val mes: String)
enum class EstadoVr { VAZIO, ACABOU, PARADO, COMECO, ACIMA, RITMO }

/** fim = em quantos dias acaba, a contar de hoje: cedo, no meio e tarde (8 em 10). chance = de chegar à recarga. */
class Vale(
    val de: String, val ate: String, val total: Int, val passados: Int, val faltam: Int, val credito: Double, /** sobra do ciclo anterior */ val veio: Double, val gasto: Double, val saldo: Double, val reg: List<RegistroVr>,
    val porDia: Double, val ritmo: Double, val fim: List<Int>?, val chance: Double, val sobra: Double, val acabou: String?, val estado: EstadoVr, /** dias desde o último registro */ val parado: Int?,
    /** comida que saiu do salário desde que o VR acabou; sem ter acabado, desde a recarga */ val fora: Double, val foraMes: Double, val vrMes: Double, val ciclos: List<CicloVr>,
    /** o mês que este ciclo paga, que pode não ser o de hoje: nomeDoVr(mes, hoje) */ val mes: String, /** ele ainda não disse o saldo do aplicativo: peça antes de mostrar os números */ val pedirSaldo: Boolean,
)

/** Como está o VR; null enquanto ele não disser o dia da recarga (a tela pergunta e mostra só a lista). gastos = Mesa.gastos. */
fun vale(vr: List<JsonObject>, gastos: List<Gasto>, hoje: String, n: Int = 600, semente: Int = 11): Vale? {
    val a = ajustesVr(vr, hoje); if (!a.sabeRecarga) return null
    val reg = registrosVr(vr); val m = hoje.take(7); var atual = somaMes(m, 1); while (recargaReal(a, atual) > hoje) atual = somaMes(atual, -1); val ate = recargaReal(a, somaMes(atual, 1)) // a do dia 1º pode ter caído em 31
    // a cada recarga: a sobra que veio + o valor do mês. Saldo abaixo de zero não passa adiante: a comida já saiu do salário
    val inicios = ArrayDeque<Pair<String, String>>(); var q0 = atual; while (inicios.size < 24) { val i0 = recargaReal(a, q0); inicios.addFirst(mesDoVr(a, q0) to i0); if (i0 <= a.inicio) break; q0 = somaMes(q0, -1) }
    var vem = 0.0
    val ciclos = inicios.mapIndexed { i, (mes, d) ->
        val t = inicios.getOrNull(i + 1)?.second ?: ate; val credito = cent(a.valor + if (a.acumula) vem else 0.0); val r = reg.filter { it.dia >= d && it.dia < t }; val gasto = cent(r.sumOf { it.valor }); val saldo = cent(credito - gasto); vem = max(0.0, saldo)
        var s = credito; CicloVr(d, t, credito, gasto, saldo, r.firstOrNull { s = cent(s - it.valor); s <= .005 }?.dia, r, mes)
    }
    val c = ciclos.last(); val porDia = HashMap<String, Double>(); for (x in reg) porDia.merge(x.dia, x.valor, Double::plus)
    // o que entrou por acerto de saldo se espalha pelos dias sem registro que ele cobre
    for (x in reg) if (x.acerto && x.desdeDia.isNotEmpty() && x.valor > 0) { val k = max(1, diasEntre(x.desdeDia, x.dia)); porDia.merge(x.dia, -x.valor, Double::plus); for (i in 0 until k) porDia.merge(somaDias(x.dia, -i), x.valor / k, Double::plus) }
    // os últimos 21 dias em que havia saldo. Dia zerado conta; 4 dias seguidos ou mais sem registro são falta de dado e ficam fora
    val bolsa = ArrayList<Double>(); fun tem(d: String) = (porDia[d] ?: 0.0) != 0.0
    for (q in ciclos.asReversed()) {
        var d = q.fim ?: if (q === c) (if (tem(hoje)) hoje else somaDias(hoje, -1)) else somaDias(q.ate, -1); var nada = 0
        while (d >= q.de && d >= a.inicio && bolsa.size < 21) { if (tem(d)) { if (nada < 4) repeat(nada) { bolsa += 0.0 }; nada = 0; bolsa += porDia.getValue(d) } else nada++; d = somaDias(d, -1) }
        if (nada in 1..3) repeat(nada) { bolsa += 0.0 }
    }
    while (bolsa.size > 21) bolsa.removeAt(bolsa.size - 1)
    val faltam = max(1, diasEntre(hoje, ate)); val ritmo = if (bolsa.isEmpty()) 0.0 else bolsa.sum() / bolsa.size; val saldo = c.saldo; val parado = reg.lastOrNull()?.let { diasEntre(it.dia, hoje) }
    var fim: List<Int>? = null; var chance = 1.0; var sobra = saldo
    if (saldo > 0 && ritmo > 0) {
        val r = Sorteio(semente); val f = DoubleArray(n); val so = ArrayList<Double>()
        for (i in 0 until n) { var s = saldo; var d = 0; while (d < 120) { s -= bolsa[floor(r.proximo() * bolsa.size).toInt()]; d++; if (s <= 0) break; if (d == faltam) so += s }; f[i] = d.toDouble(); if (d <= faltam && s <= 0) so += 0.0 }
        f.sort(); fim = listOf(.1, .5, .9).map { Math.round(quantil(f, it)).toInt() }; chance = f.count { it >= faltam } / n.toDouble(); sobra = quantil(so.sorted().toDoubleArray(), .5)
    }
    val comida = gastos.filter { it.nat == Natureza.VARIA && ehComida(it.cat) }; val desde = c.fim ?: c.de; val passados = diasEntre(c.de, hoje)
    val estado = when { reg.isEmpty() -> EstadoVr.VAZIO; saldo <= .005 -> EstadoVr.ACABOU; parado!! >= 4 -> EstadoVr.PARADO; passados <= 2 -> EstadoVr.COMECO; chance < .5 -> EstadoVr.ACIMA; else -> EstadoVr.RITMO }
    return Vale(c.de, ate, diasEntre(c.de, ate), passados, faltam, c.credito, cent(c.credito - a.valor), c.gasto, saldo, c.reg, max(0.0, saldo) / faltam, ritmo, fim, chance, sobra, c.fim, estado, parado,
        cent(comida.filter { it.dia >= desde }.sumOf { it.valor }), cent(comida.filter { it.dia.take(7) == m }.sumOf { it.valor }), cent(reg.filter { it.dia.take(7) == m }.sumOf { it.valor }), ciclos, c.mes,
        a.saldoEm.isEmpty() && ciclos[0].de < a.inicio && reg.none { it.acerto }) // começou a registrar no meio de um ciclo: a conta supõe que ele começou cheio
}

/* ---------- o que ele faz ---------- */
fun registroVr(id: String, valor: Double, dia: String, desc: String = ""): JsonObject = objeto("id" to id, "dia" to dia, "desc" to desc.ifBlank { "Comida" }, "valor" to cent(valor), "origem" to "app")
/** Valor da recarga, dia (1 a 31, ou ultimoDiaUtil = true) e se a sobra acumula. O primeiro dia guardado é o da primeira vez: antes dele não há registro para contar. */
fun ajustarVr(vr: List<JsonObject>, hoje: String, valor: Double? = null, recarga: Int? = null, acumula: Boolean? = null, ultimoDiaUtil: Boolean = false): List<JsonObject> {
    val a = vr.find { it.id == AJUSTES } ?: objeto("id" to AJUSTES, "acumula" to true, "inicio" to (registrosVr(vr).firstOrNull()?.dia ?: hoje))
    val b = a.com(*listOfNotNull(valor?.let { "valor" to it }, if (ultimoDiaUtil) "recarga" to "util" else recarga?.let { "recarga" to it }, acumula?.let { "acumula" to it }).toTypedArray())
    return if (vr.any { it.id == AJUSTES }) vr.map { if (it.id == AJUSTES) b else it } else vr + b
}
/** "Este mês caiu dia 30": muda uma recarga só, a mais perto desse dia; o dia da própria regra tira a correção. null = nenhuma recarga cai perto. */
fun corrigirRecarga(vr: List<JsonObject>, dia: String, hoje: String): List<JsonObject>? {
    val a = ajustesVr(vr, hoje); val m = mesDaRecarga(a, dia) ?: return null
    return vr.map { x -> if (x.id != AJUSTES) x else x.com("datas" to (x["datas"].obj() ?: JsonObject(emptyMap())).com(m to dia.takeIf { it != recargaDaRegra(a, m) }).takeIf { it.isNotEmpty() }) }
}
/** Ele digita o saldo do aplicativo e a lista fica certa: a diferença entra (acertoVr) e o app não pergunta mais. */
fun acertarVr(vr: List<JsonObject>, id: String, v: Vale, saldoDoApp: Double, hoje: String): List<JsonObject> = vr.map { if (it.id == AJUSTES) it.com("saldoEm" to hoje) else it } + listOfNotNull(acertoVr(id, v, saldoDoApp, hoje))
/** Ele digita o saldo do aplicativo do VR: a diferença entra como "Não registrado", espalhada pelos dias sem registro. null quando já batia. */
fun acertoVr(id: String, v: Vale, saldoDoApp: Double, hoje: String): JsonObject? {
    val d = cent(v.saldo - saldoDoApp); if (abs(d) < .01) return null
    val ultimo = v.reg.lastOrNull()?.dia ?: v.de
    return objeto("id" to id, "dia" to hoje, "desc" to if (d > 0) "Não registrado" else "Ajuste a favor", "valor" to d, "acerto" to true, "desdeDia" to if (ultimo < hoje) ultimo else somaDias(hoje, -1), "origem" to "app")
}
private val SO_LETRA = Regex("[^a-z ]"); private fun nome1(s: String) = norm(s).replace(SO_LETRA, "").split(' ')[0]
/** A comida que o banco já trouxe com o mesmo dia e valor, para oferecer "Tirar do VR". Valor redondo coincide à toa: aí o nome também tem de bater. */
fun jaNoBanco(gastos: List<Gasto>, valor: Double, dia: String, desc: String): Gasto? = gastos.firstOrNull { it.doBanco && it.nat == Natureza.VARIA && ehComida(it.cat) && it.dia == dia && abs(it.valor - valor) < .005 && (valor % 1 > .001 || desc == "Comida" || nome1(it.desc) == nome1(desc)) }
/** Os dois gastos que ele mais repete, para registrar com um toque. */
fun rapidosVr(vr: List<JsonObject>): List<RegistroVr> = registrosVr(vr).asReversed().filter { !it.acerto && it.desc !in setOf("Mercado", "Entrega", "Comida") }.groupBy { it.desc }.values.sortedByDescending { it.size }.take(2).map { it.first() }
/** O degrau de cada dia do ciclo, do crédito ao saldo: (dia do ciclo, saldo depois dele). */
fun degrausVr(v: Vale): List<Pair<Int, Double>> { var s = v.credito; return v.reg.groupBy { it.dia }.toSortedMap().map { (d, l) -> s = cent(s - l.sumOf { it.valor }); diasEntre(v.de, d) to s } }
