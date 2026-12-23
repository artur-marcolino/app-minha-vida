package androidx.activity.compose

import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.*

/** Quem trata o Voltar: o último que entrou e está ligado. No computador é o Esc e o botão lateral do mouse. */
object Voltar {
    internal class Dono(var ligado: Boolean, var f: () -> Unit); internal val donos = ArrayList<Dono>()
    fun voltar(): Boolean { val d = donos.lastOrNull { it.ligado } ?: return false; d.f(); return true }
}
@Composable fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val d = remember { Voltar.Dono(enabled, onBack) }; SideEffect { d.ligado = enabled; d.f = onBack }
    DisposableEffect(d) { Voltar.donos += d; onDispose { Voltar.donos -= d } }
}
@Composable fun <I, O> rememberLauncherForActivityResult(c: ActivityResultContract<I, O>, f: (O) -> Unit): ActivityResultLauncher<I> {
    val ult = rememberUpdatedState(f); val con = rememberUpdatedState(c)
    return remember { ActivityResultLauncher { i -> con.value.pedir(i) { ult.value(it) } } }
}
