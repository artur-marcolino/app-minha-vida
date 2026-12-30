package app.minhavida.novo.notas

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import app.minhavida.dados.*
import app.minhavida.novo.agenda.*
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import kotlinx.serialization.json.JsonObject
import kotlin.math.*

/* Notas: linha, papel, menus, grupos e as folhas. Serve ao celular e ao computador. As medidas são as do protótipo (notas/area.css). */

internal val JsonObject.titulo get() = txt("title").ifBlank { "Sem título" }
@Immutable internal class Apoio(val texto: String, val icone: Ph? = null, val aviso: Boolean = false)
/** A segunda linha: a prévia, ou o que ele precisa saber da nota. */
internal fun apoioDaNota(n: JsonObject, c: Caderno): Apoio { val espera = n.id in c.soAqui
    return if (conflitosDaNota(n).isNotEmpty()) Apoio("Mudou no celular e no computador", Icone.warningCircle, true) else if (espera && !c.semRede) Apoio("Subindo") else Apoio(previaLimpa(n.txt("body")).ifEmpty { "Sem texto" }, if (espera) Icone.cloudSlash else null) }
/** Acende no texto o que ele procurou. */
@Composable internal fun aceso(s: String, q: String): AnnotatedString { val tx = Cor.tx; return remember(s, q, tx) { buildAnnotatedString { append(s); for (r in acharEm(s, q)) addStyle(SpanStyle(tx, fontWeight = FontWeight.SemiBold), r.first, r.last + 1) } } }

