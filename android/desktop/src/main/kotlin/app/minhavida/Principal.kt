package app.minhavida

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.Kobo

fun main() = application {
    val app = remember { App() }
    Window(::exitApplication, rememberWindowState(size = DpSize(1366.dp, 860.dp)), title = "Minha Vida") {
        CompositionLocalProvider(LocalContext provides app) { Kobo { Box(Modifier.fillMaxSize()) { Casca(remember { Navegador() }) } } }
    }
}
