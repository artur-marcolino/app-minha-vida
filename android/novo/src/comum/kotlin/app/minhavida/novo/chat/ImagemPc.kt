package app.minhavida.novo.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Onde cada miniatura está agora: a imagem aberta sai dela. */
internal val ONDE_ESTA = HashMap<String, Rect>()

/** A imagem aberta no computador: cresce da miniatura até o tamanho cheio em 260 ms. O zoom é o de ImagemComZoom; as setas do teclado trocam de imagem, e Esc ou um clique fora fecham. */
internal fun abrirImagem(m: MesaPc, cs: Conversas, q: ArquivoConversa) = abrirImagens(m, cs, listOf(q), 0)
/** grande: a imagem usa a janela quase toda, e não o meio dela. */
internal fun abrirImagens(m: MesaPc, cs: Conversas, l: List<ArquivoConversa>, i: Int, grande: Boolean = false) { val de = ONDE_ESTA[l[i].id]; val ja = m.porTecla || m.calmo || de == null; m.porCima = { ImagensAbertas(m, cs, l, i, de, ja, grande) } }
@Composable private fun ImagensAbertas(m: MesaPc, cs: Conversas, l: List<ArquivoConversa>, primeira: Int, de: Rect?, ja: Boolean, grande: Boolean) {
    val e = rememberCoroutineScope(); val a = remember { Animatable(if (ja) 1f else 0f) }; LaunchedEffect(Unit) { a.animateTo(1f, muda(260)) }; var i by remember { mutableIntStateOf(primeira) }; val q = l[i]; val g = remember(q.id) { ZoomDaImagem(e) }; val lugar = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(q.tipo.ifEmpty { "application/octet-stream" })) { u -> if (u != null) e.launch { tentar(m) { cs.anexador.salvar(q, u); m.raiz.aviso("Arquivo salvo") } } }
    fun fechar() { m.porCima = null; m.devolveFoco() }
    fun passa(n: Int) { if (i + n in l.indices) i += n }
    Fora({ a.value }, ::fechar)
    NoMeio({ (a.value * 3).coerceAtMost(1f).let { if (ja) a.value else 1f } }, .5f) { Column(Modifier.width((if (grande) m.larg - 160 else minOf(1040f, m.larg - 160)).dp).graphicsLayer { alpha = 1f }.semantics { paneTitle = q.nome; isTraversalGroup = true }
        .onPreviewKeyEvent { k -> if (k.type != KeyEventType.KeyDown) false else when (k.key) { Key.DirectionLeft -> { passa(-1); true }; Key.DirectionRight -> { passa(1); true }; Key.Plus, Key.Equals, Key.NumPadAdd -> { g.vai(g.z * 1.5f); true }; Key.Minus, Key.NumPadSubtract -> { g.vai(g.z / 1.5f); true }; Key.DirectionUp -> { g.arrasta(Offset(0f, 120f)); true }; Key.DirectionDown -> { g.arrasta(Offset(0f, -120f)); true }; else -> false } }
        .prendeFoco().pointerInput(Unit) { detectTapGestures { } }) {
        Box(Modifier.fillMaxWidth().height((if (grande) m.alt - 170 else minOf(700f, m.alt - 220)).dp).onPlaced { lugar[0] = it }.graphicsLayer { val b = lugar[0]?.takeIf { it.isAttached }?.boundsInWindow(); if (de != null && b != null && a.value < 1f && b.width > 0) { val x = a.value; transformOrigin = TransformOrigin(0f, 0f); scaleX = entre(de.width / b.width, 1f, x); scaleY = entre(de.height / b.height, 1f, x); translationX = entre(de.left - b.left, 0f, x); translationY = entre(de.top - b.top, 0f, x) } }
            .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).solta(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), altura = 24.dp).clipToBounds()) { key(q.id) { ImagemComZoom(cs, q, zoom = g) } }
        Row(Modifier.fillMaxWidth().graphicsLayer { alpha = a.value }.solta(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp), altura = 24.dp).height(64.dp).padding(start = 26.dp, end = 10.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            T(q.nome, Modifier.weight(1f, false), linhas = 1); S(tamanho(q.tamanho), Modifier.padding(start = 8.dp), linhas = 1); Spacer(Modifier.weight(1f))
            if (l.size > 1) { BotaoPc(Icone.caretLeft, "Imagem anterior", tecla = "←", cor = if (i > 0) Color.Unspecified else Cor.tr) { passa(-1) }; S("${i + 1} de ${l.size}", linhas = 1); BotaoPc(Icone.caretRight, "Próxima imagem", tecla = "→", cor = if (i < l.lastIndex) Color.Unspecified else Cor.tr) { passa(1) } }
            val p = g.porcento; if (p > 0) Box(Modifier.toque(if (g.z > 1.01f) "Ver inteira" else "Ver em tamanho real", .97f) { g.alterna(Offset(g.tela.width / 2f, g.tela.height / 2f)) }.height(44.dp).widthIn(min = 72.dp), Alignment.Center) { S("$p%", linhas = 1) }
            BotaoPc(Icone.copy, "Copiar") { e.launch { tentar(m) { if (copiarImagem(cs.anexador.baixar(q))) m.raiz.aviso("Imagem copiada", ms = 1800) else m.raiz.aviso("Não consegui copiar esta imagem.") } } }
            BotaoPc(Icone.downloadSimple, "Salvar") { salvar.launch(q.nome) }; BotaoPc(Icone.x, "Fechar", tecla = "Esc", aoTocar = ::fechar)
        }
    } }
}
private suspend fun tentar(m: MesaPc, f: suspend () -> Unit) { try { f() } catch (e: CancellationException) { throw e } catch (e: Exception) { m.raiz.aviso(if (e is SemRede) e.message ?: "Sem conexão." else "Não consegui abrir o arquivo.") } }
