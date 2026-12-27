package app.minhavida.ui.telas

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.kobo.*
import app.minhavida.ui.naPagina
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Toca, pausa e continua um áudio. */
@Composable internal fun BotaoTocar(cs: Conversas, chave: String, abrir: suspend () -> File, aoFalhar: (String) -> Unit) {
    val on = cs.tocador.tocando == chave; val cor = LocalCor.current
    Box(Modifier.size(48.dp).clickable(role = Role.Button) { cs.tocador.alternar(chave, abrir, aoFalhar) }.semantics { contentDescription = if (on) "Pausar áudio" else "Ouvir áudio" }, Alignment.Center) {
        Box(Modifier.size(32.dp).border(2.dp, cor).drawBehind {
            val u = size.width / 16
            if (on) { drawRect(cor, Offset(5 * u, 4 * u), Size(2 * u, 8 * u)); drawRect(cor, Offset(9 * u, 4 * u), Size(2 * u, 8 * u)) }
            else for (i in 0..3) drawRect(cor, Offset((6 + i) * u, (4 + i) * u), Size(u * 1.05f, (8 - 2 * i) * u)) // triângulo em pixels
        })
    }
}
/** Progresso de um áudio; tocar nela pula para aquele ponto. */
@Composable internal fun Barrinha(parte: Float, irPara: (Float) -> Unit) {
    val cor = LocalCor.current
    Box(Modifier.fillMaxWidth().height(24.dp).pointerInput(Unit) { detectTapGestures { irPara((it.x / size.width).coerceIn(0f, 1f)) } }.semantics { contentDescription = "Progresso do áudio"; progressBarRangeInfo = ProgressBarRangeInfo(parte, 0f..1f) }.drawBehind {
        val h = 6.dp.toPx(); val y = (size.height - h) / 2; drawRect(cor.copy(alpha = .25f), Offset(0f, y), Size(size.width, h)); drawRect(cor, Offset(0f, y), Size(size.width * parte, h))
    })
}

@Composable internal fun CartaoArquivo(id: String, a: Acoes) {
    val c = a.c; val q = c.arquivos[id]
    if (q == null) {
        LaunchedEffect(id) { a.cs.lerArquivos(c) }
        T("[ARQUIVO] " + if (c.carregada && c.execucao == null) "não disponível" else "chegando", estilo = Vt, cor = Cor.lilas); return
    }
    CompositionLocalProvider(LocalCor provides Cor.ciano) {
        when {
            q.imagem -> Column(Modifier.widthIn(max = 420.dp).border(2.dp, Cor.apagado).clickable(role = Role.Button, onClickLabel = "Abrir imagem") { a.ver(q) }.semantics(mergeDescendants = true) {}) {
                var falhou by remember(id) { mutableStateOf(false) }
                if (falhou) T("[ERRO] Não consegui carregar a imagem", Modifier.padding(10.dp), Vt, Cor.ambar)
                // altura fixa: a imagem que termina de carregar não empurra o texto que está sendo lido
                else AsyncImage(a.cs.anexador.endereco(id), q.nome, a.cs.anexador.imagens, Modifier.fillMaxWidth().height(210.dp).background(Cor.pontilhado), contentScale = ContentScale.Fit, onError = { falhou = true })
                T(q.nome, Modifier.padding(horizontal = 8.dp, vertical = 6.dp), Letra.miudo, Cor.lilas, 1)
            }
            q.audio -> CartaoAudio(q, a)
            else -> Row(Modifier.fillMaxWidth().border(2.dp, Cor.apagado).clickable(role = Role.Button, onClickLabel = "Abrir arquivo") { a.ver(q) }.heightIn(min = 52.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Pixel(if (q.texto) Icone.note else Icone.disk, 20.dp)
                Column(Modifier.weight(1f)) { T(q.nome, estilo = Vt, linhas = 1); T("${nomeDoTipo(q.tipo, q.nome)} · ${tamanho(q.tamanho)}", estilo = Letra.miudo, cor = Cor.lilas, linhas = 1) }
                Pixel(Icone.left, 14.dp, giro = Giro.DIREITA)
            }
        }
    }
}
@Composable private fun CartaoAudio(q: ArquivoConversa, a: Acoes) {
    val c = a.c; val t = a.cs.tocador; val k = "t:" + q.id; val aberta = c.abertos[k] == true
    Column(Modifier.fillMaxWidth().border(2.dp, Cor.apagado).padding(end = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BotaoTocar(a.cs, q.id, { a.cs.anexador.baixar(q) }) { c.recado = Recado(it) }
            Box(Modifier.weight(1f).heightIn(min = 48.dp), Alignment.CenterStart) { if (t.aberto == q.id) Barrinha(t.parte) { t.irPara(q.id, it) } else T(q.nome.substringBeforeLast('.'), Modifier.clickable(role = Role.Button, onClickLabel = "Abrir áudio") { a.ver(q) }.padding(vertical = 12.dp), Vt, linhas = 1) }
            t.duracoes[q.id]?.let { T(relogio(it), Modifier.padding(start = 8.dp), Vt, Cor.lilas) }
        }
        if (q.transcricao.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button) { c.abertos[k] = !aberta }.semantics { stateDescription = if (aberta) "Aberto" else "Fechado" }.padding(start = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(if (aberta) "[-]" else "[+]", Modifier.clearAndSetSemantics {}, Vt); T("Transcrição", estilo = Vt, cor = Cor.lilas) }
            if (aberta) SelectionContainer { T(q.transcricao, Modifier.padding(start = 10.dp, bottom = 10.dp), Letra.corpo, Cor.janela) }
        }
    }
}

