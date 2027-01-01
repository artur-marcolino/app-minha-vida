package app.minhavida.nucleo

import kotlinx.serialization.json.JsonObject
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

/** Uma fala na tela: do dono ou uma resposta inteira. O histórico grava uma linha por passo; juntarTurnos junta as da mesma resposta. */
data class Turno(
    val id: String, val papel: String, val com: String? = null, val texto: String = "", val ferramentas: List<String> = emptyList(), val blocos: List<BlocoConversa> = emptyList(),
    val em: Long? = null, val custo: JsonObject? = null, val inicioTurno: Long? = null, val duracao: Long? = null,
    /** pensou = algum passo tem raciocínio; passos = houve raciocínio ou ferramenta. */
    val pensou: Boolean = false, val passos: Boolean = false,
    /** a última linha dela foi uma ferramenta: ainda não tinha acabado */
    val aberta: Boolean = false,
    val viva: Boolean = false, val erro: String = "", val aviso: String = "", val podeRepetir: Boolean = false,
    /** o que a resposta mudou no app ("Criou tarefa: Pagar luz") */
    val mudancas: List<String> = emptyList(),
    /** a Rami contando o fim de um agente: não responde a nenhuma pergunta */
    val noticia: Boolean = false,
    /** quem respondeu, na conversa por voz com a Boca rápida: sonnet, opus ou vazio */
    val quem: String = "",
) { val dono get() = papel == "dono" }

/** Igual a juntarTurnos de hermes-pensamento.js. */
fun juntarTurnos(lista: List<Mensagem>): List<Turno> {
    val out = mutableListOf<Turno>()
    val donoEm = HashMap<String, Long?>() // por voz: Rami e Hermes respondem ao mesmo tempo
    for (m in lista) {
        // a outra voz falou no meio desta resposta, que ainda não tinha acabado: ela segue inteira, no fim, como apareceu ao vivo
        out.lastOrNull()?.let { p ->
            if (m.papel == "hermes" && m.com != null && p.com != null && p.com != m.com) {
                val i = out.indexOfLast { it.com == m.com }
                if (i >= 0 && !out[i].dono && out[i].aberta) out += out.removeAt(i)
            }
        }
        val prev = out.lastOrNull()
        // Rami e Hermes em seguida são duas respostas, cada uma com o seu nome
        val continua = prev != null && !prev.dono && !m.noticia && (m.papel == "sistema" || prev.com == m.com && prev.quem == m.quem)
        // orientação no meio do trabalho faz parte da resposta em andamento
        if (m.papel == "dono" && m.meio && continua) { out[out.lastIndex] = prev!!.copy(blocos = blocosDeMensagem(prev.blocos, m)); continue }
        if (m.papel == "dono") { donoEm[m.com ?: ""] = m.em; out += Turno(m.id, "dono", m.com, m.texto, em = m.em); continue }
        if (m.papel == "sistema" && m.sub != null) {
            // o resultado de um subagente volta para o cartão dele, mesmo que a conversa já tenha andado
            val i = out.indices.reversed().firstOrNull { !out[it].dono && entregarSub(out[it].blocos, m.sub, m.em, false).second }
            if (i != null) { out[i] = out[i].copy(blocos = entregarSub(out[i].blocos, m.sub, m.em, false).first); continue }
        }
        val passo = m.pensamento.isNotEmpty() || m.ferramentas.isNotEmpty()
        var t = if (continua) prev!!.copy(
            texto = listOf(prev.texto.semBordas(), if (m.papel == "sistema") "" else m.texto.semBordas()).filter { it.isNotEmpty() }.joinToString("\n\n"),
            ferramentas = m.ferramentas.fold(prev.ferramentas) { l, f -> if (f in l) l else l + f }, passos = prev.passos || passo, pensou = prev.pensou || m.pensamento.isNotEmpty(),
            custo = m.custo ?: prev.custo, em = m.em?.takeIf { it != 0L } ?: prev.em, id = m.id, blocos = blocosDeMensagem(prev.blocos, m),
        ) else Turno(m.id, "hermes", m.com, if (m.papel == "sistema") "" else m.texto, m.ferramentas, blocosDeMensagem(emptyList(), m), m.em, m.custo, if (m.noticia) null else donoEm[m.com ?: ""], passos = passo, pensou = m.pensamento.isNotEmpty(), noticia = m.noticia, quem = m.quem)
        if (m.papel == "hermes") t = t.copy(aberta = m.ferramentas.isNotEmpty())
        val ini = t.inicioTurno; val fim = t.em
        if (ini != null && fim != null) t = t.copy(duracao = maxOf(0, fim - ini))
        if (continua) out[out.lastIndex] = t else out += t
    }
    return out
}

