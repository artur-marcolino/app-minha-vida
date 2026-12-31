package androidx.compose.ui.platform

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

val LocalContext = staticCompositionLocalOf<Context> { error("sem contexto") }
class VistaPc { fun performHapticFeedback(f: Int) = false }
val LocalView = staticCompositionLocalOf { VistaPc() }
