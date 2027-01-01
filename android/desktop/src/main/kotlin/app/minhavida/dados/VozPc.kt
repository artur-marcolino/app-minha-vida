package app.minhavida.dados

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import app.minhavida.App
import app.minhavida.nucleo.PT
import app.minhavida.pc.Sistema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/* Par de VozAndroid.kt. No computador quem ouve é sempre o notebook, pelo caminho do ditado, e quem fala é a voz do sistema. */
class AparelhoDeVozDoSistema(private val app: App) : AparelhoDeVoz {
    /** Aqui ninguém toma o som: outro programa pode tocar junto. */
    override fun entrar(perdeu: (String) -> Unit): String? = null
    override fun sair() {}
    override fun microfone(semEco: Boolean): Escuta = Microfone(app)
    /** Os mesmos dois bipes do celular: subindo, é a vez dele; um só, foi enviado. */
    override fun sinal(s: Sinal) { app.mv.escopo.launch(Dispatchers.IO) { runCatching { bipe(if (s == Sinal.SUA_VEZ) listOf(988, 1319) else listOf(784)) } } }
    private fun bipe(notas: List<Int>) {
        val hz = 22_050; val n = hz * 55 / 1000; val b = ByteArray(n * notas.size * 2)
        for (i in 0 until n * notas.size) { val t = i % n; val borda = minOf(1f, t / 60f, (n - t) / 200f); val x = ((if (t * notas[i / n] * 2 / hz % 2 == 0) 1 else -1) * borda * 2300).toInt(); b[2 * i] = x.toByte(); b[2 * i + 1] = (x shr 8).toByte() }
        AudioSystem.getSourceDataLine(AudioFormat(hz.toFloat(), 16, 1, true, false)).run { open(); start(); write(b, 0, b.size); drain(); close() }
    }
    override fun boca(comecou: (Int) -> Unit, acabou: (Int) -> Unit): Boca = VozDoComputador(app, comecou, acabou)
    override fun saida(): SaidaDeSom = CaixaDeSom()
    override fun verPortugues(e: (PortuguesLocal) -> Unit) = e(PortuguesLocal.NAO_TEM)
    override fun baixarPortugues(e: (PortuguesLocal) -> Unit) {}
    override fun ouvido(mudou: () -> Unit, falhou: (String) -> Unit): Ouvido = error("no computador quem ouve é o notebook")
}

/** A caixa de som para o som que o notebook gera. */
private class CaixaDeSom : SaidaDeSom {
    @Volatile private var l: SourceDataLine? = null
    override fun abrir(hz: Int) { calar(); val f = AudioFormat(hz.toFloat(), 16, 1, true, false); l = AudioSystem.getSourceDataLine(f).apply { open(f, hz * 2 / 4); start() } }
    override fun tocar(b: ByteArray, de: Int, n: Int) { var i = 0; while (i < n) { val q = (l ?: return).write(b, de + i, n - i); if (q <= 0) return; i += q } }
    override fun volume(v: Float) { runCatching { (l?.getControl(javax.sound.sampled.FloatControl.Type.MASTER_GAIN) as? javax.sound.sampled.FloatControl)?.value = (20 * kotlin.math.log10(v.coerceIn(.01f, 1f))) } }
    override fun esvaziar() { l?.drain() }
    override fun calar() { val x = l ?: return; l = null; runCatching { x.stop(); x.flush(); x.close() } }
}

private class VozDoComputador(private val app: App, private val comecou: (Int) -> Unit, private val acabou: (Int) -> Unit) : Boca {
    private var tts: TextToSpeech? = null; private var pronta = false; private val espera = ArrayDeque<Pair<Int, String>>()
    private fun tela(f: () -> Unit) { app.mv.escopo.launch { f() } }
    override fun preparar(pronta: (String?) -> Unit) {
        if (tts != null) return
        tts = TextToSpeech(app) { s -> tela { val t = tts ?: return@tela
            if (s != TextToSpeech.SUCCESS) { tts = null; pronta(if (Sistema.WINDOWS) "Falta a voz em português do Windows: Configurações, Hora e idioma, Fala, Adicionar vozes." else "Este computador não lê textos em voz alta."); return@tela }
            t.setLanguage(PT); t.setSpeechRate(Conversas.de(app).ritmoDaVoz)
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(u: String) = tela { u.toIntOrNull()?.let(comecou) }
                override fun onDone(u: String) = tela { u.toIntOrNull()?.let(acabou) }
                override fun onError(u: String) = onDone(u)
            })
            this.pronta = true; while (espera.isNotEmpty()) espera.removeFirst().let { (n, x) -> falar(n, x) }; pronta(null)
        } }
    }
    override fun falar(n: Int, texto: String) { if (!pronta) espera += n to texto else if (tts?.speak(texto, TextToSpeech.QUEUE_ADD, null, "$n") != TextToSpeech.SUCCESS) tela { acabou(n) } }
    override fun calar() { espera.clear(); if (pronta) tts?.stop() }
    override fun fechar() { espera.clear(); pronta = false; tts?.run { stop(); shutdown() }; tts = null }
}
