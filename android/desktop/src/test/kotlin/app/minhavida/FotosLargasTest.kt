package app.minhavida

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.Kobo
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import kotlin.test.Test

/**
 * Para olhar, não para comparar: todas as telas do computador, com a barra e o painel, nos tamanhos de monitor que importam. Só roda com MV_LARGAS=<pasta>:
 *   MV_LARGAS=~/.hermes/cache/scratch/largas [MV_TAMANHOS=3440x1440,1366x768] [MV_SO=notas] ferramentas/bancada.sh compilar :desktop:test --rerun --tests '*FotosLargasTest*'
 * O tamanho aceita a escala do Windows depois do @: 3440x1440@125.
 */
@OptIn(ExperimentalTestApi::class)
class FotosLargasTest {
    init { ServidorDeConversas.servidor }
    @Test fun `todas as telas em cada monitor`() {
        val pasta = System.getenv("MV_LARGAS"); assumeTrue(!pasta.isNullOrEmpty(), "só quando pedem, com MV_LARGAS")
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Sao_Paulo")); File(pasta!!).mkdirs()
        val app = App(); app.getSharedPreferences("prefs", 0).edit().clear().commit(); app.getSharedPreferences("sessao", 0).edit().putString("t", "teste").commit(); CenaPc.dados(app); CenaPc.conversas()
        val hab = app.mv.sincronia.docs.value["habits"]?.get("items").lista()?.firstOrNull().obj()?.id.orEmpty()
        for (tam in (System.getenv("MV_TAMANHOS") ?: "3440x1440,2560x1080,1920x1080,1366x768,3440x1440@125").split(',')) {
            val (l, a) = tam.substringBefore('@').split('x').map { it.toInt() }; val escala = (tam.substringAfter('@', "100")).toFloat() / 100
            for ((r0, juntas) in CenaPc.telas.map { it to 1 } + listOf(2, 3, 5).map { Rota(Area.RAMI) to it }) {
                val r = if (r0.arg == "habito:1") Rota(r0.area, "habito:$hab") else r0
                val nome = r0.area.name.lowercase() + r0.arg.takeIf { it.isNotEmpty() }?.let { "-" + it.replace(':', '-').trimEnd('-') }.orEmpty() + if (juntas > 1) "-$juntas-juntas" else ""; if (System.getenv("MV_SO")?.split(',')?.any { it == nome || nome.startsWith("$it-") } == false) continue
                CenaPc.lado(app, juntas)
                runDesktopComposeUiTest(l, a) {
                    mainClock.autoAdvance = false
                    setContent { CompositionLocalProvider(LocalContext provides app, LocalDensity provides Density(escala)) { Kobo { CascaPc(remember { Navegador(listOf(Rota(Area.HOJE), r).distinct()) }) } } }
                    repeat(5) { mainClock.advanceTimeBy(16); Thread.sleep(90) }; repeat(2) { mainClock.advanceTimeBy(500, ignoreFrameDuration = true); Thread.sleep(60) } // poucos quadros: desenhar 5 milhões de pontos sem placa de vídeo é o que demora
                    val raizes = onAllNodes(isRoot()); val n = raizes.fetchSemanticsNodes().size
                    val img = raizes[0].captureToImage(); val b = org.jetbrains.skia.Surface.makeRasterN32Premul(l, a); val p = org.jetbrains.skia.Paint()
                    fun por(i: androidx.compose.ui.graphics.ImageBitmap) = b.canvas.drawImage(org.jetbrains.skia.Image.makeFromBitmap(i.asSkia()), 0f, 0f, p)
                    por(img); for (k in 1 until n) por(raizes[k].captureToImage()) // folhas e caixas ficam noutra camada
                    File(pasta, "$tam-$nome.png").writeBytes(b.makeImageSnapshot().encodeToData()!!.bytes)
                }
            }
        }
    }
    private fun androidx.compose.ui.graphics.ImageBitmap.asSkia() = org.jetbrains.skia.Bitmap().also { o -> val px = IntArray(width * height); readPixels(px); o.allocN32Pixels(width, height); val by = java.nio.ByteBuffer.allocate(px.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN); by.asIntBuffer().put(px); o.installPixels(by.array()) }
}
