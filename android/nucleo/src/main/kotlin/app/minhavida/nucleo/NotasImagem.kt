package app.minhavida.nucleo

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * Imagem dentro da nota. No texto ela é uma linha: ![Foto](imagem:img_xxx?800x600). A 1.7.0 e a web mostram "Foto" e guardam a linha como está.
 * A foto tirada sem rede fica no aparelho, já com o id definitivo, e sobe depois. O servidor é src/notas.js.
 */
/** largura e altura em pontos da imagem, para a tela reservar o lugar antes de ela carregar; 0 = não se sabe. */
data class ImagemNota(val id: String, val rotulo: String, val largura: Int = 0, val altura: Int = 0) { fun linha(): String = "![${rotulo.replace(Regex("[\\[\\]\\n]"), " ").trim().ifEmpty { "Foto" }}](imagem:$id${if (largura > 0 && altura > 0) "?${largura}x$altura" else ""})" }
private val IMAGEM = Regex("!\\[([^\\]]*)\\]\\(imagem:(img_[a-z0-9]{20})(?:\\?(\\d{1,5})x(\\d{1,5}))?\\)")
/** A linha é uma imagem? (uma parte de partesDaNota) */
fun imagemDaLinha(linha: String): ImagemNota? = IMAGEM.matchEntire(linha.trim())?.let(::ler)
fun imagensDaNota(corpo: String): List<ImagemNota> = IMAGEM.findAll(corpo).map(::ler).toList()
private fun ler(m: MatchResult) = ImagemNota(m.groupValues[2], m.groupValues[1], m.groupValues[3].toIntOrNull() ?: 0, m.groupValues[4].toIntOrNull() ?: 0)
fun novaImagem(largura: Int, altura: Int, rotulo: String = "Foto") = ImagemNota("img_" + (1..20).map { "0123456789abcdefghijklmnopqrstuvwxyz".random() }.joinToString(""), rotulo, largura, altura)

/** Como os bytes viajam. Lança SemRede quando o pedido não chega. */
interface RedeImagens {
    /** PUT /api/notas/imagens/:id. Devolve o código da resposta. */ suspend fun mandar(id: String, bytes: ByteArray): Int
    /** GET do mesmo endereço. null = o servidor não tem. */ suspend fun buscar(id: String): ByteArray?
}
/** Os arquivos no aparelho. gravar só volta depois de estar no disco. */
interface ArquivosImagem { fun ler(id: String): ByteArray?; fun gravar(id: String, bytes: ByteArray); fun apagar(id: String); fun todos(): List<String> }

class ImagensNotas(private val rede: RedeImagens, private val arquivos: ArquivosImagem, private val armazem: Armazem) {
    private val trava = Mutex()
    /** A fila está no disco e o aparelho não a abriu: não é o mesmo que estar vazia. */
    private var porLer = false; private var fila: List<String> = lerFila()
    private fun lerFila(): List<String> { val t = try { armazem.ler(FILA) } catch (e: Exception) { porLer = true; return emptyList() }; porLer = false; return runCatching { t?.let { lerJson(it).obj() }?.get("ids").lista().orEmpty().map { (it as JsonPrimitive).content } }.getOrDefault(emptyList()) }
    @Synchronized private fun leuAFila(): Boolean { if (porLer) { val l = lerFila(); if (!porLer) fila = (l + fila).distinct() }; return !porLer }
    /** Ainda não subiram: só este aparelho tem. */
    val esperando: Set<String> get() = fila.toSet()
    /** Não falta mandar nada, e a fila foi lida. */
    val acabou get() = leuAFila() && fila.isEmpty()
    @Synchronized private fun guarda(f: (List<String>) -> List<String>) { leuAFila(); fila = f(fila); armazem.gravar(FILA, objeto("ids" to JsonArray(fila.map(::JsonPrimitive))).toString()) }

    /** Guarda a foto e põe na fila. Depois ponha imagem.linha() no texto da nota e chame enviar(). */
    fun guardar(imagem: ImagemNota, bytes: ByteArray) { arquivos.gravar(imagem.id, bytes); guarda { it - imagem.id + imagem.id } }

    /** Manda o que falta, em ordem. Devolve os ids que o servidor recusou de vez (grande demais, não é imagem): a foto continua neste aparelho. Lança SemSessao. */
    suspend fun enviar(): List<String> = trava.withLock {
        val recusadas = ArrayList<String>(); leuAFila()
        for (id in fila.toList()) {
            val b = try { arquivos.ler(id) } catch (e: java.io.IOException) { continue } // está lá e não abriu desta vez: fica na fila
            if (b == null) { guarda { it - id }; continue }
            val r = try { rede.mandar(id, b) } catch (e: SemRede) { return@withLock recusadas }
            when { r in 200..299 -> guarda { it - id }; r == 401 -> throw SemSessao(); r == 429 || r >= 500 -> return@withLock recusadas; else -> { recusadas += id; guarda { it - id } } }
        }
        recusadas
    }
    /** Do aparelho, ou do servidor na primeira vez. null = ainda não chegou do outro aparelho, ou sumiu. Lança SemRede. */
    suspend fun ler(id: String): ByteArray? = arquivos.ler(id) ?: rede.buscar(id)?.also { arquivos.gravar(id, it) }
    /** Tira do aparelho as cópias que nenhuma nota nem proposta usa. O que ainda não subiu fica. Chame de vez em quando, nunca com o "Desfazer" na tela. */
    fun arrumar(notas: List<JsonObject>, propostas: List<JsonObject>) { if (!leuAFila()) return; val usa = (notas.map { it.txt("body") } + propostas.flatMap { listOf(it.txt("base"), it.txt("corpo")) }).flatMap(::imagensDaNota).map { it.id }.toSet() + fila; arquivos.todos().filter { it !in usa }.forEach(arquivos::apagar) }
    private companion object { const val FILA = "imagens-fila" }
}