/* ---------- o histórico enquanto uma resposta está ao vivo ---------- */
fun inicioDe(texto: String): String = compacta(texto).take(60)
fun outraVoz(com: String?, dela: String?): Boolean = dela != null && com != null && com != dela

/**
 * O histórico até a mensagem que começou a execução ao vivo; dali em diante é ela que mostra (senão o texto aparece duas vezes).
 * O que foi dito com a outra voz enquanto isso não é desta execução: fica.
 */
fun antesDaExecucao(lista: List<Mensagem>, com: String?, inicio: String, desde: Long, interno: Boolean): List<Mensagem> {
    val dela = lista.filter { !outraVoz(it.com, com) }
    val antes = if (interno) dela.filter { (it.em ?: 0) == 0L || it.em!! < desde - 500 } else semRespostaAtual(dela, inicio)
    val ids = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Mensagem, Boolean>()).apply { addAll(antes) }
    return lista.filter { it in ids || outraVoz(it.com, com) }
}
private fun semRespostaAtual(l: List<Mensagem>, inicio: String): List<Mensagem> {
    val alvo = inicioDe(inicio)
    val i = l.indexOfLast { it.papel == "dono" && !it.meio && !it.aparte }
    if (i < 0) return l
    return if (mesmoInicio(l[i].texto, alvo)) l.take(i + 1) + l.drop(i + 1).filter { it.aparte } else l // se essa mensagem ainda não foi gravada, nada desta resposta foi
}
fun mesmoInicio(texto: String, inicio: String): Boolean { val a = inicioDe(inicio); val b = inicioDe(texto); return a.isEmpty() || b.startsWith(a) || a.startsWith(b) }

/* ---------- textos ---------- */
private val TITULO = Regex("[ \\t]*\\[\\[\\s*(?:t[íi]tulo|assunto|destaque)\\s*:[^\\]\\n]*\\]\\][ \\t]*", RegexOption.IGNORE_CASE)
/** A marca pela metade, letra por letra, enquanto a resposta chega. */
private val TITULO_PARCIAL = Regex("\\[\\[(?:\\s*(?:" + listOf(listOf("t", "[íi]", "t", "u", "l", "o"), "assunto".map { "$it" }, "destaque".map { "$it" }).joinToString("|") { p -> p.dropLast(1).foldRight(p.last() + "(?:\\s*:[^\\]\\n]*\\]?)?") { l, resto -> "$l(?:$resto)?" } } + ")?)?$", RegexOption.IGNORE_CASE)
/** Tira o [[titulo: ...]] que a resposta traz para dar nome à conversa, e o [[assunto: ...]] e o [[destaque: ...]] da Mesa, inclusive o pedaço incompleto enquanto ela chega. */
fun semMarcaTitulo(t: String): String = t.replace(TITULO, "").replace(TITULO_PARCIAL, "").trimEnd { it.isWhitespace() || it == '\ufeff' }

val MARCADOR_ARQUIVO = Regex("\\[\\[arquivo:(arq_[a-z0-9]{20})\\]\\]")
private val ARQUIVO_PARCIAL = Regex("\\[\\[?(?:a(?:r(?:q(?:u(?:i(?:v(?:o(?::[a-z0-9_]*\\]?)?)?)?)?)?)?)?)?$"); private val QUEBRAS = Regex("\\n{3,}")
/** O texto para copiar e para citar: sem marcadores. */
fun semMarcadores(t: String): String = semMarcaTitulo(t).replace(MARCADOR_ARQUIVO, "").replace(QUEBRAS, "\n\n").semBordas()
fun arquivosDo(t: String): List<String> = MARCADOR_ARQUIVO.findAll(t).map { it.groupValues[1] }.toList()

