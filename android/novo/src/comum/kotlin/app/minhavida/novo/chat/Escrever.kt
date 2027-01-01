package app.minhavida.novo.chat

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

/* O que toma a caixa de escrever ou mora nela: anexos, gravador, ditado e o microfone. */

/** Pede o microfone só na hora de usar. Negado: um aviso com a saída, e nada abre. */
@Composable internal fun microfone(c: Casca): (() -> Unit) -> Unit {
    val ctx = LocalContext.current; val vibra = vibrador(); var depois by remember { mutableStateOf<(() -> Unit)?>(null) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> val f = depois; depois = null; if (ok) f?.invoke() else { vibra(Vibra.ERRO); c.aviso("O microfone está bloqueado", if (NO_COMPUTADOR) null else "Liberar") { abrirAjustesDoApp(ctx) } } }
    return { f -> if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) f() else { depois = f; pedir.launch(Manifest.permission.RECORD_AUDIO) } }
}

internal class Seletores(val fotos: () -> Unit, val camera: () -> Unit, val arquivos: () -> Unit)
/** Ficam na tela, fora da folha: ela já fechou quando a resposta do Android chega. */
@Composable internal fun seletores(cs: Conversas, cv: ConversaAberta): Seletores {
    val e = cs.mv.escopo; var foto by rememberSaveable { mutableStateOf<String?>(null) }
    val fotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_ANEXOS)) { l -> if (l.isNotEmpty()) e.launch { cs.anexador.juntar(cv, l) } }
    val arquivos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> if (l.isNotEmpty()) e.launch { cs.anexador.juntar(cv, l) } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> foto?.let(Uri::parse)?.let { u -> foto = null; e.launch { cs.anexador.fotoTirada(cv, u, ok) } } }
    fun tentar(f: () -> Unit) = try { f() } catch (_: android.content.ActivityNotFoundException) { cv.recado = Recado("Este aparelho não tem um app para isso.") }
    return Seletores({ tentar { fotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) } },
        { val u = cs.anexador.lugarDaFoto(); if (u == null) cv.recado = Recado("Não consegui abrir a câmera.") else { foto = u.toString(); try { camera.launch(u) } catch (_: android.content.ActivityNotFoundException) { foto = null; e.launch { cs.anexador.fotoTirada(cv, u, false) }; cv.recado = Recado("Este aparelho não tem câmera.") } } },
        { tentar { arquivos.launch(arrayOf("*/*")) } })
}
internal fun folhaDeAnexar(c: Casca, cv: ConversaAberta, abrir: Seletores, colar: (() -> Unit)?, desfazer: Pair<String, () -> Unit>? = null, gravar: () -> Unit) { c.folha("Anexar") { f ->
    T("Anexar", Modifier.padding(bottom = 8.dp), Letra.t1); fun faz(g: () -> Unit) { f.fechar(); g() }
    if (desfazer != null) LinhaIc("Desfazer: ${desfazer.first}", icone = Icone.arrowUUpLeft) { faz(desfazer.second) }
    if (colar != null) LinhaIc("Colar imagem", icone = Icone.clipboardText) { faz(colar) }
    LinhaIc("Fotos e vídeos", icone = Icone.image) { faz(abrir.fotos) }; if (!NO_COMPUTADOR) LinhaIc("Tirar foto", icone = Icone.camera) { faz(abrir.camera) }; LinhaIc("Arquivos", icone = Icone.fileText) { faz(abrir.arquivos) }
    if (cv.anexos.none { it.voz }) LinhaIc("Gravar áudio", icone = Icone.microphone) { faz(gravar) }
} }

