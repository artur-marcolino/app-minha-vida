package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject

/* As regras do Quadro: em que coluna cada um está, o que o robô mostra e para onde ele pode ir. Sem tela e sem rede. O servidor é src/quadro.js. */

enum class ColunaDoQuadro(val id: String, val nome: String, /** Na faixa do celular. */ val curto: String = nome) { IDEIAS("ideias", "Ideias"), FILA("fila", "Fila"), FAZENDO("fazendo", "Fazendo"), VOCE("voce", "Precisa de você", "Você"), PRONTO("pronto", "Pronto") }

/** Um ajudante de um agente. estado: trabalhando, pronto, falhou ou parado. */
data class Ajudante(val id: String, val meta: String, val estado: String, val fala: String = "") { val oficio get() = Robo.oficioDe(meta) }
/** Uma ideia guardada: ainda não é ninguém, e nada trabalha até ele começar. */
data class Ideia(val id: String, val titulo: String, val texto: String, val porque: String = "", val de: String = "dono", val criada: Long = 0, val oficio: String = Robo.oficioDe(titulo, texto), /** Escrita sem rede: está só neste aparelho e vai sozinha quando a rede voltar. */ val aqui: Boolean = false) { val daRami get() = de == "rami" }
fun ideiaDe(o: JsonObject) = Ideia(o.id, o.txt("titulo"), o.txt("texto"), o.txt("porque"), o.txt("de").ifEmpty { "dono" }, o.longo("criada"), o.txt("oficio").ifEmpty { Robo.oficioDe(o.txt("titulo"), o.txt("texto")) })
fun ajudantesDe(o: JsonObject): List<Ajudante> = o["ajudantes"].lista().orEmpty().mapNotNull { it.obj() }.map { Ajudante(it.id, it.txt("meta"), it.txt("estado"), it.txt("fala")) }
/** Um pedido escrito em uma frase vira título como no servidor (tituloDaIdeia, em src/quadro.js). */
fun tituloDaIdeia(texto: String): String { val t = texto.replace(Regex("\\s+"), " ").trim(); val c = if (t.codePointCount(0, t.length) > 52) t.substring(0, t.offsetByCodePoints(0, 50)).trim() + "…" else t; return c.replaceFirstChar { it.uppercase(PT) } }

/** Sem nenhum sinal por este tempo, o cartão avisa. Trabalho longo de verdade dá sinal a cada etapa. */
const val SEM_SINAL = 30 * 60_000L
/** Quem parou ou falhou espera por ele dois dias; depois só a conversa conta. */
const val ESPERA_POR_ELE = 48 * 3600_000L
/** Pronto mostra o último dia: num dia cheio terminam mais de trinta. */
const val PRONTO_POR = 24 * 3600_000L
const val PRONTO_ATE = 12

/** O estado do robô, com os nomes do elenco (Robo.ESTADOS), mais "fila". */
fun estadoDoRobo(a: Agente, respondidos: Set<String> = emptySet(), agora: Long = System.currentTimeMillis()): String = when {
    a.estado != "rodando" -> a.estado
    a.pedidoAberto(respondidos) != null -> "pede"
    a.espera.isNotEmpty() -> "vez"
    a.ajudantes.any { it.estado == "trabalhando" } && a.etapa.let { it == null || it.fim != 0L || it.tool == "delegate_task" } -> "esperando"
    a.ultima > 0 && agora - a.ultima > SEM_SINAL -> "quieto"
    a.etapa == null || a.etapa.fim != 0L -> "pensando"
    else -> "trabalhando"
}

