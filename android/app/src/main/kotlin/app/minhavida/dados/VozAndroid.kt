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

/** A versão de teste troca por um que ouve um arquivo (src/debug, Digitar.kt). */
var microfoneDaVoz: (App, Boolean) -> Escuta = { a, semEco -> Microfone(a, false, semEco) }
private val VOZ = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

class AparelhoDeVozDoSistema(private val app: App) : AparelhoDeVoz {
    private val som = app.getSystemService(AudioManager::class.java); private val tela = Handler(Looper.getMainLooper())
    private var modo: Any? = null
    private var foco: AudioFocusRequest? = null; private var fone: BroadcastReceiver? = null; private val bipes = HashMap<Sinal, AudioTrack>()

    /** Um pedido de som só, do começo ao fim: a música não volta entre uma fala e outra. Ligação ou outro app que toma o som encerra a vez. */
    override fun entrar(perdeu: (String) -> Unit): String? {
        if (foco != null) return null
        if (som.mode != AudioManager.MODE_NORMAL) return "Tem uma ligação agora. Continue quando ela terminar."
        if (!app.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) return "Este aparelho não tem microfone."
        val f = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(VOZ)
            .setOnAudioFocusChangeListener({ if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) perdeu("Pausei: uma ligação ou outro app precisou do som.") }, tela).build()
        if (som.requestAudioFocus(f) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return "O som está em uso por uma ligação ou outro app. Tente quando terminar."
        foco = f
        // com o celular no silencioso, uma ligação não toma o som: ela aparece pelo modo do aparelho
        if (Build.VERSION.SDK_INT >= 31) modo = AudioManager.OnModeChangedListener { if (it != AudioManager.MODE_NORMAL) perdeu("Pausei: tem uma ligação.") }.also { som.addOnModeChangedListener(app.mainExecutor, it) }
        fone = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = perdeu("Pausei porque o fone saiu.") }.also { ContextCompat.registerReceiver(app, it, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED) }
        return null
    }
    override fun sair() { foco?.let { som.abandonAudioFocusRequest(it) }; foco = null; if (Build.VERSION.SDK_INT >= 31) (modo as? AudioManager.OnModeChangedListener)?.let { som.removeOnModeChangedListener(it) }; modo = null; fone?.let { runCatching { app.unregisterReceiver(it) } }; fone = null }
    override fun microfone(semEco: Boolean): Escuta = microfoneDaVoz(app, semEco)
    override fun boca(comecou: (Int) -> Unit, acabou: (Int) -> Unit): Boca = VozDoAparelho(app, tela, comecou, acabou)
    override fun saida(): SaidaDeSom = CaixaDeSom()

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
    // o Android às vezes responde duas ou três vezes à mesma pergunta, com um erro antes: vale a primeira resposta boa, e só ela
    @RequiresApi(33) private fun ver(e: (PortuguesLocal) -> Unit, vez: Int) {
        val r = reconhecedor(app); var fim = false
        fun acabou(f: () -> Unit) { if (fim) return; fim = true; runCatching { r.destroy() }; f() }
        fun semResposta() = acabou { if (vez < 3) ver(e, vez + 1) else experimentar(e, PortuguesLocal.NAO_TEM, 0) } // logo depois de ligar, ele ainda não sabe responder
        r.checkRecognitionSupport(pedido(lingua), app.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(s: RecognitionSupport) = acabou {
                fun pt(l: List<String>) = l.filter { it.startsWith("pt", true) }.let { x -> x.find { it.endsWith("BR", true) } ?: x.firstOrNull() }
                val tem = pt(s.installedOnDeviceLanguages)
                val senao = if (pt(s.pendingOnDeviceLanguages) != null) PortuguesLocal.BAIXANDO else if (pt(s.supportedOnDeviceLanguages) != null) PortuguesLocal.BAIXAR else PortuguesLocal.NAO_TEM
                if (tem != null) { lingua = tem; e(PortuguesLocal.PRONTO) } else if (senao == PortuguesLocal.NAO_TEM) e(senao) else experimentar(e, senao, 0)
            }
            override fun onError(x: Int) { tela.postDelayed({ semResposta() }, 1200) }
        })
        tela.postDelayed({ semResposta() }, 6000)
    }
    /** O Android às vezes diz que falta baixar um idioma que já funciona. A prova é usar: meio segundo de silêncio, e ele aceita a língua ou não. */
    @RequiresApi(33) private fun experimentar(e: (PortuguesLocal) -> Unit, senao: PortuguesLocal, vez: Int) {
        val r = reconhecedor(app); val (le, escreve) = ParcelFileDescriptor.createPipe(); var disse = false
        fun acabou(f: () -> Unit) { if (disse) return; disse = true; runCatching { r.cancel(); r.destroy() }; runCatching { le.close() }; f() }
        r.setRecognitionListener(object : Ouvinte() {
            override fun onError(x: Int) { marcar("português local: erro $x"); when (x) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> acabou { e(PortuguesLocal.PRONTO) } // ouviu e não achou palavra: entende a língua
                in OCUPADO -> acabou { if (vez < 5) tela.postDelayed({ experimentar(e, senao, vez + 1) }, 700) else e(senao) }
                else -> acabou { e(senao) }
            } }
            override fun onResults(b: Bundle?) = acabou { e(PortuguesLocal.PRONTO) }
            override fun onEndOfSegmentedSession() = acabou { e(PortuguesLocal.PRONTO) }
        })
        r.startListening(comSom(pedido(lingua), le)); tela.postDelayed({ if (!disse) marcar("português local: não respondeu"); acabou { e(senao) } }, 12_000)
        kotlin.concurrent.thread(name = "prova") { runCatching { ParcelFileDescriptor.AutoCloseOutputStream(escreve).use { it.write(ByteArray(16_000)) } } }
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
/** O som vem do app, por um cano, e a sessão só acaba quando o cano fecha: pausa no meio não encerra. */
@RequiresApi(33) private fun comSom(i: Intent, le: ParcelFileDescriptor) = i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, le).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16_000).putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
/** Passa sozinho: o reconhecedor ainda fecha a sessão de antes, ou o serviço dele caiu e volta. */
private val OCUPADO = setOf(SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_SERVER_DISCONNECTED, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS)
private abstract class Ouvinte : RecognitionListener {
    override fun onReadyForSpeech(b: Bundle?) {}; override fun onBeginningOfSpeech() {}; override fun onRmsChanged(v: Float) {}; override fun onBufferReceived(b: ByteArray?) {}; override fun onEndOfSpeech() {}; override fun onEvent(e: Int, b: Bundle?) {}
    override fun onPartialResults(b: Bundle?) {}; override fun onSegmentResults(b: Bundle) {}
}

