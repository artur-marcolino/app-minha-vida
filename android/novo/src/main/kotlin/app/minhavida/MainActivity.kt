package app.minhavida

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.minhavida.dados.abrirLogin
import app.minhavida.dados.mensagemLogin
import app.minhavida.novo.AppNovo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val mv get() = (application as App).mv
    /** Para onde um toque em notificação ou atalho manda: "RAMI|conversa:abc". */
    private val destino = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val s = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT); enableEdgeToEdge(s, s)
        window.isNavigationBarContrastEnforced = false // os três botões do Android ficam sobre a cor do app, sem faixa
        if (savedInstanceState == null) tratar(intent)
        setContent { AppNovo(application as App, destino) { if (!abrirLogin(this, mv)) mv.recadoLogin.value = "Este aparelho não tem navegador para fazer o login." } }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); tratar(intent) }
    override fun onStart() { super.onStart(); mv.apareceu() }
    override fun onStop() { mv.sumiu(); super.onStop() }

    private fun tratar(i: Intent?) {
        i ?: return
        i.getStringExtra("destino")?.let { destino.value = it }
        val u = i.data ?: return
        if (u.scheme != BuildConfig.ESQUEMA || u.path != "/entrar") return // ao lado do atual, cada app tem o seu endereço
        u.getQueryParameter("codigo")?.takeIf { it.length in 20..200 }?.let { c -> mv.escopo.launch { mv.entrarComCodigo(c) } }
        u.getQueryParameter("erro")?.let { mv.recadoLogin.value = mensagemLogin(it) }
    }
}