/* ---------- anexos esperando ---------- */
/** largo: no computador os anexos quebram linha em vez de rolar. */
@Composable internal fun AnexosDaCaixa(cs: Conversas, cv: ConversaAberta, largo: Boolean = false) = if (largo) FlowRow(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { for (a in cv.anexos) key(a.local) { UmAnexo(cs, cv, a) } } else Row(Modifier.fillMaxWidth().naoPuxaMenu().horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { for (a in cv.anexos) key(a.local) { UmAnexo(cs, cv, a) } }
@Composable private fun UmAnexo(cs: Conversas, cv: ConversaAberta, a: Anexo) {
    val k = "barra:" + a.local; val erro = a.estado == Anexo.Estado.ERRO; val nome = if (a.voz) "mensagem de voz" else a.nome; val tirar = { if (cs.tocador.aberto == k) cs.tocador.parar(); cs.anexador.tirar(cv, a) }
    if (a.tipo.startsWith("image/") && !erro) {
        // um véu claro desce da miniatura conforme sobe
        val falta by animateFloatAsState(if (a.estado == Anexo.Estado.ENVIANDO) 1f - a.progresso else 0f, muda(), label = "envio"); val sf = Cor.sf
        Box(Modifier.size(76.dp).surge(200)) {
            AsyncImage(if (a.arquivo.exists()) a.arquivo else cs.anexador.endereco(a.id.orEmpty()), a.nome, cs.anexador.imagens, Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Cor.bu), contentScale = ContentScale.Crop)
            Spacer(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).drawBehind { if (falta > 0f) drawRect(sf, size = Size(size.width, size.height * falta), alpha = .72f) })
            Box(Modifier.align(Alignment.TopEnd).offset(12.dp, (-12).dp).toque("Tirar $nome", aoTocar = tirar).size(48.dp), Alignment.Center) { Box(Modifier.size(24.dp).background(Cor.tx, CircleShape), Alignment.Center) { Ic(Icone.x, 13.dp, Cor.bg) } }
        }
    } else Row(Modifier.widthIn(min = 270.dp, max = 306.dp).surge(200).clip(RoundedCornerShape(20.dp)).background(Cor.bu).heightIn(min = 60.dp).padding(start = if (a.voz) 2.dp else 10.dp), Arrangement.spacedBy(if (a.voz) 0.dp else 12.dp), Alignment.CenterVertically) {
        if (a.tipo.startsWith("audio/") && !erro) TocaAudio(cs, k, a.dur, { a.arquivo.takeIf { it.exists() } ?: cs.anexador.baixar(a.meta!!) }, Modifier.weight(1f), 24) { cv.recado = Recado(it) }
        else { Box(Modifier.size(40.dp).background(Cor.sf, CircleShape), Alignment.Center) { Ic(if (erro) Icone.warning else if (a.tipo == "application/pdf") Icone.filePdf else if (a.tipo.startsWith("video/")) Icone.filmStrip else if (a.tipo.startsWith("image/")) Icone.image else Icone.fileText, 18.dp, Cor.pl) }
            Column(Modifier.weight(1f)) { T(a.nome, linhas = 1); S(if (erro) a.erro else if (a.estado == Anexo.Estado.ENVIANDO) "Enviando ${(a.progresso * 100).toInt()}%" else tamanho(a.tamanho), linhas = if (erro) 2 else 1) } }
        if (erro) Box(Modifier.toque { cs.anexador.tentar(cv, a) }.heightIn(min = 48.dp).padding(horizontal = 8.dp), Alignment.Center) { T("Tentar", estilo = Letra.forte) }
        BotaoIcone(Icone.x, "Tirar $nome", tamanho = 18.dp, aoTocar = tirar)
    }
}

