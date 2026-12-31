package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * A Mesa do celular: o que o servidor manda a mais para ela (src/frentes.js) e as regras que não dependem de tela.
 * Regras e medidas: docs/nativo/MESA.md, "A Mesa do celular".
 */

/** De que frente é uma coisa: um sinal (ícone ou duas letras sobre uma cor) e o nome curto, sempre juntos. */
data class Frente(val id: String, val conversa: String, val nome: String, val icone: String, val cor: String, val letras: String)
fun frenteDe(o: JsonObject) = Frente(o.id, o.txt("conversa"), o.txt("nome"), o.txt("icone"), o.txt("cor"), o.txt("letras"))
/** O que precisa dele. tipo: ok, duvida, pergunta, destaque. */
data class EsperaEle(val id: String, val tipo: String, val em: Long, val frente: String, val conversa: String, val pergunta: String, val texto: String, val peca: String, val fala: String)
fun pedeDe(o: JsonObject) = EsperaEle(o.id, o.txt("tipo"), o.longo("em"), o.txt("frente"), o.txt("conversa"), o.txt("pergunta"), o.txt("texto"), o.txt("peca"), o.txt("fala"))
/** Uma coisa que a Rami pôs para ele ver. estado: vazio (sem resposta), aprovado, mudar. */
data class Destaque(val id: String, val fala: String, val conversa: String, val frente: String, val nome: String, val diz: String, val quer: String, val estado: String, val em: Long, val alvo: String, val arquivo: JsonObject?) { val espera get() = quer.isNotEmpty() && estado.isEmpty() }
fun destaqueDe(o: JsonObject) = Destaque(o.id, o.txt("fala"), o.txt("conversa"), o.txt("frente"), o.txt("nome"), o.txt("diz"), o.txt("quer"), o.txt("estado"), o.longo("em"), o.txt("alvo"), o["arquivo"].obj())

/** Os quatro lugares de consulta. */
enum class Consulta(val nome: String) { AGENTES("Agentes"), ARQUIVOS("Arquivos"), AGENDA("Agenda"), RESPOSTAS("Respostas") }
/** Onde uma peça se consulta. Nulo: a decisão mora no pé, e o texto de uma resposta é a própria resposta, a não ser que ele o tenha mudado. */
fun consultaDe(p: PecaDaMesa): Consulta? = when (p.tipo) { "agente", "passo" -> Consulta.AGENTES; "arquivo", "video", "numero" -> Consulta.ARQUIVOS; "tarefa", "compromisso" -> Consulta.AGENDA; "texto" -> if (p.edicao != null) Consulta.ARQUIVOS else null; else -> null }
/** Conta no número do ícone: ainda não aberta, e que não veio num trabalho ou numa resposta que já tem a marca. Lembrete não conta: ele já toca no celular. */
fun contaComoNova(p: PecaDaMesa): Boolean = !p.vista && !p.guardada && !p.fazendo && !p.espera && p.de.isEmpty() && !(p.tipo == "numero" && p.origem.isNotEmpty()) && p.conteudo.txt("mod") != "lembretes" && p.estado != "parou"

private val FIM_DE_FRASE = Regex("^.{12,}?[.!?][*_)\"”]*(?=\\s|$)"); private val ESTRUTURA = Regex("^\\s*(?:\\||```|~~~|[-*+]\\s|\\d+[.)]\\s|>\\s)"); private val MARCA = Regex("[*_`]+"); private val ELO = Regex("!?\\[([^\\]]*)\\]\\([^)]*\\)")
private fun limpo(t: String) = compacta(ELO.replace(t, "$1").replace(MARCA, ""))
/** A frase principal, sem marcas, e o resto como ela escreveu. Começou por tabela ou lista: não há frase principal, e o resto é tudo. */
fun principalDe(resposta: String): Pair<String, String> { val t = semMarcadores(resposta).trim(); if (t.isEmpty() || ESTRUTURA.containsMatchIn(t.lineSequence().first())) return "" to t
    val linha = t.lineSequence().first(); val resto = t.substring(linha.length).trim(); Regex("^\\s*#{1,6}\\s+(.+)$").find(linha)?.let { return limpo(it.groupValues[1]) to resto }
    val f = FIM_DE_FRASE.find(linha)?.value ?: linha; val sobra = linha.substring(f.length).trim()
    fun par(x: String) = Regex("\\*\\*").findAll(x).count() % 2 == 0 && x.count { it == '`' } % 2 == 0
    return if (!par(f) || !par(sobra)) limpo(linha) to resto else limpo(f) to listOf(sobra, resto).filter { it.isNotEmpty() }.joinToString("\n\n") }

private fun dia(em: Long, z: ZoneId): LocalDate = Instant.ofEpochMilli(em).atZone(z).toLocalDate()
/** "Hoje", "Ontem", "27/12". */
fun diaDaMesa(em: Long, hoje: LocalDate, z: ZoneId = ZoneId.of("America/Sao_Paulo")): String = dia(em, z).let { d -> if (d == hoje) "Hoje" else if (d == hoje.minusDays(1)) "Ontem" else "%02d/%02d".format(d.dayOfMonth, d.monthValue) }
fun horaDaMesa(em: Long, z: ZoneId = ZoneId.of("America/Sao_Paulo")): String = Instant.ofEpochMilli(em).atZone(z).let { "%02d:%02d".format(it.hour, it.minute) }
/** A hora; de outro dia, o dia junto. */
fun quandoDaMesa(em: Long, hoje: LocalDate): String = diaDaMesa(em, hoje).let { if (it == "Hoje") horaDaMesa(em) else "${it.lowercase()}, ${horaDaMesa(em)}" }

/** A tabela cabe na largura (em dp, com a letra em 1x)? Soma da maior palavra de cada coluna, e nenhuma célula com mais de três linhas. Senão cada linha vira um bloco: ela nunca rola de lado nem encolhe a letra. */
fun tabelaCabe(cabeca: List<String>, linhas: List<List<String>>, largura: Float): Boolean { val n = cabeca.size; if (n == 0) return true
    val col = (0 until n).map { j -> listOf(cabeca[j]) + linhas.map { it.getOrElse(j) { "" } } }; val menor = col.map { c -> c.maxOf { x -> x.split(Regex("\\s+")).maxOf { it.length } } * 8.6f }; val maior = col.map { c -> c.maxOf { it.length } * 8.2f }
    val livre = largura - 14 * (n - 1); if (menor.sum() > livre) return false; val falta = menor.indices.map { maxOf(0f, maior[it] - menor[it]) }; val sobra = livre - menor.sum(); val soma = falta.sum().takeIf { it > 0 } ?: 1f
    return col.indices.all { j -> val w = menor[j] + minOf(falta[j], sobra * falta[j] / soma); col[j].all { x -> kotlin.math.ceil(x.length * 8.2f / w) <= 3 } } }
/** A coluna curta que vai à direita do título do bloco: a primeira, depois da do título, em que toda célula tem até 9 letras. -1: nenhuma. */
fun colunaCurta(linhas: List<List<String>>, n: Int): Int = (1 until n).firstOrNull { j -> linhas.all { it.getOrElse(j) { "" }.length <= 9 } } ?: -1
/** Procura em tudo, sem acento e em qualquer ordem. */
fun achaNaMesa(busca: String, texto: String): Boolean { val t = semAcento(texto); return semAcento(busca).trim().split(Regex("\\s+")).all { it in t } }
private fun semAcento(t: String) = java.text.Normalizer.normalize(t.lowercase(PT), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
