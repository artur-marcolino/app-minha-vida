package app.minhavida

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import app.minhavida.pc.Sistema
import app.minhavida.ui.Area
import app.minhavida.ui.Rota
import com.github.takahirom.roborazzi.*
import io.github.takahirom.roborazzi.captureRoboImage
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.util.TimeZone
import kotlin.test.Test

/** Uma foto por área em tamanho de computador (docs/nativo/FOTOS.md). Só no notebook. ZZZ fica de fora: a arte chega em outra hora a cada vez. */
@OptIn(ExperimentalTestApi::class, ExperimentalRoborazziApi::class)
class TelasTest {
    @Test fun `todas as areas no computador`() {
        assumeTrue(!Sistema.WINDOWS && System.getenv("CI") == null, "só no notebook")
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo")); System.setProperty("mv.teste", "http://127.0.0.1:1") // ninguém atende: como sem conexão
        val app = App(); app.getSharedPreferences("sessao", 0).edit().putString("t", "teste").commit(); CenaTelas.guardar(app, app.mv)
        val ruins = CenaTelas.TODAS.filter { it.area != Area.ZZZ }.mapNotNull { r -> runCatching { foto(app, r) }.exceptionOrNull()?.let { "${CenaTelas.nome(r)}: ${it.message}" } }
        kotlin.test.assertEquals(emptyList(), ruins)
    }
    private fun foto(app: App, r: Rota) = runDesktopComposeUiTest(1274, 900) { naoPintar()
        mainClock.autoAdvance = false
        setContent { CompositionLocalProvider(LocalContext provides app) { CenaTelas.Computador(r) } }
        repeat(25) { mainClock.advanceTimeByFrame(); Thread.sleep(12) }
        pintando { onAllNodes(isRoot()).onLast().captureRoboImage("src/test/fotos/pc-${CenaTelas.nome(r)}.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(outputDirectoryPath = "build/fotos", changeThreshold = 0f))) }
    }
}