/** Texto da resposta em pedaços para desenhar: parágrafos (só o último muda enquanto chega) e arquivos no lugar do marcador. */
sealed interface TrechoConversa { data class Texto(val t: String) : TrechoConversa; data class ArquivoConversa(val id: String) : TrechoConversa }
private val LISTA = Regex("^(?:[-*+]|\\d{1,3}[.)]?)(?:\\s|$)"); private val CERCA = Regex("^\\s{0,3}(```|~~~)")
fun trechos(texto: String, viva: Boolean = false): List<TrechoConversa> {
    var t = semMarcaTitulo(texto).replace("\r\n", "\n")
    if (viva) t = t.replace(ARQUIVO_PARCIAL, "")
    val out = mutableListOf<TrechoConversa>(); var de = 0
    for (m in MARCADOR_ARQUIVO.findAll(t)) { paragrafos(t.substring(de, m.range.first), out); out += TrechoConversa.ArquivoConversa(m.groupValues[1]); de = m.range.last + 1 }
    paragrafos(t.substring(de), out)
    return out
}
private fun paragrafos(t: String, out: MutableList<TrechoConversa>) {
    val atual = StringBuilder(); var cerca: String? = null; var vazia = false
    fun fecha() { if (atual.isNotBlank()) out += TrechoConversa.Texto(atual.toString().trim('\n').trimEnd()); atual.clear() }
    for (l in t.split("\n")) {
        // linha recuada, ou item numa lista, continua o que veio antes, mesmo depois de uma linha em branco
        if (cerca == null && vazia && l.isNotBlank() && !l.startsWith(" ") && !l.startsWith("\t") && !(LISTA.containsMatchIn(l) && LISTA.containsMatchIn(atual))) fecha()
        CERCA.find(l)?.let { val c = it.groupValues[1]; cerca = if (cerca == null) c else if (cerca == c) null else cerca }
        vazia = l.isBlank(); atual.append(l).append('\n')
    }
    fecha()
}

private fun decimal(v: Double, min: Int, max: Int): String = DecimalFormat("#,##0", DecimalFormatSymbols(PT)).apply { minimumFractionDigits = min; maximumFractionDigits = max; roundingMode = RoundingMode.HALF_UP }.format(v.toString().toBigDecimal())
/** "≈ US$ 0,18", "< US$ 0,01" ou "" (nunca "US$ 0,00"). */
fun custo(usd: Double?): String = when { usd == null || usd <= 0 -> ""; usd < .01 -> "< US$ 0,01"; else -> "≈ US$ " + decimal(usd, 2, 2) }
fun tokens(v: Double?): String = when { v == null || v <= 0 -> "0"; v < 1000 -> Math.round(v).toString(); v < 1e6 -> decimal(v / 1000, 0, 1) + " mil"; else -> decimal(v / 1e6, 0, 2) + " mi" }
fun duracao(ms: Long?): String {
    if (ms == null || ms < 0) return ""
    val s = maxOf(1, Math.floor(ms / 1000.0 + .5).toLong())
    return if (s < 60) "$s s" else "${s / 60} min" + if (s % 60 != 0L) " ${s % 60} s" else ""
}
/** "Pensou por 42 s · 5 etapas" */
fun resumoPassos(t: Turno): String {
    val n = t.blocos.count { it is BlocoConversa.Etapa }; val d = t.duracao?.takeIf { it > 0 }?.let { duracao(it) }.orEmpty()
    val base = if (d.isNotEmpty()) (if (t.pensou) "Pensou por " else "Trabalhou por ") + d else if (t.pensou) "Pensamento" else "Etapas"
    return if (n > 0) "$base · $n ${plural(n, "etapa")}" else base
}
/** "4:05" ou "1 h 07" */
fun relogio(ms: Long): String { val s = maxOf(0, ms / 1000); return if (s < 3600) "${s / 60}:%02d".format(s % 60) else "${s / 3600} h %02d".format(s % 3600 / 60) }

private val ACOES = mapOf("criar" to "Criou", "editar" to "Editou", "apagar" to "Apagou", "marcar" to "Marcou", "desmarcar" to "Desmarcou", "pagar" to "Pagou", "despagar" to "Desmarcou pagamento de", "desfazer" to "Desfez alteração em")
fun fraseMudanca(m: JsonObject): String {
    val a = m.txt("acao"); val tipo = if (m.txt("modulo") == "gcal") "evento na agenda" else m.txt("tipo").ifEmpty { m.txt("modulo") }.ifEmpty { "item" }
    return (ACOES[a] ?: a.replaceFirstChar { it.uppercase() }.ifEmpty { "Alterou" }) + " $tipo" + (if (m.txt("titulo").isEmpty()) "" else ": ${m.txt("titulo")}") + if (m.sim("desfeita")) " (desfeita)" else ""
}

