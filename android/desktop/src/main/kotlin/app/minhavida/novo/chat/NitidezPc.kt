package app.minhavida.novo.chat

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.skia.*
import java.io.File

/**
 * O par de novo/src/main/.../Nitidez.kt. O Skia só sabe abrir a imagem inteira; aqui ela é aberta uma vez, reduzida para a amostra pedida, e o que fica é só essa redução, enquanto ele a olha.
 * A de tamanho real (80 MB numa prancha de 2900x7200) só existe quando ele chega perto de 100%, e tudo sai ao fechar ou passar para outra. Na placa entra só o pedaço à vista (docs/nativo/MEMORIA-PC.md).
 */
internal class Nitidez private constructor(private val dados: ByteArray, val larg: Int, val alt: Int) {
    private val um = Mutex(); private var fechada = false; private var guardada: Image? = null; private var de = 0
    private fun reduzida(amostra: Int): Image {
        guardada?.let { if (de == amostra) return it; if (de < amostra) return metades(it, de, amostra).also { n -> troca(n, amostra) } } // já há uma maior: não abre o arquivo de novo
        val inteira = try { pinta(larg, alt) { c -> Image.makeFromEncoded(dados).use { c.drawImage(it, 0f, 0f) } } } finally { Graphics.purgeResourceCache() }
        return metades(inteira, 1, amostra).also { troca(it, amostra); if (it !== inteira) inteira.close() }
    }
    private fun troca(i: Image, a: Int) { guardada?.close(); guardada = i; de = a }
    private fun pinta(w: Int, h: Int, f: (Canvas) -> Unit): Image { val b = Bitmap(); check(b.allocN32Pixels(w, h, true)); Canvas(b).use(f); b.setImmutable() /* parada, a imagem usa os pontos dela em vez de copiar */; return Image.makeFromBitmap(b).also { b.close() } }
    /** De metade em metade: cada ponto é a média de quatro, e a letra miúda não some. */
    private fun metades(i: Image, a: Int, ate: Int): Image { var x = i; var n = a
        while (n < ate) { val w = maxOf(1, x.width / 2); val h = maxOf(1, x.height / 2); val m = pinta(w, h) { it.drawImageRect(x, Rect.makeWH(w * 2f, h * 2f), Rect.makeWH(w.toFloat(), h.toFloat()), SamplingMode.LINEAR, null, true) }; if (x !== i) x.close(); x = m; n *= 2 }
        return x }
    /** Em pontos da imagem. amostra: 1, 2, 4... um ponto a cada tantos. Nulo: não deu, e fica a imagem de baixo. */
    suspend fun pedaco(x: Int, y: Int, x2: Int, y2: Int, amostra: Int): ImageBitmap? = withContext(Dispatchers.IO) { um.withLock { if (fechada) null else runCatching {
        val i = reduzida(amostra); val a = x / amostra; val b = y / amostra; val w = (minOf(i.width, (x2 + amostra - 1) / amostra) - a).coerceAtLeast(1); val h = (minOf(i.height, (y2 + amostra - 1) / amostra) - b).coerceAtLeast(1)
        Bitmap().also { p -> check(p.allocN32Pixels(w, h, true)); Canvas(p).use { it.drawImageRect(i, Rect.makeXYWH(a.toFloat(), b.toFloat(), w.toFloat(), h.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), SamplingMode.DEFAULT, null, true) }; p.setImmutable() }.asComposeImageBitmap()
    }.getOrNull() } }
    suspend fun fecha() = withContext(Dispatchers.IO) { um.withLock { fechada = true; guardada?.close(); guardada = null } }
    /** Quanto ela segura agora, em bytes. */
    internal val presos: Long get() = guardada?.let { it.width * it.height * 4L } ?: 0L
    companion object { suspend fun abre(f: File): Nitidez? = withContext(Dispatchers.IO) { runCatching { val b = f.readBytes(); Image.makeFromEncoded(b).use { Nitidez(b, it.width, it.height) } }.getOrNull() } }
}