/**
 * O som da vez vai por um cano ao reconhecedor do aparelho; fechar o cano é o "terminei", e o texto certo volta em 0,1 a 0,3 s.
 * Uma sessão por vez: se ele volta a falar enquanto a anterior fecha, o som novo espera por ela.
 */
@RequiresApi(33)
private class OuvidoDoAparelho(private val app: App, private val lingua: String, private val tela: Handler, private val mudou: () -> Unit, private val falhou: (String) -> Unit) : Ouvido {
    private var firme = ""; private var parcial = ""; private var sessao: Sessao? = null; private val espera = ArrayList<ByteArray>(); private var pronto: (() -> Unit)? = null; private var solto = false; private var denovo = 0; private var pausa = false
    override val dito get() = firme + emendar(firme, parcial)
    override val semRede get() = false
    // o reconhecedor do Android não diz até onde já leu: parou de mudar desde a pausa, está em dia
    private var mexeu = 0L; private var parou = 0L
    override val emDia get() = parou > 0 && SystemClock.elapsedRealtime() - maxOf(mexeu, parou) >= 250
    override fun ouvir(som: ByteArray) { val s = sessao; if (pausa || s?.fechada == true) espera += som else (s ?: Sessao().also { sessao = it }).por(som) }
    override fun respirou() { parou = SystemClock.elapsedRealtime() }
    override fun terminar(pronto: () -> Unit) { this.pronto = pronto; val s = sessao; if (pausa) return; if (s == null) acabou() else s.fechar() }
    override fun voltar() { pronto = null }
    override fun soltar() { solto = true; pronto = null; espera.clear(); sessao?.largar(); sessao = null }
    /** O reconhecedor ainda fecha a sessão de antes, ou caiu: daqui a pouco, outra vez, com o mesmo som. */
    private fun repetir(som: List<ByteArray>) {
        denovo++; pausa = true; espera.addAll(0, som); sessao = null
        tela.postDelayed({ pausa = false; if (!solto) { val l = espera.toList(); espera.clear(); l.forEach(::ouvir); if (pronto != null) sessao?.fechar() ?: acabou() } }, 250L * denovo)
    }
    /** A sessão entregou tudo. */
    private fun acabou() {
        sessao = null; denovo = 0; if (parcial.isNotBlank()) { firme = dito; parcial = "" }; if (solto) return
        if (espera.isNotEmpty()) { val l = espera.toList(); espera.clear(); l.forEach(::ouvir); if (pronto != null) sessao?.fechar(); return }
        mudou(); pronto?.let { pronto = null; it() }
    }

