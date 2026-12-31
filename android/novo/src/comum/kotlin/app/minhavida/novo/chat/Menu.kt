package app.minhavida.novo.chat

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.dados.Conversas
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*

/** O menu do celular: o retrato, as últimas conversas, as áreas e, junto do polegar, buscar e conversa nova. As áreas não saem do lugar: na tela baixa caem conversas, depois o retrato encolhe. */
@Composable fun MenuDoApp(c: Casca) {
    val cs = Conversas.de(LocalContext.current); val vida = LocalLifecycleOwner.current.lifecycle
    if (c.menuAberto) LaunchedEffect(cs) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { cs.vigiarLista() } }
    LaunchedEffect(cs) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { cs.agentes.vigiar() } }
    val pedem = cs.agentes.lista.orEmpty().count { it.pedidoAberto(cs.agentes.respondidos) != null }; SideEffect { c.pendentes = pedem }
    MenuDesenho(c, cs.lista, aberta = c.topo.takeIf { it.id == "chat/conversa" }?.txt("id").orEmpty(), pedem)
}

@Composable internal fun MenuDesenho(c: Casca, conversas: List<Conversa>?, aberta: String, pedem: Int) {
    val pe = rodape(); val mv = LocalMv.current; val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(top = topoDaTela() + 4.dp, bottom = pe)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // o retrato vem antes: na tela baixa caem conversas até sobrar uma, depois ele encolhe até 220 e só então sai
            val linha = 48.dp * LocalDensityFator(); val livre = maxHeight - linha
            val larg = ((livre - linha) / .875f).let { if (it >= 274.dp) 274.dp else if (it >= 220.dp) it else 0.dp }; val n = ((livre - larg * .875f) / linha).toInt().coerceIn(1, 3)
            Column(Modifier.padding(horizontal = 24.dp)) {
                if (larg > 0.dp) Retrato(larg)
                Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { S("Conversas", Modifier.weight(1f), estilo = Letra.sForte); Box(Modifier.offset(x = 12.dp).toque { c.trocar("chat/conversas") }.height(48.dp).padding(horizontal = 12.dp), Alignment.Center) { S("Ver todas") } }
                for (x in conversas.orEmpty().take(n)) key(x.id) { val on = x.id == aberta
                    Row(Modifier.fillMaxWidth().toqueLinha { if (on) c.menu(false) else c.trocar("chat/conversa", "id" to x.id) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(x.titulo, Modifier.weight(1f), if (on) Letra.forte else Letra.texto, linhas = 1); MarcaDaConversa(x, on)
                        if (on) BotaoIcone(Icone.dotsThree, "Opções da conversa", Modifier.offset(x = 12.dp), cor = Cor.t2) { c.menu(false); opcoesDaConversa(c, x.id, x.titulo) }
                    } }
                if (conversas != null && conversas.isEmpty()) S("Nenhuma ainda.", Modifier.padding(vertical = 12.dp))
            }
        }
        Column(Modifier.padding(start = 24.dp, end = 16.dp)) {
            val areas = c.areas.filter { it.icone != null && it.id != "controle" }.sortedBy { it.ordem }
            if (Conversas.de(ctx).mesa.ligada) LinhaDoMenu(Icone.squaresFour, "Mesa", "", Cor.t2) { if (c.topo.id == "chat/mesa") c.menu(false) else c.trocar("chat/mesa") }
            for (a in areas) LinhaDoMenu(a.icone!!, a.nome, if (a.construida) "" else "em construção", Cor.t2) { if (a.construida) c.trocar(a.inicio) else c.aviso("${a.nome} ainda está em construção.") }
            LinhaDoMenu(Icone.usersThree, "Agentes", if (pedem == 0) "" else if (pedem == 1) "1 pede você" else "$pedem pedem você", Cor.ac) { c.trocar("chat/agentes") }
            Row(Modifier.padding(top = 6.dp).offset(x = (-4).dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CompositionLocalProvider(LocalTinta provides Cor.t2) {
                    Row(Modifier.toque { c.trocar("chat/ajustes") }.heightIn(min = 48.dp).padding(start = 4.dp, end = 18.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ic(Icone.gearSix, 22.dp); T("Ajustes") }
                    Row(Modifier.toque("ZZZ, abre no navegador") { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(mv.http.url("/#zzz")))) }.onFailure { c.aviso("Não consegui abrir o navegador.") } }.heightIn(min = 48.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T("ZZZ"); Ic(Icone.arrowUpRight, 16.dp) }
                    Spacer(Modifier.weight(1f))
                    c.areas.find { it.id == "controle" }?.let { a -> BotaoIcone(Icone.sliders, if (a.construida) "Controle" else "Controle, em construção", tamanho = 22.dp) { if (a.construida) c.trocar(a.inicio) else c.aviso("O Controle ainda está em construção.") } }
                }
            }
        }
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), Arrangement.spacedBy(8.dp)) { Redondo(Icone.magnifyingGlass, "Buscar") { c.menu(false); c.ir("chat/busca") }; Botao("Nova conversa", { c.trocar("chat/inicio", "nova" to "1") }, Modifier.weight(1f), Tom.PRINCIPAL, altura = 56.dp) }
    }
}
@Composable private fun LocalDensityFator(): Float = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
@Composable private fun LinhaDoMenu(icone: Ph, nome: String, lado: String, cor: Color, aoTocar: () -> Unit) = Row(Modifier.fillMaxWidth().toqueLinha(aoTocar = aoTocar).heightIn(min = 54.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Ic(icone, 26.dp); T(nome, Modifier.weight(1f), Letra.t1, linhas = 1); if (lado.isNotEmpty()) S(lado, cor = cor, estilo = if (cor == Cor.t2) Letra.s else Letra.sForte) }
/** À direita do nome: alguém trabalha ali, ou algo espera por ele. */
@Composable internal fun MarcaDaConversa(x: Conversa, aberta: Boolean) { when (x.estado) { EstadoDaConversa.PRECISA -> if (!aberta) Ponto(true, Modifier.semantics { contentDescription = "precisa de você" }, 10.dp); EstadoDaConversa.PARADA -> {}; else -> Gira(16.dp, Modifier.semantics { contentDescription = x.frase }) } }
