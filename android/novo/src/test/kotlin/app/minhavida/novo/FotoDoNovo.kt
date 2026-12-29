package app.minhavida.novo

import androidx.compose.runtime.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.minhavida.App
import app.minhavida.dados.Http
import app.minhavida.novo.base.*
import com.github.takahirom.roborazzi.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*

/**
 * Foto de tela do app novo no celular, sem emulador, claro e escuro. A área herda e escreve uma linha por foto (veja VitrineTest). 390 x 844, com as barras do Android do protótipo.
 * rede: respostas inventadas do servidor, para telas que leem dele (veja ChatFotosTest). Outra largura: @Config(qualifiers = "w360dp-h800dp-320dpi") em cima do teste. O normal é comparar; -Pmv.fotos=gravar troca as de referência, e só depois de abrir a imagem.
 */
@RunWith(ParameterizedRobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [36], application = App::class, qualifiers = "w390dp-h844dp-320dpi")
abstract class FotoDoNovo(private val escuro: Boolean) {
    @get:Rule val tela = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    lateinit var c: Casca

    /** nome: o do arquivo. p: os parâmetros da tela. dados: JSON para semear(). antes: o que fazer com a casca antes da foto (abrir folha, menu); quadros: quantos passam depois disso. */
    @OptIn(ExperimentalRoborazziApi::class)
    fun foto(nome: String, inicio: String, vararg p: Pair<String, Any?>, dados: String? = null, areas: List<Area> = AREAS, letra: Float = 1f, quadros: Int = 60, rede: ((String) -> String?)? = null, antes: () -> Unit = {}) {
        val app = RuntimeEnvironment.getApplication() as App; semRede(app, rede); app.mv.prefs.edit().putString("novo.tema", if (escuro) "ESCURO" else "CLARO").putFloat("novo.letra", letra).commit(); if (dados != null) semear(app, app.mv, dados)
        val a = Aparencia(app, app.mv.prefs); tela.mainClock.autoAdvance = false
        tela.setContent { CompositionLocalProvider(LocalMv provides app.mv) { ComAparencia(a) { c = rememberCasca(areas, inicio); CascaCelular(c) { MenuDaVitrine(it) } } } }
        if (p.isNotEmpty()) c.trocar(inicio, *p)
        ViewCompat.dispatchApplyWindowInsets(tela.activity.window.decorView, WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 64, 0, 0)).setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 48)).build())
        anda(50); antes(); anda(quadros)
        tela.onRoot().captureRoboImage("src/test/fotos/$nome-${if (escuro) "escuro" else "claro"}.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(outputDirectoryPath = "build/fotos", changeThreshold = 0f)))
    }
    /** O aviso de "um estado mudou" é um só para o processo e pode ficar preso no teste de antes: sem mandá-lo à mão, às vezes a tela desta foto não reagia. */
    fun anda(n: Int) = repeat(n) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); tela.mainClock.advanceTimeByFrame(); shadowOf(android.os.Looper.getMainLooper()).idle(); if (it % 10 == 0) Thread.sleep(15) }

    companion object { @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "escuro={0}") fun temas() = listOf(arrayOf<Any>(false), arrayOf<Any>(true)) }
}
/** Nenhum pedido sai daqui. rede: a resposta inventada (JSON) de cada caminho; nulo é como estar sem rede. */
internal fun semRede(app: App, rede: ((String) -> String?)? = null) { val c = okhttp3.OkHttpClient.Builder().addInterceptor { p ->
    val r = rede?.invoke(p.request().url.encodedPath) ?: throw java.io.IOException("foto não usa a rede")
    okhttp3.Response.Builder().request(p.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("ok").header("content-type", "application/json").body(r.toResponseBody()).build()
}.build(); for (n in listOf("cliente", "aoVivo")) Http::class.java.getDeclaredField(n).apply { isAccessible = true }.set(app.mv.http, c) }