private val PROVA = Regex("\\b(tests?|testes?|pytest|prova|bancada|conferir|verif)", RegexOption.IGNORE_CASE)
/** O símbolo ao lado do robô, pelo que ele está fazendo. */
fun acaoDoRobo(e: BlocoConversa.Etapa?): String { val t = e?.tool ?: return "pensando"; return when {
    t.contains("browser") -> "navegando"
    t.contains("vision") || t.contains("image") -> "olhando"
    t in setOf("web_search", "web_extract", "search_files", "session_search") || t.endsWith("_search") -> "pesquisando"
    t in setOf("read_file", "skill_view", "skills_list") || t.contains("codegraph") -> "lendo"
    t in setOf("write_file", "patch", "skill_manage", "memory") -> "escrevendo"
    t == "delegate_task" -> "chamando"
    t == "todo_list" || t == "clarify" -> "pensando"
    PROVA.containsMatchIn(e.comando.ifEmpty { e.previa }) -> "testando"
    else -> "rodando"
} }

/** A frase do cartão. */
fun passoDoRobo(a: Agente, estado: String, agora: Long = System.currentTimeMillis()): String = when (estado) {
    "fila" -> a.motivo.ifEmpty { a.espera.replaceFirstChar { it.uppercase(PT) }.ifEmpty { "Espera uma vaga" } }
    "pede" -> "Espera o seu OK"
    "vez" -> "Espera a vez do trabalho pesado"
    "esperando" -> "Esperando os ajudantes"
    "quieto" -> "Sem sinal ${haQuanto(agora - a.ultima)}"
    "falhou" -> primeiraFrase(a.resultado).ifEmpty { "Parou por erro" }
    "parado" -> "Você parou"
    "pronto" -> primeiraFrase(a.resultado).ifEmpty { "Terminou" }
    "pensando" -> if (a.etapa == null) "Começando" else "Pensando no próximo passo"
    else -> if (a.etapa == null) "Começando" else frase(a.etapa)
}
/** O que o leitor de tela diz do robô. */
val NOME_DO_ESTADO = mapOf("trabalhando" to "trabalhando", "pensando" to "pensando", "esperando" to "esperando os ajudantes", "vez" to "esperando a vez", "pede" to "pede o seu OK", "pronto" to "terminou", "falhou" to "parou por erro", "parado" to "parado por você", "quieto" to "sem dar sinal", "fila" to "na fila")

class QuadroDosAgentes(val ideias: List<Ideia>, val fila: List<Agente>, val fazendo: List<Agente>, val voce: List<Agente>, val pronto: List<Agente>) {
    fun agentes(c: ColunaDoQuadro): List<Agente> = when (c) { ColunaDoQuadro.IDEIAS -> emptyList(); ColunaDoQuadro.FILA -> fila; ColunaDoQuadro.FAZENDO -> fazendo; ColunaDoQuadro.VOCE -> voce; ColunaDoQuadro.PRONTO -> pronto }
    fun quantos(c: ColunaDoQuadro) = if (c == ColunaDoQuadro.IDEIAS) ideias.size else agentes(c).size
    fun colunaDe(id: String): ColunaDoQuadro? = ColunaDoQuadro.entries.find { c -> if (c == ColunaDoQuadro.IDEIAS) ideias.any { it.id == id } else agentes(c).any { it.id == id } }
    val vazio get() = ColunaDoQuadro.entries.all { quantos(it) == 0 }
    /** Um pesado trabalhando e outro esperando a vez: a fila diz por quê. */
    val pesadoEspera get() = fila.any { it.pesado } && (fazendo + voce).any { it.pesado && it.rodando }
}
/** A fila vem na ordem do servidor, que é a prioridade. Em Fazendo, quem não dá sinal vem primeiro; em Precisa de você, quem pede OK, depois quem falhou, depois quem ele parou. */
fun montarQuadro(l: List<Agente>, ideias: List<Ideia>, respondidos: Set<String> = emptySet(), agora: Long = System.currentTimeMillis()): QuadroDosAgentes {
    val est = l.associate { it.id to estadoDoRobo(it, respondidos, agora) }; fun de(a: Agente) = est.getValue(a.id)
    val vivos = l.filter { it.rodando }; val parou = l.filter { (it.estado == "falhou" || it.estado == "parado") && it.fora == 0L && agora - it.fim < ESPERA_POR_ELE }
    return QuadroDosAgentes(ideias, l.filter { it.estado == "fila" }, vivos.filter { de(it) != "pede" }.sortedWith(compareBy({ de(it) != "quieto" }, { it.inicio })),
        vivos.filter { de(it) == "pede" }.sortedBy { it.ultima } + parou.sortedWith(compareBy({ it.estado != "falhou" }, { -it.fim })),
        l.filter { it.estado == "pronto" && it.fora == 0L && agora - it.fim < PRONTO_POR }.sortedByDescending { it.fim }.take(PRONTO_ATE))
}

