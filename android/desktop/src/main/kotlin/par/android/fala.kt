package android.speech.tts

import android.content.Context
import app.minhavida.pc.Sistema
import app.minhavida.pc.Windows
import java.util.Base64
import java.util.Locale
import java.util.concurrent.LinkedBlockingQueue

abstract class UtteranceProgressListener { abstract fun onStart(u: String); abstract fun onDone(u: String); abstract fun onError(u: String) }

/** Voz do computador: speech-dispatcher (spd-say), que já vem no Ubuntu, ou a voz em português do Windows. */
class TextToSpeech(c: Context, aoIniciar: (Int) -> Unit) {
    private class Fala(val texto: String, val id: String?)
    private val fila = LinkedBlockingQueue<Fala>(); @Volatile private var agora: Process? = null; private var lingua = "pt-BR"; private var ritmo = 0; private var ouvinte: UtteranceProgressListener? = null
    init {
        Thread {
            aoIniciar(if (if (Sistema.WINDOWS) ligarWindows() != null else runCatching { ProcessBuilder("spd-say", "--version").redirectErrorStream(true).start().waitFor() == 0 }.getOrDefault(false)) SUCCESS else ERROR)
            while (true) { val f = fila.take(); f.id?.let { ouvinte?.onStart(it) }
                val ok = runCatching { if (Sistema.WINDOWS) dizerWindows(f.texto) else dizerLinux(f.texto) }.getOrDefault(false)
                f.id?.let { if (ok) ouvinte?.onDone(it) else ouvinte?.onError(it) } }
        }.apply { isDaemon = true; name = "voz" }.start()
    }
    // o texto vai pela entrada, não pela linha de comando
    private fun dizerLinux(t: String): Boolean = try { val p = ProcessBuilder("spd-say", "--wait", "--pipe-mode", "-l", lingua, "-r", "$ritmo").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start(); agora = p; p.outputStream.use { it.write(t.encodeToByteArray()) }; p.waitFor() == 0 } finally { agora = null }
    /** O PowerShell leva quase um segundo para abrir: um só atende todas as frases, e parar é fechá-lo. */
    private fun ligarWindows(): Process? = agora?.takeIf { it.isAlive } ?: runCatching {
        val p = Windows.powershell("fala", mapOf("MV_RITMO" to "${(ritmo / 10).coerceIn(-10, 10)}")).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        if (p.inputReader().readLine() == "pronto") p.also { agora = it } else { p.destroy(); null }
    }.getOrNull()
    private fun dizerWindows(t: String): Boolean { val p = ligarWindows() ?: return false; p.outputStream.run { write((Base64.getEncoder().encodeToString(t.encodeToByteArray()) + "\n").encodeToByteArray()); flush() }; return p.inputReader().readLine() == "ok" }
    fun setLanguage(l: Locale): Int { lingua = l.toLanguageTag(); return LANG_AVAILABLE }
    fun setSpeechRate(r: Float): Int { ritmo = ((r - 1) * 100).toInt(); return SUCCESS }
    fun setOnUtteranceProgressListener(o: UtteranceProgressListener): Int { ouvinte = o; return SUCCESS }
    fun speak(t: CharSequence, modo: Int, p: Any?, id: String?): Int { if (modo == QUEUE_FLUSH) stop(); fila.add(Fala(t.toString(), id)); return SUCCESS }
    fun stop(): Int { fila.clear(); agora?.let { if (!Sistema.WINDOWS) runCatching { ProcessBuilder("spd-say", "--cancel").start() }; it.destroy() }; return SUCCESS }
    fun shutdown() { stop() }
    companion object { const val SUCCESS = 0; const val ERROR = -1; const val QUEUE_FLUSH = 0; const val QUEUE_ADD = 1; const val LANG_AVAILABLE = 0 }
}
