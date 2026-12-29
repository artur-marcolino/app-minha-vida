package app.minhavida.novo

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import app.minhavida.App
import app.minhavida.novo.base.*

/** Só na versão de teste: as peças comuns ao vivo, para provar gesto, teclado e fluidez. */
class VitrineActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); val s = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT); enableEdgeToEdge(s, s); CAIXA = CAIXA_DO_CHAT
        val mv = (application as App).mv; val tela = intent.getStringExtra("tela") ?: "vitrine/pecas"
        setContent { CompositionLocalProvider(LocalMv provides mv) { ComAparencia(remember { Aparencia(this, mv.prefs) }) { val c = rememberCasca(AREAS_DA_VITRINE, tela); CascaCelular(c) { MenuDaVitrine(it) } } } }
    }
}
