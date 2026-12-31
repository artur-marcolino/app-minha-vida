package app.minhavida.novo.pc

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL

/** Os painéis moram no notebook e só existem na rede de casa: o app não os desenha, só leva até lá. Só no computador, por decisão do dono (31/12/2026). */
internal const val PAINEIS = "http://painel.local:8800"
/** Procurar o nome na rede de casa não tem prazo próprio: quem manda é este. */
internal const val PRAZO_DOS_PAINEIS = 6000L
/** Nas provas, responde no lugar da rede. */
internal var paineisRespondem: (String) -> Boolean = ::responde

internal fun responde(endereco: String): Boolean = runCatching {
    val c = URL(endereco).openConnection(Proxy.NO_PROXY) as HttpURLConnection
    try { c.connectTimeout = 4000; c.readTimeout = 4000; c.instanceFollowRedirects = false; c.responseCode in 200..399 } finally { c.disconnect() }
}.getOrDefault(false)

/** Confere antes de abrir: fora de casa, ou com o notebook desligado, o navegador mostraria uma aba morta sem dizer por quê. Um toque por vez. */
internal fun MesaPc.abrePaineis(ctx: Context, escopo: CoroutineScope) {
    if (procurandoPaineis) return; procurandoPaineis = true
    escopo.launch {
        try {
            val demora = launch { delay(700); raiz.aviso("Procurando os painéis", ms = PRAZO_DOS_PAINEIS) }
            val r = escopo.async(Dispatchers.IO) { paineisRespondem(PAINEIS) }; val ha = withTimeoutOrNull(PRAZO_DOS_PAINEIS) { r.await() } == true; demora.cancel()
            if (ha) { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PAINEIS))); raiz.aviso("Painéis abertos no navegador", ms = 2500) }
            else raiz.aviso("Os painéis não responderam. Eles só abrem na rede de casa, com o notebook ligado.", "Tentar", ms = 9000) { abrePaineis(ctx, escopo) }
        } catch (e: CancellationException) { throw e } catch (_: ActivityNotFoundException) { raiz.aviso("Não consegui abrir o navegador.") } finally { procurandoPaineis = false }
    }
}