    private inner class Sessao : Ouvinte() {
        private val fila = LinkedBlockingQueue<ByteArray>(); private val ouvidos = ArrayList<ByteArray>(); private val antes = firme; var fechada = false; private var viva = true; private val r = reconhecedor(app); private val lado: ParcelFileDescriptor
        init {
            val (le, escreve) = ParcelFileDescriptor.createPipe(); lado = le; r.setRecognitionListener(this)
            r.startListening(comSom(pedido(lingua), le))
            // o cano só guarda 2 s: quem escreve espera numa linha própria
            kotlin.concurrent.thread(name = "ouvido") { runCatching { ParcelFileDescriptor.AutoCloseOutputStream(escreve).use { o -> while (true) { val b = fila.take(); if (b.isEmpty()) break; o.write(b) } } } }
        }
        fun por(b: ByteArray) { if (b.isNotEmpty()) { fila.add(b); ouvidos += b } }
        fun fechar() { if (fechada) return; fechada = true; fila.add(ByteArray(0)); tela.postDelayed({ fim() }, 4000) } // não respondeu: vale o que já tinha entendido
        fun largar() { if (!viva) return; viva = false; fila.clear(); fila.add(ByteArray(0)); runCatching { r.cancel(); r.destroy() }; runCatching { lado.close() } }
        private fun fim() { if (!viva) return; val sobra = if (fechada) emptyList() else ArrayList<ByteArray>().also { fila.drainTo(it) }; largar(); if (sessao !== this) return; espera.addAll(0, sobra); acabou() }
        private fun texto(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
        private fun firmou(t: String) { if (!viva || sessao !== this) return; val x = t.ifEmpty { parcial }; if (x.isNotEmpty()) firme += emendar(firme, x); parcial = ""; mudou() }
        override fun onPartialResults(b: Bundle?) { if (!viva || sessao !== this) return; val t = (texto(b) + " " + b?.getStringArrayList("android.speech.extra.UNSTABLE_TEXT")?.firstOrNull().orEmpty()).trim() // o reconhecedor do Google põe aqui o pedaço ainda incerto
             if (t.isNotEmpty() && t != parcial) { parcial = t; mexeu = SystemClock.elapsedRealtime(); mudou() } }
        override fun onSegmentResults(b: Bundle) = firmou(texto(b))
        override fun onEndOfSegmentedSession() = fim()
        override fun onResults(b: Bundle?) { firmou(texto(b)); fim() } // quem não conhece sessão em partes entrega tudo de uma vez
        override fun onError(e: Int) {
            if (!viva || sessao !== this) return
            when (e) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> fim()
                in OCUPADO -> { largar(); firme = antes; parcial = ""; if (denovo < 5) repetir(ouvidos) else { sessao = null; if (!solto) falhou("O reconhecedor deste celular está ocupado.") } }
                else -> { largar(); sessao = null; if (!solto) falhou(if (e == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE || e == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED) "Falta o português no reconhecedor deste celular." else "O reconhecedor deste celular falhou (erro $e).") }
            }
        }
    }
}

