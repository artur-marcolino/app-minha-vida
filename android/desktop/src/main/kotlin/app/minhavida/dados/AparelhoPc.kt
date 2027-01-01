package app.minhavida.dados

import app.minhavida.SoltaAInteira
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import android.content.Context
import android.util.Log
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.minhavida.App
import app.minhavida.BuildConfig
import app.minhavida.pc.Sistema
import app.minhavida.avisos.Avisos
import app.minhavida.ui.kobo.Cor
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.*
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface

const val NO_COMPUTADOR = true
/** Como o app se apresenta ao servidor, que conta os pedidos por aparelho (servidor/pedidos.mjs). */
val QUEM_PEDE = "minha-vida/${BuildConfig.VERSION_NAME} (${if (Sistema.WINDOWS) "windows" else "linux"})"
val SERVIDOR_PERTO: Perto? get() = Casa

/** Procura o servidor nesta máquina ao abrir e, enquanto não acha, a cada 30 s (no PC Windows, pelo caminho que o notebook abre: docs/nativo/LIMITE.md). Só o programa de verdade procura (Principal.kt): prova nenhuma pode achar o servidor do dono. */
object Casa : CaminhoDeCasa("http://127.0.0.1:8795")
/** Na porta do PC quem aceita a ligação é o ssh: com o notebook dormindo ou o servidor reiniciando ela abre e fecha, ou abre e fica muda. Por isso o caminho em uso é conferido a cada passo, e cai em duas faltas. */
open class CaminhoDeCasa(private val alvo: String, private val passo: Long = 3_000, private val volta: Long = 30_000) : Perto {
    @Volatile override var endereco: String? = null; internal set
    @Volatile override var aoCair: () -> Unit = {}
    override fun caiu() { endereco = null; aoCair() }
    override fun atende() = atende(alvo)
    private val VERSAO = Regex("^\\{\"ok\":true,\"versao\":\"[0-9a-f]{7,40}\"\\}$")
    /** Só vale se quem atende é o nosso servidor. */
    internal fun atende(e: String): Boolean = runCatching {
        val c = java.net.URI("$e/saude").toURL().openConnection(java.net.Proxy.NO_PROXY) as java.net.HttpURLConnection; c.connectTimeout = 500; c.readTimeout = 2000; c.instanceFollowRedirects = false; c.setRequestProperty("Connection", "close") // ligação nova a cada olhada: é ela que diz se a porta ainda serve
        try { c.responseCode == 200 && VERSAO.matches(c.inputStream.use { it.readNBytes(200) }.decodeToString()) } finally { c.disconnect() }
    }.getOrDefault(false)
    internal fun olhar() { if (endereco == null) { if (atende()) endereco = alvo } else if (!atende() && !atende() && endereco != null) caiu() }
    fun vigiar() = Thread { try { while (true) { olhar(); Thread.sleep(if (endereco == null) volta else passo) } } catch (_: InterruptedException) { } }.apply { isDaemon = true; name = "casa"; start() }
}

