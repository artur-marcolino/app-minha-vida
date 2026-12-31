package app.minhavida.novo.pc

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.dados.Conversas
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.apagarConversa
import app.minhavida.novo.chat.copiarConversa
import app.minhavida.nucleo.Conversa
import app.minhavida.nucleo.EstadoDaConversa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Uma linha do menu que leva a uma área. Agentes não é uma área do app, mas mora aqui (ordem 40). */
internal class NoMenu(val icone: Ph, val nome: String, val tela: String, val ordem: Int, val construida: Boolean, val area: String)
internal fun MesaPc.noMenu(): List<NoMenu> = (areas().map { NoMenu(it.icone!!, it.nome, it.inicio, it.ordem, it.construida, it.id) } + (if (raiz.existe("chat/agentes")) listOf(NoMenu(Icone.usersThree, "Agentes", "chat/agentes", 40, true, "agentes")) else emptyList())).sortedBy { it.ordem }
/** O que a coluna da direita pode mostrar. */
internal fun MesaPc.paineis(): List<ItemDeMenu> = listOf(ItemDeMenu(Icone.usersThree, "Agentes") { telaNoPainel("chat/agentes") }, ItemDeMenu(Icone.gauge, "Planos e uso") { telaNoPainel("chat/planos") }) + areas().filter { it.construida && it.id != "controle" }.map { a -> ItemDeMenu(a.icone, a.nome) { telaNoPainel(a.inicio) } }
/** Em que linha do menu esta tela acende. */
private fun Coluna.linha() = if (tela.id == "chat/agentes" || tela.id == "chat/agente") "agentes" else if (area == "chat") tela.id else area

/** Os itens do botão direito numa conversa. cab: aberto pelo título dela, que já está na tela. */
internal fun MesaPc.menuDaConversa(cs: Conversas, ctx: android.content.Context, id: String, casca: Casca, cab: Boolean = false): List<ItemDeMenu> = (if (cab) emptyList() else listOf(ItemDeMenu(Icone.chatCircle, "Abrir") { abreConversa(id) }, ItemDeMenu(Icone.columns, "Abrir ao lado", "Alt+clique") { aoLado("chat/conversa", mapOf("id" to id)) })) + listOf(
    ItemDeMenu(Icone.pencilSimple, "Renomear") { renomeando = id; if (cab) renomeandoEm = "titulo" else renomeandoEm = "menu" }, ItemDeMenu(Icone.folder, "Arquivos") { arquivosDaConversa(this, cs, id) }, ItemDeMenu(Icone.copy, "Copiar a conversa") { copiarConversa(cs, ctx, id, raiz) },
    ItemDeMenu(null, "", separa = true) { }, ItemDeMenu(Icone.trash, "Apagar", perigo = true) { apagarConversa(casca, cs, id) })