/** Uma linha da lista. q: o que ele procura, e trecho, onde achou. */
@Composable internal fun LinhaDaNota(n: JsonObject, c: Caderno, modifier: Modifier = Modifier, sel: Boolean = false, luz: Boolean = false, q: String = "", trecho: String = "", noTitulo: (LayoutCoordinates) -> Unit = {}) { val a = remember(n, c.soAqui, c.semRede, c.hoje) { apoioDaNota(n, c) }; val quando = remember(n, c.hoje) { quandoDaNota(n.longo("updated"), c.hoje) }
    Row(modifier.luz(luz).fillMaxWidth().heightIn(min = if (LocalCasca.current.noPc) 62.dp else 66.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { if (q.isEmpty()) { T(n.titulo, Modifier.onPlaced(noTitulo), linhas = 1); S(a.texto, linhas = 1) } else { T(aceso(n.titulo, q), Modifier.onPlaced(noTitulo), linhas = 1); T(aceso(trecho, q), estilo = Letra.s, cor = Cor.t2, linhas = 1) } }
        if (q.isEmpty() && a.icone != null) Ic(a.icone, 20.dp, if (a.aviso) Cor.ac else Cor.t2, Modifier.semantics { contentDescription = if (a.aviso) "Precisa da sua escolha" else "Só neste aparelho" }); S(quando, linhas = 1) } }
/** O que acabou de entrar acende e apaga. */
@Composable internal fun Modifier.luz(liga: Boolean): Modifier { val a = remember { Animatable(0f) }; val cor = Cor.bu; LaunchedEffect(liga) { if (liga) { a.snapTo(1f); a.animateTo(0f, tween(700, 400, Curva.sai)) } }
    return drawBehind { if (a.value > 0f) drawRoundRect(cor, Offset(-12.dp.toPx(), 0f), size.copy(width = size.width + 24.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(20.dp.toPx()), alpha = a.value) } }

/** Uma fixada, como folha de papel. */
@Composable internal fun PapelDaNota(n: JsonObject, c: Caderno, modifier: Modifier = Modifier, sel: Boolean = false, noTitulo: (LayoutCoordinates) -> Unit = {}) { val a = remember(n, c.soAqui, c.semRede) { apoioDaNota(n, c) }; val pc = LocalCasca.current.noPc; val pl = Cor.pl
    Column(modifier.fillMaxWidth().solta(Forma.balao).then(if (sel) Modifier.border(2.dp, pl, Forma.balao) else Modifier).heightIn(min = if (pc) 0.dp else 158.dp).padding(start = if (pc) 14.dp else 16.dp, end = if (pc) 14.dp else 16.dp, top = if (pc) 14.dp else 16.dp, bottom = if (pc) 16.dp else 18.dp), Arrangement.spacedBy(8.dp)) {
        T(n.titulo, Modifier.onPlaced(noTitulo), Letra.forte.copy(lineHeight = 23.sp), linhas = 3); S(a.texto, linhas = 5, cor = if (a.aviso) Cor.ac else Color.Unspecified) } }

/** Os papéis lado a lado: tantas colunas de 150 quantas couberem, sempre com a altura do mais alto da fila. */
@Composable internal fun Papeis(l: List<JsonObject>, modifier: Modifier = Modifier, colunas: Int = 0, conteudo: @Composable (JsonObject) -> Unit) { val calmo = LocalCalmo.current; val e = rememberCoroutineScope(); val lugar = remember { HashMap<String, IntOffset>() }; val anda = remember { HashMap<String, Animatable<IntOffset, AnimationVector2D>>() }
    Layout({ for (n in l) key(n.id) { Box(Modifier.layoutId(n.id), propagateMinConstraints = true) { conteudo(n) } } }, modifier.fillMaxWidth()) { med, k -> val v = 12.dp.roundToPx(); val q = if (colunas > 0) colunas else max(1, (k.maxWidth + v) / (150.dp.roundToPx() + v)); val w = (k.maxWidth - v * (q - 1)) / q; val filas = med.chunked(q)
        val ps = filas.map { f -> val h = f.maxOf { it.minIntrinsicHeight(w) }; f.map { (it.layoutId as String) to it.measure(Constraints(w, w, h, max(h, 0))) } }; val alto = ps.sumOf { f -> f.maxOf { it.second.height } } + v * (ps.size - 1).coerceAtLeast(0)
        layout(k.maxWidth, alto) { var y = 0; for (f in ps) { f.forEachIndexed { i, (id, p) -> val o = IntOffset(i * (w + v), y); val era = lugar.put(id, o); val m = anda.getOrPut(id) { Animatable(IntOffset.Zero, IntOffset.VectorConverter) }; if (era != null && era != o && !calmo) e.launch { m.snapTo(era - o + m.value); m.animateTo(IntOffset.Zero, muda(260)) }; p.placeWithLayer(o) { translationX = m.value.x.toFloat(); translationY = m.value.y.toFloat() } }; y += f.maxOf { it.second.height } + v } } } }

/** Linha de folha com o ícone solto, sem o círculo. */
@Composable internal fun LinhaCom(titulo: String, icone: Ph, aoTocar: () -> Unit) = LinhaLista(titulo, comeco = { Ic(icone, 24.dp, Cor.t2) }, aoTocar = aoTocar)

/* ---------- grupos ---------- */
/** "Todas", cada grupo e "Sem grupo". */
internal fun filtrosDe(c: Caderno): List<Pair<String, String>> = listOf("" to "Todas") + c.grupos.map { it.id to it.txt("name") } + if (c.temSolta) listOf(SEM_GRUPO to "Sem grupo") else emptyList()
internal fun textoDeNada(c: Caderno, pc: Boolean): Pair<String, String> = if (c.filtro.isEmpty()) "Nenhuma nota ainda." to if (pc) "Ela fica guardada enquanto você escreve." else "Escreva embaixo e ela fica guardada.\nA primeira linha vira o título." else (if (c.filtro == SEM_GRUPO) "Nenhuma nota solta." else "Nada em ${c.grupo(c.filtro)?.txt("name").orEmpty()} ainda.") to if (pc) "Arraste uma nota até o nome do grupo." else "O que você anotar aqui já entra neste grupo."

/** Criar ou mudar o nome. */
internal fun Casca.nomeiaGrupo(viva: NotasViva, atual: JsonObject?, feito: (String) -> Unit) { folha(if (atual == null) "Novo grupo" else "Mudar o nome", larguraPc = 420.dp) { f -> val era = atual?.txt("name").orEmpty(); val x = remember { TextFieldState(era) }; var erro by remember { mutableStateOf("") }; val v = vibrador(); val foco = remember { FocusRequester() }; val vazio = x.text.isBlank(); LaunchedEffect(x.text) { erro = "" }; LaunchedEffect(Unit) { delay(if (noPc) 0 else 320); runCatching { foco.requestFocus() } }
    val vai = { val n = nomeDeGrupo(x.text.toString()).take(30).trim(); val outro = gruposDeNotas(viva.mv.sincronia.docs.value["notes"]).any { norm(it.txt("name")) == norm(n) && it.id != atual?.id }; if (n.isEmpty()) foco.requestFocus() else if (outro) { v(Vibra.ERRO); erro = "Já existe um grupo $n." } else { f.fechar(); v(Vibra.LEVE); feito(n.replaceFirstChar { it.uppercase() }) }; Unit }
    T(if (atual == null) "Novo grupo" else "Nome do grupo", Modifier.padding(bottom = 4.dp), Letra.t1); Campo(x, "Nome", acao = ImeAction.Done, foco = foco, aoTerminar = vai); if (erro.isNotEmpty()) S(erro, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, cor = Cor.ac)
    Botao(if (atual == null) "Criar" else "Salvar", vai, Modifier.fillMaxWidth().padding(top = 18.dp), Tom.PRINCIPAL, ligado = !vazio) } }
internal fun Casca.renomeiaGrupo(viva: NotasViva, g: JsonObject) = nomeiaGrupo(viva, g) { n -> val d = viva.renomeia(g, n); aviso("Nome mudado", desfazer = d) }
internal fun Casca.apagaGrupo(viva: NotasViva, g: JsonObject) { val d = viva.apagaGrupo(g); aviso("${g.txt("name")} apagado. As notas ficaram", ms = 7000, desfazer = d) }
/** Põe a nota em outro grupo. */
internal fun Casca.escolheGrupo(viva: NotasViva, id: String, feito: () -> Unit = {}) { folha("Grupo", larguraPc = 420.dp) { f -> val c = oCaderno(); val v = vibrador(); val n = c.nota(id); val g0 = n?.let { c.grupo(it.txt("grp"))?.id }.orEmpty()
    fun poe(g: String, nome: String) { f.fechar(); if (g == g0) return; val r = viva.poeNoGrupo(id, g); v(Vibra.LEVE); feito(); aviso(if (g.isEmpty()) "Ficou sem grupo" else "Foi para $nome", desfazer = r.volta) }
    T("Grupo", Modifier.padding(bottom = 6.dp), Letra.t1); for (g in c.grupos) LinhaLista(g.txt("name"), fim = { if (g.id == g0) Ic(Icone.check, 20.dp) }) { poe(g.id, g.txt("name")) }
    LinhaLista("Sem grupo", corDoTitulo = Cor.t2, fim = { if (g0.isEmpty()) Ic(Icone.check, 20.dp) }) { poe("", "") }; LinhaCom("Novo grupo", Icone.plus) { nomeiaGrupo(viva, null) { nome -> val g = viva.criaGrupo(nome); val r = viva.poeNoGrupo(id, g); feito(); aviso("Foi para $nome", desfazer = r.volta) } } } }
/** Todos os grupos: arrastar para arrumar, mudar o nome, apagar. */
internal fun Casca.arrumaGrupos(viva: NotasViva) { folha("Grupos", larguraPc = 440.dp) { val c = oCaderno(); T("Grupos", Modifier.padding(bottom = 6.dp), Letra.t1)
    Ordena(c.grupos, { it.id }, { ids -> viva.arruma(ids) }) { g, alca -> val nome = g.txt("name"); Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(36.dp).height(48.dp).wrapContentSize(unbounded = true).offset((-6).dp).then(alca).size(48.dp).semantics { contentDescription = "Mudar $nome de lugar" }, Alignment.Center) { Ic(Icone.dotsSixVertical, 22.dp, Cor.t2) }; T(nome, Modifier.weight(1f), linhas = 1)
        BotaoIcone(Icone.pencilSimple, "Mudar o nome de $nome", tamanho = 20.dp, cor = Cor.t2) { renomeiaGrupo(viva, g) }; BotaoIcone(Icone.trash, "Apagar $nome", tamanho = 20.dp, cor = Cor.t2) { apagaGrupo(viva, g) } } }
    LinhaCom("Novo grupo", Icone.plus) { nomeiaGrupo(viva, null) { viva.criaGrupo(it) } } } }

