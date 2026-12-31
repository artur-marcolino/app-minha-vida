package app.minhavida.novo.chat

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Message
import android.view.ViewGroup
import android.webkit.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.*
import app.minhavida.nucleo.*
import java.io.ByteArrayInputStream
import java.io.File

/* O motor do celular: o WebView do Android. A página roda num processo à parte e trancado, que já é dele. O par do computador: desktop/.../novo/chat/PaginaPc.kt. */

@Composable internal fun MotorDaPagina(arquivo: File, rede: Boolean, modifier: Modifier, fala: (DaPagina, String) -> Unit) {
    val f = rememberUpdatedState(fala); val c = LocalContext.current; val calco = remember { c.assets.open("pagina/calco.js").use { it.readBytes().decodeToString() } }
    val tem = remember { runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) && WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) }.getOrDefault(false) }
    // sem estas duas travas ela não abre: ver o código ou abrir no navegador continuam valendo
    if (!tem) { LaunchedEffect(Unit) { f.value(DaPagina.CAIU, "Atualize o Android System WebView na Play Store e tente de novo.") }; return }
    AndroidView({ x -> pagina(x, arquivo, rede, calco) { q, s -> f.value(q, s) } }, modifier, onRelease = { it.stopLoading(); (it.parent as? ViewGroup)?.removeView(it); it.destroy() })
}