/* ---------- voz ---------- */
private fun multi(s: String) = Regex(s, RegexOption.MULTILINE)
private val FALA = listOf(
    MARCADOR_ARQUIVO to " ", Regex("```[\\s\\S]*?(```|$)") to " (trecho de código) ", Regex("`([^`]+)`") to "$1",
    Regex("!\\[([^\\]]*)\\]\\([^)]*\\)") to "$1", Regex("\\[([^\\]]+)\\]\\([^)]*\\)") to "$1", Regex("https?://\\S+") to " link ",
)
private val RISCO_TABELA = Regex("^\\s*\\|?\\s*:?-{3,}")
private val FALA2 = listOf(
    multi("^\\s{0,3}#{1,6}\\s+") to "", multi("^\\s*>\\s?") to "", multi("^\\s*[-*+]\\s+\\[[ xX]\\]\\s+") to "", multi("^\\s*[-*+]\\s+") to "", multi("^\\s*-{3,}\\s*$") to "",
    Regex("(\\*\\*|__|\\*|_|~~)(.+?)\\1") to "$2", Regex("R\\$\\s?") to "R\\$ ", Regex("[ \\t]+") to " ", Regex("\\n{2,}") to ".\n",
)
/** Markdown virado texto para falar em voz alta. */
fun textoParaFala(md: String): String {
    var t = semMarcaTitulo(md); for ((r, p) in FALA) t = t.replace(r, p)
    t = t.split("\n").filter { !RISCO_TABELA.containsMatchIn(it) }.joinToString("\n") { it.replace("|", ", ") }
    for ((r, p) in FALA2) t = t.replace(r, p)
    return t.semBordas()
}
private val FRASE = Regex("[^.!?\\n]+[.!?]*|\\n")
/** Frases de até uns 220 caracteres: parar de ler responde rápido e o leitor não corta fala longa. */
fun pedacosDeFala(t: String): List<String> {
    val out = mutableListOf<String>(); var c = ""
    for (f in FRASE.findAll(t).map { it.value }.ifEmpty { sequenceOf(t) }) {
        val s = f.semBordas(); if (s.isEmpty()) continue
        if (c.isNotEmpty() && c.length + 1 + s.length > 220) { out += c; c = s } else c = if (c.isEmpty()) s else "$c $s"
    }
    if (c.isNotEmpty()) out += c
    return out
}