/** O arquivo em tela cheia: imagem com zoom, texto, markdown, tabela e áudio; o resto abre em outro app. */
@Composable internal fun VerArquivo(cs: Conversas, q: ArquivoConversa, fechar: () -> Unit) {
    val ctx = LocalContext.current; val mv = LocalMv.current; val e = rememberCoroutineScope(); var ocupado by remember { mutableStateOf(false) }; var recado by remember { mutableStateOf("") }
    fun fazer(f: suspend () -> Unit) { if (ocupado) return; ocupado = true; recado = ""; e.launch { try { f() } catch (x: CancellationException) { throw x } catch (_: android.content.ActivityNotFoundException) { recado = "Nenhum app deste aparelho abre este arquivo." } catch (x: Exception) { recado = if (x is SemRede || x is ErroServidor) x.message!! else "Não consegui abrir o arquivo." } finally { ocupado = false } } }
    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(q.tipo.ifEmpty { "application/octet-stream" })) { u -> if (u != null) fazer { cs.anexador.salvar(q, u); recado = "Arquivo salvo." } }
    Dialog(fechar, telaToda()) {
        FecharComEsc(fechar)
        Column(Modifier.fillMaxSize().background(Cor.tela)) {
            CompositionLocalProvider(LocalCor provides Color.White) {
                Row(Modifier.fillMaxWidth().background(Cor.azul).statusBarsPadding().height(50.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) { T(q.nome, Modifier.weight(1f).semantics { heading() }, Letra.barra, linhas = 1); BotaoIcone(Icone.x, "Fechar", fechar, tamanho = 20.dp) }
            }
            CompositionLocalProvider(LocalCor provides Cor.ciano) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (q.imagem) ImagemComZoom(cs, q) else if (q.audio) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).naPagina().padding(14.dp), Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { BotaoTocar(cs, q.id, { cs.anexador.baixar(q) }) { recado = it }; Box(Modifier.weight(1f)) { Barrinha(if (cs.tocador.aberto == q.id) cs.tocador.parte else 0f) { cs.tocador.irPara(q.id, it) } } }
                        if (q.transcricao.isNotEmpty()) SelectionContainer { T(q.transcricao, estilo = Letra.leitura, cor = Cor.janela) }
                    } else if (q.texto) TextoDoArquivo(cs, q) else Column(Modifier.align(Alignment.Center).padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                        Pixel(Icone.disk, 48.dp); T("${nomeDoTipo(q.tipo, q.nome)} · ${tamanho(q.tamanho)}", estilo = Vt, cor = Cor.lilas)
                        CompositionLocalProvider(LocalCor provides Cor.texto) { Botao("Abrir em outro app", { fazer { ctx.startActivity(cs.anexador.abrirFora(q)) } }, tipo = Tipo.PRINCIPAL) }
                    }
                }
            }
            if (recado.isNotEmpty()) T(recado, Modifier.fillMaxWidth().background(Cor.ambar).padding(horizontal = 14.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, cor = Cor.texto)
            Row(Modifier.fillMaxWidth().background(Cor.janela).navigationBarsPadding().naPagina().padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(10.dp)) {
                Botao("Compartilhar", { fazer { ctx.startActivity(cs.anexador.compartilhar(q)) } }, Modifier.weight(1f), ligado = !ocupado); Botao("Salvar", { try { salvar.launch(q.nome) } catch (_: android.content.ActivityNotFoundException) { mv.avisar("Este aparelho não tem onde salvar.") } }, Modifier.weight(1f), Tipo.PRINCIPAL, ligado = !ocupado)
            }
        }
    }
}
@Composable private fun ImagemComZoom(cs: Conversas, q: ArquivoConversa) {
    var z by remember { mutableFloatStateOf(1f) }; var d by remember { mutableStateOf(Offset.Zero) }; var t by remember { mutableStateOf(IntSize.Zero) }; var falhou by remember { mutableStateOf(false) }
    fun prende(o: Offset, k: Float): Offset { val x = t.width * (k - 1) / 2; val y = t.height * (k - 1) / 2; return Offset(o.x.coerceIn(-x, x), o.y.coerceIn(-y, y)) }
    if (falhou) { Box(Modifier.fillMaxSize(), Alignment.Center) { T("[ERRO] Não consegui carregar a imagem", estilo = Vt, cor = Cor.ambar) }; return }
    AsyncImage(cs.anexador.endereco(q.id), q.nome, cs.anexador.imagens, Modifier.fillMaxSize().clipToBounds().onSizeChanged { t = it }
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { p -> if (z > 1f) { z = 1f; d = Offset.Zero } else { z = 2.5f; d = prende(Offset((t.width / 2f - p.x) * 1.5f, (t.height / 2f - p.y) * 1.5f), 2.5f) } }) }
        .transformable(rememberTransformableState { k, p, _ -> z = (z * k).coerceIn(1f, 6f); d = prende(d + p, z) })
        .graphicsLayer { scaleX = z; scaleY = z; translationX = d.x; translationY = d.y }, contentScale = ContentScale.Fit, onError = { falhou = true })
}
@Composable private fun TextoDoArquivo(cs: Conversas, q: ArquivoConversa) {
    var vez by remember { mutableIntStateOf(0) }
    val r by produceState<Result<String>?>(null, q.id, vez) { value = null; value = try { val f = cs.anexador.baixar(q); Result.success(withContext(Dispatchers.IO) { f.inputStream().use { String(it.readNBytes(400_000)) } }) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) } }
    val v = r ?: return Carregando("Abrindo", Cor.lilas)
    val t = v.getOrElse { return Column(Modifier.padding(14.dp)) { T("[ERRO] ${it.message}", estilo = Vt, cor = Cor.ambar); Botao("Tentar de novo", { vez++ }) } }
    val nome = q.nome.lowercase(); val tabela = q.tipo == "text/csv" || q.tipo == "text/tab-separated-values" || nome.endsWith(".csv") || nome.endsWith(".tsv")
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(if (tabela) Modifier else Modifier.naPagina()).padding(14.dp)) { // a tabela precisa da largura
        when {
            q.tipo == "text/markdown" || nome.endsWith(".md") -> Markdown(t, cor = Cor.janela)
            tabela -> {
                val l = remember(t) { lerTabela(t, nome.endsWith(".tsv") || q.tipo.contains("tab"), 301) }; val n = l.maxOfOrNull { it.size } ?: 0
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    for (x in 0 until n) Column(Modifier.width(IntrinsicSize.Max).widthIn(min = 56.dp, max = 260.dp)) { l.forEachIndexed { y, f -> T(f.getOrElse(x) { "" }, Modifier.fillMaxWidth().height(36.dp).background(if (y == 0) Cor.azulFundo else Color.Transparent).border(.5.dp, Cor.apagado).padding(horizontal = 8.dp, vertical = 7.dp), Letra.corpo, Cor.janela, 1) } }
                }
            }
            else -> SelectionContainer { T(t, estilo = Letra.corpo, cor = Cor.janela) }
        }
    }
}
