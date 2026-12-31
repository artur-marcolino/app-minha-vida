package app.minhavida.dados

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.*
import app.minhavida.nucleo.PT
import app.minhavida.nucleo.horaAgora
import app.minhavida.nucleo.novoId
import app.minhavida.nucleo.pedacosDeFala
import app.minhavida.nucleo.textoParaFala
import kotlinx.coroutines.*
import java.io.File

/** Mensagem de voz em m4a. Ao concluir, o áudio espera na barra de escrita: só vai quando o dono toca em Enviar. */
class Gravador(private val cs: Conversas) {
    var gravandoEm by mutableStateOf<ConversaAberta?>(null); private set
    var tempo by mutableLongStateOf(0); private set
    /** Volume das últimas leituras, de 0 a 1. */
    var volume by mutableStateOf(List(BARRAS) { 0f }); private set
    private var mr: MediaRecorder? = null; private var arquivo: File? = null; private var inicio = 0L; private var relogio: Job? = null

    /** Quem chama já tem a permissão do microfone. */
    fun comecar(c: ConversaAberta) {
        if (gravandoEm != null || c.enviando) return
        if (c.anexos.size >= MAX_ANEXOS) { c.recado = Recado("Máximo de $MAX_ANEXOS anexos por mensagem."); return }
        cs.leitor.parar(); cs.tocador.parar()
        val f = cs.anexador.novoArquivo("m4a")
        @Suppress("DEPRECATION") val m = if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(cs.app) else MediaRecorder()
        try {
            m.setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION); m.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); m.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            m.setAudioSamplingRate(44_100); m.setAudioEncodingBitRate(48_000); m.setAudioChannels(1); m.setMaxDuration(MAX_MS); m.setOutputFile(f)
            m.setOnInfoListener { _, o, _ -> if (o == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) parar() }
            m.prepare(); m.start()
        } catch (e: Exception) { m.release(); f.delete(); c.recado = Recado("Não consegui começar a gravação."); return }
        mr = m; arquivo = f; inicio = SystemClock.elapsedRealtime(); tempo = 0; volume = List(BARRAS) { 0f }; gravandoEm = c
        relogio = cs.mv.escopo.launch { while (true) { delay(90); tempo = SystemClock.elapsedRealtime() - inicio; val v = runCatching { m.maxAmplitude }.getOrDefault(0); volume = volume.drop(1) + Math.sqrt(v / 32767.0).toFloat() } }
    }
    fun parar(cancelar: Boolean = false) {
        val m = mr ?: return; val f = arquivo!!; val c = gravandoEm!!; val dur = SystemClock.elapsedRealtime() - inicio
        relogio?.cancel(); mr = null; gravandoEm = null
        val ok = runCatching { m.stop() }.isSuccess; m.release()
        if (cancelar || !ok || dur < 600) { f.delete(); if (!cancelar) c.recado = Recado("Áudio curto demais."); return }
        cs.anexador.por(c, Anexo(novoId(), "Áudio ${horaAgora().replace(':', 'h')}.m4a", "audio/mp4", f.length(), f, voz = true, dur = dur))
    }
    companion object { const val BARRAS = 24; private const val MAX_MS = 300_000 }
}

/** O microfone aberto para o ditado (dados/Ditado.kt) e para a conversa por voz, que já tem o som do aparelho para si (comFoco = false). */
class Microfone(private val app: app.minhavida.App, private val comFoco: Boolean = true, /** aberto com a Rami falando: o Android tira a voz dela do que o microfone ouve */ private val semEco: Boolean = false) : Escuta {
    private var eco: android.media.audiofx.AcousticEchoCanceler? = null
    @Volatile private var aberto = false; private var fio: Thread? = null
    private val som = app.getSystemService(AudioManager::class.java); private var foco: AudioFocusRequest? = null

    @android.annotation.SuppressLint("MissingPermission") // quem chama já pediu
    override fun abrir(ouvir: (ByteArray, Int) -> Unit, perdeu: () -> Unit): String? {
        val min = AudioRecord.getMinBufferSize(HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0 || !app.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_MICROPHONE)) return "Este aparelho não tem microfone."
        val r = try { AudioRecord(if (semEco) MediaRecorder.AudioSource.VOICE_COMMUNICATION else MediaRecorder.AudioSource.VOICE_RECOGNITION, HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, HZ * 2)) } catch (_: Exception) { return "Não consegui abrir o microfone." }
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return "Não consegui abrir o microfone." }
        if (semEco) runCatching { if (android.media.audiofx.AcousticEchoCanceler.isAvailable()) eco = android.media.audiofx.AcousticEchoCanceler.create(r.audioSessionId)?.apply { enabled = true } }
        runCatching { r.startRecording() }
        if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) { r.release(); return "O microfone está ocupado. Feche a ligação ou o outro app e tente de novo." }
        // a música para enquanto ele fala; uma ligação toma o som e encerra o ditado, sem perder o que foi dito
        if (comFoco) foco = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener { if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) perdeu() }.build().also { som.requestAudioFocus(it) }
        aberto = true
        fio = kotlin.concurrent.thread(name = "microfone") {
            val b = ByteArray(if (semEco) HZ * 2 / 25 else HZ / 5); var sobra = 300 / (b.size / 32) // na conversa por voz, de 40 em 40 ms; depois do toque em parar, mais 0,3 s: é onde mora a última sílaba
            try { while (aberto || sobra-- > 0) { val n = r.read(b, 0, b.size); if (n < 0) { if (aberto) perdeu(); break }; if (n > 0) ouvir(b, n) } } finally { runCatching { eco?.release() }; runCatching { r.stop() }; r.release() }
        }
        return null
    }
    override fun fechar(depois: () -> Unit) { aberto = false; foco?.let { som.abandonAudioFocusRequest(it) }; kotlin.concurrent.thread { fio?.join(1500); depois() } }
    private companion object { const val HZ = 16_000 }
}

