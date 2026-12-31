package app.minhavida.novo

import android.os.Looper
import androidx.compose.ui.test.*
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.minhavida.App
import app.minhavida.dados.Mv
import com.github.takahirom.roborazzi.*
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.security.Security

/** A tela de entrar quando o cofre do Android não abre a conta: o app inteiro começa assim, diz o que houve e sai sozinho dela quando o cofre volta. */
class EntrarFotosTest(private val escuro: Boolean) : FotoDoNovo(escuro) {
    @After fun depois() { Security.removeProvider("AndroidKeyStore") }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun fechada(nome: String, letra: Float = 1f) {
        Security.removeProvider("AndroidKeyStore"); Security.addProvider(Cofre.provedor); Cofre.fora = false; Cofre.chaves.clear(); val app = RuntimeEnvironment.getApplication() as App
        fun renasce() { app.mv.escopo.cancel(); App::class.java.getDeclaredField("mv").apply { isAccessible = true }.set(app, Mv(app)); semRede(app) }
        renasce(); app.mv.sessao.token = "conta-de-mentira"; app.mv.prefs.edit().putString("eu", "{}").putString("novo.tema", if (escuro) "ESCURO" else "CLARO").putFloat("novo.letra", letra).commit()
        Cofre.fora = true; renasce(); app.mv.apareceu(); assertFalse(app.mv.logado.value)
        tela.mainClock.autoAdvance = false; tela.setContent { AppNovo(app, MutableStateFlow(null)) { } }
        ViewCompat.dispatchApplyWindowInsets(tela.activity.window.decorView, WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 64, 0, 0)).setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 48)).build())
        anda(90); tela.onNodeWithText("Não consegui abrir a sua conta agora", substring = true).assertIsDisplayed(); tela.onNodeWithText("Entrar com o Google").assertIsDisplayed().assertIsEnabled()
        tela.onRoot().captureRoboImage("src/test/fotos/$nome-${if (escuro) "escuro" else "claro"}.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(outputDirectoryPath = "build/fotos", changeThreshold = 0f)))
        Cofre.fora = false; val fim = System.nanoTime() + 20_000_000_000; while (!app.mv.logado.value && System.nanoTime() < fim) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1)); Thread.sleep(20) }
        assertTrue("o cofre voltou e a tela de entrar ficou", app.mv.logado.value); assertNull(app.mv.recadoLogin.value)
    }
    @Test fun contaFechada() = fechada("entrar-conta-fechada")
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun estreitaLetraGrande() = fechada("entrar-conta-fechada-360-grande", 1.3f)
}
