package app.minhavida.dados

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.*
import app.minhavida.nucleo.PT
import app.minhavida.pc.Sistema
import app.minhavida.nucleo.horaAgora
import app.minhavida.nucleo.novoId
import app.minhavida.nucleo.pedacosDeFala
import app.minhavida.nucleo.textoParaFala
import kotlinx.coroutines.*
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import javax.sound.sampled.*

/* Par de ConversasVoz.kt (Android): mesmas classes, mesmo comportamento, com o som do computador. */

/** Grava em WAV de 16 kHz. Ao concluir, o áudio espera na barra de escrita: só vai quando o dono manda enviar. */
class Gravador(private val cs: Conversas) {
    var gravandoEm by mutableStateOf<ConversaAberta?>(null); private set
    var tempo by mutableLongStateOf(0); private set
    var volume by mutableStateOf(List(BARRAS) { 0f }); private set
    private var linha: TargetDataLine? = null; private var arquivo: File? = null; private var inicio = 0L; private var trabalho: Job? = null
    @Volatile private var pico = 0

    fun comecar(c: ConversaAberta) {
        if (gravandoEm != null || c.enviando) return
        if (c.anexos.size >= MAX_ANEXOS) { c.recado = Recado("Máximo de $MAX_ANEXOS anexos por mensagem."); return }
        cs.leitor.parar(); cs.tocador.parar()
        val f = cs.anexador.novoArquivo("wav")
        val l = try { (AudioSystem.getLine(DataLine.Info(TargetDataLine::class.java, FORMATO)) as TargetDataLine).apply { open(FORMATO); start() } }
        catch (e: Exception) { f.delete(); c.recado = Recado("Não encontrei um microfone neste computador." + if (Sistema.WINDOWS) " Se ele existe, libere em Configurações, Privacidade, Microfone." else ""); return }
        linha = l; arquivo = f; inicio = agora(); tempo = 0; volume = List(BARRAS) { 0f }; gravandoEm = c; pico = 0
        trabalho = cs.mv.escopo.launch(Dispatchers.IO) {
            RandomAccessFile(f, "rw").use { r ->
                r.write(ByteArray(44)); val b = ByteArray(3200)
                while (isActive && l.isOpen) { val n = l.read(b, 0, b.size); if (n <= 0) break; r.write(b, 0, n); var p = 0; for (i in 0 until n - 1 step 2) p = maxOf(p, kotlin.math.abs((b[i + 1].toInt() shl 8) or (b[i].toInt() and 255))); pico = maxOf(pico, p) }
                r.seek(0); r.write(cabecalho(r.length().toInt() - 44))
            }
        }
        cs.mv.escopo.launch { while (gravandoEm === c && linha === l) { delay(90); tempo = agora() - inicio; val v = pico; pico = 0; volume = volume.drop(1) + Math.sqrt(minOf(v, 32767) / 32767.0).toFloat(); if (tempo > MAX_MS) parar() } }
    }
    fun parar(cancelar: Boolean = false) {
        val l = linha ?: return; val f = arquivo!!; val c = gravandoEm!!; val dur = agora() - inicio; val t = trabalho
        linha = null; gravandoEm = null
        cs.mv.escopo.launch {
            withContext(Dispatchers.IO) { runCatching { l.stop(); l.close() }; t?.join() }
            if (cancelar || dur < 600 || f.length() < 1000) { f.delete(); if (!cancelar) c.recado = Recado("Áudio curto demais."); return@launch }
            cs.anexador.por(c, Anexo(novoId(), "Áudio ${horaAgora().replace(':', 'h')}.wav", "audio/wav", f.length(), f, voz = true, dur = dur))
        }
    }
    companion object {
        const val BARRAS = 24; private const val MAX_MS = 300_000L; private val FORMATO = AudioFormat(16_000f, 16, 1, true, false)
        private fun agora() = System.nanoTime() / 1_000_000
        private fun cabecalho(n: Int): ByteArray = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + n); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(16_000); putInt(32_000); putShort(2); putShort(16); put("data".toByteArray()); putInt(n)
        }.array()
    }
}

/** O microfone aberto para o ditado (dados/Ditado.kt). */
class Microfone(@Suppress("UNUSED_PARAMETER") app: app.minhavida.App) : Escuta {
    @Volatile private var aberto = false; private var fio: Thread? = null
    override fun abrir(ouvir: (ByteArray, Int) -> Unit, perdeu: () -> Unit): String? {
        val f = AudioFormat(16_000f, 16, 1, true, false)
        val l = try { (AudioSystem.getLine(DataLine.Info(TargetDataLine::class.java, f)) as TargetDataLine).apply { open(f, 32_000); start() } }
        catch (e: Exception) { return "Não encontrei um microfone neste computador." + if (Sistema.WINDOWS) " Se ele existe, libere em Configurações, Privacidade, Microfone." else "" }
        aberto = true
        fio = kotlin.concurrent.thread(name = "microfone") {
            val b = ByteArray(1280); var sobra = 8 // de 40 em 40 ms; depois do clique em parar, mais 0,3 s: é onde mora a última sílaba
            try { while (aberto || sobra-- > 0) { val n = l.read(b, 0, b.size); if (n <= 0) { if (aberto) perdeu(); break }; ouvir(b, n) } } finally { runCatching { l.stop(); l.close() } }
        }
        return null
    }
    override fun fechar(depois: () -> Unit) { aberto = false; kotlin.concurrent.thread { fio?.join(1500); depois() } }
}

