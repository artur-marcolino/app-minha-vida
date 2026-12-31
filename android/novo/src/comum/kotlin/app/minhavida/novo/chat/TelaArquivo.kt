package app.minhavida.novo.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.*

/** Um arquivo da conversa em tela cheia. A imagem cresce de onde estava; toque duplo ou pinça aproximam. */
@Composable internal fun TelaArquivo(t: TelaViva, lado: Boolean = false) {
    val ctx = LocalContext.current; val cs = Conversas.de(ctx); val c = t.casca; val cv = remember { cs.aberta(t.txt("c")) }; val id = t.txt("id"); val q = cv.arquivos[id]; val e = rememberCoroutineScope(); var olhou by remember { mutableStateOf(false) }; var ocupado by remember { mutableStateOf(false) }
    t.UsaAlto(AltoDaTela(ponto = false)); if (q == null) LaunchedEffect(id) { cs.lerArquivos(cv); olhou = true }
    if (q == null) { if (olhou) NaoExisteMais("Este arquivo") else Demorando { Esqueleto(4, Modifier.padding(start = 24.dp, end = 24.dp, top = topoDaTela() + 82.dp)) }; return }
    fun fazer(f: suspend () -> Unit) { if (ocupado) return; ocupado = true; e.launch { try { f() } catch (x: CancellationException) { throw x } catch (_: android.content.ActivityNotFoundException) { c.aviso("Nenhum app deste aparelho abre este arquivo.") } catch (x: Exception) { c.aviso(if (x is SemRede || x is ErroServidor) x.message!! else "Não consegui abrir o arquivo.") } finally { ocupado = false } } }
    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(q.tipo.ifEmpty { "application/octet-stream" })) { u -> if (u != null) fazer { cs.anexador.salvar(q, u); c.aviso("Arquivo salvo") } }
    fun guardar() { try { salvar.launch(q.nome) } catch (_: android.content.ActivityNotFoundException) { c.aviso("Este aparelho não tem onde salvar.") } }
    if (q.pagina && !lado) { TelaPagina(t, cs, q, ::fazer, ::guardar); return }
    val topo = if (lado) 4.dp else topoDaTela() + 62.dp; val meio = if (lado) 28.dp else 24.dp
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) { when {
            q.imagem -> ImagemComZoom(cs, q)
            q.audio -> Column(Modifier.padding(start = meio, end = meio, top = topo)) { Nome(q); TocaAudio(cs, q.id, 0, { cs.anexador.baixar(q) }, Modifier.padding(top = 20.dp)) { c.aviso(it) }; if (q.transcricao.isNotEmpty()) SelectionContainer { T(q.transcricao, Modifier.padding(top = 20.dp)) } }
            q.texto -> TextoDoArquivo(cs, q, topo, meio)
            else -> Column(Modifier.padding(start = meio, end = meio, top = topo)) { Nome(q); Vazio("${nomeDoTipo(q.tipo, q.nome)}, ${tamanho(q.tamanho)}", if (lado) "Abre no programa do computador." else "Abre em outro app do aparelho.", Modifier.padding(top = if (lado) 90.dp else 150.dp), if (lado) "Abrir" else "Abrir em outro app") { fazer { ctx.startActivity(cs.anexador.abrirFora(q)) } } }
        } }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = rodape()), Arrangement.spacedBy(8.dp)) {
            if (lado) Botao("Abrir fora", { fazer { ctx.startActivity(cs.anexador.abrirFora(q)) } }, Modifier.weight(1f), icone = Icone.arrowUpRight, ligado = !ocupado, altura = 48.dp)
            else Botao("Compartilhar", { fazer { ctx.startActivity(cs.anexador.compartilhar(q)) } }, Modifier.weight(1f), icone = Icone.shareNetwork, ligado = !ocupado, altura = 56.dp)
            Botao("Salvar", ::guardar, Modifier.weight(1f), icone = Icone.downloadSimple, ligado = !ocupado, altura = 56.dp)
        }
    }
}
@Composable private fun Nome(q: ArquivoConversa) = T(q.nome, Modifier.semantics { heading() }, Letra.t1, linhas = 2)

@Composable private fun ImagemComZoom(cs: Conversas, q: ArquivoConversa) {
    val e = rememberCoroutineScope(); val z = remember { Animatable(1f) }; val dx = remember { Animatable(0f) }; val dy = remember { Animatable(0f) }; var t by remember { mutableStateOf(IntSize.Zero) }; var falhou by remember { mutableStateOf(false) }
    fun prende(o: Offset, k: Float): Offset { val x = maxOf(0f, t.width * (k - 1) / 2); val y = maxOf(0f, t.height * (k - 1) / 2); return Offset(o.x.coerceIn(-x, x), o.y.coerceIn(-y, y)) }
    fun vai(k: Float, p: Offset) { val f = prende(p, k); e.launch { z.animateTo(k, Mola.tela()) }; e.launch { dx.animateTo(f.x, Mola.tela()) }; e.launch { dy.animateTo(f.y, Mola.tela()) } }
    if (falhou) { Vazio("Não consegui carregar a imagem.", "Confira a conexão e abra de novo.", Modifier.padding(start = 24.dp, end = 24.dp, top = topoDaTela() + 170.dp)); return }
    AsyncImage(cs.anexador.endereco(q.id), q.nome, cs.anexador.imagens, Modifier.fillMaxSize().clipToBounds().naoPuxaMenu().onSizeChanged { t = it }
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { p -> if (z.targetValue > 1f) vai(1f, Offset.Zero) else vai(2.4f, Offset((t.width / 2f - p.x) * 1.4f, (t.height / 2f - p.y) * 1.4f)) }) }
        .transformable(rememberTransformableState { k, p, _ -> e.launch { val n = (z.value * k).coerceIn(1f, 6f); val o = prende(Offset(dx.value, dy.value) * (n / z.value) + p, n); z.snapTo(n); dx.snapTo(o.x); dy.snapTo(o.y) } }, canPan = { z.value > 1f })
        .graphicsLayer { scaleX = z.value; scaleY = z.value; translationX = dx.value; translationY = dy.value }, contentScale = ContentScale.Fit, onError = { falhou = true })
}

