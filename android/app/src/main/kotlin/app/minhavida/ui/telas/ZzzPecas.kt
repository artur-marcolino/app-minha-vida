package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.minhavida.dados.FecharComEsc
import app.minhavida.dados.NO_COMPUTADOR
import app.minhavida.dados.telaToda
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.serialization.json.JsonObject
import android.content.Context
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.dados.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.*

/** Peças do ZZZ: arte do jogo, relógio, passo a passo numérico, escolha por imagem e a conversa com a HoYoLAB. */

/* ---------- catálogo ---------- */
object ZzzArquivos {
    var pronto by mutableStateOf<ZzzCatalogo?>(null); private set
    var erro by mutableStateOf<String?>(null); private set
    suspend fun ler(ctx: Context) {
        if (pronto != null) return
        erro = null
        val a = ctx.applicationContext.assets
        runCatching { withContext(Dispatchers.Default) { ZzzCatalogo.de { n -> a.open("zzz/$n").use { it.readBytes().decodeToString() } } } }.onSuccess { pronto = it }.onFailure { if (it is CancellationException) throw it; erro = "Não consegui abrir os dados do jogo." }
    }
}

/* ---------- relógio ---------- */
/** Agora, em ms, de segundo em segundo e só com a tela à vista. Leia .value no menor pedaço de tela possível. */
@Composable fun zzzRelogio(passo: Long = 1000): State<Long> {
    val s = remember { mutableLongStateOf(System.currentTimeMillis()) }; val dono = LocalLifecycleOwner.current
    LaunchedEffect(dono, passo) { dono.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { s.longValue = System.currentTimeMillis(); delay(passo - System.currentTimeMillis() % passo + 5) } } }
    return s
}
/** Contagem até um instante. O leitor de tela ouve só até os minutos, para não repetir a cada segundo. */
@Composable fun ZzzContagem(ate: Long, relogio: State<Long>, modifier: Modifier = Modifier, estilo: androidx.compose.ui.text.TextStyle = Letra.terminal, cor: Color = LocalCor.current, antes: String = "", fim: String = "agora") {
    // só redesenha quando o texto muda: com dias na conta, é uma vez por minuto
    val s by remember(ate, relogio, antes, fim) { derivedStateOf { (ate - relogio.value).let { if (it <= 0) fim else antes + zzzFalta(it) } } }
    T(s, modifier.clearAndSetSemantics { contentDescription = s.replace(Regex(" \\d\\ds$"), "") }, estilo, cor, 1)
}

/* ---------- arte ---------- */
fun zzzCorRank(r: String) = when (r) { "S" -> Cor.ambar; "A" -> Color(0xFFB87AFF); else -> Color(0xFF6AA8FF) }
/** Cor do atributo. Vento é cinza-azulado: não existe verde no app. */
fun zzzCorElemento(e: Int) = when (e) { 200 -> Color(0xFFD9AD5C); 201 -> Color(0xFFFF6B4A); 202 -> Color(0xFF62D6E8); 203 -> Color(0xFF6E85FF); 204 -> Color(0xFFA9B7CC); 205 -> Color(0xFFC57BFF); else -> Color(0xFFF5D878) }
/** Estes arquivos são a folha de quadros inteira espremida, não o ícone; o jogo não nos deu arte melhor. */
private val QUADROS = Regex("^it/(1100(0[1-9]|1[0-2])|1105\\d\\d)\\.webp$")
private val CINZA = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Uma imagem do jogo (caminho como em dados.json, "ag/1401.webp"). descricao null = o nome já está escrito ao lado. */
@Composable fun ZzzArte(caminho: String, modifier: Modifier = Modifier, descricao: String? = null, apagada: Boolean = false, escala: ContentScale = ContentScale.Fit, alinhar: Alignment = Alignment.Center) {
    if (caminho.isEmpty() || QUADROS.matches(caminho)) Box(modifier.then(if (descricao != null) Modifier.semantics { contentDescription = descricao } else Modifier), Alignment.Center) { Pixel(if (caminho.startsWith("it/1100")) Icone.fire else if (caminho.isEmpty()) Icone.plus else Icone.disk, 20.dp, if (caminho.isEmpty()) Cor.apagado else Cor.azul) }
    else AsyncImage("file:///android_asset/zzz/img/$caminho", descricao, modifier.alpha(if (apagada) .5f else 1f), contentScale = escala, alignment = alinhar, colorFilter = if (apagada) CINZA else null)
}
/** Quadro com a arte, borda na cor do rank e, se houver, uma etiqueta no pé ("Nv. 30"). */
@Composable fun ZzzQuadro(caminho: String, tamanho: Dp, rank: String = "", etiqueta: String? = null, descricao: String? = null, apagada: Boolean = false, folga: Dp = if (caminho.startsWith("ag/")) 0.dp else 4.dp, modifier: Modifier = Modifier) =
    Box(modifier.size(tamanho).background(Cor.campo).border(2.dp, if (rank.isEmpty()) Cor.lilas else if (apagada) Cor.apagado else zzzCorRank(rank)).clipToBounds()) {
        ZzzArte(caminho, Modifier.fillMaxSize().padding(folga + 2.dp), descricao, apagada)
        if (etiqueta != null) T(etiqueta, Modifier.align(Alignment.BottomEnd).background(Cor.fundo).padding(horizontal = 4.dp, vertical = 1.dp), Letra.rotulo.copy(fontSize = Letra.miudo.fontSize, lineHeight = Letra.miudo.fontSize), Color.White, 1)
    }
