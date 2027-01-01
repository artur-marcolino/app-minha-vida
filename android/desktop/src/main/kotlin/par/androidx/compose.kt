package androidx.compose.ui.platform

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

val LocalContext = staticCompositionLocalOf<Context> { error("sem contexto") }
class VistaPc { fun performHapticFeedback(f: Int) = false }
val LocalView = staticCompositionLocalOf { VistaPc() }

/** Só a largura da tela, que é o que as telas do celular perguntam. No computador quem decide o arranjo é a janela, e não isto. */
class ConfiguracaoDaTela(val screenWidthDp: Int)
val LocalConfiguration = androidx.compose.runtime.staticCompositionLocalOf { ConfiguracaoDaTela(411) }
