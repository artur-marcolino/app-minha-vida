package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/** Um pedido de aprovação aberto por um agente. */
data class PedidoDeOk(val id: String, val comando: String, val motivo: String)

/** Um agente como o servidor manda em /api/hermes/agentes. completo = veio da ficha dele, com pedido e lista de tarefas. */
data class Agente(
    val id: String, val titulo: String, val estado: String, val criado: Long, val inicio: Long, val fim: Long, val ultima: Long, val resultado: String,
    val conversaId: String, val conversa: String, val modelo: String, val esforco: String, val modo: String, val etapa: BlocoConversa.Etapa?,
    val run: String, val pedidos: List<PedidoDeOk>, val pedido: String = "", val tarefas: List<ItemDaConversa> = emptyList(), val completo: Boolean = false,
    /** Por que ele não anda agora, nas palavras do servidor: a fila, ou a vez do programa pesado. Vazio = nada o segura (ou servidor antigo). */
    val espera: String = "",
    /** O robô dele, gravado ao nascer (Robo.kt). */
    val cor: String = "", val oficio: String = "",
    /** Na fila: por que ainda não começou, em poucas palavras. segura: acabou de entrar pelo Quadro, e ainda dá para desfazer. */
    val motivo: String = "", val segura: Boolean = false,
    /** Quando saiu do quadro; 0 = está nele. */
    val fora: Long = 0, val pesado: Boolean = false, val ajudantes: List<Ajudante> = emptyList(),
) {
    val rodando get() = estado == "rodando"
    val vivo get() = rodando || estado == "fila"
    /** Os pedidos já respondidos daqui saem na hora, sem esperar o servidor. */
    fun pedidoAberto(respondidos: Set<String> = emptySet()): PedidoDeOk? = if (rodando) pedidos.firstOrNull { it.id !in respondidos } else null
}

fun etapaDoAgente(o: JsonObject?): BlocoConversa.Etapa? = o?.takeIf { it.txt("tool").isNotEmpty() }?.let { BlocoConversa.Etapa("", it.txt("tool"), it.txt("previa"), it.txt("comando"), fim = it.longo("fim"), erro = it.sim("erro")) }
fun pedidosDeOk(o: JsonObject): List<PedidoDeOk> = o["pedidos"].lista().orEmpty().mapNotNull { it.obj() }.map { PedidoDeOk(it.id, it.txt("comando"), it.txt("motivo")) }.filter { it.id.isNotEmpty() }
fun agenteDe(o: JsonObject, completo: Boolean = false): Agente = o["conversa"].obj().let { c ->
    Agente(o.id, o.txt("titulo"), o.txt("estado"), o.longo("criado"), o.longo("inicio"), o.longo("fim"), o.longo("ultima"), o.txt("resultado"), c?.txt("id").orEmpty(), c?.txt("titulo").orEmpty(),
        o.txt("modelo"), o.txt("esforco"), o.txt("modo"), etapaDoAgente(o["etapa"].obj()), o.txt("run"), pedidosDeOk(o), o.txt("pedido"),
        o["tarefas"].lista().orEmpty().mapNotNull { it.obj() }.map { ItemDaConversa(it.txt("texto"), it.txt("estado")) }, completo, o.txt("espera"),
        o.txt("cor").ifEmpty { Robo.corDoId(o.id) }, o.txt("oficio").ifEmpty { Robo.oficioDe(o.txt("titulo"), o.txt("pedido")) }, o.txt("motivo"), o.sim("segura"), o.longo("fora"), o.txt("peso") == "pesado", ajudantesDe(o))
}

/* ---------- a lista ---------- */
data class GruposDeAgentes(val precisa: List<Agente>, val trabalhando: List<Agente>, val terminados: List<Agente>) { val vazio get() = precisa.isEmpty() && trabalhando.isEmpty() && terminados.isEmpty() }
/** Quem espera há mais tempo vem primeiro; quem está na fila, depois dos que trabalham; o terminado mais novo, no alto. */
fun agruparAgentes(l: List<Agente>, respondidos: Set<String> = emptySet()): GruposDeAgentes {
    val (precisa, resto) = l.partition { it.pedidoAberto(respondidos) != null }
    return GruposDeAgentes(precisa.sortedBy { it.ultima }, resto.filter { it.vivo }.sortedWith(compareBy({ !it.rodando }, { if (it.rodando) it.inicio else it.criado })), resto.filter { !it.vivo }.sortedByDescending { it.fim })
}

