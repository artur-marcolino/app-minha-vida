package app.minhavida.dados

import android.content.*
import android.content.pm.PackageManager
import android.media.*
import android.os.*
import android.speech.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import app.minhavida.App
import app.minhavida.BuildConfig
import app.minhavida.nucleo.PT
import app.minhavida.nucleo.emendar
import java.util.concurrent.LinkedBlockingQueue

/* O que a conversa por voz usa do Android. No computador ela ainda não existe (par: VozPc.kt). */

private val VOZ = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

class AparelhoDeVozDoSistema(private val app: App) : AparelhoDeVoz {
    private val som = app.getSystemService(AudioManager::class.java); private val tela = Handler(Looper.getMainLooper())
    private var foco: AudioFocusRequest? = null; private var fone: BroadcastReceiver? = null; private val bipes = HashMap<Sinal, AudioTrack>()

    /** Um pedido de som só, do começo ao fim: a música não volta entre uma fala e outra. Ligação ou outro app que toma o som encerra a vez. */
    override fun entrar(perdeu: (String) -> Unit): String? {
        if (foco != null) return null
        if (!app.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) return "Este aparelho não tem microfone."
        val f = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(VOZ)
            .setOnAudioFocusChangeListener({ if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) perdeu("Pausei: uma ligação ou outro app precisou do som.") }, tela).build()
        if (som.requestAudioFocus(f) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return "O som está em uso por uma ligação ou outro app. Tente quando terminar."
        foco = f
        fone = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = perdeu("Pausei porque o fone saiu.") }.also { ContextCompat.registerReceiver(app, it, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED) }
        return null
    }
    override fun sair() { foco?.let { som.abandonAudioFocusRequest(it) }; foco = null; fone?.let { runCatching { app.unregisterReceiver(it) } }; fone = null }
    override fun microfone(): Escuta = Microfone(app, false)
    override fun boca(comecou: (Int) -> Unit, acabou: (Int) -> Unit): Boca = VozDoAparelho(app, tela, comecou, acabou)

    /** Dois bipes de onda quadrada, baixinhos: subindo, é a vez dele; um só, foi enviado. */
    override fun sinal(s: Sinal) { runCatching { bipes.getOrPut(s) { bipe(if (s == Sinal.SUA_VEZ) listOf(988, 1319) else listOf(784)) }.run { stop(); reloadStaticData(); play() } } }
    private fun bipe(notas: List<Int>): AudioTrack {
        val hz = 22_050; val n = hz * 55 / 1000; val b = ShortArray(n * notas.size) { i -> val t = i % n; val borda = minOf(1f, t / 60f, (n - t) / 200f); ((if (t * notas[i / n] * 2 / hz % 2 == 0) 1 else -1) * borda * 2300).toInt().toShort() }
        return AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(hz).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(b.size * 2).build().apply { write(b, 0, b.size) }
    }

    /* ---------- o reconhecedor de dentro do aparelho ---------- */
    // Só o que o Android garante rodar no aparelho (createOnDeviceSpeechRecognizer). O outro reconhecedor pode mandar a voz ao Google, e não é usado nem como reserva.
    // Do Android 13 em diante o app entrega o som; antes disso o reconhecedor abria o microfone por conta própria, e não daria para saber quando a vez acaba.
    private var lingua = "pt-BR"
    override fun verPortugues(e: (PortuguesLocal) -> Unit) { if (Build.VERSION.SDK_INT < 33 || !podeOuvir(app)) e(PortuguesLocal.NAO_TEM) else ver(e, 0) }
    @RequiresApi(33) private fun ver(e: (PortuguesLocal) -> Unit, vez: Int) {
        val r = reconhecedor(app)
        r.checkRecognitionSupport(pedido(lingua), app.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(s: RecognitionSupport) {
                fun pt(l: List<String>) = l.filter { it.startsWith("pt", true) }.let { x -> x.find { it.endsWith("BR", true) } ?: x.firstOrNull() }
                val tem = pt(s.installedOnDeviceLanguages); if (tem != null) lingua = tem
                r.destroy(); e(if (tem != null) PortuguesLocal.PRONTO else if (pt(s.pendingOnDeviceLanguages) != null) PortuguesLocal.BAIXANDO else if (pt(s.supportedOnDeviceLanguages) != null) PortuguesLocal.BAIXAR else PortuguesLocal.NAO_TEM)
            }
            // logo depois de ligar, ele ainda não sabe responder. Se nunca souber, tento usar: falhando, o notebook assume com o mesmo som
            override fun onError(x: Int) { r.destroy(); if (vez < 3) tela.postDelayed({ ver(e, vez + 1) }, 1200) else e(PortuguesLocal.PRONTO) }
        })
    }
    override fun baixarPortugues(e: (PortuguesLocal) -> Unit) {
        if (Build.VERSION.SDK_INT < 33) return
        val r = reconhecedor(app); e(PortuguesLocal.BAIXANDO); runCatching { r.triggerModelDownload(pedido(lingua)) } // o próprio Android mostra o tamanho e pede o sim
        fun olhar(n: Int) { tela.postDelayed({ ver({ s -> if (s == PortuguesLocal.PRONTO || n > 200) { r.destroy(); e(s) } else { if (s == PortuguesLocal.BAIXAR && n > 12) e(s); olhar(n + 1) } }, 0) }, 3000) } // ele pode ter negado
        olhar(0)
    }
    override fun ouvido(mudou: () -> Unit, falhou: (String) -> Unit): Ouvido = if (Build.VERSION.SDK_INT >= 33) OuvidoDoAparelho(app, lingua, tela, mudou, falhou) else error("sem reconhecedor local")
    override fun marcar(o: String) { if (BuildConfig.TESTE) Log.i("Voz", "${SystemClock.elapsedRealtime()} $o") }
}

