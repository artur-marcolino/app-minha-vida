package app.minhavida.novo.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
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

/** As imagens de uma peça, uma por vez: de lado passa para a outra. l: a lista em JSON; i: por qual começa. */
@Composable internal fun TelaImagens(t: TelaViva) {
    val ctx = LocalContext.current; val cs = Conversas.de(ctx); val c = t.casca; val l = remember { lerJson(t.txt("l")).lista().orEmpty().mapNotNull { it.obj()?.let(::arquivoDe) } }; if (l.isEmpty()) return; val p = rememberPagerState(t.txt("i").toIntOrNull() ?: 0) { l.size }; val e = rememberCoroutineScope(); var ocupado by remember { mutableStateOf(false) }
    t.UsaAlto(AltoDaTela(ponto = false)); val zooms = remember { l.map { ZoomDaImagem(e) } }; val q = l[p.currentPage]
    fun fazer(f: suspend () -> Unit) { if (ocupado) return; ocupado = true; e.launch { try { f() } catch (x: CancellationException) { throw x } catch (x: Exception) { c.aviso(if (x is SemRede || x is ErroServidor) x.message!! else "Não consegui abrir o arquivo.") } finally { ocupado = false } } }
    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(q.tipo.ifEmpty { "application/octet-stream" })) { u -> if (u != null) fazer { cs.anexador.salvar(q, u); c.aviso("Arquivo salvo") } }
    LaunchedEffect(p) { snapshotFlow { p.settledPage }.collect { n -> zooms.forEachIndexed { i, z -> if (i != n) z.volta() } } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 76.dp, end = 24.dp, top = topoDaTela()).height(62.dp), verticalAlignment = Alignment.CenterVertically) { T(q.nome, Modifier.weight(1f).semantics { heading() }, Letra.forte, linhas = 1); if (l.size > 1) S("${p.currentPage + 1} de ${l.size}", Modifier.padding(start = 12.dp), linhas = 1) }
        HorizontalPager(p, Modifier.weight(1f).fillMaxWidth().naoPuxaMenu(), key = { l[it].id }, pageSpacing = 16.dp, userScrollEnabled = zooms[p.currentPage].z <= 1.01f) { n -> ImagemComZoom(cs, l[n], aVista = n == p.settledPage, zoom = zooms[n]) }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = rodape()), Arrangement.spacedBy(8.dp)) {
            Botao("Compartilhar", { fazer { ctx.startActivity(cs.anexador.compartilhar(q)) } }, Modifier.weight(1f), icone = Icone.shareNetwork, ligado = !ocupado, altura = 56.dp)
            Botao("Salvar", { try { salvar.launch(q.nome) } catch (_: android.content.ActivityNotFoundException) { c.aviso("Este aparelho não tem onde salvar.") } }, Modifier.weight(1f), icone = Icone.downloadSimple, ligado = !ocupado, altura = 56.dp)
        }
    }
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