/** Lista curta que se arruma arrastando pela alça: o item segue o dedo, os outros abrem espaço, e solto ele assenta numa mola. Com o teclado, as setas na alça. */
@Composable internal fun <X> Ordena(itens: List<X>, chave: (X) -> String, aoArrumar: (List<String>) -> Unit, linha: @Composable (X, Modifier) -> Unit) { val v = vibrador(); val e = rememberCoroutineScope(); var ordem by remember { mutableStateOf(itens.map(chave)) }; val ks = itens.map(chave); val vivos = remember { mutableStateOf(itens) }; vivos.value = itens
    var na by remember { mutableStateOf<String?>(null) }; val desl = remember { Animatable(0f) }; val alto = remember { HashMap<String, Int>() }; var de by remember { mutableIntStateOf(0) }; var para by remember { mutableIntStateOf(0) }; if (na == null && ordem != ks) ordem = ks; val h = { alto.values.maxOrNull()?.toFloat() ?: 1f }; val calmo = LocalCalmo.current; val pede = rememberUpdatedState(aoArrumar)
    fun troca(k: String, d: Int) { val l = ordem.toMutableList(); val i = l.indexOf(k); val j = (i + d).coerceIn(0, l.size - 1); if (i == j) return; l.add(j, l.removeAt(i)); ordem = l; pede.value(l) }
    Column { for (k in ordem) { val x = itens.find { chave(it) == k } ?: continue; key(k) { val i = ordem.indexOf(k); val eu = na == k; val vai = if (na == null || eu) 0f else if (i in (de + 1)..para) -h() else if (i in para until de) h() else 0f; val abre by animateFloatAsState(vai, if (na == null || calmo) snap() else muda(220), label = "abre")
        val alca = Modifier.naoPuxaMenu().focusable().onKeyEvent { q -> if (q.type != KeyEventType.KeyDown) false else when (q.key) { Key.DirectionUp -> { troca(k, -1); true }; Key.DirectionDown -> { troca(k, 1); true }; else -> false } }.pointerInput(k) { awaitEachGesture { val p = awaitFirstDown(); p.consume(); if (na != null) return@awaitEachGesture; val n = ordem.size; de = ordem.indexOf(k); para = de; na = k; v(Vibra.LEVE); e.launch { desl.snapTo(0f) }; var y = 0f
            while (true) { val c = awaitPointerEvent().changes.find { it.id == p.id } ?: break; if (!c.pressed) { c.consume(); break }; y += c.positionChange().y; c.consume(); val folga = 10.dp.toPx(); val d = y.coerceIn(-de * h() - folga, (n - 1 - de) * h() + folga); e.launch { desl.snapTo(d) }; val j = (de + d / h()).roundToInt().coerceIn(0, n - 1); if (j != para) { para = j; v(Vibra.LEVE) } }
            e.launch { if (!calmo) desl.animateTo((para - de) * h(), Mola.firme()); val l = ordem.toMutableList(); if (de != para) { l.add(para, l.removeAt(de)); ordem = l; pede.value(l) }; na = null; desl.snapTo(0f) } } }
        Box(Modifier.zIndex(if (eu) 1f else 0f).onSizeChanged { alto[k] = it.height }.graphicsLayer { translationY = if (na == k) desl.value else abre; val s = if (na == k) 1.02f else 1f; scaleX = s; scaleY = s }.then(if (eu) Modifier.shadow(12.dp, RoundedCornerShape(18.dp)) else Modifier).background(Cor.sf, RoundedCornerShape(18.dp))) { linha(x, alca) } } } } }

