package app.minhavida

import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.minhavida.dados.Conversas
import app.minhavida.dados.Http
import app.minhavida.ui.Rota
import com.github.takahirom.roborazzi.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*
import java.util.TimeZone

/** Nenhum pedido sai daqui: o endereço de teste é o mesmo do servidor dos roteiros, que pode estar no ar agora por causa de outra rodada. */
internal fun semRede(app: App) {
    val c = okhttp3.OkHttpClient.Builder().addInterceptor { throw java.io.IOException("foto não usa a rede") }.build()
    for (n in listOf("cliente", "aoVivo")) Http::class.java.getDeclaredField(n).apply { isAccessible = true }.set(app.mv.http, c)
}

/** Uma foto por área, com a barra de baixo, numa tela comprida para caber a página inteira; e algumas em celular estreito com letra grande (docs/nativo/FOTOS.md). */
@RunWith(ParameterizedRobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [36], application = App::class, qualifiers = "w411dp-h1700dp-240dpi")
class TelasTest(private val nome: String, private val rota: Rota) {
    @get:Rule val tela = createComposeRule()
    init { TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo")) }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun foto(arquivo: String, letra: Float = 1f) {
        val app = RuntimeEnvironment.getApplication() as App; RuntimeEnvironment.setFontScale(letra)
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        CenaTelas.por(app.mv, "_logado", true)
        Conversas::class.java.getDeclaredField("unica").apply { isAccessible = true }.set(null, null)
        semRede(app); CenaTelas.guardar(app, app.mv)
        tela.mainClock.autoAdvance = false
        tela.setContent { CenaTelas.Celular(rota) }
        repeat(25) { tela.mainClock.advanceTimeByFrame(); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(12) } // contas feitas fora da tela (Estudos, ZZZ) têm de chegar
        tela.onRoot().captureRoboImage("src/test/fotos/$arquivo.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(outputDirectoryPath = "build/fotos", changeThreshold = 0f)))
    }
    @Test fun celular() = foto("tela-$nome")
    @Test @Config(qualifiers = "w320dp-h1900dp-240dpi") fun estreitaELetraGrande() = foto("estreita-$nome", 1.3f)

    companion object { @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}") fun telas() = CenaTelas.TODAS.map { arrayOf(CenaTelas.nome(it), it) } }
}
