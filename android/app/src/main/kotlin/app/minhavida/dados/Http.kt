package app.minhavida.dados

import app.minhavida.nucleo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** O servidor respondeu com erro; a mensagem já vem em português, pronta para mostrar. */
class ErroServidor(val status: Int, val codigo: String, mensagem: String) : Exception(mensagem)

/** O servidor mora no notebook. O programa aberto na mesma máquina, ou no PC com o caminho aberto pelo notebook, fala direto com ele, sem dar a volta pela Cloudflare (AparelhoPc.kt). Vazio = pelo endereço público. */
interface Perto { val endereco: String?; /** não usar mais, até ele voltar a responder; solta o que estiver preso (aoCair) */ fun caiu(); var aoCair: () -> Unit; /** responde agora? */ fun atende(): Boolean }

class Http(val base: String, private val sessao: Sessao, private val perto: Perto? = null) : Rede {
    /** Põe a sessão em todo pedido ao nosso servidor, e só nele. */
    val cliente: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { c ->
            val r = c.request(); if (!(r.url.toString() + "/").startsWith("$base/")) return@addInterceptor c.proceed(r)
            val t = sessao.token
            fun por(b: String) = r.newBuilder().url(b + r.url.toString().removePrefix(base)).header("User-Agent", QUEM_PEDE).apply { if (t != null) { header("Cookie", "mv_s=$t"); header("Origin", b) } }.build()
            perto?.endereco?.let { p -> pelaCasa(c, por(p), perto)?.let { return@addInterceptor it } }
            c.proceed(por(base))
        }.eventListener(object : EventListener() { override fun canceled(call: Call) { filhos[call]?.cancel() } }).build()

    /** O que está indo pelo caminho de casa, por pedido de quem chamou. Fica à parte para poder ser solto sem desistir do pedido: a porta do PC aceita a ligação mesmo com o notebook dormindo, e aí nada responde. */
    private val filhos = java.util.concurrent.ConcurrentHashMap<Call, Call>()
    private val direto by lazy { OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS).eventListener(object : EventListener() { override fun callEnd(call: Call) { filhos.values.remove(call) }; override fun callFailed(call: Call, ioe: IOException) { filhos.values.remove(call) } }).build() } // o fim de quem chamou vem antes do fim do corpo: só o filho sabe quando a conversa ao vivo acabou
    init { perto?.aoCair = { filhos.values.forEach { it.cancel() } } } // inclusive a conversa ao vivo, que volta pelo endereço público do ponto em que parou
    /** Nulo: siga pelo endereço público. Leitura sempre segue; o que muda dado, só quando a porta nem abriu. Se pode ter chegado, falha como falta de rede: quem mandou confere e repete, como já faz. */
    private fun pelaCasa(c: Interceptor.Chain, r: Request, perto: Perto): Response? {
        val f = direto.newBuilder().readTimeout(c.readTimeoutMillis().toLong(), TimeUnit.MILLISECONDS).writeTimeout(c.writeTimeoutMillis().toLong(), TimeUnit.MILLISECONDS).build().newCall(r)
        filhos[c.call()] = f; if (c.call().isCanceled()) f.cancel(); if (perto.endereco == null) { filhos.remove(c.call()); return null } // caiu agora mesmo, e este nem saiu
        try { return f.execute() } catch (e: IOException) {
            if (c.call().isCanceled()) throw e // quem pediu desistiu
            if (e is java.net.SocketTimeoutException && perto.endereco != null && perto.atende()) throw e // só demorou: o caminho está bom
            if (perto.endereco != null) perto.caiu()
            if (r.method != "GET" && !(e is java.net.ConnectException && e.suppressed.isEmpty())) throw e
            return null
        }
    }
    /** Para respostas que ficam abertas (eventos ao vivo da conversa). */
    val aoVivo: OkHttpClient = cliente.newBuilder().readTimeout(0, TimeUnit.SECONDS).build()

    /** Para mandar mensagem: numa conexão travada desiste cedo, porque repetir é seguro (dados/Envio.kt). O servidor responde em poucos segundos: quem demora é a resposta da Rami, que vem por fora. */
    private val doEnvio by lazy { cliente.newBuilder().readTimeout(prazoDoEnvio, TimeUnit.MILLISECONDS).build() }

    fun url(caminho: String) = base + caminho

    override suspend fun pedir(metodo: String, caminho: String, corpo: String?, cabecalhos: Map<String, String>): Resposta =
        mandar(metodo, caminho, corpo?.toRequestBody(JSON) ?: if (metodo == "GET") null else ByteArray(0).toRequestBody(), cabecalhos)

    suspend fun mandar(metodo: String, caminho: String, corpo: RequestBody?, cabecalhos: Map<String, String> = emptyMap(), com: OkHttpClient = cliente): Resposta = withContext(Dispatchers.IO) {
        // sem ler a conta, o pedido iria sem dizer de onde vem: o servidor recusa com 403, e quem manda a fila toma a recusa por definitiva e joga a mudança fora
        if (caminho.startsWith("/api/") && sessao.ilegivel) throw SemSessao()
        val req = Request.Builder().url(url(caminho)).method(metodo, corpo).apply { cabecalhos.forEach { (k, v) -> header(k, v) } }.build()
        val r = try { com.newCall(req).esperar() } catch (e: IOException) { throw SemRede(e) }
        r.use {
            val txt = try { it.body.string() } catch (e: IOException) { throw SemRede(e) }
            Resposta(it.code, runCatching { lerJson(txt) }.getOrNull().obj())
        }
    }

    /** Pedido comum das telas: devolve o JSON ou lança SemRede, SemSessao ou ErroServidor. */
    suspend fun api(metodo: String, caminho: String, corpo: JsonElement? = null, /** o cliente não repete sozinho um pedido que pode ter chegado: quem chama confere antes */ umaVez: Boolean = false, /** mensagem com nome: prazo curto */ envio: Boolean = false): JsonObject {
        val r = if (envio) mandar(metodo, caminho, if (metodo == "GET") null else corpo.toString().toRequestBody(JSON), com = doEnvio) else if (umaVez) mandar(metodo, caminho, UmaVez(corpo.toString().toRequestBody(JSON))) else pedir(metodo, caminho, corpo?.toString())
        if (r.status == 401) throw SemSessao()
        if (r.status !in 200..299) {
            val e = r.corpo?.get("error").obj()
            throw ErroServidor(r.status, e?.txt("code") ?: "http_${r.status}", e?.txt("message")?.ifEmpty { null } ?: "O servidor respondeu com erro ${r.status}.")
        }
        return r.corpo ?: JsonObject(emptyMap())
    }
    private class UmaVez(private val b: RequestBody) : RequestBody() { override fun contentType() = b.contentType(); override fun contentLength() = b.contentLength(); override fun writeTo(sink: okio.BufferedSink) = b.writeTo(sink); override fun isOneShot() = true }
    companion object { private val JSON = "application/json; charset=utf-8".toMediaType(); /** as provas encurtam */ @Volatile internal var prazoDoEnvio = 20_000L }
}

suspend fun Call.esperar(): Response = suspendCancellableCoroutine { c ->
    c.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (c.isActive) c.resumeWithException(e) }
        override fun onResponse(call: Call, response: Response) { c.resume(response) { _, r, _ -> r.close() } }
    })
}
