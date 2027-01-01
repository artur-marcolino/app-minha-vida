package app.minhavida.dados

import androidx.compose.runtime.*
import app.minhavida.App
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

/** O microfone de cada sistema (Microfone, em ConversasVoz.kt e ConversasVozPc.kt): som cru de 16 kHz, 16 bits, um canal. */
interface Escuta {
    /** Devolve o que deu errado, ou null. ouvir e perdeu chegam de outra linha; perdeu = ligação, outro app, microfone desligado. */
    fun abrir(ouvir: (ByteArray, Int) -> Unit, perdeu: () -> Unit): String?
    /** depois roda quando a última sílaba já foi entregue. */
    fun fechar(depois: () -> Unit)
}
/** Os testes trocam por um microfone de mentira. */
var novaEscuta: (App) -> Escuta = { Microfone(it) }

/**
 * Leva o som da fila ao servidor do dono e traz o texto. O mesmo caminho serve ao ditado e à conversa por voz.
 * Sem rede, espera e manda de novo: a fila só esquece o som depois que o texto dele está firme.
 */
class FioDoDitado(private val cs: Conversas, minimo: Int = FilaDitado.HZ / 5, /** ele fala por cima da voz da Rami: o servidor também procura uma ordem curta ("chega") */ private val cima: Boolean = false) {
    var ordem = false; private set
    @Volatile private var sessao = "" // antes da fila, que a preenche ao nascer
    val fila = FilaDitado(minimo) { UUID.randomUUID().toString().also { sessao = it } }
    var semRede by mutableStateOf(false); internal set
    private var envio: Job? = null
    private val rede by lazy { cs.mv.http.cliente.newBuilder().callTimeout(25, TimeUnit.SECONDS).build() }

    /** Chame a cada som novo ou mudança na fila; com um envio andando, não faz nada. terminou = não falta nada virar texto. */
    fun levar(mudou: () -> Unit, falhou: (String) -> Unit, terminou: () -> Unit) {
        if (envio?.isActive == true) return
        envio = cs.mv.escopo.launch {
            var ruins = 0; var recusas = 0
            while (!fila.terminou) {
                val p = fila.proximo(); if (p == null) { delay(40); continue }
                try {
                    val r = cs.mv.http.mandar("POST", "/api/ditado/${p.id}?de=${p.de}" + (if (p.fim) "&fim=1" else "") + if (cima && !ordem) "&cima=1" else "", p.som.toRequestBody(SOM), com = rede); val o = r.corpo; val cod = o?.get("error").obj()?.txt("code")
                    when {
                        r.status == 200 && o != null -> { if (o.txt("ordem").isNotEmpty()) ordem = true; fila.respondeu(p, o.longo("tem").toInt(), o.longo("base").toInt(), o["firmes"].lista().orEmpty().map { it.texto() }, o.txt("parcial")); semRede = false; ruins = 0; recusas = 0; mudou() }
                        r.status == 409 && ++recusas < 6 -> fila.perdida(p)
                        r.status == 401 -> { fila.falhou(p); parou(falhou, "Entre de novo na sua conta."); return@launch }
                        cod == "ditado_fora" && ++ruins >= 5 || r.status in 400..499 -> { fila.falhou(p); parou(falhou, "O reconhecimento de voz não respondeu. O que falta não virou texto."); return@launch }
                        else -> { fila.falhou(p); semRede = cod != "ditado_fora"; delay(1500) } // o servidor de casa não respondeu
                    }
                } catch (e: CancellationException) { fila.falhou(p); throw e } catch (_: SemRede) { fila.falhou(p); semRede = true; delay(1500) }
            }
            envio = null; terminou()
        }
    }
    private fun parou(falhou: (String) -> Unit, m: String) { semRede = false; envio = null; falhou(m) }
    /** Desiste do que falta, e o servidor esquece o som já; sem isto, esqueceria em minutos. */
    fun soltar() { envio?.cancel(); envio = null; val s = sessao; cs.mv.escopo.launch { runCatching { cs.mv.http.mandar("DELETE", "/api/ditado/$s", ByteArray(0).toRequestBody(), com = rede) } } }
    private companion object { val SOM = "application/octet-stream".toMediaType() }
}

/**
 * O dono fala e o texto aparece na caixa desta conversa. O som vai aos pedaços ao servidor dele e não é guardado; o texto é um rascunho comum, que só sai quando ele toca em Enviar.
 * Vive fora da tela: sair dela fecha o microfone, e o que faltava ainda vira texto.
 */
