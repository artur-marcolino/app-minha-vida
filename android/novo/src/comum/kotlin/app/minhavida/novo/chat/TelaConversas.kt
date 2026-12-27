package app.minhavida.novo.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.launch
import kotlin.math.min

/** Todas as conversas, por dia. Tocar abre; os três pontos e arrastar para a esquerda guardam o resto. */
@Composable internal fun TelaConversas(t: TelaViva) {
    val cs = Conversas.de(LocalContext.current); val vida = LocalLifecycleOwner.current.lifecycle; val hoje = hojeAgora(); val c = t.casca; val lista = rememberLazyListState()
    if (t.naFrente) LaunchedEffect(cs) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { cs.vigiarLista() } }
    t.UsaCaixa(Caixa("Procurar conversa", simples = true)); val q by remember { derivedStateOf { t.escrito.text.toString().trim() } }; LaunchedEffect(q) { if (q.isNotEmpty()) lista.scrollToItem(0) }
    val l = cs.lista; val grupos = remember(l, q, hoje) { agruparConversas(l.orEmpty(), q, hoje) }
    Pagina("Conversas", lista = lista) {
        if (l == null) { if (cs.erroLista.isEmpty()) item("espera") { Demorando { Esqueleto(6, Modifier.padding(top = 22.dp)) } } else item("erro") { Recado(cs.erroLista, "Tentar", Modifier.padding(top = 22.dp)) { cs.mv.escopo.launch { cs.carregarLista() } } } }
        else if (grupos.isEmpty()) item("vazio") { if (l.isEmpty()) Vazio("Nenhuma conversa ainda.", "A primeira mensagem abre uma.", Modifier.padding(top = 170.dp)) else Vazio("Nada com “$q”.", "Procuro pelo nome da conversa.", Modifier.padding(top = 170.dp)) }
        grupos.forEachIndexed { n, (nome, xs) ->
            item("g:$nome", "grupo") { S(nome, animado().padding(top = if (n == 0) 18.dp else 26.dp, bottom = 4.dp), estilo = Letra.sForte) }
            items(xs, { it.id }, { "conversa" }) { x -> LinhaQueSai(animado(), { apagarConversa(c, cs, x.id) }) { LinhaDeConversa(x, q, hoje, c) } }
        }
    }
}
@Composable private fun LinhaDeConversa(x: Conversa, q: String, hoje: java.time.LocalDate, c: Casca) = Row(Modifier.fillMaxWidth().abre("chat/conversa", "id" to x.id).heightIn(min = 56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    T(remember(x.titulo, q) { marcado(x.titulo, q) }, Modifier.weight(1f), if (x.precisa) Letra.forte else Letra.texto, linhas = 1); EstadoDaLinha(x, hoje)
    BotaoIcone(Icone.dotsThree, "Opções de ${x.titulo}", Modifier.offset(x = 12.dp).padding(start = 0.dp), cor = Cor.t2) { opcoesDaConversa(c, x.id, x.titulo) }
}
@Composable private fun EstadoDaLinha(x: Conversa, hoje: java.time.LocalDate) { when (x.estado) {
    EstadoDaConversa.PRECISA -> S("precisa de você", cor = Cor.ac, estilo = Letra.sForte, linhas = 1); EstadoDaConversa.PARADA -> S(quandoConversa(x.quando, hoje), linhas = 1)
    else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Gira(16.dp); S(when (x.estado) { EstadoDaConversa.RAMI -> "respondendo"; EstadoDaConversa.FILA -> "na fila"; else -> "trabalhando" }, linhas = 1) }
} }
/** O pedaço procurado, em meio-grosso. */
internal fun marcado(t: String, q: String) = buildAnnotatedString { val i = if (q.isEmpty()) -1 else norm(t).indexOf(norm(q)); if (i < 0 || norm(t).length != t.length) append(t) else { append(t.take(i)); withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(t.substring(i, i + q.length)) }; append(t.drop(i + q.length)) } }

/** A linha segue o dedo para a esquerda. Passou de 96 dp, a lixeira cresce e vibra; soltar ali, ou jogar, apaga. Antes disso, volta. */
@Composable internal fun LinhaQueSai(modifier: Modifier = Modifier, apagar: () -> Unit, conteudo: @Composable () -> Unit) {
    val x = remember { Animatable(0f) }; val e = rememberCoroutineScope(); val v = vibrador(); val d = LocalDensity.current.density; var larg by remember { mutableIntStateOf(1) }; var passou by remember { mutableStateOf(false) }; val bu = Cor.bu; val bg = Cor.bg
    Box(modifier.fillMaxWidth().onSizeChanged { larg = it.width }.arrastaDeLado(Unit, -1, { true }, { passou = false }, { dx -> val p = dx < -96 * d; if (p != passou) { passou = p; v(Vibra.LEVE) }; e.launch { x.snapTo(if (dx > 0) dx * .12f else dx) } }) { vel -> if (x.value < -96 * d || vel < -700 * d) e.launch { x.animateTo(-larg - 40 * d, Mola.folha(), vel); apagar() } else e.launch { x.animateTo(0f, Mola.folha(), vel) } }) {
        val lixo by androidx.compose.animation.core.animateFloatAsState(if (passou) 1.15f else 1f, some(), label = "lixeira"); val fora = remember { derivedStateOf { x.value < -.5f } }
        if (fora.value) Box(Modifier.matchParentSize().graphicsLayer { alpha = min(1f, -x.value / (60 * density)) }.drawBehind { val f = 12.dp.toPx(); drawRoundRect(bu, androidx.compose.ui.geometry.Offset(-f, 0f), androidx.compose.ui.geometry.Size(size.width + 2 * f, size.height), CornerRadius(20.dp.toPx())) }.padding(end = 14.dp), Alignment.CenterEnd) { Ic(Icone.trash, 22.dp, modifier = Modifier.graphicsLayer { scaleX = lixo; scaleY = lixo }) }
        Box(Modifier.graphicsLayer { translationX = x.value }.then(if (fora.value) Modifier.drawBehind { val f = 12.dp.toPx(); drawRect(bg, androidx.compose.ui.geometry.Offset(-f, 0f), androidx.compose.ui.geometry.Size(size.width + 2 * f, size.height)) } else Modifier)) { conteudo() }
    }
}
