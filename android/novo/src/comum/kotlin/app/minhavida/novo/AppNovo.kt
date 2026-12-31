package app.minhavida.novo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import app.minhavida.App
import app.minhavida.BuildConfig
import app.minhavida.dados.NO_COMPUTADOR
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.MenuDoApp
import app.minhavida.novo.chat.TelaEntrar
import kotlinx.coroutines.flow.MutableStateFlow

/** O app novo inteiro. destino: o que um aviso ou atalho pede para abrir ("RAMI|conversa:abc"). */
@Composable fun AppNovo(app: App, destino: MutableStateFlow<String?>, aoEntrar: () -> Unit) {
    val mv = app.mv; val a = remember { Aparencia(app, mv.prefs) }
    CompositionLocalProvider(LocalMv provides mv) { ComAparencia(a) { Box(Modifier.fillMaxSize().background(Cor.bg)) {
        val logado by mv.logado.collectAsState()
        if (!logado) TelaEntrar(aoEntrar) else {
            val c = rememberCasca(AREAS, "chat/inicio", NO_COMPUTADOR)
            c.bichinhoLigado = a.bichinho
            // os recados que nascem nos dados (apagou, falhou) saem na mesma faixa
            LaunchedEffect(c) { mv.aviso.collect { v -> if (v != null) { mv.fecharAviso(v); val f = v.aoTocar; c.aviso(v.texto, v.acao, acao = if (f == null) null else ({ f() })) } } }
            LaunchedEffect(c) { destino.collect { d -> if (d != null) { destino.value = null; abrirDestino(c, d) } } }
            if (NO_COMPUTADOR) CascaPc(c) else CascaCelular(c) { MenuDoApp(it) }
        }
    } } }
}
/** Os endereços dos avisos vêm do app de sempre: "RAMI|conversa:abc", "AGENDA|evento:x". */
internal fun abrirDestino(c: Casca, d: String) {
    // só na versão de teste, para os roteiros abrirem qualquer tela já com a conta: "TELA|financas/conta&id=3"
    if (BuildConfig.TESTE && d.startsWith("TELA|")) { val p = d.removePrefix("TELA|").split('&'); c.trocar(p[0], *p.drop(1).map { it.substringBefore('=') to it.substringAfter('=') }.toTypedArray()); return }
    val x = d.substringAfter('|', ""); if (d.startsWith("RAMI|conversa:")) c.trocar("chat/conversa", "id" to x.substringAfter(':')) else if (d.startsWith("RAMI|agente:")) c.ir("chat/agente", "id" to x.substringAfter(':'))
    else c.areas.find { it.id == d.substringBefore('|').lowercase() }?.takeIf { it.construida }?.let { a -> a.destino?.invoke(c, x) ?: c.trocar(a.inicio) }
}