@Composable internal fun MenuPc(m: MesaPc) {
    val ctx = LocalContext.current; val mv = LocalMv.current; val cs = Conversas.de(ctx); val vida = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(cs) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { launch { cs.vigiarLista() }; cs.agentes.vigiar() } }
    val pedem = cs.agentes.lista.orEmpty().count { it.pedidoAberto(cs.agentes.respondidos) != null }; SideEffect { m.raiz.pendentes = pedem; m.ultimaConversa = cs.lista?.firstOrNull()?.id }
    LaunchedEffect(m) { m.sincroniza = { mv.sincronizarLogo(0); mv.escopo.launch { mv.google.atualizar(true) }; m.raiz.aviso("Sincronizando", ms = 1800) }; m.paineisNoNavegador = { m.abrePaineis(ctx, mv.escopo) } }
    val rec = m.recolhido; val salta = m.porTecla || m.calmo; val cheio = m.menuCheio.dp
    val larg = animateFloatAsState(m.menuW, if (salta) snap() else muda(Tempo.T3), label = "menu"); val some = animateFloatAsState(if (rec) 1f else 0f, if (salta) snap() else muda(Tempo.T3), label = "nomes"); val composto by remember { derivedStateOf { some.value < 1f } }
    val linha = m.uso.linha(); val s = remember(some) { { some.value } }
    Box(Modifier.fillMaxHeight().layout { q, k -> val p = q.measure(k.copy(minWidth = cheio.roundToPx(), maxWidth = cheio.roundToPx())); layout(larg.value.dp.roundToPx(), p.height) { p.place(0, 0) } }.clipToBounds().semantics { isTraversalGroup = true; paneTitle = "Menu" }) {
        Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 12.dp, top = 4.dp, bottom = 16.dp)) {
            Box(Modifier.height(52.dp), Alignment.CenterStart) { BotaoPc(Icone.sidebarSimple, if (rec) "Abrir o menu" else "Recolher o menu", tecla = "Ctrl+B") { m.recolhe() } }
            if (cs.mesa.ligada) LinhaDoMenu(m, Icone.squaresFour, "Mesa", linha == "chat/mesa", s) { m.trocar("chat/mesa") }
            LinhaDoMenu(m, Icone.notePencil, "Nova conversa", linha == "chat/inicio", s) { if (m.comAlt) m.aoLado("chat/inicio", mapOf("nova" to "1")) else m.abreConversa(null, mapOf("nova" to "1")) }
            LinhaDoMenu(m, Icone.magnifyingGlass, "Buscar", false, s, fim = { S("Ctrl K", linhas = 1) }) { m.abrePaleta() }
            Spacer(Modifier.height(18.dp))
            for (a in remember(m) { m.noMenu() }) key(a.tela) { LinhaDoMenu(m, a.icone, a.nome, linha == a.area, s, fim = if (a.area == "agentes" && pedem > 0) ({ S(if (pedem == 1) "1 pede você" else "$pedem pedem você", cor = Cor.ac, estilo = Letra.sForte, linhas = 1) }) else if (!a.construida) ({ S("em construção", linhas = 1) }) else null, alerta = a.area == "agentes" && pedem > 0 && linha != "agentes",
                aoBotaoDireito = if (!a.construida) null else ({ m.abreMenu(listOf(ItemDeMenu(a.icone, "Abrir") { m.trocar(a.tela) }, ItemDeMenu(Icone.columns, "Abrir ao lado", "Alt+clique") { m.aoLado(a.tela) }, ItemDeMenu(Icone.sidebarSimple, "Abrir na coluna da direita") { m.telaNoPainel(a.tela) })) })) {
                if (!a.construida) m.raiz.aviso("${a.nome} ainda está em construção.") else if (m.comAlt) m.aoLado(a.tela) else m.trocar(a.tela) } }
            LinhaDoMenu(m, Icone.chartBar, "Painéis", false, s, fim = { Ic(Icone.arrowUpRight, 16.dp, Cor.t2) }) { m.paineisNoNavegador() }
            Spacer(Modifier.height(20.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) { val alto = maxHeight
                if (rec) { val o = rememberOrigem(); LinhaDoMenu(m, Icone.chatsCircle, "Conversas", false, s, Modifier.origem(o)) { m.abreMenu(cs.lista.orEmpty().take(14).map { x -> ItemDeMenu(if (x.precisa) Icone.warningCircle else Icone.chatCircle, x.titulo) { m.abreConversa(x.id) } } + ItemDeMenu(Icone.magnifyingGlass, "Ver todas") { m.abrePaleta(so = SoNaPaleta.CONVERSAS) }, (o.agora() ?: Rect(m.ponteiro, 0f)).let { it.copy(top = it.top - 8, bottom = it.top - 8, left = it.right.coerceAtMost(TRILHO * 1.1f), right = it.right) }) } }
                if (composto) Conversas(m, cs, alto, cheio - 28.dp, Modifier.graphicsLayer { alpha = 1 - s() })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CompositionLocalProvider(LocalTinta provides if (linha == "chat/ajustes") Cor.tx else Cor.t2) { LinhaDoMenu(m, Icone.gearSix, "Ajustes", linha == "chat/ajustes", s, Modifier.weight(1f)) { m.trocar("chat/ajustes") } }
                if (composto) CompositionLocalProvider(LocalTinta provides Cor.t2) { Row(Modifier.graphicsLayer { alpha = 1 - s() }.height(44.dp).toquePc("ZZZ, abre no navegador", ligado = !rec) { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(mv.http.url("/#zzz")))) }.onFailure { m.raiz.aviso("Não consegui abrir o navegador.") } }.padding(horizontal = 14.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { T("ZZZ"); Ic(Icone.arrowUpRight, 16.dp) } }
            }
        }
    }
}

