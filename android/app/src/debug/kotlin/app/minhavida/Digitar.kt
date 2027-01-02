package app.minhavida

import android.content.*
import android.os.SystemClock
import android.util.Log
import app.minhavida.dados.*
import kotlinx.coroutines.launch
import java.io.File

/**
 * Só na versão de teste; só o adb consegue chamar. texto: vai para a área de transferência, para o emulador colar (acentos).
 * reconhecedor: escolhe o reconhecedor de voz local (dados/VozAndroid.kt). fala: um .wav de files/ entra no microfone da conversa por voz. provar: idem, direto no reconhecedor.
 */
class Digitar : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        microfoneDaVoz = { a, _ -> MicrofoneComFala(a) } // sem fala posta, passa o som de verdade
        i.getStringExtra("reconhecedor")?.let { return c.getSharedPreferences("teste", 0).edit().putString("reconhecedor", it).apply() }
        i.getStringExtra("fala")?.let { return MicrofoneComFala.por(File(c.filesDir, it)) }
        i.getStringExtra("provar")?.let { return provar(c.applicationContext as App, it, i.getIntExtra("antes", 0), i.getIntExtra("depois", 0)) }
        c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", i.getStringExtra("texto") ?: ""))
    }
}
/** O reconhecedor do aparelho com um .wav de files/, sem a tela: quanto ele acerta com mais ou menos silêncio nas pontas (ms). */
private fun provar(app: App, n: String, antes: Int, depois: Int) {
    val b = File(app.filesDir, n).readBytes(); val som = ByteArray(antes * 32) + b.copyOfRange(44, b.size) + ByteArray(depois * 32); lateinit var o: Ouvido; val e = kotlinx.coroutines.MainScope()
    val r = java.util.Random(5); for (k in som.indices step 2) { val v = ((som[k + 1].toInt() shl 8) or (som[k].toInt() and 255)) + r.nextInt(25) - 12; som[k] = v.toByte(); som[k + 1] = (v shr 8).toByte() } // zeros puros não existem num microfone
    fun diz(t: String) = Log.i("Voz", "${SystemClock.elapsedRealtime()} prova $n $antes $depois: $t")
    o = AparelhoDeVozDoSistema(app).ouvido({}, { diz("ERRO $it") })
    e.launch { for (k in som.indices step 3200) { o.ouvir(som.copyOfRange(k, minOf(k + 3200, som.size))); kotlinx.coroutines.delay(60) }; o.terminar { diz(o.dito); o.soltar() } }
}
/**
 * O microfone de verdade, aberto como sempre (permissão, ligação, outro app), com a fala da prova posta por cima do som dele. Com o notebook ocupado, o emulador perde
 * pedaços do som que entra de fora, e a prova mediria a bancada, não o app.
 */
class MicrofoneComFala(app: App) : Escuta {
    private val m = Microfone(app, false)
    override fun abrir(ouvir: (ByteArray, Int) -> Unit, perdeu: () -> Unit) = m.abrir({ b, n -> trocar(b, n); ouvir(b, n) }, perdeu)
    override fun fechar(depois: () -> Unit) = m.fechar(depois)
    companion object {
        private var som = ByteArray(0); private var i = 0
        @Synchronized fun por(f: File) { som = f.readBytes().let { it.copyOfRange(44, it.size) }; i = 0 }
        @Synchronized private fun trocar(b: ByteArray, n: Int) {
            if (i >= som.size) return
            val q = minOf(n, som.size - i); som.copyInto(b, 0, i, i + q); i += q
            if (i >= som.size) Log.i("Voz", "${SystemClock.elapsedRealtime() - (n - q) / 32} fala acabou")
        }
    }
}