/** Cartão da galeria: arte grande, nome e nível, direto no fundo preto. */
@Composable fun ZzzCartao(arte: String, nome: String, rank: String, nivel: String?, tem: Boolean, modifier: Modifier = Modifier, marca: Color? = null, onClick: (() -> Unit)?) =
    Column(modifier.sombraDura(3.dp).background(if (tem) Cor.janela else Cor.lilasClaro).relevo().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Abrir", onClick = onClick) else Modifier).semantics(true) { contentDescription = nome + ", rank $rank" + (nivel?.let { ", $it" } ?: if (tem) "" else ", não tenho") }.padding(4.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(if (tem) zzzCorRank(rank).copy(alpha = .38f) else Cor.lilas).clipToBounds()) {
            ZzzArte(arte, Modifier.fillMaxSize().padding(if (arte.startsWith("ag/")) 0.dp else 8.dp), apagada = !tem)
            T(rank, Modifier.align(Alignment.TopStart).background(if (tem) zzzCorRank(rank) else Cor.lilasClaro).padding(horizontal = 5.dp, vertical = 1.dp), Letra.rotulo, Cor.texto, 1)
            if (nivel != null) T(nivel, Modifier.align(Alignment.BottomEnd).background(Cor.fundo).padding(horizontal = 5.dp, vertical = 1.dp), Letra.rotulo, Color.White, 1)
        }
        if (marca != null) Box(Modifier.fillMaxWidth().height(3.dp).background(if (tem) marca else Cor.apagado))
        T(nome, Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 5.dp).clearAndSetSemantics {}, Letra.miudo, linhas = 1, alinhar = TextAlign.Center)
    }
/** Três cartões por linha, cada linha um item da lista: só o que está à vista é desenhado. */
fun <X> LazyListScope.zzzGaleria(l: List<X>, chave: (X) -> Any, cartao: @Composable (X, Modifier) -> Unit) = items(l.chunked(3), key = { chave(it.first()) }) { trio ->
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (x in trio) cartao(x, Modifier.weight(1f)); repeat(3 - trio.size) { Spacer(Modifier.weight(1f)) } }
}

/* ---------- entrada ---------- */
/** Número com − e + de 48 dp e o valor digitável no meio. travado = só leitura (veio da conta). */
@Composable fun ZzzAjuste(rotulo: String, valor: Int, faixa: IntRange, modifier: Modifier = Modifier, travado: Boolean = false, mostrar: (Int) -> String = { it.toString() }, digita: Boolean = true, aoMudar: (Int) -> Unit) = Row(modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
    T(rotulo, Modifier.weight(1f), linhas = 2)
    if (travado) { Pixel(Icone.lock, 14.dp, Cor.apagado, descricao = "Da conta"); T(mostrar(valor), Modifier.widthIn(min = 44.dp), Letra.barra, alinhar = TextAlign.End); return@Row }
    Botao("−", { aoMudar((valor - 1).coerceIn(faixa)) }, ligado = valor > faixa.first, altura = 36.dp, descricao = "$rotulo: menos")
    if (digita) {
        var texto by remember(valor) { mutableStateOf(valor.toString()) }
        Campo(texto, { t -> texto = t.filter(Char::isDigit).take(8); texto.toIntOrNull()?.takeIf { it in faixa }?.let(aoMudar) }, Modifier.width(if (faixa.last > 9999) 104.dp else 58.dp).semantics { contentDescription = rotulo }, teclado = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), estilo = Letra.barra.copy(textAlign = TextAlign.Center))
    } else T(mostrar(valor), Modifier.width(40.dp), Letra.barra, alinhar = TextAlign.Center)
    Botao("+", { aoMudar((valor + 1).coerceIn(faixa)) }, ligado = valor < faixa.last, altura = 36.dp, descricao = "$rotulo: mais")
}