/* ---------- lista de conversas ---------- */
/** O que acontece numa conversa agora. PRECISA = a Rami ou um agente espera o OK do dono; FILA = só há agente esperando vaga. */
enum class EstadoDaConversa { PARADA, FILA, AGENTE, RAMI, PRECISA }
/** trabalhando é a vez da própria Rami: só ela põe a próxima mensagem na fila. Com agente andando (agentes) ou esperando vaga (naFila), escrever continua livre. */
data class Conversa(val id: String, val titulo: String, val quando: Long, val trabalhando: Boolean = false, val pai: String? = null, val agentes: Int = 0, val naFila: Int = 0, val precisa: Boolean = false) {
    val estado get() = when { precisa -> EstadoDaConversa.PRECISA; trabalhando -> EstadoDaConversa.RAMI; agentes > 0 -> EstadoDaConversa.AGENTE; naFila > 0 -> EstadoDaConversa.FILA; else -> EstadoDaConversa.PARADA }
    val ativa get() = estado != EstadoDaConversa.PARADA
    val frase get() = when (estado) { EstadoDaConversa.PRECISA -> "precisa de você"; EstadoDaConversa.RAMI -> "Rami pensando"; EstadoDaConversa.AGENTE -> agentesTrabalhando(agentes); EstadoDaConversa.FILA -> agentesNaFila(naFila); EstadoDaConversa.PARADA -> "" }
}
fun agentesTrabalhando(n: Int) = "$n ${plural(n, "agente")} trabalhando"
fun agentesNaFila(n: Int) = "$n ${plural(n, "agente")} na fila"
fun conversaDe(o: JsonObject) = o["agentes"].obj().let { a -> Conversa(o.txt("id"), o.txt("titulo").ifEmpty { "Nova conversa" }, o.longo("atualizada").takeIf { it != 0L } ?: o.longo("criada"), o.sim("trabalhando"), o.txt("pai").ifEmpty { null }, a?.longo("rodando")?.toInt() ?: 0, a?.longo("fila")?.toInt() ?: 0, o.sim("precisa")) }
/** As três últimas e, depois delas, as que ainda têm alguém trabalhando: a que ficou para trás não pode parecer parada. */
fun recentesDaEntrada(l: List<Conversa>): List<Conversa> = l.take(3) + l.drop(3).filter { it.ativa }.sortedByDescending { it.estado }.take(3)
/** Na barra do computador, em qualquer área. conversa vazia = são várias: abre a lista. */
data class ResumoDasAtivas(val texto: String, val estado: EstadoDaConversa, val conversa: String)
fun resumoDasAtivas(l: List<Conversa>, aVista: Set<String>): ResumoDasAtivas? {
    val a = l.filter { it.ativa && it.id !in aVista }.ifEmpty { return null }; val p = a.filter { it.precisa }
    val uma = (if (p.isEmpty()) a else p).singleOrNull()
    return if (uma != null) ResumoDasAtivas(uma.frase, uma.estado, uma.id) else if (p.isNotEmpty()) ResumoDasAtivas("${p.size} conversas precisam de você", EstadoDaConversa.PRECISA, "") else ResumoDasAtivas("${a.size} conversas trabalhando", a.maxOf { it.estado }, "")
}
fun agruparConversas(l: List<Conversa>, busca: String, hoje: java.time.LocalDate): List<Pair<String, List<Conversa>>> {
    val q = norm(busca).trim()
    return l.filter { q.isEmpty() || norm(it.titulo).contains(q) }.groupBy { -diasAte(diaDe(it.quando), hoje) }.entries
        .groupBy({ (d, _) -> when { d <= 0 -> "Hoje"; d == 1 -> "Ontem"; d <= 6 -> "Esta semana"; else -> "Mais antigas" } }, { it.value })
        .let { g -> listOf("Hoje", "Ontem", "Esta semana", "Mais antigas").mapNotNull { n -> g[n]?.flatten()?.let { n to it } } }
}
/** À direita da linha: "agora", "14:05", "sáb", "03/12". */
fun quandoConversa(ms: Long, hoje: java.time.LocalDate, agora: Long = System.currentTimeMillis()): String {
    if (ms <= 0) return ""
    val d = diaDe(ms); val n = -diasAte(d, hoje)
    return when {
        n <= 0 && agora - ms < 60_000 -> "agora"
        n <= 1 -> horaDe(ms)
        n <= 6 -> SEMANA[d.dow].take(3)
        else -> "%02d/%02d".format(d.dayOfMonth, d.monthValue) + if (d.year != hoje.year) "/%02d".format(d.year % 100) else ""
    }
}
fun horaDe(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).let { "%02d:%02d".format(it.hour, it.minute) }

