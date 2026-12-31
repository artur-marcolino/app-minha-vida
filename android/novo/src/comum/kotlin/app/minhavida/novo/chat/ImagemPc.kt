package app.minhavida.novo.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Onde cada miniatura está agora: a imagem aberta sai dela. */
internal val ONDE_ESTA = HashMap<String, Rect>()

/** A imagem aberta no computador: cresce da miniatura até o tamanho cheio em 260 ms. Clicar nela aproxima; Esc ou clicar fora fecha. */
internal fun abrirImagem(m: MesaPc, cs: Conversas, q: ArquivoConversa) { val de = ONDE_ESTA[q.id]; val ja = m.porTecla || m.calmo || de == null; m.porCima = { ImagemAberta(m, cs, q, de, ja) } }
@Composable private fun ImagemAberta(m: MesaPc, cs: Conversas, q: ArquivoConversa, de: Rect?, ja: Boolean) {
    val e = rememberCoroutineScope(); val a = remember { Animatable(if (ja) 1f else 0f) }; LaunchedEffect(Unit) { a.animateTo(1f, muda(260)) }; var perto by remember { mutableStateOf(false) }; val z by animateFloatAsState(if (perto) 1.8f else 1f, muda(), label = "perto"); var onde by remember { mutableStateOf(Offset(.5f, .5f)) }; var falhou by remember { mutableStateOf(false) }; val lugar = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(q.tipo.ifEmpty { "application/octet-stream" })) { u -> if (u != null) e.launch { tentar(m) { cs.anexador.salvar(q, u); m.raiz.aviso("Arquivo salvo") } } }
    fun fechar() { m.porCima = null; m.devolveFoco() }
    Fora({ a.value }, ::fechar)
    NoMeio({ (a.value * 3).coerceAtMost(1f).let { if (ja) a.value else 1f } }, .5f) { Column(Modifier.width(minOf(1040f, m.larg - 160).dp).graphicsLayer { alpha = 1f }.semantics { paneTitle = q.nome; isTraversalGroup = true }.prendeFoco().pointerInput(Unit) { detectTapGestures { } }) {
        Box(Modifier.fillMaxWidth().height(minOf(700f, m.alt - 220).dp).onPlaced { lugar[0] = it }.graphicsLayer { val b = lugar[0]?.takeIf { it.isAttached }?.boundsInWindow(); if (de != null && b != null && a.value < 1f && b.width > 0) { val x = a.value; transformOrigin = TransformOrigin(0f, 0f); scaleX = entre(de.width / b.width, 1f, x); scaleY = entre(de.height / b.height, 1f, x); translationX = entre(de.left - b.left, 0f, x); translationY = entre(de.top - b.top, 0f, x) } }
            .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).solta(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), altura = 24.dp).clipToBounds().pointerInput(Unit) { detectTapGestures { p -> onde = Offset(p.x / size.width, p.y / size.height); perto = !perto } }) {
            if (falhou) Vazio("Não consegui carregar a imagem.", "Confira a conexão e abra de novo.", Modifier.align(Alignment.Center)) else AsyncImage(cs.anexador.endereco(q.id), q.nome, cs.anexador.imagens, Modifier.fillMaxSize().graphicsLayer { scaleX = z; scaleY = z; transformOrigin = TransformOrigin(onde.x, onde.y) }, contentScale = ContentScale.Fit, onError = { falhou = true })
        }
        Row(Modifier.fillMaxWidth().graphicsLayer { alpha = a.value }.solta(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp), altura = 24.dp).height(64.dp).padding(start = 26.dp, end = 10.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            T(q.nome, Modifier.weight(1f, false), linhas = 1); S(tamanho(q.tamanho), Modifier.padding(start = 8.dp), linhas = 1); Spacer(Modifier.weight(1f))
            BotaoPc(Icone.copy, "Copiar") { e.launch { tentar(m) { if (copiarImagem(cs.anexador.baixar(q))) m.raiz.aviso("Imagem copiada", ms = 1800) else m.raiz.aviso("Não consegui copiar esta imagem.") } } }
            BotaoPc(Icone.downloadSimple, "Salvar") { salvar.launch(q.nome) }; BotaoPc(Icone.x, "Fechar", tecla = "Esc", aoTocar = ::fechar)
        }
    } }
}
private suspend fun tentar(m: MesaPc, f: suspend () -> Unit) { try { f() } catch (e: CancellationException) { throw e } catch (e: Exception) { m.raiz.aviso(if (e is SemRede) e.message ?: "Sem conexão." else "Não consegui abrir o arquivo.") } }