/** Folha alta para listas longas (a Folha comum desenha tudo de uma vez). */
@Composable fun ZzzFolhaAlta(titulo: String, fechar: () -> Unit, conteudo: @Composable ColumnScope.() -> Unit) = Dialog(fechar, telaToda()) {
    FecharComEsc(fechar)
    Column(Modifier.fillMaxSize().background(Color(0x990B0B0F)).statusBarsPadding().padding(top = 24.dp).then(if (NO_COMPUTADOR) Modifier.wrapContentWidth().width(760.dp) else Modifier).background(Cor.janela).relevo().navigationBarsPadding().imePadding().padding(2.dp)) {
        CompositionLocalProvider(LocalCor provides Color.White) { Row(Modifier.fillMaxWidth().background(Cor.azul).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) { T(titulo, Modifier.weight(1f).semantics { heading() }, Letra.barra, linhas = 1); BotaoIcone(Icone.x, "Fechar", fechar) } }
        CompositionLocalProvider(LocalCor provides Cor.texto) { conteudo() }
    }
}
class ZzzOpcao(val id: Int, val nome: String, val arte: String, val rank: String = "", val tem: Boolean = true, val nivel: String? = null, val busca: String = nome)
/** Escolha pela arte, com busca. vazio = a opção "nenhum". */
@Composable fun ZzzEscolher(titulo: String, opcoes: List<ZzzOpcao>, escolhida: Int, fechar: () -> Unit, vazio: String? = null, aoEscolher: (Int) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val l = remember(opcoes, q) { val n = norm(q.trim()); (if (vazio != null && n.isEmpty()) listOf(ZzzOpcao(0, vazio, "")) else emptyList()) + if (n.isEmpty()) opcoes else opcoes.filter { n in norm(it.busca) } }
    ZzzFolhaAlta(titulo, fechar) {
        Campo(q, { q = it }, Modifier.padding(12.dp), dica = "Buscar", teclado = KeyboardOptions(imeAction = ImeAction.Search))
        LazyVerticalGrid(GridCells.Adaptive(92.dp), Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(l, key = { it.id }) { o ->
                Column(Modifier.background(Cor.campo).border(if (o.id == escolhida) 3.dp else 1.dp, if (o.id == escolhida) Cor.azul else Cor.lilas).clickable(role = Role.Button) { aoEscolher(o.id); fechar() }.semantics(true) { contentDescription = o.nome + (o.nivel?.let { ", $it" } ?: ""); selected = o.id == escolhida }.padding(6.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) { ZzzQuadro(o.arte, maxWidth, o.rank, o.nivel, apagada = !o.tem) }
                    T(o.nome, Modifier.clearAndSetSemantics {}, Letra.miudo, linhas = 1)
                }
            }
        }
    }
}
/** Campo que abre a escolha: mostra a arte e o nome do que está escolhido. */
@Composable fun ZzzCampoArte(rotulo: String, arte: String?, nome: String, rank: String = "", travado: Boolean = false, aoTocar: () -> Unit) = Linha(onClick = if (travado) null else aoTocar) {
    if (arte != null) ZzzQuadro(arte, 44.dp, rank) else Box(Modifier.size(44.dp).background(Cor.campo).border(1.dp, Cor.lilas), Alignment.Center) { Pixel(Icone.plus, 16.dp, Cor.apagado) }
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) { T(rotulo, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1); T(nome, linhas = 2) }
    Pixel(if (travado) Icone.lock else Icone.left, 14.dp, Cor.apagado, if (travado) Giro.NENHUM else Giro.DIREITA)
}

/* ---------- HoYoLAB ---------- */
/** Os pedidos à HoYoLAB pelo servidor. Um de cada tipo por vez, mesmo trocando de tela. */
object ZzzHoyo {
    var completa by mutableStateOf(false); private set
    var nota by mutableStateOf(false); private set
    var sinais by mutableStateOf(false); private set
    private var tentouNota = 0L; private var tentouSinais = 0L

    private fun recado(e: Exception) = e.message ?: "Não consegui falar com a HoYoLAB."
    /** Manda antes o que está esperando (o servidor lê e grava o mesmo documento) e busca de volta o que ele gravou. */
    private suspend fun pedir(mv: Mv, rota: String, corpo: JsonObject = objeto()): JsonObject { withContext(Dispatchers.IO) { mv.rodarSincronia() }; return mv.http.api("POST", rota, corpo).also { mv.sincronizarLogo(0) } }