/* ---------- arquivos ---------- */
data class ArquivoConversa(val id: String, val nome: String, val tipo: String, val tamanho: Long, val doDono: Boolean, val criado: Long, val transcricao: String) {
    val imagem get() = tipo in IMAGENS
    val audio get() = tipo.startsWith("audio/")
    val texto get() = tipo.startsWith("text/") || tipo == "application/json"
}
fun arquivoDe(o: JsonObject) = ArquivoConversa(o.txt("id"), o.txt("nome"), o.txt("tipo").lowercase(), o.longo("tamanho"), o.txt("origem") == "dono", o.longo("criado"), o.txt("transcricao"))
private val IMAGENS = setOf("image/png", "image/jpeg", "image/gif", "image/webp", "image/avif", "image/bmp", "image/heic", "image/heif")
private val TIPOS = mapOf(
    "image/png" to "PNG", "image/jpeg" to "JPEG", "image/gif" to "GIF", "image/webp" to "WebP", "image/avif" to "AVIF", "image/bmp" to "BMP", "image/svg+xml" to "SVG", "image/heic" to "HEIC", "image/heif" to "HEIF",
    "application/pdf" to "PDF", "text/markdown" to "Markdown", "text/plain" to "Texto", "text/csv" to "CSV", "text/tab-separated-values" to "TSV", "application/json" to "JSON", "text/html" to "HTML", "text/xml" to "XML",
    "text/yaml" to "YAML", "text/javascript" to "JavaScript", "text/typescript" to "TypeScript", "text/x-python" to "Python", "text/css" to "CSS", "text/x-sql" to "SQL", "text/x-shellscript" to "Shell",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "Word", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "Excel",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "PowerPoint", "application/zip" to "ZIP",
    "audio/mpeg" to "MP3", "audio/mp4" to "M4A", "audio/ogg" to "OGG", "audio/wav" to "WAV", "audio/webm" to "Áudio", "video/mp4" to "MP4", "video/webm" to "WebM",
)
private val EXTENSAO = Regex("\\.([A-Za-z0-9]{1,8})$")
fun nomeDoTipo(tipo: String, nome: String): String = TIPOS[tipo.lowercase()] ?: when (tipo.lowercase().substringBefore('/')) { "audio" -> "Áudio"; "video" -> "Vídeo"; "image" -> "Imagem"; "text" -> "Texto"; else -> EXTENSAO.find(nome)?.groupValues?.get(1)?.uppercase() ?: "Arquivo" }
fun tamanho(n: Long): String = if (n < 1024) "$n B" else if (n < 1024 * 1024) "${Math.round(n / 1024.0)} KB" else "%.1f MB".format(java.util.Locale.ROOT, n / 1048576.0).replace('.', ',')

/** CSV e TSV com aspas (RFC 4180); no Brasil o separador costuma ser ";". A primeira linha é o cabeçalho; guarda até `max` linhas. */
fun lerTabela(texto: String, tsv: Boolean, max: Int = 1001): List<List<String>> {
    val s = texto.removePrefix("\ufeff"); val linhas = mutableListOf<List<String>>(); var linha = mutableListOf<String>(); val c = StringBuilder(); var aspas = false
    var sep = if (tsv) '\t' else ','
    if (!tsv) { var q = false; var v = 0; var p = 0; for (ch in s.substringBefore('\n')) { if (ch == '"') q = !q else if (!q && ch == ',') v++ else if (!q && ch == ';') p++ }; if (p > v) sep = ';' }
    fun fecha() { linha += c.toString(); c.clear(); if (linha.size > 1 || linha[0].isNotEmpty()) linhas += linha; linha = mutableListOf() }
    var i = 0
    while (i < s.length && linhas.size < max) {
        val ch = s[i]
        when {
            aspas -> if (ch == '"') { if (s.getOrNull(i + 1) == '"') { c.append('"'); i++ } else aspas = false } else c.append(ch)
            ch == '"' -> aspas = true
            ch == sep -> { linha += c.toString(); c.clear() }
            ch == '\r' || ch == '\n' -> { if (ch == '\r' && s.getOrNull(i + 1) == '\n') i++; fecha() }
            else -> c.append(ch)
        }
        i++
    }
    if (linhas.size < max && (c.isNotEmpty() || linha.isNotEmpty())) fecha()
    return linhas
}

/* ---------- eventos ao vivo ---------- */
data class EventoVivo(val id: Long?, val nome: String, val dados: String)
/** Lê text/event-stream linha a linha. Devolve o evento quando a linha em branco o fecha. */
class LeitorSse {
    private var id: Long? = null; private var nome = ""; private val dados = StringBuilder(); private var tem = false
    fun linha(l: String): EventoVivo? {
        if (l.isEmpty()) {
            val e = if (tem) EventoVivo(id, nome.ifEmpty { "message" }, dados.toString()) else null
            nome = ""; dados.clear(); tem = false
            return e
        }
        if (l[0] == ':') return null // ": keepalive"
        val campo = l.substringBefore(':'); val v = l.substringAfter(':', "").removePrefix(" ")
        when (campo) { "data" -> { if (tem) dados.append('\n'); dados.append(v); tem = true }; "event" -> nome = v; "id" -> v.toLongOrNull()?.let { id = it } }
        return null
    }
}
/** Espera antes da tentativa n (1, 2, 3...): 2 s, 4 s, 8 s, até 30 s. */
fun esperaDe(tentativa: Int): Long = minOf(30_000L, 1000L shl minOf(maxOf(tentativa, 1), 5))
val TERMINAIS = setOf("completed", "failed", "cancelled", "canceled", "interrupted", "expired", "error")
