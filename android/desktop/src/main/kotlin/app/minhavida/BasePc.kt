package app.minhavida

import android.content.Context
import android.content.Privado
import app.minhavida.dados.Mv
import java.io.File

object R { object font { const val dotgothic16 = 0; const val vt323 = 1; const val plexmono = 2; const val plexmono_medio = 3; internal val arquivos = listOf("dotgothic16.ttf", "vt323.ttf", "plexmono.ttf", "plexmono_medio.ttf") } }

object BuildConfig {
    /** MV_TESTE=http://127.0.0.1:8790 usa o servidor de demonstração, com os dados em outra pasta. */
    private val teste: String? = System.getenv("MV_TESTE")?.takeIf { Regex("^http://127\\.0\\.0\\.1:\\d+$").matches(it) }
    val TESTE = teste != null
    val SERVIDOR: String = teste ?: "https://minha-vida.minha-vida-app.workers.dev"
    val VERSION_NAME: String = System.getProperty("mv.versao") ?: "1.0.0"
    const val VERSION_CODE = 1
}

private fun pasta(xdg: String, padrao: String) = Privado.pasta(File(System.getenv("MV_PASTA")?.let { "$it/$padrao" } ?: ((System.getenv(xdg)?.takeIf { it.startsWith("/") } ?: (System.getProperty("user.home") + "/" + padrao)) + "/minha-vida" + if (BuildConfig.TESTE) "-teste" else "")))

class App : Context(pasta("XDG_DATA_HOME", ".local/share"), pasta("XDG_CACHE_HOME", ".cache")) { val mv: Mv by lazy { Mv(this) } }
class MainActivity
