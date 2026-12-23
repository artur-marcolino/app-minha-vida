package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.dados.NO_COMPUTADOR
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import androidx.compose.ui.text.style.TextAlign
import app.minhavida.BuildConfig
import kotlinx.coroutines.launch

@Composable fun TelaEntrar(aoEntrar: () -> Unit) {
    val mv = LocalMv.current; val recado by mv.recadoLogin.collectAsState()
    Column(Modifier.fillMaxSize().pontilhado().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(18.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        RetratoRami(if (NO_COMPUTADOR) 420.dp else 300.dp, detalhado = NO_COMPUTADOR)
        T("MINHA VIDA", estilo = Letra.numero.copy(shadow = androidx.compose.ui.graphics.Shadow(Cor.rosa, androidx.compose.ui.geometry.Offset(8f, 8f), 0f)), cor = Cor.janela)
        Janela("ENTRAR.EXE", Modifier.widthIn(max = 460.dp)) {
            T("Entre com a sua conta do Google. O navegador abre, você escolhe a conta e volta para cá.")
            recado?.let { T(it, Modifier.fillMaxWidth().background(Cor.ambar).padding(8.dp)) }
            Botao("Entrar com o Google", aoEntrar, Modifier.fillMaxWidth(), Tipo.PRINCIPAL)
            if (BuildConfig.TESTE) Botao("Entrar no servidor de teste", { mv.escopo.launch { mv.entrarNoTeste() } }, Modifier.fillMaxWidth())
        }
        T("Só a conta dona do app consegue entrar.", estilo = Letra.miudo, cor = Cor.lilas, alinhar = TextAlign.Center)
    }
}
