package app.minhavida

import android.content.Context
import android.content.Privado
import app.minhavida.dados.Mv
import app.minhavida.pc.Sistema

object R { object font { const val dotgothic16 = 0; const val vt323 = 1; const val plexmono = 2; const val plexmono_medio = 3; internal val arquivos = listOf("dotgothic16.ttf", "vt323.ttf", "plexmono.ttf", "plexmono_medio.ttf") } }

object BuildConfig {
    /** MV_TESTE=http://127.0.0.1:8790 usa o servidor de demonstração, com os dados em outra pasta. */
    private val teste: String? = (System.getProperty("mv.teste") ?: System.getenv("MV_TESTE"))?.takeIf { Regex("^http://127\\.0\\.0\\.1:\\d+$").matches(it) }
    val TESTE = teste != null
    val SERVIDOR: String = teste ?: "https://minha-vida.minha-vida-app.workers.dev"
    val VERSION_NAME: String = System.getProperty("mv.versao") ?: "1.0.0"
    val VERSION_CODE: Int = System.getProperty("mv.codigo")?.toIntOrNull() ?: 1
}

private fun pasta(cache: Boolean) = Privado.pasta(Sistema.pasta(cache, BuildConfig.TESTE))

class App : Context(pasta(false), pasta(true)) { val mv: Mv by lazy { Mv(this) } }
class MainActivity