/* ---------- frases ---------- */
/** "agora", "12 min", "2 h 05" */
fun tempoCorrido(ms: Long): String { val m = maxOf(0, ms) / 60_000; return if (m < 1) "agora" else if (m < 60) "$m min" else "${m / 60} h" + if (m % 60 != 0L) " %02d".format(m % 60) else "" }
/** "há 8 s", "há 3 min", "há 2 h" */
fun haQuanto(ms: Long): String { val s = maxOf(0, ms) / 1000; return when { s < 1 -> "agora"; s < 60 -> "há $s s"; s < 3600 -> "há ${s / 60} min"; s < 86400 -> "há ${s / 3600} h"; else -> "há ${s / 86400} ${plural((s / 86400).toInt(), "dia")}" } }
/** À direita de quem terminou: "14:20", "ontem", "sáb", "03/12". */
fun quandoTerminou(ms: Long, hoje: LocalDate): String {
    if (ms <= 0) return ""
    val d = diaDe(ms); val n = -diasAte(d, hoje)
    return when { n <= 0 -> horaDe(ms); n == 1 -> "ontem"; n <= 6 -> SEMANA[d.dow].take(3); else -> "%02d/%02d".format(d.dayOfMonth, d.monthValue) }
}
/** Na barra da janela: "TRABALHANDO 12 MIN", "PRONTO · 3 MIN". */
fun estadoDoAgente(estado: String, inicio: Long, fim: Long, esperando: Boolean, agora: Long): String {
    fun gasto(ate: Long) = if (inicio > 0 && ate - inicio >= 60_000) tempoCorrido(ate - inicio) else ""
    return (when {
        esperando -> "esperando você"
        estado == "fila" -> "na fila"
        estado == "rodando" -> "trabalhando " + gasto(agora)
        estado == "pronto" -> "pronto" + gasto(fim).let { if (it.isEmpty()) "" else " · $it" }
        estado == "falhou" -> "falhou"
        estado == "parado" -> "parado"
        else -> ""
    }).trim().uppercase(PT)
}

private val MARCAS = Regex("[*_`#>|]+"); private val ITEM = Regex("^\\s*(?:[-+]|\\d+[.)])\\s+")
/** A primeira linha do resultado, sem marcação, para caber numa linha de lista. */
fun primeiraFrase(t: String): String = semMarcadores(t).lineSequence().map { it.replace(ITEM, "").replace(MARCAS, "").trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
/** "O site" vira "o site"; "PDF" e "R$" ficam como estão. */
private fun minuscula(t: String) = if (t.length > 1 && t[0].isUpperCase() && (t[1].isLowerCase() || t[1] == ' ')) t[0].lowercase(PT) + t.substring(1) else t
private val INFINITIVO = Regex("^\\p{Lu}\\p{Ll}*(?:ar|er|ir)\\b")

/** O que ele quer fazer, depois do nome dele: "quer publicar", "pede o seu OK: dangerous command". */
fun querFazer(p: PedidoDeOk): String { val m = p.motivo.trim().trimEnd('.'); return if (m.isEmpty()) "quer rodar um comando" else if (INFINITIVO.containsMatchIn(m)) "quer " + minuscula(m) else "pede o seu OK: $m" }
/** Numa linha só, com o começo do comando: ninguém aprova sem ver o quê. */
fun pedidoNaLista(p: PedidoDeOk): String = querFazer(p).replaceFirstChar { it.uppercase() } + (primeiraLinha(p.comando).let { if (it.isEmpty()) "." else ": $it" })
private fun primeiraLinha(t: String) = t.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty().take(200)

/** O que ele faz agora. */
fun agoraDoAgente(a: Agente): String = when { a.espera.isNotEmpty() -> a.espera.replaceFirstChar { it.uppercase() }; a.estado == "fila" -> "Espera uma vaga"; a.etapa != null -> frase(a.etapa); else -> "Começando" }
/** A segunda linha dele na lista. */
fun linhaDoAgente(a: Agente): String = when (a.estado) {
    "fila", "rodando" -> agoraDoAgente(a)
    "pronto" -> "Pronto"
    "falhou" -> primeiraFrase(a.resultado).let { if (it.isEmpty()) "Falhou" else "Falhou: " + minuscula(it) }
    "parado" -> "Parado por você"
    else -> ""
}

private val ESFORCOS = mapOf("none" to "sem raciocínio", "minimal" to "raciocínio mínimo", "low" to "raciocínio baixo", "medium" to "raciocínio médio", "high" to "raciocínio alto", "xhigh" to "raciocínio muito alto", "max" to "raciocínio máximo")
/** "Opus 5.6, raciocínio alto" */
fun modeloDoAgente(a: Agente): String = listOf(a.modelo.removePrefix("Claude "), ESFORCOS[a.esforco].orEmpty()).filter { it.isNotEmpty() }.joinToString(", ")