/* ---------- compartilhar, copiar ---------- */
internal fun copiar(c: android.content.Context, s: String) { val m = c.getSystemService(android.content.ClipboardManager::class.java); m.setPrimaryClip(android.content.ClipData.newPlainText("nota", s)) }
internal fun textoInteiro(n: JsonObject) = listOf(n.txt("title"), textoPuro(n.txt("body")).trim()).filter { it.isNotBlank() }.joinToString("\n\n")
internal fun Casca.copiaNota(viva: NotasViva, n: JsonObject) { copiar(viva.ctx, textoInteiro(n)); aviso("Texto copiado") }
internal fun nomeDeArquivo(t: String) = t.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").replace(Regex(" +"), " ").trim().trim('.').take(60).trim().ifEmpty { "Nota" } + ".md"
internal fun Casca.compartilhaNota(viva: NotasViva, n: JsonObject) { folha("Compartilhar", larguraPc = 420.dp) { f -> val nao = { aviso("Não achei um app para isso.") }
    T("Compartilhar", estilo = Letra.t1); T(n.titulo, Modifier.padding(top = 4.dp, bottom = 10.dp), cor = Cor.t2, linhas = 1)
    LinhaLista("Só o texto", apoio = if (NO_COMPUTADOR) "Copia para colar onde quiser" else "Abre a lista de apps do celular", comeco = { Ic(Icone.textT, 24.dp, Cor.t2) }) { f.fechar(); if (!compartilharTexto(viva.ctx, n.titulo, textoInteiro(n))) nao() else if (NO_COMPUTADOR) aviso("Texto copiado") }
    LinhaLista("Arquivo .md", apoio = "Guarda títulos, listas e caixas", comeco = { Ic(Icone.noteBlank, 24.dp, Cor.t2) }) { f.fechar(); if (!compartilharArquivo(viva.ctx, nomeDeArquivo(n.txt("title")), "# ${n.titulo}\n\n${n.txt("body")}\n")) nao() else if (NO_COMPUTADOR) aviso("Guardado em Downloads") } } }