    fun sincronizar(mv: Mv) { if (completa) return; completa = true; mv.escopo.launch {
        try {
            val r = pedir(mv, "/api/zzz/sync")
            // histórico ainda curto ou incompleto: já aproveita e busca mais
            if (!r.sim("skipped") && !r.sim("busy") && (r.int("pullsPend") > 0 || r.int("pullsTotal") < 40)) try { pedir(mv, "/api/zzz/gacha-sync") } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            mv.avisar(when { r.sim("skipped") -> "Sincronizado agora há pouco."; r.sim("busy") -> "Já há uma sincronização em andamento."; else -> "HoYoLAB sincronizada" + (if (r.int("pullsAdded") > 0) ": +${r.int("pullsAdded")} ${plural(r.int("pullsAdded"), "puxada")}" else ".") })
        } catch (e: CancellationException) { throw e }
        catch (e: ErroServidor) { val agora = System.currentTimeMillis(); mv.mudarItens("zzz") { l -> zzzMudarCfg(l, agora) { it.com("syncErr" to recado(e), "syncErrAt" to agora) } }; mv.avisar(recado(e)) }
        catch (e: Exception) { mv.avisar(recado(e)) }
        finally { completa = false }
    } }
    fun lerNota(mv: Mv, pedida: Boolean) { if (completa || nota) return; nota = true; tentouNota = System.currentTimeMillis(); mv.escopo.launch {
        try { pedir(mv, "/api/zzz/note") } catch (e: CancellationException) { throw e } catch (e: Exception) { if (pedida) mv.avisar(recado(e)) } finally { nota = false }
    } }
    fun lerSinais(mv: Mv, pedida: Boolean) { if (completa || sinais) return; sinais = true; tentouSinais = System.currentTimeMillis(); mv.escopo.launch {
        try {
            val r = pedir(mv, "/api/zzz/gacha-sync"); val n = r.int("added")
            if (pedida) mv.avisar(if (r.sim("skipped")) "Histórico lido agora há pouco." else if (r.sim("busy")) "Já há uma leitura em andamento." else (if (n > 0) "+$n ${plural(n, "puxada")}." else "Nada novo.") + if (r.int("pend") > 0) " Toque de novo para buscar o resto." else "")
            else if (n > 0) mv.avisar("Histórico de sinais: +$n ${plural(n, "puxada nova", "puxadas novas")}")
        } catch (e: CancellationException) { throw e } catch (e: Exception) { if (pedida) mv.avisar(recado(e)) } finally { sinais = false }
    } }
    fun importar(mv: Mv, link: String, deuCerto: () -> Unit) { if (sinais) return; sinais = true; mv.escopo.launch {
        try { val r = pedir(mv, "/api/zzz/gacha", objeto("url" to link)); mv.avisar("${r.int("added")} ${plural(r.int("added"), "puxada nova importada", "puxadas novas importadas")}"); deuCerto() }
        catch (e: CancellationException) { throw e } catch (e: Exception) { mv.avisar(recado(e)) } finally { sinais = false }
    } }
    /** Com o hub à vista: bateria a cada 10 min, sinais a cada 15 min. */
    fun automatico(mv: Mv) {
        val cfg = ZzzConta(mv.sincronia.docs.value["zzz"]?.get("items").lista().orEmpty().filterIsInstance<JsonObject>()).cfg; val t = System.currentTimeMillis()
        if (zzzRelerNota(cfg, tentouNota, t)) lerNota(mv, false)
        if (zzzRelerSinais(cfg, tentouSinais, t)) lerSinais(mv, false)
    }
}

/** Cria as tarefas da rotina em Tarefas, com Desfazer. */
fun zzzEnviarFarm(mv: Mv, nome: String, dias: List<ZzzDia>) {
    if (dias.isEmpty()) { mv.avisar("Nada para farmar agora."); return }
    var novas = emptyList<JsonObject>()
    mv.mudarItens("tasks") { l -> novas = zzzTarefasDeFarm(nome, dias, l); l + novas }
    if (novas.isEmpty()) { mv.avisar("Essas tarefas já estão na sua lista."); return }
    val ids = novas.map { it.id }.toSet()
    mv.avisar("${novas.size} ${plural(novas.size, "tarefa criada", "tarefas criadas")}", "Desfazer") { mv.mudarItens("tasks") { l -> l.filter { it.id !in ids } } }
}
fun zzzNumero(n: Number): String = java.text.NumberFormat.getIntegerInstance(PT).format(n)