/** O Java não avisa quando a rede volta: olha a cada 10 s se apareceu uma interface ligada. */
fun aoVoltarARede(ctx: Context, f: () -> Unit) {
    fun ligada() = runCatching { NetworkInterface.getNetworkInterfaces().asSequence().any { it.isUp && !it.isLoopback && it.inetAddresses.hasMoreElements() } }.getOrDefault(true)
    CoroutineScope(Dispatchers.IO).launch { var antes = ligada(); while (true) { delay(10_000); val a = ligada(); if (a && !antes) withContext(Dispatchers.Main) { f() }; antes = a } }
}
/** No computador, fechar a janela já espera o envio (Principal.kt); minimizada, o programa segue ligado e envia sozinho. */
fun enviarDepois(app: App, garantia: Boolean = false) {}
/** Login do Google no navegador; a volta chega por um endereço que só existe nesta máquina, por 5 minutos (RFC 8252). */
private var espera: HttpServer? = null
fun abrirLogin(c: Context, mv: Mv): Boolean {
    espera?.stop(0)
    val s = portaDeVolta(); espera = s
    val fim = mv.escopo.launch { delay(300_000); s.stop(0) }
    s.createContext("/entrar") { x ->
        val q = x.requestURI.rawQuery.orEmpty().split('&').associate { java.net.URLDecoder.decode(it.substringBefore('='), "UTF-8") to java.net.URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }
        val codigo = q["codigo"]?.takeIf { it.length in 20..200 }; val erro = q["erro"]
        val b = ("<!doctype html><html lang=pt-BR><meta charset=utf-8><title>Minha Vida</title><body style='margin:0;min-height:100vh;display:grid;place-items:center;background:#0B0B0F;color:#E7E7FF;font:18px monospace'><p>" + (if (codigo != null) "Pronto. Pode fechar esta aba e voltar ao Minha Vida." else "O login não terminou. Volte ao Minha Vida e tente de novo.")).toByteArray()
        x.responseHeaders.add("content-type", "text/html; charset=utf-8"); x.responseHeaders.add("cache-control", "no-store"); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.use { it.write(b) }
        if (codigo == null && erro == null) return@createContext
        mv.escopo.launch { fim.cancel(); launch(Dispatchers.IO) { s.stop(1) }; if (codigo != null) mv.entrarComCodigo(codigo) else mv.recadoLogin.value = mensagemLogin(erro!!); trazerParaFrente?.invoke() }
    }
    s.start()
    return runCatching { Context.abrirFora(Uri.parse(mv.enderecoLogin() + "&porta=" + s.address.port)) }.onFailure { s.stop(0) }.isSuccess
}
/** O servidor aceita portas de 1025 a 64999, e o Windows sorteia até 65535: sorteia de novo se passar. */
private fun portaDeVolta(): HttpServer { while (true) { val s = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0); if (s.address.port < 65_000) return s; s.stop(0) } }
var trazerParaFrente: (() -> Unit)? = null
/** Fecha como o X da janela: grava e envia o que falta antes de sair. */
var fecharPrograma: (() -> Unit)? = null
/** A janela está na frente, com o dono olhando. */
@Volatile var janelaNaFrente = true

/** Aviso do sistema quando o dono está em outro programa. Com a janela na frente, a faixa do app já avisa. */
fun avisarFora(app: App, titulo: String, texto: String, destino: String) {
    if (janelaNaFrente || !app.mv.prefs.getBoolean("avisos", true)) return
    app.mv.escopo.launch { Avisos.mostrar("erro", titulo.replace(Regex("\\p{Cntrl}+"), " ").trim().take(60).ifEmpty { "Rami" }, texto) { trazerParaFrente?.invoke(); Context.aoIr?.invoke(destino) } }
}

@Composable fun BarraRolagem(estado: Any, modifier: Modifier) {
    val a = when (estado) { is ScrollState -> rememberScrollbarAdapter(estado); is LazyListState -> rememberScrollbarAdapter(estado); else -> return }
    VerticalScrollbar(a, modifier.fillMaxHeight().width(8.dp), style = ScrollbarStyle(40.dp, 8.dp, RectangleShape, 0, Cor.azul.copy(alpha = .55f), Cor.azulClaro))
}
fun telaToda() = DialogProperties(dismissOnBackPress = false, usePlatformDefaultWidth = false)
fun caixa() = DialogProperties(dismissOnBackPress = false)
/** O Esc é da caixa de cima. O do Compose não serve: a tecla chega também à janela de trás. */
@Composable fun FecharComEsc(fechar: () -> Unit) { BackHandler(true, fechar); DisposableEffect(Unit) { caixasAbertas++; onDispose { caixasAbertas-- } } }
var caixasAbertas = 0; private set
@Composable fun BarrasEscuras() {}
@Composable fun TelaAcesa() {}

/** No computador a conversa segue ao vivo mesmo com a janela minimizada. */
fun aoEntrarESair(app: App, entrou: () -> Unit, saiu: () -> Unit) {}
fun leitorDeImagens(app: App, cliente: () -> OkHttpClient): ImageLoader = ImageLoader.Builder(PlatformContext.INSTANCE).components { add(OkHttpNetworkFetcherFactory(callFactory = cliente)); add(SoltaAInteira) }
    .diskCache { DiskCache.Builder().directory(app.cacheDir.resolve("imagens").toOkioPath()).maxSizeBytes(200L shl 20).build() }.build()
