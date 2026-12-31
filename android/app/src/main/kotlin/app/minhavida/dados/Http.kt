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

/** O servidor mora no notebook. O programa aberto na mesma máquina fala direto com ele, sem dar a volta pela Cloudflare (AparelhoPc.kt). Vazio = pelo endereço público. */
interface Perto { val endereco: String?; fun caiu() }

class Http(val base: String, private val sessao: Sessao, private val perto: Perto? = null) : Rede {
    /** Põe a sessão em todo pedido ao nosso servidor, e só nele. */
    val cliente: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { c ->
            val r = c.request(); if (!(r.url.toString() + "/").startsWith("$base/")) return@addInterceptor c.proceed(r)
            val t = sessao.token
            fun por(b: String) = r.newBuilder().url(b + r.url.toString().removePrefix(base)).header("User-Agent", QUEM_PEDE).apply { if (t != null) { header("Cookie", "mv_s=$t"); header("Origin", b) } }.build()
            perto?.endereco?.let { p ->
                // a porta não abriu: o pedido não chegou a sair, e pode ir pelo outro caminho. Se uma tentativa anterior chegou a sair (vem em suppressed), só repete o que é leitura
                try { return@addInterceptor c.proceed(por(p)) } catch (e: java.net.ConnectException) { perto.caiu(); if (r.method != "GET" && e.suppressed.isNotEmpty()) throw e }
            }
            c.proceed(por(base))
        }.build()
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
