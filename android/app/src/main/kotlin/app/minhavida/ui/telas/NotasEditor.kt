package app.minhavida.ui.telas

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.minhavida.dados.Mv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.serialization.json.JsonObject

/**
 * O que está sendo escrito e o que já se sabe guardado (base). Só grava o que mudou em relação à base, juntando com o
 * que estiver no aparelho na hora: assim uma mudança que chegou de outro aparelho nunca é trocada em silêncio.
 */
private class EditorNota(private val mv: Mv, val id: String, private val nova: Boolean, private val grupo: String) {
    var titulo by mutableStateOf(""); var corpo by mutableStateOf(TextFieldValue(""))
    private var baseT by mutableStateOf(""); private var baseC by mutableStateOf("")
    private var ultima: JsonObject? = null
    var apagada = false
    val pendente: Boolean get() = titulo != baseT || corpo.text != baseC

    /** A nota como está guardada agora (carregou, ou mudou por fora). */
    fun chegou(n: JsonObject) {
        ultima = n
        val t = n.txt("title"); val c = n.txt("body")
        if (t == baseT && c == baseC) return
        if (pendente) gravar() else adotar(t, c)
    }
    private fun adotar(t: String, c: String) {
        titulo = t; if (c != corpo.text) corpo = TextFieldValue(c, TextRange(cursorDepois(corpo.text, c, corpo.selection.end)))
        baseT = t; baseC = c
    }
    private var visto = 0L
    /**
     * Antes de gravar, vê se a conta já tem outra versão. Depois de gravado aqui, o merge comum decide por campo e ficaria
     * só com este texto; vista antes, a mudança é juntada linha por linha. Sem rede não espera mais que 1,5 s.
     */
    suspend fun conferir() {
        if (System.currentTimeMillis() - visto < 3000) return
        val j = mv.escopo.launch(Dispatchers.IO) { mv.rodarSincronia() }
        if (withTimeoutOrNull(1500) { j.join() } != null) visto = System.currentTimeMillis()
    }
    fun gravar() {
        if (apagada || !pendente) return
        // apagada em outro aparelho enquanto era escrita: volta, com o que foi escrito
        val seNova = ultima ?: if (nova) objeto("pinned" to false, "grp" to grupo.ifEmpty { null }) else return
        var g: Gravada? = null; val agora = System.currentTimeMillis()
        mv.mudarItens("notes") { l -> gravarNota(l, id, baseT, baseC, titulo, corpo.text, agora, seNova).also { g = it }.itens }
        val r = g ?: return; val n = r.itens.find { it.id == id } ?: return
        ultima = n; adotar(r.titulo, r.corpo)
        if (r.conflito) mv.avisar("Esta nota mudou em outro aparelho. Ficaram as duas versões do trecho.")
    }
    /** Ao sair: grava na hora; a nota que nasceu aqui e ficou vazia é descartada. */
    fun sair() {
        gravar()
        if (nova && !apagada && ultima != null && titulo.isBlank() && corpo.text.isBlank()) mv.mudarItens("notes") { l -> l.filterNot { it.id == id && it.txt("title").isBlank() && it.txt("body").isBlank() } }
    }
}

