package app.minhavida.novo

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import app.minhavida.App
import app.minhavida.naoPintar
import app.minhavida.pintando
import app.minhavida.sossega
import app.minhavida.dados.Http
import app.minhavida.novo.base.*
import app.minhavida.pc.Sistema
import com.github.takahirom.roborazzi.*
import io.github.takahirom.roborazzi.captureRoboImage
import org.junit.jupiter.api.Assumptions.assumeTrue

/** Foto de tela do app novo no computador. A área herda e escreve uma linha por foto (veja VitrinePcTest). Só no notebook: a letra sai um pouco diferente em cada sistema. */
@OptIn(ExperimentalTestApi::class, ExperimentalRoborazziApi::class)
abstract class FotoDoNovoPc {
    fun foto(nome: String, inicio: String, vararg p: Pair<String, Any?>, dados: String? = null, areas: List<Area> = AREAS, escuro: Boolean = false, larg: Int = 1366, alt: Int = 820, antes: (Casca) -> Unit = {}) {
        assumeTrue(!Sistema.WINDOWS && System.getenv("CI") == null, "só no notebook")
        val app = App(); app.getSharedPreferences("prefs", 0).edit().putString("novo.tema", if (escuro) "ESCURO" else "CLARO").commit(); if (dados != null) semear(app, app.mv, dados); lateinit var c: Casca
        val mudo = okhttp3.OkHttpClient.Builder().addInterceptor { throw java.io.IOException("foto não usa a rede") }.build(); for (n in listOf("cliente", "aoVivo")) Http::class.java.getDeclaredField(n).apply { isAccessible = true }.set(app.mv.http, mudo)
        runDesktopComposeUiTest(larg, alt) { naoPintar()
            mainClock.autoAdvance = false; val a = Aparencia(app, app.mv.prefs)
            setContent { CompositionLocalProvider(LocalContext provides app, LocalMv provides app.mv) { ComAparencia(a) { c = rememberCasca(areas, inicio, true); CascaPc(c) } } }
            if (p.isNotEmpty()) c.trocar(inicio, *p)
            repeat(20) { mainClock.advanceTimeByFrame(); if (it % 5 == 0) sossega(40) }; antes(c); repeat(60) { mainClock.advanceTimeByFrame(); if (it % 10 == 0) sossega(20) }; sossega()
            pintando { onRoot().captureRoboImage("src/test/fotos/novo-$nome.png", RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(outputDirectoryPath = "build/fotos", changeThreshold = 0f))) }
        }
    }
}