/* ---------- foto ---------- */
/** Escolher ou tirar uma foto; escolhendo várias, entram na ordem. Fica na tela, fora da folha: ela já fechou quando a resposta do Android chega. aoTer recebe os bytes. */
@Composable internal fun pegaFoto(c: Casca, viva: NotasViva, aoTer: (ByteArray) -> Unit): () -> Unit { val ctx = LocalContext.current; val e = rememberCoroutineScope(); val f = rememberUpdatedState(aoTer); var tirando by rememberSaveable { mutableStateOf<String?>(null) }
    fun leu(l: List<Uri>, tirada: Boolean = false) { e.launch { for (u in l) { val b = viva.lerUri(u); if (b == null || b.isEmpty()) c.aviso("Não consegui ler esta imagem.") else f.value(b) }; if (tirada) l.forEach { largaFoto(ctx, it) } } }
    val fotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { l -> leu(l) }; val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> tirando?.let(Uri::parse)?.let { u -> tirando = null; if (ok) leu(listOf(u), true) else largaFoto(ctx, u) } }
    val abrir = { try { fotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (_: android.content.ActivityNotFoundException) { c.aviso("Este aparelho não tem um app para isso.") } }
    val tirar = { try { val u = lugarDaFoto(ctx)!!; tirando = u.toString(); camera.launch(u) } catch (_: android.content.ActivityNotFoundException) { tirando = null; c.aviso("Este aparelho não tem câmera.") } }
    return { if (NO_COMPUTADOR) abrir() else c.folha("Foto") { h -> T("Foto", Modifier.padding(bottom = 8.dp), Letra.t1); LinhaCom("Tirar agora", Icone.camera) { h.fechar(); tirar() }; LinhaCom("Escolher uma foto", Icone.image) { h.fechar(); abrir() } } } }