/** Toca um áudio por vez. O sistema abre os formatos (m4a do celular, webm do navegador); o Java toca. */
class Tocador(private val cs: Conversas) {
    var tocando by mutableStateOf<String?>(null); private set
    var parte by mutableFloatStateOf(0f); private set
    var aberto by mutableStateOf<String?>(null); private set
    val duracoes = mutableStateMapOf<String, Long>()
    private var clipe: Clip? = null; private var relogio: Job? = null

    fun alternar(id: String, abrir: suspend () -> File, aoFalhar: (String) -> Unit) {
        val m = clipe
        if (m != null && aberto == id) { if (tocando == id) { m.stop(); tocando = null } else { if (m.framePosition >= m.frameLength) m.framePosition = 0; m.start(); tocando = id; contar(id, m) }; return }
        parar(); cs.leitor.parar(); aberto = id
        relogio = cs.mv.escopo.launch {
            try {
                val f = abrir(); val p = withContext(Dispatchers.IO) { carregar(f) }
                if (aberto != id) { p.close(); return@launch }
                clipe = p; duracoes[id] = p.microsecondLength / 1000; p.start(); tocando = id; contar(id, p)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { aberto = null; aoFalhar(if (e is app.minhavida.nucleo.SemRede) e.message ?: "Sem conexão." else "Não consegui tocar o áudio.") }
        }
    }
    private fun carregar(f: File): Clip {
        val s = if (f.extension == "wav") f.readBytes() else {
            val t = File.createTempFile("som", ".wav", cs.app.cacheDir)
            try { Sistema.paraWav(f, t); t.readBytes() } finally { t.delete() }
        }
        return AudioSystem.getClip().apply { open(AudioSystem.getAudioInputStream(ByteArrayInputStream(s))) }
    }
    private fun contar(id: String, m: Clip) { relogio?.cancel(); relogio = cs.mv.escopo.launch { while (tocando == id) { parte = (m.framePosition.toFloat() / maxOf(1, m.frameLength)).coerceIn(0f, 1f); if (m.framePosition >= m.frameLength) { tocando = null; parte = 0f; m.stop(); m.framePosition = 0 }; delay(80) } } }
    fun irPara(id: String, p: Float) { if (aberto == id) clipe?.let { it.framePosition = (p * it.frameLength).toInt(); parte = p } }
    fun parar() { relogio?.cancel(); clipe?.let { c -> cs.mv.escopo.launch(Dispatchers.IO) { runCatching { c.stop(); c.close() } } }; clipe = null; tocando = null; aberto = null; parte = 0f }
}

/** Lê a resposta com a voz do computador. */
class Leitor(private val cs: Conversas) {
    var lendo by mutableStateOf<String?>(null); private set
    /** O pedaço que a voz diz agora, para a tela marcar o parágrafo. */
    var falando by mutableStateOf(""); private set
    private var tts: TextToSpeech? = null; private var pronto = false; private var aFalar: List<String> = emptyList()
    fun ler(id: String, md: String) {
        if (lendo == id) { parar(); return }
        parar(); cs.tocador.parar()
        aFalar = pedacosDeFala(textoParaFala(md)); if (aFalar.isEmpty()) return
        lendo = id
        if (pronto) falar() else if (tts == null) tts = TextToSpeech(cs.app) { s -> cs.mv.escopo.launch { iniciou(s == TextToSpeech.SUCCESS) } }
    }
    private fun iniciou(ok: Boolean) {
        val t = tts
        if (!ok || t == null) { tts = null; if (lendo != null) cs.quemLe(lendo)?.recado = Recado(if (Sistema.WINDOWS) "Falta a voz em português do Windows: Configurações, Hora e idioma, Fala, Adicionar vozes." else "Este computador não lê textos em voz alta."); lendo = null; return }
        t.setLanguage(PT); t.setSpeechRate(cs.ritmoDaVoz)
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(u: String) { cs.mv.escopo.launch { if (lendo != null && u.startsWith(lendo!!)) falando = u.substringAfterLast('|').let { n -> if (n == "fim") aFalar.lastOrNull() else n.toIntOrNull()?.let(aFalar::getOrNull) }.orEmpty() } }
            override fun onDone(u: String) { if (u.endsWith("|fim")) cs.mv.escopo.launch { if (lendo == u.removeSuffix("|fim")) parar() } }
            override fun onError(u: String) { cs.mv.escopo.launch { if (u.startsWith(lendo ?: "\u0000")) parar() } }
        })
        pronto = true; if (lendo != null) falar()
    }
    private fun falar() { aFalar.forEachIndexed { i, p -> tts?.speak(p, TextToSpeech.QUEUE_ADD, null, "$lendo|" + if (i == aFalar.lastIndex) "fim" else "$i") } }
    fun parar() { if (lendo == null) return; lendo = null; falando = ""; tts?.stop() }
}
