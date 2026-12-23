package app.minhavida.avisos

import android.content.Context
import app.minhavida.App

/** Avisos na área de notificações do GNOME, enquanto o programa está aberto ou minimizado. */
object Avisos {
    fun permitido(c: Context) = true
    fun canais(c: Context) {}
    suspend fun registrar(app: App): String? = null
    suspend fun desligar(app: App) {}
    fun limpar(c: Context, conversa: String) {}
    fun limparAgente(c: Context, agente: String) {}
    fun mostrar(titulo: String, texto: String) { runCatching { ProcessBuilder("notify-send", "-a", "Minha Vida", "-i", "minha-vida", "--", titulo, texto).start() } }
}
