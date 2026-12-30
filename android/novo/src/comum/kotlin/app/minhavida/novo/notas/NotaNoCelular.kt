package app.minhavida.novo.notas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.*
import app.minhavida.novo.agenda.*
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.pow

/** A nota no celular: tocar no texto já escreve, e com o teclado aberto a caixa vira a barra de formatar. */
@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun NotaNoCelular(t: TelaViva) {
    val c = oCaderno(); val viva = c.viva; val casca = t.casca; val id = t.txt("id"); val nova = t.txt("nova").isNotEmpty(); val f = rememberFolha(casca, id, nova, t.txt("g"), t.txt("md"), false); val ed = f.ed; val e = ed.e; val n = c.nota(id)
    val dono = LocalFocusManager.current; val vibra = vibrador(); val dens = LocalDensity.current; val calmo = LocalCalmo.current; val daqui = remember { viva.saiuDe?.takeIf { t.origem != null && it.origem === t.origem } }

    // apagada em outro aparelho com ela aberta: o que está escrito continua na tela até ele decidir
    val sumiu = n == null && !ed.apagada && (ed.existiu || !nova) && !c.carregando; var foi by remember { mutableStateOf(sumiu && !ed.existiu) }
    LaunchedEffect(sumiu) { if (sumiu && !foi) casca.aviso("Esta nota foi apagada em outro aparelho", "Manter", 9000, aoSair = { foi = true }) { ed.mantem(); casca.aviso("Ela voltou para os dois") } }
    if (foi && n == null) { t.UsaCaixa(null); NaoExisteMais("Esta nota"); return }

    val noTitulo by f.doTitulo.collectIsFocusedAsState(); val noTexto by f.doTexto.collectIsFocusedAsState(); val escreve = noTitulo || noTexto; val p = c.proposta(id); val pedindo = viva.pedidos[id] != null; var semRede by remember { mutableStateOf(false) }; LaunchedEffect(c.semRede) { if (!c.semRede) semRede = false }
    // fechou o teclado pelo gesto do Android: a barra de formatar sai junto
    val teclado = WindowInsets.ime.getBottom(dens) > 0; var tinha by remember { mutableStateOf(false) }; LaunchedEffect(teclado) { if (tinha && !teclado && escreve) dono.clearFocus(); tinha = teclado }
    val menu = rememberMenuzinho(); val foto = pegaFoto(casca, viva) { b -> viva.mv.escopo.launch { f.poeFoto(b) } }; RespostaDoPedido(t.escrito, casca, f) { semRede = true }
    val apagar = { dono.clearFocus(); ed.guarda(); ed.apagada = true; casca.voltar(); viva.mv.escopo.launch { delay(180); casca.apagaNota(viva, id, vibra) }; Unit }

    val modo = when { p != null -> modoDaProposta(p, { f.recusa(p) }) { f.aceita(p) }; pedindo -> modoPedindo { viva.desiste(id) }; escreve -> modoDeFormatar(f, foto) { dono.clearFocus() }; else -> null }
    val linha = if (semRede && c.semRede) LinhaCaixa("Sem conexão. Ela lê quando voltar", "Tentar") { viva.mv.sincronizarLogo(0); vibra(Vibra.LEVE) } else null
    val opcoes = BotaoCaixa(Icone.dotsThree, "Opções da nota") { val r = t.lugarDoCampo(); val d = dens.density; menu.abre(if (r == null) null else Rect(r.right, r.center.y - 28 * d, r.right + 60 * d, r.center.y + 28 * d)) }
    t.UsaCaixa(Caixa("Pedir algo sobre a nota", { x -> dono.clearFocus(); f.pede(x) { semRede = true } }, modo = modo, linha = linha, botoes = if (n == null) emptyList() else listOf(opcoes)))
    t.AoVoltar(escreve || p != null) { if (escreve) dono.clearFocus() else if (p != null) f.recusa(p, true); true }
    if (n != null) menu.Itens(opcoesDaNota(casca, viva, n, vibra, true, apagar), "Opções da nota", cima = true)

    // chegou: nota nova já escreve; a busca acende o trecho; o conflito vem à vista
    LaunchedEffect(t.assentada) {
        if (!t.assentada || !viva.umaVez(t)) return@LaunchedEffect; val q = t.txt("q")
        if (nova) { if (t.txt("md").isEmpty()) runCatching { f.noTitulo.requestFocus() } else if (!t.txt("md").startsWith("![")) f.foca(true) } else if (q.isNotEmpty()) f.acha(q)
        else ed.conflitos().firstOrNull()?.let { k -> delay(200); val i = e.corpo.linhas.indexOfFirst { it.cru == k.a + "\n" + k.b }; if (i >= 0) f.mostraLinha(i) }
    }

    f.folgaDeCima = with(dens) { (topoDaTela() + 62.dp).toPx() }; f.folgaDeBaixo = with(dens) { (rodape() + 90.dp).toPx() }
    // quem leva a tela até o cursor é f.mostra, que sabe da caixa; o campo, sozinho, o deixaria atrás dela
    val parado = remember { object : BringIntoViewSpec { override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f } }
    CompositionLocalProvider(LocalBringIntoViewSpec provides parado) {
        Box(Modifier.fillMaxSize().imePadding().onSizeChanged { f.janela = it.height }.verticalScroll(f.rola)) {
            Column(Modifier.fillMaxWidth().heightIn(min = t.altura).noVazio { if (viva.proposta(id) == null) f.foca(true) }.onPlaced { f.pagina = it }.padding(start = 24.dp, end = 24.dp, top = topoDaTela(), bottom = rodape() + 124.dp)) {
                PapelAberto(f, c, Modifier.fillMaxWidth(), if (daqui == null || calmo) Modifier else Modifier.tituloQueAnda(t, daqui))
            }
        }
    }
}