/** A imagem de uma linha da nota. Reserva o lugar antes de carregar; sem ela, diz por quê. */
@Composable internal fun ImagemDaNota(cru: String, viva: NotasViva, pc: Boolean, modifier: Modifier = Modifier, aoTocar: (() -> Unit)? = null) { val i = remember(cru) { imagemDaLinha(cru) }; val audio = i == null
    if (audio) { Row(modifier.fillMaxWidth().background(Cor.bu, Forma.pilula).height(56.dp).padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ic(Icone.image, 22.dp, Cor.t2); T("Imagem de fora", cor = Cor.t2, linhas = 1) }; return }
    var falhou by remember(i.id) { mutableStateOf("") }; var b by remember(i.id) { mutableStateOf<ByteArray?>(null) }; val rede by viva.mv.sincronia.situacao.collectAsState()
    LaunchedEffect(i.id, rede == Situacao.SEM_REDE, viva.chegaram) { if (b == null) { falhou = ""; try { b = withContext(Dispatchers.IO) { viva.imagens.ler(i.id) }; if (b == null) falhou = "A foto ainda não chegou do outro aparelho" } catch (e: CancellationException) { throw e } catch (_: Exception) { falhou = "A foto aparece quando a conexão voltar" } } }
    val teto = if (pc) 420.dp else 340.dp; val prop = if (i.largura > 0 && i.altura > 0) i.largura.toFloat() / i.altura else 4f / 3
    Box(modifier.fillMaxWidth().layout { m, k -> val h = min(k.maxWidth / prop, teto.toPx()).roundToInt().coerceAtLeast(56.dp.roundToPx()); val p = m.measure(Constraints.fixed(k.maxWidth, h)); layout(p.width, p.height) { p.place(0, 0) } }.clip(Forma.linha).background(Cor.bu).then(if (aoTocar != null) Modifier.clickable(null, null, role = Role.Image, onClick = aoTocar) else Modifier).semantics { contentDescription = i.rotulo }, Alignment.Center) {
        if (falhou.isNotEmpty()) S(falhou, Modifier.padding(horizontal = 20.dp)); b?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } } }

/* ---------- tabela e código ---------- */
internal fun eCodigo(cru: String) = cru.trimStart().startsWith("```")
@Composable internal fun CruDaNota(cru: String, modifier: Modifier = Modifier, aoTocar: (() -> Unit)? = null) { val bl = remember(cru) { lerMarkdown(cru).firstOrNull() }; val forma = RoundedCornerShape(18.dp); val ln = Cor.ln
    BoxWithConstraints(modifier.fillMaxWidth().solta(forma).clip(forma).then(if (aoTocar != null) Modifier.clickable(null, null, onClickLabel = "Mudar", onClick = aoTocar) else Modifier).naoPuxaMenu()) { val cabe = maxWidth - 32.dp; Box(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        when (bl) { is Tabela -> { val filas = listOf(bl.cabeca) + bl.linhas; Layout({ filas.forEachIndexed { i, f -> f.forEach { x -> T(x.joinToString("") { it.texto }, Modifier.padding(top = 9.dp, bottom = 9.dp, end = 18.dp), (if (i == 0) Letra.forte else Letra.texto).copy(lineHeight = 24.sp, fontFeatureSettings = "tnum"), linhas = 1) } } }, Modifier.widthIn(min = cabe).tracos(ln, filas.size)) { m, k -> val q = bl.cabeca.size.coerceAtLeast(1); val ps = m.map { it.measure(Constraints()) }; val w = IntArray(q) { c -> ps.indices.filter { it % q == c }.maxOf { ps[it].width } }; val fs = ps.chunked(q); val h = fs.maxOf { f -> f.maxOf { it.height } } + 1.dp.roundToPx(); val sobra = ((k.minWidth - w.sum()) / q).coerceAtLeast(0)
                layout(max(w.sum(), k.minWidth), h * fs.size) { fs.forEachIndexed { i, f -> var x = 0; f.forEachIndexed { c, p -> p.place(x, i * h); x += w[c] + sobra } } } } }
            is Codigo -> androidx.compose.foundation.text.BasicText(bl.texto.trimEnd('\n'), Modifier.padding(vertical = 8.dp), Letra.texto.copy(color = Cor.tx, fontSize = 16.sp, lineHeight = 24.sp), softWrap = false); else -> T(cru) } } } }
