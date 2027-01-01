package app.minhavida.nucleo

/** O que fazer com o que foi copiado, quando há uma imagem no meio. OS_DOIS: a imagem vira anexo e o texto entra na caixa. */
enum class Colagem { NADA, TEXTO, IMAGEM, OS_DOIS }

private val ENDERECO_SO = Regex("(?i)^(?:https?|file|data|blob|content|ftp):\\S+$")
private val NOME_DE_IMAGEM = Regex("(?i)^[^\\n\\t]{1,200}\\.(?:png|jpe?g|gif|webp|bmp|avif|heic|heif|tiff?)$")
private val IMG = Regex("(?i)<img\\b[^>]*>"); private val MARCA_HTML = Regex("(?s)<!--.*?-->|<style\\b.*?</style>|<[^>]*>", RegexOption.IGNORE_CASE); private val VAZIO_HTML = Regex("(?i)&nbsp;|[\\s\\u00a0]+")

/**
 * O navegador que copia uma imagem manda junto o endereço dela (Firefox) ou um html só com ela (Chrome): isso não é texto dele, é da imagem.
 * Planilha e editor fazem o contrário, copiam o texto e um retrato dele: aí vale o texto. Trecho de página ou de documento com figura no meio traz os dois.
 */
fun oQueColar(temImagem: Boolean, texto: String?, html: String? = null): Colagem {
    val t = texto?.trim().orEmpty()
    if (!temImagem) return if (texto.isNullOrEmpty()) Colagem.NADA else Colagem.TEXTO
    if (t.isEmpty() || ENDERECO_SO.matches(t) || NOME_DE_IMAGEM.matches(t)) return Colagem.IMAGEM
    val figura = html?.let(IMG::find)?.value ?: return Colagem.TEXTO
    // só a figura, e o texto é a legenda que o navegador tira dela
    val sobra = html.substringAfter("<!--StartFragment-->").substringBefore("<!--EndFragment-->").replace(MARCA_HTML, "").replace(VAZIO_HTML, "")
    return if (sobra.isEmpty() && figura.contains(t.take(80))) Colagem.IMAGEM else Colagem.OS_DOIS
}