/** A caixa de som para o som que o notebook gera. */
private class CaixaDeSom : SaidaDeSom {
    @Volatile private var t: AudioTrack? = null; private var folga = 0; private var postos = 0
    override fun abrir(hz: Int) {
        calar(); val f = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(hz).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        folga = maxOf(AudioTrack.getMinBufferSize(hz, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), hz * 2 / 4); postos = 0
        t = AudioTrack.Builder().setAudioAttributes(VOZ).setAudioFormat(f).setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(folga).build().also { check(it.state == AudioTrack.STATE_INITIALIZED) { "o Android não abriu o som" }; it.play() }
    }
    override fun tocar(b: ByteArray, de: Int, n: Int) { var i = 0; while (i < n) { val x = t ?: return; val q = x.write(b, de + i, n - i); if (q < 0) { if (t == null) return; error("o Android parou o som ($q)") }; if (q == 0 && x.playState != AudioTrack.PLAYSTATE_PLAYING) return; i += q; postos += q / 2 } }
    override fun volume(v: Float) { runCatching { t?.setVolume(v) } }
    /** O AudioTrack só começa com a fila cheia: o silêncio empurra uma frase curta. Acabou quando a última amostra dela já saiu. */
    override fun esvaziar() {
        val alvo = postos; tocar(ByteArray(folga), 0, folga); val fim = SystemClock.elapsedRealtime() + 1500
        while (SystemClock.elapsedRealtime() < fim) { val x = t ?: return; if (runCatching { x.playbackHeadPosition }.getOrDefault(alvo) >= alvo) return; SystemClock.sleep(10) }
    }
    override fun calar() { val x = t ?: return; t = null; runCatching { x.pause(); x.flush() }; runCatching { x.release() } }
}

/** A voz do próprio aparelho, a mesma da leitura em voz alta. */
private class VozDoAparelho(private val app: App, private val tela: Handler, private val comecou: (Int) -> Unit, private val acabou: (Int) -> Unit) : Boca {
    private var tts: TextToSpeech? = null; private var pronta = false; private val espera = ArrayDeque<Pair<Int, String>>()
    override fun preparar(pronta: (String?) -> Unit) { if (tts == null) ligar(pronta, 0) }
    private fun ligar(pronta: (String?) -> Unit, vez: Int) {
        tts = TextToSpeech(app) { s -> tela.post {
            val t = tts ?: return@post
            // com o aparelho cheio, o serviço da voz às vezes não sobe na primeira
            if (s != TextToSpeech.SUCCESS) { runCatching { t.shutdown() }; if (vez < 3) tela.postDelayed({ if (tts === t) ligar(pronta, vez + 1) }, 1500L * (vez + 1)) else { tts = null; pronta("A voz do Android não respondeu. Toque em Continuar para tentar de novo.") }; return@post }
            if (t.setLanguage(PT) < 0 && t.setLanguage(java.util.Locale.forLanguageTag("pt-PT")) < 0) return@post pronta("Falta a voz em português do Android. Instale em Configurações, Sistema, Idiomas, Conversão de texto em voz.")
            t.setSpeechRate(Conversas.de(app).ritmoDaVoz); t.setAudioAttributes(VOZ)
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(u: String) { tela.post { u.toIntOrNull()?.let(comecou) } }
                override fun onDone(u: String) { tela.post { u.toIntOrNull()?.let(acabou) } }
                @Deprecated("exigido pela classe") override fun onError(u: String) = onDone(u)
                override fun onError(u: String, e: Int) = onDone(u)
            })
            // sem volume: carrega a voz já, e a primeira resposta não espera por isso
            if (espera.isEmpty()) t.speak("Oi", TextToSpeech.QUEUE_ADD, Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 0f) }, "-1")
            this.pronta = true; while (espera.isNotEmpty()) espera.removeFirst().let { (n, x) -> falar(n, x) }; pronta(null)
        } }
    }
    override fun falar(n: Int, texto: String) { if (!pronta) espera += n to texto else if (tts?.speak(texto, TextToSpeech.QUEUE_ADD, null, "$n") != TextToSpeech.SUCCESS) tela.post { acabou(n) } }
    override fun calar() { espera.clear(); if (pronta) tts?.stop() }
    override fun fechar() { espera.clear(); pronta = false; tts?.run { stop(); shutdown() }; tts = null }
}