/** 44 de altura. Recolhido, o ícone não sai do lugar: o nome some e o fundo encolhe até a bolinha. */
@Composable private fun LinhaDoMenu(m: MesaPc, icone: Ph, nome: String, on: Boolean, some: () -> Float, modifier: Modifier = Modifier, fim: (@Composable () -> Unit)? = null, alerta: Boolean = false, aoBotaoDireito: (() -> Unit)? = null, aoTocar: () -> Unit) {
    val inter = remember { MutableInteractionSource() }; val rec = m.recolhido
    Row(modifier.fillMaxWidth().height(44.dp).fundoDoMenu(on, inter, 22.dp, some).then(DicaElemento(nome, "", doMenu = true)).clickable(inter, null, role = Role.Button) { aoTocar() }.semantics { contentDescription = nome; selected = on }.then(if (aoBotaoDireito != null) Modifier.aoBotaoDireito(aoBotaoDireito) else Modifier).padding(start = 11.dp, end = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box { Ic(icone, 22.dp); if (alerta) { val a by animateFloatAsState(if (rec) 1f else 0f, muda(), label = "alerta"); val ac = Cor.ac; val bg = Cor.bg; Spacer(Modifier.matchParentSize().drawBehind { if (a > 0f) { val c = Offset(size.width - 1.dp.toPx(), 2.dp.toPx()); drawCircle(bg, 8.dp.toPx() * a, c); drawCircle(ac, 5.dp.toPx() * a, c) } }) } }
        Row(Modifier.weight(1f).graphicsLayer { alpha = 1 - some() }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(nome, Modifier.weight(1f), if (on) Letra.forte else Letra.texto, linhas = 1); fim?.invoke() }
    }
}
@Composable private fun Modifier.fundoDoMenu(on: Boolean, inter: InteractionSource, canto: Dp, some: () -> Float): Modifier { val passa by inter.collectIsHoveredAsState(); val a by animateFloatAsState(if (on) 1f else if (passa) .55f else 0f, some(Tempo.T1), label = "fundo"); val bu = Cor.bu
    return drawBehind { if (a > 0f) drawRoundRect(bu, size = Size(entre(size.width, 44.dp.toPx(), some()), size.height), cornerRadius = CornerRadius(canto.toPx()), alpha = a) } }

/** As últimas 40, com quem trabalha e quem espera por ele. O retrato fica no pé quando sobram ao menos quatro à vista; na janela baixa, cede o lugar. */
@Composable private fun Conversas(m: MesaPc, cs: Conversas, alto: Dp, retrato: Dp, modifier: Modifier) { val l = cs.lista.orEmpty().take(40)
    val altoDoRetrato = retrato * .875f + 22.dp; val lista = 40.dp * l.size; val livre = alto - 36.dp - 40.dp; val cabe = livre - altoDoRetrato >= minOf(160.dp, lista)
    Column(modifier.fillMaxSize()) {
        Box(Modifier.height(36.dp).padding(horizontal = 12.dp), Alignment.CenterStart) { S("Conversas", estilo = Letra.sForte) }
        LazyColumn(Modifier.heightIn(max = 40.dp * ((if (cabe) livre - altoDoRetrato else livre) / 40.dp).toInt().coerceAtLeast(0))) { items(l, { it.id }) { x -> LinhaDaConversa(m, cs, x, m.uso.idDaConversa == x.id, animado()) } }
        if (cs.lista != null) { val inter = remember { MutableInteractionSource() }; Box(Modifier.fillMaxWidth().height(40.dp).fundoDoMenu(false, inter, 20.dp) { 0f }.clickable(inter, null) { m.abrePaleta(so = SoNaPaleta.CONVERSAS) }.padding(horizontal = 12.dp), Alignment.CenterStart) { T(if (l.isEmpty()) "Nenhuma conversa ainda" else "Ver todas", cor = Cor.t2, linhas = 1) } }
        Spacer(Modifier.weight(1f)); if (cabe) Retrato(retrato, Modifier.offset(x = (-2).dp))
    }
}
@Composable private fun LinhaDaConversa(m: MesaPc, cs: Conversas, x: Conversa, on: Boolean, modifier: Modifier) { val ctx = LocalContext.current; val inter = remember { MutableInteractionSource() }
    if (m.renomeando == x.id && m.renomeandoEm == "menu") { Box(modifier.fillMaxWidth().height(40.dp).padding(horizontal = 4.dp), Alignment.Center) { NomeDaConversa(m, cs, x.id, x.titulo) }; return }
    val leva = m.levando?.id == x.id
    Row(modifier.fillMaxWidth().height(40.dp).graphicsLayer { alpha = if (leva) .4f else 1f }.fundoDoMenu(on, inter, 20.dp) { 0f }.clickable(inter, null, role = Role.Button) { if (m.comAlt) m.aoLado("chat/conversa", mapOf("id" to x.id)) else m.abreConversa(x.id) }.semantics { selected = on }
        .aoBotaoDireito { m.abreMenu(m.menuDaConversa(cs, ctx, x.id, if (on) m.uso.casca else m.raiz)) }.levaParaOLado(m, x).padding(start = 12.dp, end = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        T(x.titulo, Modifier.weight(1f), if (on) Letra.forte else Letra.texto, linhas = 1); if (!on) MarcaDeQuem(x)
    }
}
/** Ameixa: alguém trabalha ali. Rosa: algo espera por ele. */
@Composable internal fun MarcaDeQuem(x: Conversa) { if (!x.ativa) return; Spacer(Modifier.size(8.dp).background(if (x.estado == EstadoDaConversa.PRECISA) Cor.ac else Cor.pl, Forma.pilula).semantics { contentDescription = x.frase }) }
@Composable internal fun MarcaDaColuna(c: Coluna) { val id = c.idDaConversa; if (id.isNotEmpty()) Conversas.de(LocalContext.current).lista?.find { it.id == id }?.let { MarcaDeQuem(it) } }
@Composable internal fun nomeDaColuna(m: MesaPc, c: Coluna): String { val id = c.idDaConversa; if (id.isEmpty()) return m.nomeDe(c.tela.id); val cs = Conversas.de(LocalContext.current); return cs.lista?.find { it.id == id }?.titulo ?: cs.aberta(id).titulo }

/** O nome vira campo no próprio lugar. Enter guarda, Esc desiste, sair do campo guarda. */
@Composable internal fun NomeDaConversa(m: MesaPc, cs: Conversas, id: String, titulo: String, modifier: Modifier = Modifier) {
    val campo = rememberTextFieldState(titulo); val foco = remember { FocusRequester() }; var teve by remember { mutableStateOf(false) }
    fun fim(guarda: Boolean) { if (m.renomeando != id) return; m.renomeando = null; val v = campo.text.toString().trim().take(120); if (guarda && v.isNotEmpty() && v != titulo) cs.mv.escopo.launch { try { cs.renomear(id, v) } catch (e: CancellationException) { throw e } catch (e: Exception) { m.raiz.aviso(e.message ?: "Não consegui mudar o nome.") } } }
    LaunchedEffect(Unit) { foco.requestFocus(); campo.edit { selectAll() } }
    androidx.compose.foundation.text.BasicTextField(campo, modifier.fillMaxWidth().focusRequester(foco).onFocusChanged { if (it.isFocused) teve = true else if (teve) fim(true) }.semantics { contentDescription = "Nome da conversa" }
        .onPreviewKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Enter, Key.NumPadEnter -> { fim(true); m.devolveFoco(); true }; Key.Escape -> { fim(false); m.devolveFoco(); true }; else -> false } }
        .background(Cor.sf, androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).border(2.dp, Cor.tx, androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
        textStyle = Letra.texto.copy(color = Cor.tx), cursorBrush = androidx.compose.ui.graphics.SolidColor(Cor.ac), lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Done))
}

/** Segura e leva: depois de 8 dp vira etiqueta, e a metade da coluna embaixo do mouse acende. Soltar fora cancela. */
private fun Modifier.levaParaOLado(m: MesaPc, x: Conversa) = pointerInput(m, x.id) { awaitEachGesture {
    val d = awaitFirstDown(requireUnconsumed = false); if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture; val ini = m.ponteiro; var l: Levando? = null
    try { while (true) { val e = awaitPointerEvent(); val c = e.changes.find { it.id == d.id } ?: break
        if (!c.pressed) { l?.let { v -> c.consume(); val a = v.alvo; if (a != null) m.aoLado("chat/conversa", mapOf("id" to v.id), m.colunas.indexOf(a) + if (v.direita) 1 else 0) }; break }
        val v = l ?: if ((m.ponteiro - ini).getDistance() < 8.dp.toPx()) null else Levando(x.id, x.titulo).also { l = it; m.levando = it; m.dicaSai() }
        if (v != null) { c.consume(); v.em = m.ponteiro; val px = m.ponteiro.x / density; val a = m.vistas.find { px >= it.x && px < it.x + it.w }; v.alvo = a; if (a != null) v.direita = px > a.x + a.w / 2 }
    } } finally { m.levando = null }
} }