/** O que acontece ao soltar um robô (ou ao tocar no controle que faz o mesmo). verbo é o que a coluna mostra enquanto ele está no ar; solte, o do computador. */
enum class Mover(val verbo: String, val solte: String) { COMECAR("Começar", "começar"), GUARDAR("Guardar", "guardar"), PARAR("Parar", "parar"), TENTAR("Tentar", "tentar de novo"), RETOMAR("Retomar", "retomar"), DE_NOVO("De novo", "pedir de novo") }
/** Para onde quem está nesta coluna pode ir. Fora daqui, o robô volta para o cartão. */
fun podeIr(de: ColunaDoQuadro, estado: String): Pair<ColunaDoQuadro, Mover>? = when (de) {
    ColunaDoQuadro.IDEIAS -> ColunaDoQuadro.FILA to Mover.COMECAR
    ColunaDoQuadro.FILA -> ColunaDoQuadro.IDEIAS to Mover.GUARDAR
    ColunaDoQuadro.FAZENDO -> ColunaDoQuadro.VOCE to Mover.PARAR
    ColunaDoQuadro.VOCE -> when (estado) { "falhou" -> ColunaDoQuadro.FILA to Mover.TENTAR; "parado" -> ColunaDoQuadro.FILA to Mover.RETOMAR; else -> null }
    ColunaDoQuadro.PRONTO -> ColunaDoQuadro.FILA to Mover.DE_NOVO
}
/** Soltou onde não dá: a frase diz por quê. */
fun porqueNaoVai(estado: String, para: ColunaDoQuadro): String = if (estado == "pede") "Ele está esperando a sua resposta" else if (para == ColunaDoQuadro.VOCE || para == ColunaDoQuadro.PRONTO) "Só o próprio agente chega aí" else "Daqui ele não vai para essa coluna"
/** O texto que o agente recebe quando ele retoma pelo quadro. */
fun pedidoDeRetomar(estado: String) = when (estado) { "falhou" -> "Tente de novo, de onde parou."; "parado" -> "Continue de onde parou."; else -> "Faça de novo." }
/** A ordem nova da fila com um deles em outro lugar. Nulo: não mudou nada. */
fun reordenar(fila: List<String>, id: String, pos: Int): List<String>? { val i = fila.indexOf(id); if (i < 0 || pos !in fila.indices || pos == i) return null; return fila.toMutableList().apply { removeAt(i); add(pos, id) } }

/**
 * Título em linhas de largura parecida, em vez de deixar uma palavra sozinha embaixo (o text-wrap: balance da maquete). ini e fim: onde cada palavra começa e acaba, com o texto numa linha só;
 * primeira: a largura da primeira linha, que divide o lugar com os botões do canto; resto: a das outras. Devolve a primeira palavra de cada linha; nulo se uma palavra não cabe.
 */
fun equilibra(ini: FloatArray, fim: FloatArray, primeira: Float, resto: Float): List<Int>? {
    fun quebra(a: Float, b: Float): List<Int>? { val l = arrayListOf(0); for (k in ini.indices) { if (fim[k] - ini[l.last()] <= (if (l.size == 1) a else b)) continue; if (l.last() == k || fim[k] - ini[k] > b) return null; l += k }; return l }
    if (ini.isEmpty()) return null; val n = quebra(primeira, resto)?.size ?: return null
    var a = 0f; var b = resto; repeat(12) { val m = (a + b) / 2; val q = quebra(minOf(primeira, m), m); if (q != null && q.size <= n) b = m else a = m }
    return quebra(minOf(primeira, b), b)
}
