package app.minhavida.novo.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.minhavida.dados.NO_COMPUTADOR
import app.minhavida.BuildConfig
import app.minhavida.novo.base.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Sem conta: um botão só. O navegador abre, ele escolhe a conta e volta para cá. */
@Composable fun TelaEntrar(aoEntrar: () -> Unit) {
    val mv = LocalMv.current; val recado by mv.recadoLogin.collectAsState(); var indo by remember { mutableStateOf(false) }; var voltou by remember { mutableIntStateOf(0) }; val v = vibrador()
    // voltou do navegador sem ter entrado: dou um instante para o código valer e solto o botão
    LifecycleResumeEffect(Unit) { voltou++; onPauseOrDispose { } }; LaunchedEffect(voltou) { if (indo && voltou > 0) { delay(4000); indo = false } }; LaunchedEffect(recado) { if (recado != null) { indo = false; v(Vibra.ERRO) } }
    BoxWithConstraints(Modifier.fillMaxSize()) { val alto = if (NO_COMPUTADOR) ((maxHeight - 290.dp) / 2).coerceAtLeast(24.dp) else (maxHeight * .355f).coerceAtMost(330.dp)
        // o limite vem antes de encher: depois, a largura mínima já seria a da janela
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = if (NO_COMPUTADOR) 468.dp else 528.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = topoDaTela() + alto, bottom = rodape() + 24.dp)) {
            T("Minha Vida", Modifier.semantics { heading() }, if (NO_COMPUTADOR) app.minhavida.novo.pc.LETRA_H1 else Letra.h); T("Conversa, agenda, notas e dinheiro num lugar só.", Modifier.padding(top = 8.dp, bottom = 28.dp), cor = Cor.t2)
            AbreEFecha(recado != null) { Recado(recado.orEmpty(), modifier = Modifier.padding(bottom = 14.dp).semantics { liveRegion = LiveRegionMode.Assertive }) }
            Box(Modifier.fillMaxWidth(), Alignment.Center) { Botao(if (indo) "" else "Entrar com o Google", { indo = true; mv.recadoLogin.value = null; voltou = 0; aoEntrar() }, Modifier.fillMaxWidth(), Tom.PRINCIPAL, ligado = !indo, altura = 56.dp); if (indo) Gira(24.dp) }
            S(if (indo) "Escolha a conta no navegador" else "Só a conta dona do app entra.", Modifier.fillMaxWidth().padding(top = 14.dp), alinhar = androidx.compose.ui.text.style.TextAlign.Center)
            if (BuildConfig.TESTE) Botao("Entrar no servidor de teste", { mv.escopo.launch { mv.entrarNoTeste() } }, Modifier.fillMaxWidth().padding(top = 24.dp))
        }
    }
}