/** Toca um áudio por vez: o que está na barra, antes de mandar, ou o de uma mensagem. */
class Tocador(private val cs: Conversas) {
    var tocando by mutableStateOf<String?>(null); private set
    /** De 0 a 1, do áudio aberto. */
    var parte by mutableFloatStateOf(0f); private set
    var aberto by mutableStateOf<String?>(null); private set
    val duracoes = mutableStateMapOf<String, Long>()
    private var mp: MediaPlayer? = null; private var relogio: Job? = null

    /** Toca, pausa ou continua. abrir devolve o arquivo no aparelho. */
    fun alternar(id: String, abrir: suspend () -> File, aoFalhar: (String) -> Unit) {
        val m = mp
        if (m != null && aberto == id) { if (m.isPlaying) { m.pause(); tocando = null } else { m.start(); tocando = id; contar(id, m) }; return }
        parar(); cs.leitor.parar(); aberto = id
        relogio = cs.mv.escopo.launch {
            try {
                val f = abrir(); val p = withContext(Dispatchers.IO) { MediaPlayer().apply { setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()); setDataSource(f.path); prepare() } }
                if (aberto != id) { p.release(); return@launch }
                mp = p; duracoes[id] = p.duration.toLong(); p.setOnCompletionListener { tocando = null; parte = 0f }; p.start(); tocando = id; contar(id, p)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { aberto = null; aoFalhar(if (e is app.minhavida.nucleo.SemRede) e.message ?: "Sem conexão." else "Não consegui tocar o áudio.") }
        }
    }
    private fun contar(id: String, m: MediaPlayer) { relogio?.cancel(); relogio = cs.mv.escopo.launch { while (tocando == id) { parte = runCatching { m.currentPosition.toFloat() / maxOf(1, m.duration) }.getOrDefault(0f); delay(80) } } }
    fun irPara(id: String, p: Float) { if (aberto == id) mp?.let { it.seekTo((p * it.duration).toInt()); parte = p } }
    fun parar() { relogio?.cancel(); mp?.release(); mp = null; tocando = null; aberto = null; parte = 0f }
}

/** Lê a resposta em voz alta com a voz do aparelho, em português. */
class Leitor(private val cs: Conversas) {
    var lendo by mutableStateOf<String?>(null); private set
    /** O pedaço que a voz diz agora, para a tela marcar o parágrafo. */
    var falando by mutableStateOf(""); private set
    private var tts: TextToSpeech? = null; private var pronto = false; private var aFalar: List<String> = emptyList()
    private val som = cs.app.getSystemService(AudioManager::class.java)
    private val foco = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()).setOnAudioFocusChangeListener { if (it == AudioManager.AUDIOFOCUS_LOSS) parar() }.build()

    fun ler(id: String, md: String) {
        if (lendo == id) { parar(); return }
        parar(); cs.tocador.parar()
        aFalar = pedacosDeFala(textoParaFala(md)); if (aFalar.isEmpty()) return
        lendo = id
        if (pronto) falar() else if (tts == null) tts = TextToSpeech(cs.app) { s -> cs.mv.escopo.launch { iniciou(s == TextToSpeech.SUCCESS) } }
    }
    private fun iniciou(ok: Boolean) {
        val t = tts
        if (!ok || t == null) { tts = null; if (lendo != null) cs.quemLe(lendo)?.recado = Recado("Este aparelho não lê textos em voz alta."); lendo = null; return }
        if (t.setLanguage(PT) < 0) t.setLanguage(java.util.Locale.forLanguageTag("pt-PT"))
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(u: String) { cs.mv.escopo.launch { if (lendo != null && u.startsWith(lendo!!)) falando = u.substringAfterLast('|').let { n -> if (n == "fim") aFalar.lastOrNull() else n.toIntOrNull()?.let(aFalar::getOrNull) }.orEmpty() } }
            override fun onDone(u: String) { if (u.endsWith("|fim")) cs.mv.escopo.launch { if (lendo == u.removeSuffix("|fim")) parar() } }
            @Deprecated("exigido pela classe") override fun onError(u: String) { cs.mv.escopo.launch { if (u.startsWith(lendo ?: "\u0000")) parar() } }
        })
        pronto = true; if (lendo != null) falar()
    }
    private fun falar() { som.requestAudioFocus(foco); tts?.setSpeechRate(cs.ritmoDaVoz); aFalar.forEachIndexed { i, p -> tts?.speak(p, TextToSpeech.QUEUE_ADD, null, "$lendo|" + if (i == aFalar.lastIndex) "fim" else "$i") } }
    fun parar() { if (lendo == null) return; lendo = null; falando = ""; tts?.stop(); som.abandonAudioFocusRequest(foco) }
}
