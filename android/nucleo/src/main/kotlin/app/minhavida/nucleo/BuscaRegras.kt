package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/** Busca em tudo (src/client/app/comandos.js), sem tela. O índice é montado uma vez e cada letra só filtra. */
object BuscaRegras {
    enum class Tipo(val titulo: String) { TAREFA("Tarefas"), COMPROMISSO("Agenda"), NOTA("Notas"), LANCAMENTO("Lançamentos"), CONTA("Contas fixas"), HABITO("Hábitos"), BARALHO("Estudos") }

    /** arg é o que a área recebe para abrir o item. chave = texto normalizado onde se procura. */
    class Achado(val tipo: Tipo, val titulo: String, val detalhe: String, val arg: String, internal val nome: String, internal val chave: String)

    class Fontes(
        val tarefas: List<JsonObject> = emptyList(), val eventos: List<Evento> = emptyList(), val notas: List<JsonObject> = emptyList(), val grupos: List<JsonObject> = emptyList(),
        val lancamentos: List<JsonObject> = emptyList(), val contas: List<JsonObject> = emptyList(), val habitos: List<JsonObject> = emptyList(),
        val baralhos: List<JsonObject> = emptyList(), val cards: List<JsonObject> = emptyList(),
    )

    /** Tudo o que se acha, já na ordem de mostrar: o que está por vir ou é mais recente primeiro. */
    fun indice(f: Fontes, hoje: LocalDate, ocultarValores: Boolean = false): List<Achado> = buildList {
        fun por(t: Tipo, titulo: String, detalhe: String, arg: String, resto: String = "") { val n = norm(titulo); add(Achado(t, titulo, detalhe, arg, n, if (resto.isEmpty()) n else n + " " + norm(resto))) }
        fun dia(s: String) = data(s)?.let { relativa(it, hoje) + if (it.year != hoje.year) " ${it.year}" else "" } ?: ""
        fun junto(vararg s: String) = s.filter { it.isNotEmpty() }.joinToString(" · ")
        fun valor(o: JsonObject) = if (ocultarValores) "" else reais(o.num("amount") ?: 0.0)
        val h = hoje.iso

        f.tarefas.sortedWith(compareBy({ it.sim("done") }, { it.txt("due").ifEmpty { "9999" } }))
            .forEach { por(Tipo.TAREFA, it.txt("title"), if (it.sim("done")) "concluída" else dia(it.txt("due")), it.id) }
        val (vem, foi) = f.eventos.partition { it.dia >= h }; val vistos = HashSet<String>()
        (vem.sortedWith(compareBy({ it.dia }, { it.hora })) + foi.sortedByDescending { it.dia + it.hora })
            .forEach { if (it.gid.isEmpty() || vistos.add(it.gid)) por(Tipo.COMPROMISSO, it.titulo, junto(dia(it.dia), it.hora), "evento:" + it.id) }
        val grupo = f.grupos.associate { it.id to it.txt("name") }
        f.notas.sortedByDescending { it.longo("updated") }.forEach { por(Tipo.NOTA, it.txt("title").ifEmpty { "Sem título" }, grupo[it.txt("grp")] ?: "", "nota:" + it.id, it.txt("body")) }
        f.lancamentos.sortedByDescending { it.txt("date") }.forEach { por(Tipo.LANCAMENTO, it.txt("desc"), junto(valor(it), dia(it.txt("date"))), "tx:" + it.id, it.txt("cat")) }
        f.contas.forEach { por(Tipo.CONTA, it.txt("name"), junto(valor(it), "dia ${it.int("day")}"), "conta:" + it.id, it.txt("cat")) }
        f.habitos.sortedBy { it.sim("arch") }.forEach { por(Tipo.HABITO, it.txt("name"), if (it.sim("arch")) "arquivado" else "", "habito:" + it.id) }
        val baralho = f.baralhos.associate { it.id to it.txt("name") }
        f.baralhos.forEach { por(Tipo.BARALHO, it.txt("name"), "baralho", "baralho:" + it.id) }
        f.cards.forEach { c -> baralho[c.txt("deck")]?.let { por(Tipo.BARALHO, semMarcas(c.txt("f")).take(90), it, "baralho:" + c.txt("deck"), semMarcas(c.txt("b"))) } }
    }

    /** Itens com todas as palavras pedidas, sem acento nem maiúsculas. Quem tem no nome vem antes de quem só tem no texto. */
    fun achar(indice: List<Achado>, texto: String): Map<Tipo, List<Achado>> {
        val p = norm(texto).split(' ', '\n', '\t').filter { it.isNotEmpty() }; if (p.isEmpty()) return emptyMap()
        return indice.filter { a -> p.all { it in a.chave } }.groupBy { it.tipo }.toSortedMap().mapValues { (_, l) -> l.sortedBy { a -> if (p.all { it in a.nome }) 0 else 1 } }
    }

    private val OMISSAO = Regex("\\{\\{c(\\d+)::([\\s\\S]*?)(?:::([^}]*?))?\\}\\}")
    private val NEGRITO = Regex("\\*\\*|`")
    private val ITALICO = Regex("(^|[^*\\w])\\*([^*\\n]+)\\*(?![*\\w])")
    /** Card sem negrito, itálico nem chaves de omissão, numa linha. */
    fun semMarcas(s: String) = s.replace(OMISSAO) { it.groupValues[2] }.replace(NEGRITO, "").replace(ITALICO) { it.groupValues[1] + it.groupValues[2] }.replace(Regex("\\s+"), " ").trim()

    private val VALOR = Regex("^(?:r\\$)?\\s*[\\d.,]+$", RegexOption.IGNORE_CASE)
    /** Buscas recentes com esta na frente. Valor em dinheiro nunca fica guardado. */
    fun comRecente(l: List<String>, busca: String): List<String> {
        val t = busca.trim().replace(Regex("\\s+"), " ").take(60)
        return if (t.length < 2 || VALOR.matches(t)) l else (listOf(t) + l.filter { norm(it) != norm(t) }).take(8)
    }
}
