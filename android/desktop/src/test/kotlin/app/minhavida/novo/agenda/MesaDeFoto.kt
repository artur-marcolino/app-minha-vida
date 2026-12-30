package app.minhavida.novo.agenda

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.minhavida.App
import app.minhavida.naoPintar
import app.minhavida.pintando
import app.minhavida.sossega
import app.minhavida.dados.Http
import app.minhavida.novo.*
import app.minhavida.novo.base.*
import app.minhavida.pc.Sistema
import com.github.takahirom.roborazzi.*
import io.github.takahirom.roborazzi.captureRoboImage
import org.junit.jupiter.api.Assumptions.assumeTrue

/** Uma janela do computador com o App à mão, para semear antes, mexer com mouse e teclado e fotografar quantas vezes quiser. Usada pela Agenda e pelas Notas. */
@OptIn(ExperimentalTestApi::class, ExperimentalRoborazziApi::class)
class MesaDeFoto(val u: ComposeUiTest, val app: App, val c: Casca) {
    fun anda(n: Int = 40) = repeat(n) { u.mainClock.advanceTimeByFrame(); if (it % 10 == 0 || it == n - 1) sossega(15) }
    /** Espera a tela chegar lá, no máximo 10 s: com o notebook cheio, o tempo contado em quadros acaba antes de a tela carregar. */
    fun ate(f: () -> Boolean): Boolean { repeat(200) { if (f()) return true; anda(10); Thread.sleep(35) }; return f() }
    fun foto(nome: String) = u.pintando { u.onRoot().captureRoboImage("src/test/fotos/novo-$nome.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(outputDirectoryPath = "build/fotos", changeThreshold = 0f))) }
}
@OptIn(ExperimentalTestApi::class)
fun mesaDeFoto(inicio: String, vararg p: Pair<String, Any?>, dados: String? = null, escuro: Boolean = false, larg: Int = 1920, alt: Int = 1080, pintar: Boolean = false, antes: (App) -> Unit = {}, depois: (App) -> Unit = {}, f: MesaDeFoto.() -> Unit) {
    assumeTrue(!Sistema.WINDOWS && System.getenv("CI") == null, "só no notebook")
    val app = App(); app.getSharedPreferences("sessao", 0).edit().putString("t", "teste").commit() // com conta: antes, a cena só ficava certa porque outra prova deixava a dela na pasta de todos
    app.getSharedPreferences("prefs", 0).edit().clear().putString("novo.tema", if (escuro) "ESCURO" else "CLARO").commit(); if (dados != null) semear(app, app.mv, dados); antes(app); lateinit var c: Casca
    val mudo = okhttp3.OkHttpClient.Builder().addInterceptor { throw java.io.IOException("foto não usa a rede") }.build(); for (n in listOf("cliente", "aoVivo")) Http::class.java.getDeclaredField(n).apply { isAccessible = true }.set(app.mv.http, mudo)
    runDesktopComposeUiTest(larg, alt) { if (!pintar) naoPintar(); mainClock.autoAdvance = false; val a = Aparencia(app, app.mv.prefs)
        setContent { CompositionLocalProvider(LocalContext provides app, LocalMv provides app.mv) { ComAparencia(a) { c = rememberCasca(AREAS, "chat/inicio", true); CascaPc(c) } } }
        val m = MesaDeFoto(this, app, c); m.anda(10); depois(app); c.trocar(inicio, *p); m.anda(20); depois(app); m.anda(60); m.f() }
}