/** Só na versão de teste: o emulador tem dois reconhecedores locais, e o padrão dele não consegue baixar o português. */
private fun doTeste(app: Context) = if (BuildConfig.TESTE) app.getSharedPreferences("teste", 0).getString("reconhecedor", null)?.let(ComponentName::unflattenFromString) else null
private fun podeOuvir(app: Context) = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(app)
@RequiresApi(31) private fun reconhecedor(app: Context): SpeechRecognizer = doTeste(app)?.let { SpeechRecognizer.createSpeechRecognizer(app, it) } ?: SpeechRecognizer.createOnDeviceSpeechRecognizer(app)
private fun pedido(lingua: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, lingua).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)

/**
 * O som da vez vai por um cano ao reconhecedor do aparelho; fechar o cano é o "terminei", e o texto certo volta em 0,1 a 0,3 s.
 * Uma sessão por vez: se ele volta a falar enquanto a anterior fecha, o som novo espera por ela.
 */
@RequiresApi(33)
private class OuvidoDoAparelho(private val app: App, private val lingua: String, private val tela: Handler, private val mudou: () -> Unit, private val falhou: (String) -> Unit) : Ouvido {
    private var firme = ""; private var parcial = ""; private var sessao: Sessao? = null; private val espera = ArrayList<ByteArray>(); private var pronto: (() -> Unit)? = null; private var solto = false
    override val dito get() = firme + emendar(firme, parcial)
    override val semRede get() = false
    override fun ouvir(som: ByteArray) { val s = sessao; if (s == null) Sessao().also { sessao = it }.por(som) else if (s.fechada) espera += som else s.por(som) }
    override fun respirou() {}
    override fun terminar(pronto: () -> Unit) { this.pronto = pronto; val s = sessao; if (s == null) acabou() else s.fechar() }
    override fun voltar() { pronto = null }
    override fun soltar() { solto = true; pronto = null; espera.clear(); sessao?.largar(); sessao = null }
    /** A sessão entregou tudo. */
    private fun acabou() {
        sessao = null; if (parcial.isNotBlank()) { firme = dito; parcial = "" }; if (solto) return
        if (espera.isNotEmpty()) { val l = espera.toList(); espera.clear(); l.forEach(::ouvir); if (pronto != null) sessao?.fechar(); return }
        mudou(); pronto?.let { pronto = null; it() }
    }