private sealed interface Lido { class Marcado(val e: Escrito) : Lido; class Tabela(val l: List<List<String>>, val larg: List<Dp>, val numero: List<Boolean>) : Lido; class Linhas(val l: List<String>) : Lido; class Erro(val m: String) : Lido }
private val NUMERO = Regex("^[-+]?\\s*(?:R\\$)?\\s*[\\d.,]+\\s*%?$")
/** Texto, markdown e tabela, em linhas soltas: um arquivo comprido abre e rola como um curto. */
@Composable internal fun TextoDoArquivo(cs: Conversas, q: ArquivoConversa, topo: Dp, meio: Dp) {
    var vez by remember { mutableIntStateOf(0) }; val nome = q.nome.lowercase()
    val v by produceState<Lido?>(null, q.id, vez) { value = null; value = try { val f = cs.anexador.baixar(q); withContext(Dispatchers.IO) { val s = f.inputStream().use { String(it.readNBytes(if (q.pagina) 8_000_000 else 400_000)) }.let { x -> if (q.pagina) codigoParaLer(x) else x }
        when {
            q.tipo == "text/markdown" || nome.endsWith(".md") -> Lido.Marcado(Escritos.de(s))
            q.tipo == "text/csv" || q.tipo == "text/tab-separated-values" || nome.endsWith(".csv") || nome.endsWith(".tsv") -> { val l = lerTabela(s, nome.endsWith(".tsv") || q.tipo.contains("tab"), 2001); val n = l.maxOfOrNull { it.size } ?: 0; val amostra = l.take(200)
                Lido.Tabela(l, List(n) { x -> (amostra.maxOf { it.getOrElse(x) { "" }.length } * 9 + 24).coerceIn(64, 260).dp }, List(n) { x -> amostra.drop(1).any { it.getOrElse(x) { "" }.isNotBlank() } && amostra.drop(1).all { it.getOrElse(x) { "" }.trim().let { c -> c.isEmpty() || NUMERO.matches(c) } } }) }
            else -> Lido.Linhas(s.split('\n').chunked(30).map { it.joinToString("\n") })
        } } } catch (e: CancellationException) { throw e } catch (e: Exception) { Lido.Erro(if (e is SemRede || e is ErroServidor) e.message!! else "Não consegui ler o arquivo.") } }
    val margens = PaddingValues(start = meio, end = meio, top = topo, bottom = 24.dp)
    when (val x = v) {
        null -> Demorando { Esqueleto(6, Modifier.padding(margens)) }
        is Lido.Erro -> Recado(x.m, "Tentar", Modifier.padding(margens)) { vez++ }
        is Lido.Marcado -> SelectionContainer { LazyColumn(Modifier.fillMaxSize(), contentPadding = margens) { items(x.e.pedacos.size) { i -> UmPedaco(x.e.pedacos[i], x.e.pedacos.getOrNull(i - 1)) } } }
        is Lido.Linhas -> SelectionContainer { LazyColumn(Modifier.fillMaxSize(), contentPadding = margens) { item { Nome(q); Spacer(Modifier.height(14.dp)) }; items(x.l) { T(it) } } }
        is Lido.Tabela -> BoxWithConstraints { val rola = rememberScrollState(); val dens = maxWidth.value - 48; val soma = x.larg.sumOf { it.value.toDouble() }.toFloat(); val larg = if (soma in 1f..dens) x.larg.mapIndexed { i, l -> if (i == 0) l + (dens - soma).dp else l } else x.larg
            LazyColumn(Modifier.fillMaxSize(), contentPadding = margens) { item { Nome(q); Spacer(Modifier.height(14.dp)) }
                items(x.l.size) { y -> Row(Modifier.then(if (rola.maxValue > 0) Modifier.naoPuxaMenu() else Modifier).horizontalScroll(rola).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { for (i in larg.indices) T(x.l[y].getOrElse(i) { "" }, Modifier.width(larg[i]).padding(end = 12.dp), (if (y == 0) Letra.sForte else Letra.texto).coluna(), if (y == 0) Cor.t2 else Cor.tx, 2, if (x.numero[i]) TextAlign.End else TextAlign.Start) } } } }
    }
}