/** O título anda da linha tocada até o alto e cresce, junto com a mola da tela; na volta, faz o mesmo caminho. */
@Composable private fun Modifier.tituloQueAnda(t: TelaViva, de: SaiuDe): Modifier {
    val eu = remember { arrayOfNulls<LayoutCoordinates>(2) }; val pagina = topoDaTela()
    return onPlaced { eu[0] = it }.graphicsLayer {
        val x = t.abre.value.coerceIn(0f, 1f); if (x >= .9995f) return@graphicsLayer
        val o = de.origem.visto ?: return@graphicsLayer; val l = de.titulo?.takeIf { it.isAttached }?.let { val p = it.positionInWindow(); Rect(p.x, p.y, p.x + it.size.width, p.y + it.size.height) } ?: return@graphicsLayer
        val q = 1 - (1 - x).pow(1.6f); val k = de.corpo / Letra.al.fontSize.value; val s = entre(k, 1f, q); transformOrigin = TransformOrigin(0f, 0f); scaleX = s; scaleY = s
        // no fim, o texto começa em 24 + 52, com o meio da primeira linha a 21,5 do alto da tela
        translationX = entre(l.left - o.left - 24.dp.toPx() - 52.dp.toPx() * k, 0f, q); translationY = entre(l.center.y - o.top - pagina.toPx() - 21.5.dp.toPx() * k, 0f, q)
    }
}

/** A caixa com o teclado aberto: os botões de formatar. */
private fun modoDeFormatar(f: Folha, foto: () -> Unit, pronto: () -> Unit) = ModoCaixa("formatar", 56.dp) {
    val e = f.e; val menu = rememberMenuzinho(); val t = if (f.focado) e.tipo else null
    Row(Modifier.fillMaxSize().padding(horizontal = 5.dp).semantics { paneTitle = "Formatar" }, verticalAlignment = Alignment.CenterVertically) {
        BotaoDeFormatar(Icone.arrowCounterClockwise, "Desfazer", null, e.podeVoltar) { f.desfaz() }; BotaoDeFormatar(Icone.textH, "Título", t == Tipo.H) { f.formata(Tipo.H) }; BotaoDeFormatar(Icone.listBullets, "Lista", t == Tipo.LI) { f.formata(Tipo.LI) }; BotaoDeFormatar(Icone.checkSquare, "Caixa de marcar", t == Tipo.CX) { f.formata(Tipo.CX) }
        BotaoDeFormatar(Icone.textB, "Negrito", f.focado && e.emNegrito) { f.negrito() }; BotaoDeFormatar(Icone.plus, "Link, foto e mais", modifier = Modifier.prende(menu)) { menu.abre() }; BotaoDeFormatar(Icone.check, "Pronto") { pronto() }
    }
    val recuo = if (t !in COM_RECUO) emptyList() else listOfNotNull(if (e.nivel < 2) Op(Icone.arrowElbowDownRight, "Pôr dentro do item de cima") { f.recua(1) } else null, if (e.nivel > 0) Op(Icone.arrowLeft, "Trazer de volta") { f.recua(-1) } else null) + null
    val refaz = if (e.podeIr) listOf(null, Op(Icone.arrowClockwise, "Refazer") { f.refaz() }) else emptyList()
    menu.Itens(recuo + listOf(Op(Icone.listNumbers, "Lista numerada", t == Tipo.OL) { f.formata(Tipo.OL) }, Op(Icone.quotes, "Citação", t == Tipo.CIT) { f.formata(Tipo.CIT) }, Op(Icone.link, "Link") { f.link() }, Op(Icone.image, "Foto") { foto() }) + refaz, "Mais formatos", cima = true)
}
/** on nulo: não é de ligar e desligar. Tocar nele não tira o foco do texto. */
@Composable private fun RowScope.BotaoDeFormatar(i: Ph, nome: String, on: Boolean? = null, ligado: Boolean = true, modifier: Modifier = Modifier, aoTocar: () -> Unit) {
    val v by animateFloatAsState(if (on == true) 1f else 0f, some(), label = "ligado"); val bu = Cor.bu
    Box(modifier.weight(1f).fillMaxHeight().toque(nome, .94f, ligado, aoTocar = aoTocar).semantics { if (on != null) toggleableState = if (on) ToggleableState.On else ToggleableState.Off }.drawBehind { if (v > 0f) drawCircle(bu, 20.dp.toPx(), alpha = v) }, Alignment.Center) { Ic(i, 22.dp, if (on == true) Cor.tx else Cor.t2, Modifier.graphicsLayer { alpha = if (ligado) 1f else .35f }) }
}