@Composable internal fun NotaAberta(id: String, nova: Boolean, grupo: String) {
    val mv = LocalMv.current; val nav = LocalNav.current; val hoje = hojeAgora()
    val documento = doc("notes"); val grupos = remember(documento) { gruposDeNotas(documento) }
    val nota = itens("notes").find { it.id == id }
    val ed = remember(id) { EditorNota(mv, id, nova, grupo).also { e -> nota?.let(e::chegou) } }
    var editando by rememberSaveable { mutableStateOf(nova || nota?.txt("body")?.isBlank() == true) }
    var opcoes by rememberSaveable { mutableStateOf(false) }
    var existiu by rememberSaveable { mutableStateOf(nota != null) }
    LaunchedEffect(nota) { if (nota != null) { existiu = true; ed.chegou(nota) } }
    LaunchedEffect(Unit) { mv.sincronizarLogo(0) }
    LaunchedEffect(ed.titulo, ed.corpo.text) { if (ed.pendente) { delay(500); ed.conferir(); ed.gravar() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { ed.gravar() }
    DisposableEffect(ed) { onDispose { ed.sair() } }
    val foco = LocalFocusManager.current; val noTitulo = remember { FocusRequester() }; val noTexto = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (nova && nota == null) runCatching { noTitulo.requestFocus() } }

    if (nota == null && (!nova || existiu) && !ed.pendente) { Tela(Area.NOTAS, voltar = true) { item { Janela("NOTA.TXT") { Vazio("Nota não encontrada", "Ela pode ter sido apagada em outro aparelho.", "Ver as notas", Icone.note) { virarPagina(nav, Area.NOTAS) } } } }; return }
    fun apagar() { ed.gravar(); ed.apagada = true; mv.apagar("notes", id, "Nota apagada"); nav.voltar() }

    Column(Modifier.fillMaxSize().background(Cor.janela)) {
        BarraTela(arquivoDaNota(ed.titulo), true) {
            if (nota != null) {
                BotaoIcone(Icone.pin, if (nota.sim("pinned")) "Desafixar nota" else "Fixar nota", { fixarNota(mv, nota) }, if (nota.sim("pinned")) Modifier.padding(5.dp).background(Cor.azulFundo).relevo(true, Cor.azulClaro, Color.Black) else Modifier)
                BotaoIcone(Icone.dots, "Opções da nota", { ed.gravar(); opcoes = true })
            }
        }
        CompositionLocalProvider(LocalCor provides Cor.texto) {
            Column(Modifier.weight(1f).fillMaxWidth().imePadding()) {
                Row(Modifier.fillMaxWidth().pontosEmbaixo().naPagina().padding(start = 14.dp, end = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    val g = if (nota != null) grupoDe(nota, grupos) else grupos.find { it.id == grupo }
                    if (g != null) { Ponto(g.txt("color")); T(g.txt("name"), Modifier.widthIn(max = 110.dp), Letra.rotulo, linhas = 1) }
                    T(if (ed.pendente) "Escrevendo" else if (nota != null) dataCompletaDaNota(nota.longo("updated"), hoje) else "", Modifier.weight(1f), Letra.miudo, Cor.apagado, 1)
                    if (editando) Botao("Pronto", { ed.gravar(); foco.clearFocus(); if (ed.corpo.text.isNotBlank()) editando = false }, tipo = Tipo.PRINCIPAL, altura = 34.dp)
                    else Botao("Editar", { editando = true }, altura = 34.dp)
                }
                if (editando) {
                    BasicTextField(ed.titulo, { ed.titulo = it }, Modifier.naPagina().focusRequester(noTitulo).semantics { contentDescription = "Título da nota" }, textStyle = Letra.titulo.copy(color = Cor.texto), maxLines = 3, cursorBrush = SolidColor(Cor.azul),
                        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { noTexto.requestFocus() })) { dentro -> Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) { if (ed.titulo.isEmpty()) T("Título", estilo = Letra.titulo, cor = Cor.apagado); dentro() } }
                    BasicTextField(ed.corpo, { ed.corpo = it }, Modifier.weight(1f).naPagina().padding(horizontal = 16.dp).focusRequester(noTexto).semantics { contentDescription = "Texto da nota" }, textStyle = Letra.leitura.copy(color = Cor.texto), cursorBrush = SolidColor(Cor.azul),
                        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences)) { dentro -> Box(Modifier.fillMaxSize()) { if (ed.corpo.text.isEmpty()) T("Escreva aqui", estilo = Letra.leitura, cor = Cor.apagado); dentro() } }
                    BarraFormato { f -> val (t, p) = formatarLinha(ed.corpo.text, ed.corpo.selection.end, f); ed.corpo = TextFieldValue(t, TextRange(p.coerceIn(0, t.length))); noTexto.requestFocus() }
                } else Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).naPagina().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp), Arrangement.spacedBy(10.dp)) {
                    if (ed.titulo.isNotBlank()) T(ed.titulo, estilo = Letra.titulo)
                    Markdown(ed.corpo.text, aoMarcar = { i, m -> ed.corpo = TextFieldValue(marcarCaixa(ed.corpo.text, i, m)); ed.gravar() })
                }
            }
        }
    }
    if (opcoes && nota != null) FolhaNota(nota, grupos, { opcoes = false }, ::apagar)
}

@Composable private fun BarraFormato(aplicar: (Formato) -> Unit) {
    val foco = LocalFocusManager.current; val teclado = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    Row(Modifier.fillMaxWidth().drawBehind { drawRect(Cor.escuro, size = size.copy(height = 2.dp.toPx())) }.naPagina().padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Botao("Aa", { aplicar(Formato.TITULO) }, descricao = "Subtítulo"); Botao(null, { aplicar(Formato.LISTA) }, icone = Icone.menu, descricao = "Lista"); Botao(null, { aplicar(Formato.CAIXA) }, icone = Icone.check, descricao = "Caixa de marcar")
        Spacer(Modifier.weight(1f)); if (teclado) Botao(null, { foco.clearFocus() }, icone = Icone.left, giro = Giro.BAIXO, descricao = "Fechar teclado")
    }
}
