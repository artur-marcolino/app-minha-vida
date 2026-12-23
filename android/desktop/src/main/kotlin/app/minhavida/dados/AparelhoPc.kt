package app.minhavida.dados

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties
import app.minhavida.App
import kotlinx.coroutines.*
import java.net.NetworkInterface

const val NO_COMPUTADOR = true

/** O Java não avisa quando a rede volta: olha a cada 10 s se apareceu uma interface ligada. */
fun aoVoltarARede(ctx: Context, f: () -> Unit) {
    fun ligada() = runCatching { NetworkInterface.getNetworkInterfaces().asSequence().any { it.isUp && !it.isLoopback && it.inetAddresses.hasMoreElements() } }.getOrDefault(true)
    CoroutineScope(Dispatchers.IO).launch { var antes = ligada(); while (true) { delay(10_000); val a = ligada(); if (a && !antes) withContext(Dispatchers.Main) { f() }; antes = a } }
}
/** No computador, fechar a janela já espera o envio (Principal.kt); minimizada, o programa segue ligado e envia sozinho. */
fun enviarDepois(app: App) {}
fun telaToda() = DialogProperties(usePlatformDefaultWidth = false)
@Composable fun BarrasEscuras() {}
