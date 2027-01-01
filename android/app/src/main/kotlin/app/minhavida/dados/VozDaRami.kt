package app.minhavida.dados

import app.minhavida.nucleo.objeto
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/*
 * A voz da Rami na conversa por voz: o notebook gera o som de cada frase (servidor/voz) e o app toca conforme chega, com a frase seguinte já pedida, para não haver
 * silêncio entre as duas. O notebook demorou ou caiu: a frase, e o que vier depois dela, sai na voz do aparelho, que fica ligada de reserva o tempo todo.
 * Voz: tiny-voca-ptbr, de SemFence (Gustavo Toledo), CC BY 4.0. O crédito que o dono vê está em Ajustes, Voz da conversa.
 */

/** Quem fala na conversa por voz. */
enum class QuemFala(val id: String, val nome: String) { RAMI("rami", "Da Rami"), APARELHO("aparelho", "Do aparelho") }
const val CREDITO_DA_VOZ = "tiny-voca-ptbr, de SemFence (Gustavo Toledo)"
const val LICENCA_DA_VOZ = "CC BY 4.0"
const val ENDERECO_DA_VOZ = "https://huggingface.co/semfence/tiny-voca-ptbr"

/** Por onde o som dela sai do aparelho: PCM de 16 bits, um canal. Só abrir() e tocar() podem demorar; nunca na linha da tela. */
interface SaidaDeSom {
    fun abrir(hz: Int)
    /** Entrega um pedaço curto; volta quando ele coube na fila do som. */
    fun tocar(b: ByteArray, de: Int, n: Int)
    /** Espera o que foi entregue sair pela caixa. */
    fun esvaziar()
    /** De 0 a 1, já. Vale até calar(). */
    fun volume(v: Float) {}
    /** Silêncio já, e solta o som. Pode ser chamado a qualquer hora, de qualquer linha. */
    fun calar()
}

/** Tudo aqui corre na linha da tela, menos a rede e a entrega do som. */
internal class VozDaRami(private val cs: Conversas, private val saida: SaidaDeSom, private val reserva: Boca, private val comecou: (Int) -> Unit, private val acabou: (Int) -> Unit, private val marcar: (String) -> Unit) : Boca {
    private class Frase(var n: Int, val texto: String) { val som = Channel<ByteArray>(Channel.UNLIMITED); var chamada: Call? = null; var pediu = false }
    private val escopo get() = cs.mv.escopo; private val http = cs.mv.http
    private val rede = http.cliente.newBuilder().connectTimeout(PRAZO, TimeUnit.MILLISECONDS).readTimeout(PRAZO * 2, TimeUnit.MILLISECONDS).retryOnConnectionFailure(true).build()
    private var adiantada: Frase? = null
    private val fila = ArrayDeque<Frase>(); private var toca: Job? = null; private var vez = 0
    private var fora = false; private var olhou = 0L; private var olhando = false; private val naReserva = HashSet<Int>()
    private var erroDaReserva: String? = null; private var avisar: (String?) -> Unit = {}
    private fun tempo() = System.nanoTime() / 1_000_000
    private val querRami get() = cs.quemFala == QuemFala.RAMI

    /** A voz do aparelho é ligada junto: se o notebook falhar no meio de uma resposta, ela já está pronta. */
    override fun preparar(pronta: (String?) -> Unit) {
        avisar = pronta; olhar(); if (querRami) pronta(null)
        reserva.preparar { e -> erroDaReserva = e; if (!querRami || e != null && fora) pronta(e) }
    }
    /** O notebook está aí? Também acorda o modelo, que solta a memória depois de 10 minutos parado. */
    private fun olhar() {
        if (!querRami || olhando || olhou > 0 && tempo() - olhou < (if (fora) DE_NOVO else 240_000)) return
        olhando = true; olhou = tempo()
        escopo.launch {
            val ok = runCatching { withTimeout(8000) { http.mandar("POST", "/api/voz/acordar" + if (cs.bocaRapida) "?boca=1" else "", ByteArray(0).toRequestBody(), com = rede).status in 200..299 } }.getOrDefault(false)
            olhando = false; if (fora == ok) marcar(if (ok) "a voz do notebook voltou" else "a voz do notebook não respondeu"); fora = !ok
        }
    }
    override fun falar(n: Int, texto: String) {
        // quem está no meio de uma resposta termina com a mesma voz
        if (toca?.isActive != true && (!querRami || fora) || naReserva.isNotEmpty()) { olhar(); return naDoAparelho(n, texto) }
        olhar(); val pronta = adiantada; adiantada = null; fila += if (pronta?.texto == texto) pronta.also { it.n = n } else { pronta?.let(::largar); Frase(n, texto) }; adiantar(); if (toca?.isActive != true) tocar()
    }
    private fun naDoAparelho(n: Int, texto: String) { erroDaReserva?.let { return avisar(it) }; naReserva += n; reserva.falar(n, texto) }
    /** A reserva acabou esta frase. */
    internal fun reservaAcabou(n: Int) { naReserva -= n; acabou(n) }

