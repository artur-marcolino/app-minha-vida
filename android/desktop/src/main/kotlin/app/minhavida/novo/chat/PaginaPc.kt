package app.minhavida.novo.chat

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import app.minhavida.nucleo.*
import app.minhavida.pc.AjudanteDaPagina
import java.awt.Canvas
import java.io.File

/* O motor do computador: o que já vem no sistema (WebKitGTK no Ubuntu, WebView2 no Windows 11), num programa à parte (AjudanteDaPagina), que se desenha dentro desta área da janela. O par do celular: novo/.../novo/chat/PaginaNoCelular.kt. */

@Composable internal fun MotorDaPagina(arquivo: File, rede: Boolean, modifier: Modifier, fala: (DaPagina, String) -> Unit) {
    val f = rememberUpdatedState(fala)
    val area = remember { object : Canvas() {
        var quem: AjudanteDaPagina? = null
        override fun addNotify() { super.addNotify(); background = java.awt.Color.WHITE; java.awt.EventQueue.invokeLater { if (isDisplayable && quem == null) quem = AjudanteDaPagina(this, arquivo, rede) { q, s -> java.awt.EventQueue.invokeLater { if (quem != null) f.value(q, s) } } } }
        override fun removeNotify() { fecha(); super.removeNotify() }
        fun fecha() { val x = quem; quem = null; x?.fechar() }
    } }
    DisposableEffect(area) { onDispose { area.fecha() } }
    SwingPanel(background = Color.White, factory = { area }, modifier = modifier)
}