class Ditado(private val cs: Conversas, val c: ConversaAberta) {
    enum class Fase { OUVINDO, TERMINANDO, FALHOU }
    var fase by mutableStateOf(Fase.OUVINDO); internal set
    private val fio = FioDoDitado(cs); private val fila get() = fio.fila
    var semRede by fio::semRede; internal set
    var erro by mutableStateOf(""); internal set
    var tempo by mutableLongStateOf(0); internal set
    var volume by mutableStateOf(List(Gravador.BARRAS) { 0f }); internal set
    /** Ele tocou em Enviar com a fala ainda virando texto. */
    var enviarNoFim by mutableStateOf<(() -> Unit)?>(null); private set
    /** Os botões não trocam de lugar debaixo do dedo durante o ditado. */
    val comecouVazio = c.texto.isBlank() && c.anexos.isEmpty()

    private val texto = TextoDitado(c.texto, c.cursor)
    @Volatile private var pico = 0; @Volatile private var vez = 0
    private var mic: Escuta? = null; private var relogio: Job? = null; private var falado = 0L
    private val escopo get() = cs.mv.escopo

    internal fun comecar() { if (abrir()) { c.ditado = this; mandarSom() } }
    private fun abrir(): Boolean {
        val n = ++vez; val m = novaEscuta(cs.app)
        m.abrir({ b, q -> if (n == vez) { fila.por(b, q); var p = 0; for (i in 0 until q - 1 step 2) p = maxOf(p, kotlin.math.abs((b[i + 1].toInt() shl 8) or (b[i].toInt() and 255))); pico = maxOf(pico, p) } },
            { escopo.launch { if (n == vez) parar() } })?.let { c.recado = Recado(it); return false }
        mic = m; fase = Fase.OUVINDO; erro = ""; c.recado = null; pico = 0; val desde = System.nanoTime() / 1_000_000 - falado
        relogio = escopo.launch { while (true) { delay(90); tempo = System.nanoTime() / 1_000_000 - desde; falado = tempo; val v = pico; pico = 0; volume = volume.drop(1) + Math.sqrt(minOf(v, 32767) / 32767.0).toFloat(); if (tempo > MAX_MS) parar() } }
        return true
    }
    /** Fecha o microfone. O que já foi dito termina de virar texto. */
    fun parar() {
        val m = mic ?: return; mic = null; relogio?.cancel(); fase = Fase.TERMINANDO; volume = List(Gravador.BARRAS) { 0f }; val n = vez
        m.fechar { escopo.launch { if (n == vez) fila.parou() } }
    }
    /** Tocou de novo antes de terminar, ou depois de uma falha: continua o mesmo ditado. */
    fun continuar() { if (mic != null) return; enviarNoFim = null; fila.voltou(); if (!abrir()) fila.parou(); mandarSom() }
    fun tentar() { if (fase == Fase.FALHOU) { fase = Fase.TERMINANDO; erro = ""; mandarSom() } }
    fun enviarAoTerminar(f: () -> Unit) { if (fase == Fase.FALHOU) { soltar(); f() } else { enviarNoFim = f; parar() } }
    /** Volta ao texto de antes do ditado. */
    fun cancelar() { soltar(); c.escrever(texto.original) }
    /** Para na hora e fica com o texto que já apareceu. */
    fun soltar() { vez++; mic?.fechar {}; mic = null; relogio?.cancel(); fio.soltar(); if (c.ditado === this) c.ditado = null }

    private fun mandarSom() = fio.levar(::mostrar, ::falhar) { mostrar(); if (c.ditado === this) c.ditado = null; enviarNoFim?.let { f -> enviarNoFim = null; f() } }
    private fun falhar(m: String) { parar(); enviarNoFim = null; erro = m; fase = Fase.FALHOU }
    /** O que ele digitou no meio fica; o cursor dele só anda se estava acompanhando a fala. */
    private fun mostrar() {
        texto.editou(c.texto); val fim = texto.cursor; val dele = c.cursor; texto.ouviu(fila.dito); val t = texto.texto; if (t == c.texto) return
        c.escrever(t, if (dele == fim) texto.cursor else if (dele < fim) dele else dele + texto.cursor - fim)
    }
    private companion object { const val MAX_MS = 15 * 60_000L }
}
private fun kotlinx.serialization.json.JsonElement.texto() = (this as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
