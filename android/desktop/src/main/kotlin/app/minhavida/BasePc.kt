package app.minhavida

import android.content.Context
import android.content.Privado
import app.minhavida.dados.Mv
import app.minhavida.pc.Sistema

object R { object font { const val dotgothic16 = 0; const val vt323 = 1; const val plexmono = 2; const val plexmono_medio = 3
    /* do app novo (../novo/src/main/res/font) */ const val hanken_400 = 4; const val hanken_500 = 5; const val hanken_600 = 6; const val kaisei_500 = 7; const val plexmono_700 = 8
    internal val arquivos = listOf("dotgothic16.ttf", "vt323.ttf", "plexmono.ttf", "plexmono_medio.ttf", "hanken_400.ttf", "hanken_500.ttf", "hanken_600.ttf", "kaisei_500.ttf", "plexmono_700.ttf") } }

object BuildConfig {
    /** MV_TESTE=http://127.0.0.1:8790 usa o servidor de demonstração, com os dados em outra pasta. */
    private val teste: String? = (System.getProperty("mv.teste") ?: System.getenv("MV_TESTE"))?.takeIf { Regex("^http://127\\.0\\.0\\.1:\\d+$").matches(it) }
    val TESTE = teste != null
    val SERVIDOR: String = teste ?: "https://minha-vida.minha-vida-app.workers.dev"
    val VERSION_NAME: String = System.getProperty("mv.versao") ?: "1.0.0"
    /** MV_NOVO=1 (ou --novo na linha de comando) abre o app novo ao lado do de sempre, com os dados em outra pasta, até o Artur aprovar a troca. */
    val AO_LADO = (System.getProperty("mv.novo") ?: System.getenv("MV_NOVO")) == "1"
    /** As telas novas. MV_TROCA=1 (gradlew -Pmv.troca=1): elas no lugar das de sempre, com o nome, a pasta de dados, o login e a atualização do programa atual. */
    val NOVO = AO_LADO || (System.getProperty("mv.troca") ?: System.getenv("MV_TROCA")) == "1"
    /** Sempre vazio aqui, até no app novo: o login do computador volta por uma porta, e o servidor recusa porta e nome de app juntos. */
    const val APP = ""
    val VERSION_CODE: Int = System.getProperty("mv.codigo")?.toIntOrNull() ?: 1
}

private fun pasta(cache: Boolean) = Privado.pasta(Sistema.pasta(cache, BuildConfig.TESTE, novo = BuildConfig.AO_LADO))

class App : Context(pasta(false), pasta(true)) { val mv: Mv by lazy { Mv(this) } }
class MainActivity