    /** A que toca e a próxima já pedidas; as outras esperam, para não gerar o que ele pode calar. */
    private fun adiantar() = fila.take(2).filter { !it.pediu }.forEach(::pedir)
    private fun pedir(f: Frase) {
        f.pediu = true; val corpo = objeto("texto" to f.texto.take(2000), "ritmo" to (cs.ritmoDaVoz / 1.05f).coerceIn(.5f, 2f).toDouble()).toString().toRequestBody(JSON)
        val c = rede.newCall(Request.Builder().url(http.url("/api/voz")).post(corpo).build()); f.chamada = c
        escopo.launch(Dispatchers.IO) {
            try {
                c.execute().use { r ->
                    if (!r.isSuccessful || r.header("content-type")?.startsWith("audio/L16") != true) throw IOException("voz: ${r.code}")
                    val s = r.body.byteStream(); val b = ByteArray(9600); var resto = 0 // uma amostra são dois bytes: a metade que sobra vai com o pedaço seguinte
                    while (true) { val q = s.read(b, resto, b.size - resto); if (q < 0) break; val t = resto + q; val par = t and 1.inv(); if (par > 0) f.som.trySend(b.copyOf(par)); resto = t - par; if (resto > 0) b[0] = b[par] }
                }
                f.som.close()
            } catch (e: Exception) { f.som.close(e) }
        }
    }
    private fun tocar() {
        val antes = toca; val eu = ++vez
        toca = escopo.launch {
            antes?.join(); var aberta = false // a de antes ainda pode estar soltando o som
            try {
                while (fila.isNotEmpty()) {
                    val f = fila.first(); adiantar(); var disse = false; var bom = true
                    while (true) {
                        val r = withTimeoutOrNull(PRAZO) { f.som.receiveCatching() }; if (r == null) { marcar("a voz do notebook demorou"); bom = false; break }
                        val b = r.getOrNull(); if (b == null) { r.exceptionOrNull()?.let { marcar("a voz do notebook falhou: ${it.message}"); bom = false }; break }
                        if (!aberta) { withContext(Dispatchers.IO) { saida.abrir(HZ) }; aberta = true }
                        if (!disse) { disse = true; comecou(f.n) }
                        withContext(Dispatchers.IO) { var i = 0; while (i < b.size) { ensureActive(); val q = minOf(FATIA, b.size - i); saida.tocar(b, i, q); i += q } }
                    }
                    if (!bom) { if (aberta) withContext(Dispatchers.IO) { saida.esvaziar(); saida.calar() }; aberta = false; return@launch cair() }
                    if (!disse) comecou(f.n) // não havia nada para dizer
                    fila.removeFirst()
                    if (fila.isEmpty()) { if (aberta) withContext(Dispatchers.IO) { saida.esvaziar() }; if (fila.isEmpty() && aberta) { saida.calar(); aberta = false } } // ninguém ouve antes de o som acabar de sair
                    acabou(f.n)
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { marcar("a caixa de som falhou: ${e.message}"); aberta = false; saida.calar(); cair() } finally { if (aberta || eu != vez) saida.calar() }
        }
    }
    /** O que faltava sai na voz do aparelho, a frase cortada desde o começo dela. */
    private fun cair() { val l = fila.toList(); fila.clear(); l.forEach(::largar); fora = true; olhou = tempo(); toca = null; for (f in l) naDoAparelho(f.n, f.texto) }
    private fun largar(f: Frase) { f.chamada?.cancel(); f.som.cancel() }
    /** O som da primeira frase começa a ser feito antes de ele confirmar que terminou. Vazio: não é mais ela. */
    override fun adiantar(texto: String) { adiantada?.let(::largar); adiantada = null; if (texto.isNotEmpty() && querRami && !fora && naReserva.isEmpty()) adiantada = Frase(0, texto).also(::pedir) }
    override fun volume(v: Float) { saida.volume(v); reserva.volume(v) }
    override fun calar() {
        vez++; val t = toca; if (t?.isActive == true) { t.cancel(); saida.calar() }
        adiantada?.let(::largar); adiantada = null; fila.forEach(::largar); fila.clear(); naReserva.clear(); reserva.calar()
    }
    override fun fechar() { calar(); olhou = 0; erroDaReserva = null; reserva.fechar() }
    companion object { /** o notebook falhou: de quanto em quanto tempo ver se voltou */ internal var DE_NOVO = 15_000L; const val HZ = 24_000; /** quanto esperar por um pedaço do som antes de trocar de voz */ const val PRAZO = 2500L; private const val FATIA = 1920 /* 40 ms */; private val JSON = "application/json; charset=utf-8".toMediaType() }
}