    private inner class Sessao : RecognitionListener {
        private val fila = LinkedBlockingQueue<ByteArray>(); var fechada = false; private var viva = true; private val r = reconhecedor(app); private val lado: ParcelFileDescriptor
        init {
            val (le, escreve) = ParcelFileDescriptor.createPipe(); lado = le; r.setRecognitionListener(this)
            r.startListening(pedido(lingua).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, le).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16_000).putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE))
            // o cano só guarda 2 s: quem escreve espera numa linha própria
            kotlin.concurrent.thread(name = "ouvido") { runCatching { ParcelFileDescriptor.AutoCloseOutputStream(escreve).use { o -> while (true) { val b = fila.take(); if (b.isEmpty()) break; o.write(b) } } } }
        }
        fun por(b: ByteArray) { if (b.isNotEmpty()) fila.add(b) }
        fun fechar() { if (fechada) return; fechada = true; fila.add(ByteArray(0)); tela.postDelayed({ fim() }, 4000) } // não respondeu: vale o que já tinha entendido
        fun largar() { if (!viva) return; viva = false; fila.clear(); fila.add(ByteArray(0)); runCatching { r.cancel(); r.destroy() }; runCatching { lado.close() } }
        private fun fim() { if (!viva) return; val sobra = if (fechada) emptyList() else ArrayList<ByteArray>().also { fila.drainTo(it) }; largar(); if (sessao !== this) return; espera.addAll(0, sobra); acabou() }
        private fun texto(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
        private fun firmou(t: String) { if (!viva || sessao !== this) return; val x = t.ifEmpty { parcial }; if (x.isNotEmpty()) firme += emendar(firme, x); parcial = ""; mudou() }
        override fun onPartialResults(b: Bundle?) { if (!viva || sessao !== this) return; val t = (texto(b) + " " + b?.getStringArrayList("android.speech.extra.UNSTABLE_TEXT")?.firstOrNull().orEmpty()).trim() // o reconhecedor do Google põe aqui o pedaço ainda incerto
             if (t.isNotEmpty() && t != parcial) { parcial = t; mudou() } }
        override fun onSegmentResults(b: Bundle) = firmou(texto(b))
        override fun onEndOfSegmentedSession() = fim()
        override fun onResults(b: Bundle?) { firmou(texto(b)); fim() } // quem não conhece sessão em partes entrega tudo de uma vez
        override fun onError(e: Int) {
            if (!viva || sessao !== this) return
            when (e) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> fim()
                else -> { largar(); sessao = null; if (!solto) falhou(if (e == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE || e == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED) "Falta o português no reconhecedor deste celular." else "O reconhecedor deste celular falhou (erro $e).") }
            }
        }
        override fun onReadyForSpeech(b: Bundle?) {}; override fun onBeginningOfSpeech() {}; override fun onRmsChanged(v: Float) {}; override fun onBufferReceived(b: ByteArray?) {}; override fun onEndOfSpeech() {}; override fun onEvent(e: Int, b: Bundle?) {}
    }
}

/** A voz do próprio aparelho, a mesma da leitura em voz alta. */
private class VozDoAparelho(private val app: App, private val tela: Handler, private val comecou: (Int) -> Unit, private val acabou: (Int) -> Unit) : Boca {
    private var tts: TextToSpeech? = null; private var pronta = false; private val espera = ArrayDeque<Pair<Int, String>>()
    override fun preparar(pronta: (String?) -> Unit) {
        if (tts != null) return
        tts = TextToSpeech(app) { s -> tela.post {
            val t = tts ?: return@post
            if (s != TextToSpeech.SUCCESS) return@post pronta("Este aparelho não lê textos em voz alta.")
            if (t.setLanguage(PT) < 0 && t.setLanguage(java.util.Locale.forLanguageTag("pt-PT")) < 0) return@post pronta("Falta a voz em português do Android. Instale em Configurações, Sistema, Idiomas, Conversão de texto em voz.")
            t.setSpeechRate(1.05f); t.setAudioAttributes(VOZ)
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(u: String) { tela.post { u.toIntOrNull()?.let(comecou) } }
                override fun onDone(u: String) { tela.post { u.toIntOrNull()?.let(acabou) } }
                @Deprecated("exigido pela classe") override fun onError(u: String) = onDone(u)
                override fun onError(u: String, e: Int) = onDone(u)
            })
            this.pronta = true; while (espera.isNotEmpty()) espera.removeFirst().let { (n, x) -> falar(n, x) }; pronta(null)
        } }
    }
    override fun falar(n: Int, texto: String) { if (!pronta) espera += n to texto else if (tts?.speak(texto, TextToSpeech.QUEUE_ADD, null, "$n") != TextToSpeech.SUCCESS) tela.post { acabou(n) } }
    override fun calar() { espera.clear(); if (pronta) tts?.stop() }
    override fun fechar() { espera.clear(); pronta = false; tts?.run { stop(); shutdown() }; tts = null }
}
