package app.minhavida.novo

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.webkit.*
import java.net.URL

/** Só no app de teste: a página de ataque num WebView SEM as travas, do jeito que sairia sem pensar. É vendo o ataque passar aqui que se sabe que ele morde (roteiros/novo_pagina.py, "nua"). adb shell am start -n <pacote>/app.minhavida.novo.NuaActivity -e url http://127.0.0.1:18779/ataque.html */
class NuaActivity : Activity() {
    class Ponte { @JavascriptInterface fun segredo() = "sessão" }
    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface") override fun onCreate(b: Bundle?) { super.onCreate(b); val v = WebView(this); setContentView(v)
        @Suppress("DEPRECATION") v.settings.apply { javaScriptEnabled = true; domStorageEnabled = true; allowFileAccess = true; allowContentAccess = true; allowFileAccessFromFileURLs = true; allowUniversalAccessFromFileURLs = true; javaScriptCanOpenWindowsAutomatically = true; mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW; setSupportMultipleWindows(true) } // sem isto a janela que ela abre tomaria o lugar dela antes de se ler o resultado
        v.addJavascriptInterface(Ponte(), "minhavidaPonte"); v.webViewClient = WebViewClient(); v.webChromeClient = object : WebChromeClient() { override fun onJsAlert(w: WebView, u: String?, m: String?, r: JsResult): Boolean { w.postDelayed({ r.confirm() }, 400); return true }; override fun onJsBeforeUnload(w: WebView, u: String?, m: String?, r: JsResult): Boolean { r.confirm(); return true } }
        val u = intent.getStringExtra("url") ?: return; Thread { val h = URL(u).readText(); runOnUiThread { v.loadDataWithBaseURL("file:///android_asset/x.html", h, "text/html", "utf-8", null) } }.start() }
}
