package app.minhavida

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.minhavida.ui.*
import app.minhavida.ui.kobo.Kobo
import app.minhavida.ui.kobo.LocalMv
import app.minhavida.ui.telas.TelaEntrar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val mv get() = (application as App).mv
    /** Para onde um toque em notificação ou atalho manda: "RAMI|conversa:abc". */
    private val destino = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val escuro = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(escuro, escuro)
        if (savedInstanceState == null) tratar(intent)
        setContent {
            Kobo {
                val logado by LocalMv.current.logado.collectAsState()
                if (!logado) TelaEntrar(aoEntrar = { abrir(mv.enderecoLogin()) }) else {
                    val nav = rememberSaveable(saver = Navegador.Guarda) { Navegador() }
                    val d by destino.collectAsState()
                    LaunchedEffect(d) { d?.let { x -> runCatching { nav.ir(Area.valueOf(x.substringBefore('|')), x.substringAfter('|', "")) }; destino.value = null } }
                    Casca(nav)
                }
            }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); tratar(intent) }
    override fun onStart() { super.onStart(); mv.apareceu() }
    override fun onStop() { mv.sumiu(); super.onStop() }

    private fun tratar(i: Intent?) {
        i ?: return
        i.getStringExtra("destino")?.let { destino.value = it }
        val u = i.data ?: return
        if (u.scheme != "app.minhavida" || u.path != "/entrar") return
        u.getQueryParameter("codigo")?.takeIf { it.length in 20..200 }?.let { c -> mv.escopo.launch { mv.entrarComCodigo(c) } }
        u.getQueryParameter("erro")?.let { mv.recadoLogin.value = when (it) { "cancelado" -> "Login cancelado."; "acesso" -> "Esta conta não é a dona do app."; "conta" -> "O Google não confirmou o e-mail desta conta."; else -> "O login não terminou. Tente de novo." } }
    }
    private fun abrir(url: String) {
        try { CustomTabsIntent.Builder().setShareState(CustomTabsIntent.SHARE_STATE_OFF).build().launchUrl(this, Uri.parse(url)) }
        catch (e: android.content.ActivityNotFoundException) { mv.recadoLogin.value = "Este aparelho não tem navegador para fazer o login." }
    }
}
