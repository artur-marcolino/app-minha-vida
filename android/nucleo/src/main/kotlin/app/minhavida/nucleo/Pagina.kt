package app.minhavida.nucleo

/* Uma página HTML da conversa, aberta já funcionando. Ela é conteúdo de fora: roda sem ver a conta, os arquivos nem as funções do app. As regras daqui valem nos três sistemas; quem as aplica é o motor de cada um. */

/** Abre como página, e não como texto. */
val ArquivoConversa.pagina get() = tipo.substringBefore(';').trim().let { it == "text/html" || it == "application/xhtml+xml" } || nome.substringAfterLast('.', "").lowercase() in setOf("html", "htm", "xhtml")

/** Endereço inventado, que não existe na internet (.invalid é reservado para isso): o motor entrega ali os bytes do arquivo, e nada mais. */
const val ENDERECO_DA_PAGINA = "https://pagina.invalid/"

/**
 * A lei da página, que o próprio motor cumpre. "sandbox" sem allow-same-origin: ela não tem origem, então não há cookie, banco nem arquivo guardado para ver, nem dela mesma da outra vez.
 * Sem internet, só vale o que veio dentro do arquivo. Formulário nunca sai: quem escreve numa página não está mandando nada a ninguém.
 * Nem com internet ela põe outra página dentro de si: a de dentro não obedeceria a esta lei. Sem alert() nem captura do ponteiro: os dois servem para prender quem está vendo.
 */
fun leiDaPagina(rede: Boolean): String {
    val sempre = "sandbox allow-scripts allow-forms allow-popups; form-action 'none'; base-uri 'none'; object-src 'none'; manifest-src 'none'; webrtc 'block'"
    val dentro = "data: blob:"; val fora = if (rede) "https: wss: $dentro" else dentro
    return "$sempre; default-src 'none'; script-src 'unsafe-inline' 'unsafe-eval' $fora; style-src 'unsafe-inline' $fora; img-src $fora; font-src $fora; media-src $fora; connect-src $fora; worker-src $dentro; frame-src $dentro"
}

private val BUSCA_DE_NOME = Regex("(?i)dns-prefetch")
/**
 * Só o Android precisa: lá, um "dns-prefetch" faz o motor procurar o nome na rede por fora da lei e da saída desviada, e nenhum ajuste do WebView o desliga. Some a palavra, sem mudar o tamanho do arquivo.
 * Não é trava completa: um script que monte a palavra em pedaços ainda consegue. Por ali só sai um nome de endereço, com o que a própria página sabe (COLAR-E-PAGINA.md).
 */
fun semBuscaDeNome(b: ByteArray): ByteArray = b.toString(Charsets.ISO_8859_1).let { s -> if (BUSCA_DE_NOME.containsMatchIn(s)) BUSCA_DE_NOME.replace(s, "sem-prefetch").toByteArray(Charsets.ISO_8859_1) else b }
/** O endereço de um link, se for de abrir no navegador: só http e https. Qualquer outro (tel:, intent:, file:, minhavida:) abriria outro app ou um arquivo daqui. */
fun linkDaPagina(u: String): String? { val s = u.trim(); if (s.length > 4000 || s.any { it.isISOControl() }) return null
    val x = runCatching { java.net.URI(s) }.getOrNull() ?: return null; return s.takeIf { x.scheme?.lowercase() in setOf("http", "https") && !x.host.isNullOrEmpty() && x.host != "pagina.invalid" && x.rawUserInfo == null } }

/** Computador, roteador e serviços da casa: nem com a internet permitida uma página fala com eles. */
fun enderecoDeCasa(host: String): Boolean {
    val h = host.trim('.', '[', ']').lowercase(); if (h.isEmpty() || ':' in h || '.' !in h) return true // IPv6 escrito por extenso e nome solto da rede
    if (h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home") || h.endsWith(".internal") || h.endsWith(".arpa") || h.endsWith(".invalid")) return true
    val n = h.split('.').map { it.toIntOrNull() }; if (n.any { it == null }) return h.substringAfterLast('.').let { it.all(Char::isDigit) || it.startsWith("0x") }
    if (n.size != 4) return true; val (a, b) = n.map { it!! }; return a == 0 || a == 10 || a == 127 || a >= 224 || a == 100 && b in 64..127 || a == 169 && b == 254 || a == 172 && b in 16..31 || a == 192 && b == 168
}

private val DE_FORA = Regex("""(?i)<(?:script|link|img|iframe|video|audio|source)\b[^>]*?\b(?:src|href)\s*=\s*["']?(?:https?:)?//|@import\s+(?:url\()?["']?(?:https?:)?//|url\(\s*["']?https?://|\b(?:fetch|import|importScripts|EventSource|WebSocket)\s*\(\s*["'`](?:https?|wss?):|\bfrom\s*["']https?://""")
private val SCRIPT = Regex("(?is)<script\\b[^>]*>(.*?)</script>"); private val ENDERECO_ESCRITO = Regex("[\"'`](?:https?|wss?)://(?!www\\.w3\\.org)"); private val BUSCA = Regex("\\bfetch\\s*\\(|XMLHttpRequest|\\bWebSocket\\b|EventSource|\\bimport\\s*\\(")
private operator fun String.contains(r: Regex) = r.containsMatchIn(this)
/** Ela busca algo na internet? Só para dizer isso a ele: quem barra é a lei da página. */
fun pedeInternet(html: String): Boolean = DE_FORA.containsMatchIn(html) || SCRIPT.findAll(html).any { val s = it.groupValues[1]; BUSCA in s && ENDERECO_ESCRITO.containsMatchIn(s) }

/** A codificação que o motor deve usar: UTF-8 quando o arquivo é UTF-8; senão nulo, e vale o que a página disser. */
fun codificacaoDaPagina(b: ByteArray): String? = runCatching { Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)); "utf-8" }.getOrNull()

/** O código para ler: uma foto dentro da página é uma linha de centenas de milhares de letras, que travaria a tela e não diz nada. */
fun codigoParaLer(s: String, limite: Int = 2000): String = if (s.length <= limite) s else s.split('\n').joinToString("\n") { if (it.length <= limite) it else it.take(limite) + " … (mais ${"%,d".format(java.util.Locale.ROOT, it.length - limite).replace(',', '.')} letras)" }
