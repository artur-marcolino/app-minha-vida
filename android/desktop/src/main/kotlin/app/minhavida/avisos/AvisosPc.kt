package app.minhavida.avisos

import android.content.Context
import app.minhavida.App
import app.minhavida.pc.Sistema
import java.awt.EventQueue
import java.awt.SystemTray
import java.awt.TrayIcon

/** Avisos do sistema enquanto o programa está aberto ou minimizado: área de notificações do GNOME ou do Windows. */
object Avisos {
    fun permitido(c: Context) = true
    fun canais(c: Context) {}
    suspend fun registrar(app: App): String? = null
    suspend fun desligar(app: App) {}
    fun limpar(c: Context, conversa: String) {}
    fun limparAgente(c: Context, agente: String) {}
    /** aoTocar só funciona no Windows: o notify-send não espera o toque. */
    fun mostrar(titulo: String, texto: String, aoTocar: () -> Unit = {}) {
        if (Sistema.WINDOWS) EventQueue.invokeLater { runCatching { noWindows(titulo, texto, aoTocar) }.onFailure { System.err.println("W/Avisos: $it") } }
        else runCatching { ProcessBuilder("notify-send", "-a", "Minha Vida", "-i", "minha-vida", "--", titulo, texto).start() }
    }

    /** O Windows só aceita aviso de quem tem ícone perto do relógio. Ele entra no primeiro aviso, e clicar nele também traz a janela. */
    private var icone: TrayIcon? = null; private var tocar: () -> Unit = {}
    private fun noWindows(titulo: String, texto: String, aoTocar: () -> Unit) {
        val i = icone ?: TrayIcon(javax.imageio.ImageIO.read(Avisos::class.java.classLoader.getResource("icone.png")), "Minha Vida").apply { isImageAutoSize = true; addActionListener { tocar() }; SystemTray.getSystemTray().add(this); icone = this }
        tocar = aoTocar; i.displayMessage(titulo, texto, TrayIcon.MessageType.NONE); System.err.println("I/Avisos: aviso entregue ao Windows")
    }
}