/* ---------- gravar e ditar ---------- */
@Composable internal fun Barras(volume: () -> List<Float>, n: Int, viva: Boolean, modifier: Modifier) { val ac = Cor.ac; val t2 = Cor.t2
    Spacer(modifier.height(28.dp).drawBehind { val v = volume().takeLast(n); val w = 3.dp.toPx(); val passo = (size.width - w) / (n - 1); v.forEachIndexed { i, x -> val h = maxOf(w, size.height * (if (viva) x else 0f).coerceIn(.08f, 1f)); drawRoundRect(if (viva) ac else t2, Offset(i * passo, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2)) } })
}
@Composable internal fun PontoVivo() { val a = rememberInfiniteTransition(label = "gravando").animateFloat(1f, .35f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a"); val ac = Cor.ac; Spacer(Modifier.padding(start = 6.dp, end = 10.dp).size(10.dp).drawBehind { drawCircle(ac, alpha = a.value) }) }
/** O botão cheio que conclui: rosa quando é a ação, cinza quando não é. */
@Composable internal fun Cheio(icone: Ph, nome: String, rosa: Boolean, ligado: Boolean = true, aoTocar: () -> Unit) = Box(Modifier.toque(nome, .94f, ligado, aoTocar = aoTocar).size(48.dp), Alignment.Center) { val f by androidx.compose.animation.animateColorAsState(if (rosa && ligado) Cor.ac else Cor.bu, some(), label = "fundo"); val c by androidx.compose.animation.animateColorAsState(if (rosa && ligado) Cor.on else if (ligado) Cor.tx else Cor.t2, some(), label = "tinta"); Box(Modifier.size(44.dp).drawBehind { drawCircle(f) }, Alignment.Center) { IcTroca(icone, 22.dp, c) } }

@Composable internal fun modoGravador(cs: Conversas): ModoCaixa { val v = vibrador(); LaunchedEffect(Unit) { v(Vibra.LEVE) }
    return ModoCaixa("gravando", 56.dp) { val g = cs.gravador; TelaAcesa()
        Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BotaoIcone(Icone.trash, "Apagar a gravação", tamanho = 22.dp) { g.parar(true) }; PontoVivo(); T(relogio(g.tempo), Modifier.width(46.dp).clearAndSetSemantics { }, Letra.texto.coluna(), linhas = 1)
            Barras({ g.volume }, 24, true, Modifier.weight(1f).semantics { contentDescription = "Gravando" }); Spacer(Modifier.width(4.dp)); Cheio(Icone.check, "Concluir a gravação", true) { v(Vibra.LEVE); g.parar() }
        }
    }
}
/** A caixa vira ditado: x desfaz, visto para, seta manda. As duas últimas palavras ficam apagadas até firmarem. */
@Composable internal fun modoDitado(cs: Conversas, cv: ConversaAberta, d: Ditado, enviar: () -> Unit): ModoCaixa {
    var alto by remember(d) { mutableStateOf(26.dp) }; val v = vibrador(); val dens = LocalDensity.current; LaunchedEffect(d) { v(Vibra.LEVE) }
    return ModoCaixa("ditado", 14.dp + minOf(130.dp, alto) + 60.dp) {
        val ouve = d.fase == Ditado.Fase.OUVINDO; if (ouve) TelaAcesa()
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp).clipToBounds(), Alignment.BottomStart) { val t2 = Cor.t2; val t = cv.texto
                T(remember(t, ouve, t2) { buildAnnotatedString { if (t.isEmpty()) withStyle(SpanStyle(t2)) { append("Pode falar") } else { var i = t.length; if (ouve) repeat(2) { i = t.lastIndexOf(' ', i - 1).coerceAtLeast(0) }; append(t.take(i)); withStyle(SpanStyle(t2)) { append(t.drop(i)) } } } }, Modifier.wrapContentHeight(Alignment.Bottom, true).onSizeChanged { alto = with(dens) { it.height.toDp() } }.semantics { liveRegion = LiveRegionMode.Polite }) }
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val falhou = d.fase == Ditado.Fase.FALHOU; BotaoIcone(Icone.x, if (falhou) "Fechar o ditado e ficar com o texto" else "Cancelar o ditado", tamanho = 22.dp) { if (falhou) d.soltar() else d.cancelar() }
                val aviso = when { falhou -> d.erro; ouve -> if (d.semRede) "Sem conexão. Pode falar" else ""; d.semRede -> "Sem conexão. Escrevo quando voltar"; d.enviarNoFim != null -> "Terminando para mandar"; else -> "Terminando de escrever" }
                if (aviso.isEmpty()) Barras({ d.volume }, 20, ouve, Modifier.weight(1f).semantics { contentDescription = "Ouvindo" }) else S(aviso, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, linhas = 2)
                if (ouve) S(relogio(d.tempo), Modifier.width(46.dp).padding(end = 4.dp).clearAndSetSemantics { }, estilo = Letra.s.coluna(), alinhar = androidx.compose.ui.text.style.TextAlign.End)
                if (falhou) Cheio(Icone.arrowClockwise, "Tentar de novo", false) { d.tentar() } else Cheio(Icone.check, "Parar o ditado", false, ouve) { cs.ditar(cv) }
                Cheio(Icone.arrowUp, "Enviar", true, cv.texto.isNotBlank() && d.enviarNoFim == null) { d.enviarAoTerminar(enviar) }
            }
        }
    }
}

/** Ditado numa caixa que não é a da conversa. rascunho só guarda o que ele diz, até ir para a caixa. */
internal class DitadoNaCaixa(val mic: () -> Unit, val modo: ModoCaixa?)
@Composable internal fun ditadoNaCaixa(t: TelaViva, cs: Conversas, rascunho: ConversaAberta, enviar: (String) -> Unit): DitadoNaCaixa {
    val mic = microfone(t.casca); val d = rascunho.ditado
    if (d != null) LaunchedEffect(d) { snapshotFlow { rascunho.texto }.collect { t.escreve(it) } }; DisposableEffect(rascunho) { onDispose { rascunho.ditado?.soltar() } }
    LaunchedEffect(rascunho.recado) { rascunho.recado?.let { rascunho.recado = null; t.casca.aviso(it.texto) } }
    return DitadoNaCaixa({ mic { rascunho.escrever(t.escrito.text.toString()); cs.ditar(rascunho) } }, if (d == null) null else modoDitado(cs, rascunho, d) { val x = rascunho.texto.trim(); rascunho.escrever(""); t.escreve(""); if (x.isNotEmpty()) enviar(x) })
}
