package app.minhavida.pc

import app.minhavida.SoltaAInteira
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Graphics
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect

/** As pranchas dele têm uns 2900x7200 pontos: 80 MB abertas. A miniatura fica; a imagem inteira não pode ficar presa na memória. */
class MemoriaDeImagemTest {
    private fun prancha(): ByteArray { val b = Bitmap().apply { allocN32Pixels(2900, 7200) }; Canvas(b).drawRect(Rect.makeXYWH(100f, 100f, 900f, 900f), Paint().apply { color = 0xFF3366CC.toInt() }); return Image.makeFromBitmap(b).encodeToData(EncodedImageFormat.PNG)!!.bytes }
    private fun presoDepoisDeAbrir(l: ImageLoader): Int { val r = runBlocking { l.execute(ImageRequest.Builder(PlatformContext.INSTANCE).data(prancha()).size(208, 148).build()) }; assertTrue(r is SuccessResult, "abriu: $r"); assertTrue(r.image.width in 1..400, "veio no tamanho pedido: ${r.image.width}"); return (Graphics.resourceCacheTotalUsed shr 20).toInt() }

    @Test fun miniaturaNaoPrendeAImagemInteira() {
        val sem = presoDepoisDeAbrir(ImageLoader.Builder(PlatformContext.INSTANCE).build()); assertTrue(sem > 60, "sem o conserto o Skia prende a imagem inteira, senão esta prova não prova nada: $sem MB")
        val com = presoDepoisDeAbrir(ImageLoader.Builder(PlatformContext.INSTANCE).components { add(SoltaAInteira) }.build()); assertTrue(com < 4, "presos: $com MB")
    }
    @Test fun osDoisLeitoresDoAppSoltam() {
        val chat = app.minhavida.dados.leitorDeImagens(app.minhavida.App()) { okhttp3.OkHttpClient() }
        assertTrue(presoDepoisDeAbrir(chat) < 4, "o leitor da conversa"); app.minhavida.ligarImagens(); assertTrue(presoDepoisDeAbrir(coil3.SingletonImageLoader.get(PlatformContext.INSTANCE)) < 4, "o leitor das outras telas")
    }
}
