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
    /** A imagem aberta e aproximada: os pontos são os do arquivo, a inteira existe só enquanto ele a olha, e fechar solta tudo. */
    @Test fun aproximarMostraOsPontosDoArquivoEFecharSolta() = runBlocking {
        val f = java.io.File.createTempFile("prancha", ".png").apply { writeBytes(prancha()); deleteOnExit() }; Graphics.purgeResourceCache(); val n = app.minhavida.novo.chat.Nitidez.abre(f)!!; assertTrue(n.larg == 2900 && n.alt == 7200 && n.presos == 0L, "abrir só lê o tamanho")
        val longe = n.pedaco(0, 0, 2900, 7200, 8)!!; assertTrue(longe.width in 362..363 && longe.height == 900, "de longe, reduzida: ${longe.width} x ${longe.height}"); assertTrue(n.presos shr 20 < 4, "de longe, presos: ${n.presos shr 20} MB")
        val perto = n.pedaco(90, 90, 1290, 890, 1)!!; assertTrue(perto.width == 1200 && perto.height == 800); val m = androidx.compose.ui.graphics.PixelMap(IntArray(1200 * 800).also { perto.readPixels(it) }, 1200, 800, 0, 1200); val azul = androidx.compose.ui.graphics.Color(0xFF3366CC)
        assertTrue(m[10, 10] == azul && m[909, 700] == azul && m[9, 50] != azul && m[910, 50] != azul, "a beira do quadrado cai no ponto exato: ${m[9, 50]} ${m[10, 10]} ${m[909, 700]} ${m[910, 50]}"); assertTrue(n.presos shr 20 in 70..90, "de perto, só uma inteira: ${n.presos shr 20} MB")
        n.pedaco(0, 0, 2900, 7200, 8); assertTrue(n.presos shr 20 < 4, "afastou, soltou: ${n.presos shr 20} MB"); n.fecha(); assertTrue(n.presos == 0L && n.pedaco(0, 0, 10, 10, 1) == null, "fechada"); assertTrue((Graphics.resourceCacheTotalUsed shr 20) < 4, "o Skia não prendeu: ${Graphics.resourceCacheTotalUsed shr 20} MB")
    }
}