private fun Modifier.tracos(cor: Color, filas: Int) = drawBehind { val h = size.height / filas; for (i in 1 until filas) drawLine(cor, Offset(0f, h * i), Offset(size.width, h * i), 1.dp.toPx()) }
/** Tabela e código abrem como texto. aoMudar(vazio) tira da nota. */
internal fun Casca.mudaCru(cru: String, aoMudar: (String) -> Unit) { val nome = if (eCodigo(cru)) "Código" else "Tabela"; folha(nome, larguraPc = 560.dp) { f -> val x = remember { TextFieldState(cru) }; T(nome, Modifier.padding(bottom = 12.dp), Letra.t1); Campo(x, nome, linhas = 8)
    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp)) { Botao("Salvar", { f.fechar(); aoMudar(x.text.toString().trim('\n').trimEnd()) }, Modifier.weight(1f), Tom.PRINCIPAL); Botao("Tirar da nota", { f.fechar(); aoMudar("") }, Modifier.weight(1f)) } } }

/* ---------- link ---------- */
private val LINK_BOM = Regex("^https?://[^\\s.]+\\.[^\\s]{2,}$")
internal fun arrumaLink(s: String): String? { val u = s.trim().let { if (Regex("^https?://").containsMatchIn(it)) it else "https://$it" }; return u.takeIf { LINK_BOM.matches(it) && ')' !in it } }
/** Pôr ou mudar um link. feito recebe o endereço e o texto. */
internal fun Casca.pedeLink(endereco: String, texto: String, aoFechar: () -> Unit = {}, feito: (String, String) -> Unit) { folha("Link", larguraPc = 420.dp, aoFechar = aoFechar) { f -> val a = remember { TextFieldState(endereco) }; val t = remember { TextFieldState(texto) }; var erro by remember { mutableStateOf(false) }; val fa = remember { FocusRequester() }; val ft = remember { FocusRequester() }; val v = vibrador(); LaunchedEffect(a.text) { erro = false }; LaunchedEffect(Unit) { delay(if (noPc) 0 else 320); runCatching { fa.requestFocus() } }
    val vai = { val u = arrumaLink(a.text.toString()); if (u == null) { v(Vibra.ERRO); erro = true } else { f.fechar(); feito(u, t.text.toString().replace('\n', ' ').trim().ifEmpty { u.replace(Regex("^https?://"), "") }) } }
    T("Link", Modifier.padding(bottom = 12.dp), Letra.t1); Campo(a, "Endereço", teclado = androidx.compose.ui.text.input.KeyboardType.Uri, acao = if (texto.isBlank()) ImeAction.Next else ImeAction.Done, foco = fa, aoTerminar = { if (t.text.isBlank()) ft.requestFocus() else vai() }); Spacer(Modifier.height(10.dp)); Campo(t, "Texto que aparece", acao = ImeAction.Done, foco = ft, aoTerminar = vai)
    if (erro) S("Este endereço não parece um link.", Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, cor = Cor.ac); Botao("Pôr o link", vai, Modifier.fillMaxWidth().padding(top = 18.dp), Tom.PRINCIPAL) } }

/* ---------- o que se faz com uma nota (celular) ---------- */
internal fun opcoesDaNota(c: Casca, viva: NotasViva, n: JsonObject, vibra: (Vibra) -> Unit, aberta: Boolean = false, apagar: () -> Unit): List<Op?> = listOfNotNull(Op(if (n.sim("pinned")) Icone.pushPinSlash else Icone.pushPin, if (n.sim("pinned")) "Tirar das fixadas" else "Fixar") { viva.fixa(n); vibra(Vibra.LEVE) }, Op(Icone.folderSimple, if (n.txt("grp").isEmpty()) "Pôr em um grupo" else "Mudar de grupo") { c.escolheGrupo(viva, n.id) }) + null +
    listOfNotNull(Op(Icone.shareNetwork, "Compartilhar") { c.compartilhaNota(viva, n) }, Op(Icone.copy, "Copiar o texto") { c.copiaNota(viva, n) }, if (aberta) null else Op(Icone.noteBlank, "Duplicar") { val (_, f) = viva.duplica(n); c.aviso("Nota duplicada", desfazer = f.volta) }) + null + Op(Icone.trash, "Apagar") { apagar() }
internal fun Casca.apagaNota(viva: NotasViva, id: String, vibra: (Vibra) -> Unit) { val f = viva.apaga(id); vibra(Vibra.MEDIO); aviso("Nota apagada", ms = 7000, desfazer = f.volta) }