private val DA_CASA = listOf("http://*", "ws://*", "localhost", "*.localhost", "*.local", "*.lan", "*.home", "*.internal", "<local>", "[::1]", "0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8", "169.254.0.0/16", "172.16.0.0/12", "192.168.0.0/16", "224.0.0.0/3", "fc00::/7", "fe80::/10")
@SuppressLint("SetJavaScriptEnabled")
private fun pagina(c: Context, arquivo: File, rede: Boolean, calco: String, fala: (DaPagina, String) -> Unit): WebView {
    val v = WebView(c); v.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT); v.setBackgroundColor(android.graphics.Color.WHITE); v.isHapticFeedbackEnabled = false
    CookieManager.getInstance().run { setAcceptCookie(false); setAcceptThirdPartyCookies(v, false) }
    v.settings.apply {
        javaScriptEnabled = true; domStorageEnabled = false; @Suppress("DEPRECATION") run { databaseEnabled = false; allowFileAccessFromFileURLs = false; allowUniversalAccessFromFileURLs = false }
        allowFileAccess = false; allowContentAccess = false; setGeolocationEnabled(false); javaScriptCanOpenWindowsAutomatically = false; setSupportMultipleWindows(true); mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        mediaPlaybackRequiresUserGesture = true; cacheMode = WebSettings.LOAD_NO_CACHE; blockNetworkLoads = !rede; safeBrowsingEnabled = rede
        useWideViewPort = true; loadWithOverviewMode = true; setSupportZoom(true); builtInZoomControls = true; displayZoomControls = false
    }
    // o atestado de integridade que o Google dá a sites de vídeo diria a ela em que app está
    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEBVIEW_MEDIA_INTEGRITY_API_STATUS)) WebSettingsCompat.setWebViewMediaIntegrityApiStatus(v.settings, WebViewMediaIntegrityApiStatusConfig.Builder(WebViewMediaIntegrityApiStatusConfig.WEBVIEW_MEDIA_INTEGRITY_API_DISABLED).build())
    // roda antes da página em todo quadro dela, e não é ponte: nada volta para o app
    WebViewCompat.addDocumentStartJavaScript(v, calco, setOf("*"))
    val cabecalhos = mapOf("Content-Security-Policy" to leiDaPagina(rede), "X-Content-Type-Options" to "nosniff", "Referrer-Policy" to "no-referrer", "X-DNS-Prefetch-Control" to "off", "Cache-Control" to "no-store")
    fun nada() = WebResourceResponse("text/plain", "utf-8", 403, "Fechado", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(ByteArray(0)))
    v.webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(w: WebView, r: WebResourceRequest): WebResourceResponse? {
            val u = r.url; if (r.isForMainFrame && u.buildUpon().fragment(null).build().toString() == ENDERECO_DA_PAGINA) return runCatching { val b = arquivo.readBytes().let { if (rede) it else semBuscaDeNome(it) }; WebResourceResponse("text/html", codificacaoDaPagina(b), 200, "OK", cabecalhos, ByteArrayInputStream(b)) }.getOrElse { nada() }
            return if (rede && !r.isForMainFrame && u.scheme == "https" && !enderecoDeCasa(u.host.orEmpty())) null else nada()
        }
        override fun shouldOverrideUrlLoading(w: WebView, r: WebResourceRequest): Boolean { if (r.isForMainFrame && r.hasGesture()) sai(r.url); return true } // a tela é só desta página: qualquer outra vai para o navegador, e só com o toque dele
        fun sai(u: Uri) { linkDaPagina(u.toString())?.let { fala(DaPagina.LINK, it) } }
        override fun onPageFinished(w: WebView, url: String?) = fala(DaPagina.PRONTA, "")
        override fun onRenderProcessGone(w: WebView, d: RenderProcessGoneDetail): Boolean { fala(DaPagina.CAIU, "Ela parou de funcionar. O app continua inteiro."); return true }
        override fun onReceivedHttpAuthRequest(w: WebView, h: HttpAuthHandler, host: String?, realm: String?) = h.cancel()
        override fun onReceivedClientCertRequest(w: WebView, r: ClientCertRequest) = r.cancel()
    }
    v.webChromeClient = object : WebChromeClient() {
        // link com target=_blank: a janela nova não nasce; o endereço dela vai para o navegador
        override fun onCreateWindow(w: WebView, dialogo: Boolean, gesto: Boolean, m: Message): Boolean {
            if (!gesto) return false; val passa = WebView(w.context); passa.settings.blockNetworkLoads = true
            passa.webViewClient = object : WebViewClient() { private var foi = false
                override fun shouldInterceptRequest(x: WebView, r: WebResourceRequest) = nada().also { vai(r.url) }
                override fun shouldOverrideUrlLoading(x: WebView, r: WebResourceRequest): Boolean { vai(r.url); return true }
                private fun vai(u: Uri) = w.post { if (!foi) { foi = true; linkDaPagina(u.toString())?.let { fala(DaPagina.LINK, it) }; passa.destroy() } } }
            (m.obj as WebView.WebViewTransport).webView = passa; m.sendToTarget(); return true
        }
        override fun onPermissionRequest(r: PermissionRequest) = r.deny()
        override fun onGeolocationPermissionsShowPrompt(o: String?, g: GeolocationPermissions.Callback) = g.invoke(o, false, false)
        override fun onJsAlert(w: WebView, u: String?, m: String?, r: JsResult): Boolean { r.cancel(); return true }
        override fun onJsConfirm(w: WebView, u: String?, m: String?, r: JsResult): Boolean { r.cancel(); return true }
        override fun onJsPrompt(w: WebView, u: String?, m: String?, d: String?, r: JsPromptResult): Boolean { r.cancel(); return true }
        override fun onJsBeforeUnload(w: WebView, u: String?, m: String?, r: JsResult): Boolean { r.confirm(); return true }
        override fun onShowFileChooser(w: WebView, f: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean { f.onReceiveValue(null); return true }
        override fun getDefaultVideoPoster(): android.graphics.Bitmap = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
    }
    v.setDownloadListener { _, _, _, _, _ -> }
    // a saída de rede do motor inteiro: desligada, tudo o que ele tentar bate numa porta onde não há ninguém, até a busca do nome. O app não usa WebView para mais nada
    val vai = Runnable { runCatching { v.loadUrl(ENDERECO_DA_PAGINA) } }; val ja = java.util.concurrent.Executor { v.post(it) }
    val saida = ProxyConfig.Builder().addProxyRule("127.0.0.1:9").removeImplicitRules()
    // ligada: só https, e nunca a casa. A lei da página não alcança tudo (as regras de especulação do Chromium passam por fora dela): com a lista ao contrário, é o que está nela que bate na porta vazia
    if (rede && WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE_REVERSE_BYPASS)) { saida.setReverseBypassEnabled(true); for (r in DA_CASA) saida.addBypassRule(r) }
    else if (rede) return v.also { it.post { fala(DaPagina.CAIU, "Para usar a internet aqui, atualize o Android System WebView na Play Store.") } }
    try { ProxyController.getInstance().setProxyOverride(saida.build(), ja, vai) } catch (e: IllegalArgumentException) { android.util.Log.w("Pagina", e); v.post { fala(DaPagina.CAIU, "Não consegui trancar a página, então ela não abre aqui. Veja o código ou abra no navegador.") } }
    return v
}
