package android.speech.tts

import android.content.Context
import java.util.Locale
import java.util.concurrent.LinkedBlockingQueue

abstract class UtteranceProgressListener { abstract fun onStart(u: String); abstract fun onDone(u: String); abstract fun onError(u: String) }

/** Voz do computador pelo speech-dispatcher (spd-say), que já vem no Ubuntu. */
class TextToSpeech(c: Context, aoIniciar: (Int) -> Unit) {
    private class Fala(val texto: String, val id: String?)
    private val fila = LinkedBlockingQueue<Fala>(); @Volatile private var agora: Process? = null; private var lingua = "pt-BR"; private var ritmo = 0; private var ouvinte: UtteranceProgressListener? = null
    init {
        Thread {
            aoIniciar(if (runCatching { ProcessBuilder("spd-say", "--version").redirectErrorStream(true).start().waitFor() == 0 }.getOrDefault(false)) SUCCESS else ERROR)
            while (true) { val f = fila.take(); f.id?.let { ouvinte?.onStart(it) }
                // o texto vai pela entrada, não pela linha de comando
                val ok = runCatching { val p = ProcessBuilder("spd-say", "--wait", "--pipe-mode", "-l", lingua, "-r", "$ritmo").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start(); agora = p; p.outputStream.use { it.write(f.texto.encodeToByteArray()) }; p.waitFor() == 0 }.getOrDefault(false)
                agora = null; f.id?.let { if (ok) ouvinte?.onDone(it) else ouvinte?.onError(it) } }
        }.apply { isDaemon = true; name = "voz" }.start()
    }
    fun setLanguage(l: Locale): Int { lingua = l.toLanguageTag(); return LANG_AVAILABLE }
    fun setSpeechRate(r: Float): Int { ritmo = ((r - 1) * 100).toInt(); return SUCCESS }
    fun setOnUtteranceProgressListener(o: UtteranceProgressListener): Int { ouvinte = o; return SUCCESS }
    fun speak(t: CharSequence, modo: Int, p: Any?, id: String?): Int { if (modo == QUEUE_FLUSH) stop(); fila.add(Fala(t.toString(), id)); return SUCCESS }
    fun stop(): Int { fila.clear(); if (agora != null) { runCatching { ProcessBuilder("spd-say", "--cancel").start() }; agora?.destroy() }; return SUCCESS }
    fun shutdown() { stop() }
    companion object { const val SUCCESS = 0; const val ERROR = -1; const val QUEUE_FLUSH = 0; const val QUEUE_ADD = 1; const val LANG_AVAILABLE = 0 }
}
