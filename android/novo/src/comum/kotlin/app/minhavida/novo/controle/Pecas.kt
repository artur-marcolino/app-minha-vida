package app.minhavida.novo.controle

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.selection.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.novo.chat.AbreEFecha
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.obj
import kotlinx.serialization.json.*
import kotlin.math.max
import kotlin.math.roundToInt

/* As peças do Controle nas duas versões: a linha de um ajuste, o detalhe com o caminho da mudança, o histórico. Cada linha lê só o ajuste dela. */

/** Está na composição do computador. Dentro de uma coluna da direita ou de uma janela aberta por ela, também. */
internal val LocalPc = staticCompositionLocalOf { false }
/** Na coluna da direita, que já mostra o título. */
internal val LocalNoLado = staticCompositionLocalOf { false }

/** Janela no computador (na coluna da direita se lado), folha no celular. */
internal fun Casca.janela(nome: String, larg: Dp = 520.dp, lado: Boolean = false, aoFechar: () -> Unit = {}, conteudo: @Composable ColumnScope.(FolhaViva) -> Unit): FolhaViva { val noPc = mesa != null; val aoLado = lado && this.noPc; if (!noPc) avisoAtual?.let { sairAviso(it) } // no celular o aviso ficaria por cima dos botões do pé da folha
    val dentro: @Composable ColumnScope.(FolhaViva) -> Unit = { f -> CompositionLocalProvider(LocalPc provides noPc, LocalNoLado provides aoLado, LocalCasca provides this@janela) { conteudo(f) } }
    return if (aoLado) painel(nome, 432.dp, aoFechar, dentro) else folha(nome, larguraPc = larg, aoFechar = aoFechar, conteudo = dentro) }
/** Vai a um assunto do Controle: no computador troca o miolo, no celular abre a tela. */
internal fun Casca.assunto(k: String, vararg p: Pair<String, Any?>) { if (noPc && topo.id.startsWith("controle/")) topo.virar("controle/$k", *p) else ir("controle/$k", *p) }
internal fun Casca.pedeARami(texto: String) = trocar("chat/inicio", "pede" to texto)
internal fun Casca.abrirAjuste(k: EstadoDoControle, id: String) { val a = k.aj(id) ?: return; if (noPc) k.aoLado = id; janela(a.nome, lado = true, aoFechar = { if (k.aoLado == id) k.aoLado = "" }) { Detalhe(k, id) } }

/* ---------- o valor que rola ---------- */
private class Troca(var agora: String) { var velho = ""; var dir = 1; var vez = 0 }
/** O velho sobe 10 e sai em 140 ms; o novo entra de 12 abaixo em 220, com 40 de atraso. Diminuindo (dir -1), inverte. Vindo do teclado, troca direto. */
@Composable internal fun Rola(texto: String, modifier: Modifier = Modifier, estilo: TextStyle = Letra.texto, cor: Color = Color.Unspecified, dir: Int = 1, fim: Boolean = false, linhas: Int = 1) {
    val salta = LocalCalmo.current || LocalCasca.current.mesa?.porTecla == true; val t = remember { Troca(texto) }
    if (t.agora != texto) { t.velho = if (salta) "" else t.agora; t.agora = texto; t.dir = dir; t.vez++ }
    val a = remember(t.vez) { Animatable(if (t.velho.isEmpty()) 260f else 0f) }; var velho by remember(t.vez) { mutableStateOf(t.velho) }; val anda = velho.isNotEmpty(); val d = t.dir
    if (anda) LaunchedEffect(a) { a.animateTo(260f, tween(260, easing = LinearEasing)); velho = "" }
    Layout({ T(texto, if (anda) Modifier.graphicsLayer { val x = Curva.sai.transform(((a.value - 40) / 220).coerceIn(0f, 1f)); alpha = x; translationY = (1 - x) * 12 * density * d } else Modifier, estilo, cor, linhas)
        if (anda) T(velho, Modifier.clearAndSetSemantics { }.graphicsLayer { val x = Curva.sai.transform((a.value / 140).coerceIn(0f, 1f)); alpha = 1 - x; translationY = -10 * x * density * d }, estilo, cor, linhas) }, modifier) { ms, k ->
        val p = ms.map { it.measure(k.copy(minWidth = 0, minHeight = 0)) }; val w = max(k.minWidth, p[0].width); layout(w, max(k.minHeight, p[0].height)) { p.forEach { it.place(if (fim) w - it.width else 0, 0) } } }
}

/* ---------- controles ---------- */
@Composable internal fun Contador(k: EstadoDoControle, a: Ajuste, grande: Boolean = false, fundo: Color = Cor.bu) { val c = LocalCasca.current; val v = vibrador(); val alto = if (grande) 72.dp else if (LocalPc.current) 44.dp else 48.dp; val larg = if (grande) 64.dp else alto
    @Composable fun lado(i: Ph, nome: String, d: Int, pode: Boolean) = Box(Modifier.toque("$nome: ${a.nome}", .88f, pode && a.muda) { v(Vibra.LEVE); k.somar(c, a.id, d) }.size(larg, alto).graphicsLayer { alpha = if (pode && a.muda) 1f else .35f }, Alignment.Center) { Ic(i, if (grande) 22.dp else 16.dp) }
    Row(Modifier.background(fundo, Forma.pilula).semantics { stateDescription = a.texto }, verticalAlignment = Alignment.CenterVertically) {
        lado(Icone.minus, "Menos", -1, a.numero > a.min)
        Box(Modifier.widthIn(min = if (grande) 104.dp else 34.dp), Alignment.Center) { Rola(curto(a.numero) + if (a.unidade.firstOrNull() == "%") "%" else "", estilo = if (grande) Letra.numero.copy(fontSize = 48.sp, lineHeight = 60.sp) else Letra.forte.coluna(), dir = k.lado[a.id] ?: 1) }
        lado(Icone.plus, "Mais", 1, a.numero < a.max)
    }
}
/** A bolinha de uma escolha: o anel enche para dentro em 220 ms. */
@Composable internal fun Bolinha(on: Boolean) { val x by animateFloatAsState(if (on) 1f else 0f, muda(), label = "bolinha"); val t2 = Cor.t2; val tx = Cor.tx; Spacer(Modifier.size(24.dp).drawBehind { val e = entre(1.75f, 7.5f, x).dp.toPx(); drawCircle(lerp(t2, tx, x), size.minDimension / 2 - e / 2, style = Stroke(e)) }) }
@Composable internal fun LinhaDeOpcao(nome: String, nota: String, on: Boolean, ligado: Boolean = true, aoTocar: () -> Unit) = Row(Modifier.fillMaxWidth().then(if (ligado) Modifier.escolha(on, aoTocar = aoTocar) else Modifier).heightIn(min = 60.dp).padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Bolinha(on); Column(Modifier.weight(1f)) { T(nome); if (nota.isNotEmpty()) S(nota) } }
/** Uma linha com fundo neutro e interruptor. */
@Composable internal fun Faixa(titulo: String, ligado: Boolean, apoio: String = "", modifier: Modifier = Modifier, forte: Boolean = true, pode: Boolean = true, nome: String = titulo, aoMudar: (Boolean) -> Unit) = Row(modifier.fillMaxWidth().background(Cor.bu, Forma.cartao).heightIn(min = 64.dp).padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Rola(titulo, estilo = if (forte) Letra.forte else Letra.texto); if (apoio.isNotEmpty()) S(apoio) }; if (pode) Interruptor(ligado, nome, aoMudar = aoMudar) else Ic(Icone.lockSimple, 20.dp, Cor.t2) }
/** Abas do computador: cada uma do tamanho da maior, 44 de altura. */
@Composable internal fun AbasDoControle(l: List<String>, i: Int, modifier: Modifier = Modifier, fundo: Color = Cor.bu, cheia: Boolean = false, aoEscolher: (Int) -> Unit) { if (!LocalPc.current) return Abas(l, i, modifier, aoEscolher); val tx = Cor.tx; val x by animateFloatAsState(i.toFloat(), if (LocalCasca.current.mesa?.porTecla == true) snap() else muda(), label = "aba")
    Row(modifier.then(if (cheia) Modifier.fillMaxWidth() else Modifier.width(IntrinsicSize.Max)).height(44.dp).selectableGroup().clip(Forma.pilula).drawBehind { drawRect(fundo); val w = size.width / l.size; if (i >= 0) drawRoundRect(tx, Offset(w * x, 0f), Size(w, size.height), CornerRadius(size.height / 2)) }, verticalAlignment = Alignment.CenterVertically) {
        l.forEachIndexed { j, t -> val on = j == i; val c by animateColorAsState(if (on) Cor.sf else Cor.tx, some(), label = "cor"); Box(Modifier.weight(1f).fillMaxHeight().selectable(on, interactionSource = null, indication = null, role = Role.Tab) { if (!on) aoEscolher(j) }.padding(horizontal = if (cheia) 4.dp else 14.dp), Alignment.Center) { T(t, Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics { }, Letra.botao, linhas = 1); T(t, estilo = if (on) Letra.botao else Letra.texto, cor = c, linhas = 1) } } } }
/** Uma linha para escrever. solto: branca, com sombra, como a caixa do chat. */
@Composable internal fun CampoLivre(estado: TextFieldState, dica: String, modifier: Modifier = Modifier, alto: Dp = if (LocalPc.current) 44.dp else 48.dp, solto: Boolean = false, foco: androidx.compose.ui.focus.FocusRequester? = null, fim: (@Composable () -> Unit)? = null, aoTerminar: (() -> Unit)? = null) { val tx = Cor.tx; val f = androidx.compose.foundation.shape.RoundedCornerShape(alto / 2)
    androidx.compose.foundation.text.BasicTextField(estado, modifier.fillMaxWidth().then(if (foco != null) Modifier.focusRequester(foco) else Modifier).semantics { contentDescription = dica }, textStyle = Letra.texto.copy(color = tx), cursorBrush = SolidColor(Cor.ac), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done), onKeyboardAction = { aoTerminar?.invoke() }, lineLimits = TextFieldLineLimits.SingleLine,
        decorator = { dentro -> Row((if (solto) Modifier.solta(f) else Modifier.background(Cor.bu, f)).height(alto).padding(start = if (solto) 24.dp else 18.dp, end = if (fim == null) 18.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f), Alignment.CenterStart) { if (estado.text.isEmpty()) T(dica, cor = Cor.t2, linhas = 1); dentro() }; fim?.invoke() } }) }
/** Escrever e juntar a uma lista. */
@Composable internal fun Juntar(dica: String, modifier: Modifier = Modifier, icone: Ph = Icone.plus, foco: Boolean = false, aoJuntar: (String) -> Boolean) { val campo = rememberTextFieldState(); val f = remember { androidx.compose.ui.focus.FocusRequester() }; if (foco) LaunchedEffect(Unit) { withFrameNanos { }; runCatching { f.requestFocus() } }
    fun vai() { val x = campo.text.toString().trim(); if (x.isNotEmpty() && aoJuntar(x)) campo.clearText() }
    val pc = LocalPc.current; CampoLivre(campo, dica, modifier, foco = f, fim = { if (pc) BotaoPc(icone, "Adicionar", tamanho = 20.dp) { vai() } else BotaoIcone(icone, "Adicionar", tamanho = 20.dp) { vai() } }) { vai() } }

/** O que a linha tem no fim: interruptor, contador, abas ou o valor com a seta. */
@Composable internal fun Fim(k: EstadoDoControle, a: Ajuste, seg: Boolean = false, passo: Boolean = false, on: Boolean = false) { val c = LocalCasca.current; val pc = LocalPc.current
    when {
        !a.muda && a.tipo != "lista" -> { Rola(a.naLinha, estilo = Letra.texto, cor = Cor.t2, fim = true); Ic(if (a.fixo.isEmpty()) Icone.caretRight else Icone.lockSimple, 16.dp, Cor.t2) }
        a.tipo == "lig" -> Interruptor(a.ligado, a.nome) { k.mudar(c, a.id, JsonPrimitive(it)) }
        a.tipo == "num" && (a.max <= 20 || passo) -> Contador(k, a, fundo = if (on) Cor.sf else Cor.bu)
        a.tipo == "op" && seg && a.opcoes.size <= 4 -> AbasDoControle(a.opcoes.map { it.nome }, a.opcoes.indexOfFirst { it.v == a.valor }.coerceAtLeast(0), fundo = if (on) Cor.sf else Cor.bu) { k.mudar(c, a.id, a.opcoes[it].v) }
        else -> { Rola(a.naLinha, Modifier.widthIn(max = if (pc) 260.dp else 176.dp), dir = k.lado[a.id] ?: 1, fim = true); Ic(if (pc && a.tipo == "op") Icone.caretDown else Icone.caretRight, 16.dp, Cor.t2) }
    }
}
/** O fundo que acende ao tocar (celular) ou ao passar o mouse, 14 para fora dos lados. on: marcada. */
@Composable internal fun Modifier.linha(on: Boolean = false, canto: Dp = 22.dp, aoTocar: (() -> Unit)?): Modifier { val bu = Cor.bu
    val m = if (on) drawBehind { val f = 14.dp.toPx(); drawRoundRect(bu, Offset(-f, 0f), Size(size.width + 2 * f, size.height), CornerRadius(canto.toPx())) } else this; return if (aoTocar == null) m else if (LocalPc.current) m.toquePc(canto = canto, fora = 14.dp, escala = .995f, aoTocar = aoTocar) else m.toqueLinha(fora = 14.dp, canto = canto, aoTocar = aoTocar) }
/** O apoio de um ajuste. Esperando valer, começa com a ampulheta. */
@Composable internal fun Apoio(a: Ajuste, texto: String? = null, dir: Int = 1) { val t = texto ?: apoioDo(a, LocalPc.current)
    Row(verticalAlignment = Alignment.CenterVertically) { if (texto == null && a.espera != null) Ic(Icone.hourglass, 15.dp, Cor.t2, Modifier.padding(end = 4.dp)); Rola(t, Modifier.weight(1f, false), Letra.s, Cor.t2, dir, linhas = 3) } }

/** A linha de um ajuste. O nome, o valor de agora e, embaixo, o padrão e quando vale. Tocar abre o detalhe. */
@Composable internal fun LinhaAj(k: EstadoDoControle, id: String, modifier: Modifier = Modifier, nome: String? = null, apoio: String? = null, seg: Boolean = false, passo: Boolean = false, semVolta: Boolean = false) {
    val a = k.aj(id) ?: return; val c = LocalCasca.current; val pc = LocalPc.current; val on by remember(id) { derivedStateOf { k.aoLado == id } }; val ctx = LocalContext.current; val mesa = c.mesa
    val m = if (pc && mesa != null) modifier.aoBotaoDireito { mesa.abreMenu(menuDoAjuste(k, c, a, ctx)) } else modifier
    Row(m.fillMaxWidth().linha(on) { c.abrirAjuste(k, id) }.heightIn(min = 66.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T(nome ?: a.nome); Apoio(a, apoio, k.lado[id] ?: 1) }
        if (pc && !semVolta && !a.noPadrao && a.muda) BotaoPc(Icone.arrowUUpLeft, "Voltar para ${minuscula(a.padraoTexto)}", tamanho = 18.dp, cor = Cor.t2) { k.padrao(c, id) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Fim(k, a, seg, passo, on && pc) }
    }
}
private fun menuDoAjuste(k: EstadoDoControle, c: Casca, a: Ajuste, ctx: android.content.Context) = listOfNotNull(ItemDeMenu(Icone.slidersHorizontal, if (a.muda) "Mudar" else "Abrir") { c.abrirAjuste(k, a.id) }, if (a.muda && !a.noPadrao) ItemDeMenu(Icone.arrowUUpLeft, "Voltar para ${minuscula(a.padraoTexto)}") { k.padrao(c, a.id) } else null,
    ItemDeMenu(Icone.copy, "Copiar o nome técnico") { copiarTecnico(c, ctx, a.tecnico) }, ItemDeMenu(Icone.clockCounterClockwise, "Ver no histórico") { c.assunto("historico") })
internal fun copiarTecnico(c: Casca, ctx: android.content.Context, t: String) { app.minhavida.novo.chat.copiar(ctx, t); c.aviso("Copiado: $t", ms = 2200) }
/** Uma linha que não é ajuste. */
@Composable internal fun Linha(nome: String, apoio: String = "", modifier: Modifier = Modifier, alto: Dp = 66.dp, on: Boolean = false, corDoApoio: Color = Cor.t2, fim: (@Composable RowScope.() -> Unit)? = { Ic(Icone.caretRight, 16.dp, Cor.t2) }, aoTocar: (() -> Unit)? = null) =
    Row(modifier.fillMaxWidth().linha(on, aoTocar = aoTocar).heightIn(min = alto).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(nome); if (apoio.isNotEmpty()) Rola(apoio, estilo = Letra.s, cor = corDoApoio, linhas = 3) }; fim?.let { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { it(this@Row) } } }
/** Botão curto no fim de uma linha. */
@Composable internal fun Acao(texto: String, tom: Tom = Tom.NEUTRO, ligado: Boolean = true, modifier: Modifier = Modifier, icone: Ph? = null, aoTocar: () -> Unit) { if (!LocalPc.current) return Botao(texto, aoTocar, modifier, tom, icone, ligado, 48.dp)
    val (fundo, tinta) = when (tom) { Tom.PRINCIPAL -> Cor.ac to Cor.on; Tom.TEXTO -> Color.Transparent to Cor.tx; else -> Cor.bu to Cor.tx }
    CompositionLocalProvider(LocalTinta provides tinta) { Row(modifier.toque(ligado = ligado, aoTocar = aoTocar).graphicsLayer { alpha = if (ligado) 1f else .45f }.background(fundo, Forma.pilula).height(44.dp).padding(horizontal = if (tom == Tom.TEXTO) 14.dp else 18.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { if (icone != null) Ic(icone, 18.dp); T(texto, estilo = Letra.botao, linhas = 1) } } }
/** Botão só de texto no fim da linha: a letra encosta na margem, e a folga dele passa para fora. */
private fun Modifier.naMargem() = layout { m, k -> val f = 14.dp.roundToPx(); val p = m.measure(k); layout((p.width - f).coerceAtLeast(0), p.height) { p.place(0, 0) } }
@Composable internal fun Fato(nome: String, valor: String, modifier: Modifier = Modifier, fim: (@Composable () -> Unit)? = null) = Row(modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) { S(nome, Modifier.width(108.dp)); T(valor, Modifier.weight(1f)); fim?.invoke() }
/** O nome do que se abriu. Na coluna da direita, quem mostra é ela. */
@Composable internal fun Titulo(texto: String) { if (!LocalNoLado.current) T(texto, Modifier.padding(end = 40.dp, bottom = 4.dp).semantics { heading() }, Letra.t1) }
@Composable internal fun Sub(texto: String) = T(texto, Modifier.padding(top = 26.dp, bottom = 6.dp).semantics { heading() }, Letra.forte)
@Composable internal fun Medida(nome: String, valor: String, quanto: Float) = Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) { Row { T(nome, Modifier.weight(1f)); T(valor, estilo = Letra.texto.coluna()) }; Progresso(quanto, Modifier.padding(top = 8.dp)) }

/** Barra que cresce da esquerda em 500 ms, uma vez, ao aparecer. */
@Composable internal fun cresceEm(atraso: Int): State<Float> { val a = remember { Animatable(0f) }; LaunchedEffect(Unit) { a.animateTo(1f, tween(500, atraso, Curva.fo)) }; return a.asState() }
@Composable internal fun Barra(v: () -> Float, trilho: Color, cor: Color) = Spacer(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(trilho, cornerRadius = r); val x = v(); if (x > 0f) drawRoundRect(cor, size = Size(max(size.width * x, size.height), size.height), cornerRadius = r) })

/* ---------- o caminho da mudança ---------- */
private enum class No { FEITO, AGORA, ESPERA, VAZIO }
/** Antes, Agora e Vale, ligados por um fio. A cada mudança o fio cresce de cima para baixo e cada ponto surge. O terceiro fica vazado enquanto espera. */
/** Ocupa a parte f da altura, de 0 a 1, e aparece junto. Lido só na medida: não refaz a tela. */
private fun Modifier.parteDaAltura(f: () -> Float) = clipToBounds().graphicsLayer { alpha = f().coerceIn(0f, 1f) }.layout { m, k -> val p = m.measure(k); val h = (p.height * f().coerceIn(0f, 1f)).roundToInt(); layout(p.width, h) { p.place(0, 0) } }
@Composable internal fun Caminho(k: EstadoDoControle, a: Ajuste, abre: State<Float>) { val c = LocalCasca.current; val hoje = hojeAgora()
    val h by remember(a.id) { derivedStateOf { k.hist.find { it.ajuste == a.id && !it.desfeita && !it.volta } } }; val u = h?.takeIf { it.para == a.texto }; val e = a.espera
    val vale = when { e != null -> e.valeTexto; u != null -> if (u.valeu > 0 && System.currentTimeMillis() - u.valeu > 60_000) "desde ${if (diaDe(u.valeu) == hoje) horaDe(u.valeu) else quandoFoi(u.valeu, hoje)}" else if (a.vale == "?") "não confirmei quando" else "já está valendo"; a.vale == "?" -> "não confirmei quando"; else -> "vale ${a.valeTexto}" }
    val salta = LocalCalmo.current || c.mesa?.porTecla == true; val estado = "${a.texto}|${u != null}|${e != null}"; val nasceu = remember { estado }; val an = remember(estado) { Animatable(if (salta || estado == nasceu) 440f else 0f) }; LaunchedEffect(an) { an.animateTo(440f, tween((440 - an.value).toInt(), easing = LinearEasing)) }
    var i = 0
    val veio = remember { arrayOfNulls<Mudanca>(1) }; if (u != null) veio[0] = u; val mostra by remember(abre) { derivedStateOf { abre.value > 0f } }
    if (u != null || mostra) Box(Modifier.parteDaAltura { abre.value }) { val x = veio[0]; if (x != null) UmNo(No.FEITO, "Antes", minuscula(x.de).let(::maiuscula), an, 0, false, true, true) { if (x.desfaz || x.n == 0L) Botao("Desfazer", { k.desfazer(c, x.n) }, Modifier.naMargem(), tom = Tom.TEXTO, ligado = x.n > 0, altura = 44.dp) } }
    if (u != null) i = 1
    UmNo(No.AGORA, "Agora", a.texto.ifEmpty { "sem leitura" }, an, i, i > 0, true, u != null && e == null, forte = true)
    UmNo(if (e != null) No.ESPERA else if (u != null) No.FEITO else No.VAZIO, if (e != null || u != null) "Vale" else "Se mudar", vale, an, i + 1, true, false) { if (e?.vale == "R") Botao("Reiniciar", { c.folhaAtual?.fechar(); c.assunto("saude") }, Modifier.naMargem(), tom = Tom.TEXTO, altura = 44.dp) }
}
@Composable private fun UmNo(q: No, rotulo: String, texto: String, an: Animatable<Float, AnimationVector1D>, i: Int, fioEmCima: Boolean, fioEmbaixo: Boolean, cheio: Boolean = false, forte: Boolean = false, fim: @Composable () -> Unit = {}) { val pl = Cor.pl; val tr = Cor.tr; val tx = Cor.tx; val bu = Cor.bu; val feito = q == No.FEITO || q == No.AGORA
    // o fio leva 260 ms por trecho: a metade de cima deste ponto vem depois da metade de baixo do anterior
    fun parte(v: Float, de: Float, ms: Float) = Curva.fo.transform(((v - de) / ms).coerceIn(0f, 1f))
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).drawBehind { val v = an.value; val x = 10.dp.toPx(); val y = size.height / 2; val r = 6.dp.toPx(); val g = 2.dp.toPx(); val t0 = (i - 1) * 120f
        if (fioEmCima) { val f = parte(v, t0 + 130, 130f); val h = (y - r - 2.dp.toPx()) * f; if (h > 0) drawRect(if (feito) pl else tr, Offset(x - g / 2, 0f), Size(g, h)) }
        if (fioEmbaixo) { val f = parte(v, i * 120f, 130f); val h = (size.height - y - r - 2.dp.toPx()) * f; if (h > 0) drawRect(if (cheio) pl else tr, Offset(x - g / 2, y + r + 2.dp.toPx()), Size(g, h)) }
        val s = entre(.4f, 1f, Curva.sai.transform(((v - i * 90) / 220).coerceIn(0f, 1f))); val o = Offset(x, y)
        when (q) { No.FEITO -> drawCircle(pl, r * s, o); No.AGORA -> { drawCircle(bu, (r + 4.dp.toPx()) * s, o); drawCircle(tx, r * s, o) }; No.ESPERA -> drawCircle(pl, (r - 1.25.dp.toPx()) * s, o, style = Stroke(2.5.dp.toPx())); No.VAZIO -> drawCircle(tr, (r - 1.dp.toPx()) * s, o, style = Stroke(2.dp.toPx())) }
    }.padding(start = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        val m = Modifier.graphicsLayer { val x = Curva.sai.transform(((an.value - i * 90) / 220).coerceIn(0f, 1f)); alpha = x; translationY = -6 * (1 - x) * density }
        S(rotulo, m.width(76.dp)); T(texto, m.weight(1f).padding(vertical = 6.dp), if (forte) Letra.forte else Letra.texto, if (q == No.FEITO && rotulo == "Antes") Cor.t2 else Color.Unspecified); fim()
    }
}

/* ---------- o detalhe ---------- */
@Composable internal fun ColumnScope.Detalhe(k: EstadoDoControle, id: String) { val a = k.aj(id) ?: return NaoExisteMais("Este ajuste"); val c = LocalCasca.current; val v = vibrador(); val ctx = LocalContext.current; val hoje = hojeAgora()
    DisposableEffect(id) { k.abertos += id; onDispose { k.abertos -= id } }
    Titulo(a.nome); T(a.descr, Modifier.padding(bottom = 14.dp), cor = Cor.t2)
    if (a.fixo.isNotEmpty() || a.semValor) Row(Modifier.fillMaxWidth().background(Cor.bu, Forma.balao).padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(12.dp)) { Ic(if (a.semValor) Icone.warningCircle else Icone.lockSimple, 20.dp, Cor.t2, Modifier.padding(top = 3.dp)); T(a.fixo.ifEmpty { "O Hermes não respondeu. Tente daqui a pouco." }, Modifier.weight(1f)) }
    else when (a.tipo) {
        "op" -> Column(Modifier.semantics { isTraversalGroup = true }) { for (o in a.opcoes) LinhaDeOpcao(maiuscula(o.nome), o.nota, o.v == a.valor) { if (o.v != a.valor) { v(Vibra.LEVE); k.mudar(c, id, o.v) } } }
        "num" -> Row(Modifier.padding(top = 6.dp, bottom = 4.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { Contador(k, a, true); T(if (a.unidade.firstOrNull() == "%") "da conversa" else if (a.numero == 1.0) a.unidade.firstOrNull().orEmpty() else a.unidade.lastOrNull().orEmpty(), cor = Cor.t2) }
        "lig" -> Faixa(if (a.ligado) "Ligado" else "Desligado", a.ligado, nome = a.nome) { k.mudar(c, id, JsonPrimitive(it)) }
        "lista" -> ItensDaLista(k, a)
    }
    if (id.startsWith("fer.")) k.parte("ferramentas")?.get("uso").obj()?.let { u -> val n = u["grupos"].obj()?.get(id.removePrefix("fer.")).let { (it as? JsonPrimitive)?.intOrNull }; if (n != null) Fato("Uso", if (n == 0) "sem uso na semana" else if (n == 1) "1 vez na semana" else "$n vezes na semana", Modifier.padding(top = 12.dp)) }
    val temAntes by remember(id) { derivedStateOf { ultimaDe(k, id) != null } }; val abre = animateFloatAsState(if (temAntes) 1f else 0f, if (LocalCalmo.current || c.mesa?.porTecla == true) snap() else muda(), label = "antes")
    Sub("O caminho da mudança"); Caminho(k, a, abre)
    Column(Modifier.padding(top = 14.dp)) {
        if (a.tipo != "lista" || a.padrao is JsonArray && a.padrao.isNotEmpty()) Fato("Padrão", a.padraoTexto) { if (!a.noPadrao && a.muda) Botao("Voltar ao padrão", { k.padrao(c, id) }, Modifier.naMargem(), tom = Tom.TEXTO, altura = 44.dp) }
        if (a.risco.isNotEmpty()) Fato("Risco", a.risco)
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) { S("Nome técnico", Modifier.width(108.dp)); Box(Modifier.weight(1f).toque("Copiar o nome técnico") { copiarTecnico(c, ctx, a.tecnico) }.heightIn(min = 44.dp), Alignment.CenterStart) { T(quebravel(a.tecnico), cor = Cor.t2) } }
    }
    // A folha do celular cresce para cima: se ganhasse linhas quando ele muda, o botão sairia de baixo do dedo. Ela abre com o lugar do "Antes" guardado no pé, e o histórico troca de linhas sem mudar de tamanho.
    val folha = !LocalPc.current; val cabem = remember(id) { if (folha) k.hist.count { it.ajuste == id }.coerceAtMost(4) else 4 }; val l by remember(id) { derivedStateOf { k.hist.filter { it.ajuste == id }.take(cabem) } }
    if (l.isNotEmpty()) { Sub("Histórico deste ajuste"); for (h in l) key(h.chave) { Row(Modifier.fillMaxWidth().acende(k, h.chave).padding(vertical = 8.dp)) { S(if (diaDe(h.em) == hoje) horaDe(h.em) else quandoFoi(h.em, hoje).substringBefore(','), Modifier.width(64.dp).alignByBaseline(), estilo = Letra.s.coluna()); Column(Modifier.weight(1f).alignByBaseline()) { DeParaCorrido(h); S(listOfNotNull(quemMudou(h.quem), h.porque.ifEmpty { null }, "voltou atrás".takeIf { h.volta }).joinToString(", ")) } } } }
    if (folha && a.muda) Spacer(Modifier.layout { m, kk -> val cheio = 44.dp.roundToPx(); val p = m.measure(kk.copy(minHeight = 0)); layout(p.width, cheio - (cheio * abre.value.coerceIn(0f, 1f)).roundToInt()) { } })
}
/** A mudança que explica o valor de agora, se houver. */
private fun ultimaDe(k: EstadoDoControle, id: String): Mudanca? { val t = k.aj(id)?.texto; return k.hist.find { it.ajuste == id && !it.desfeita && !it.volta }?.takeIf { it.para == t } }
/** Nome técnico que pode quebrar de linha depois de ponto, traço baixo e barra. */
internal fun quebravel(t: String) = t.replace(Regex("([._/])"), "$1\u200B")
@Composable internal fun ItensDaLista(k: EstadoDoControle, a: Ajuste, modifier: Modifier = Modifier) { val c = LocalCasca.current
    fun poe(l: List<String>) = k.mudar(c, a.id, JsonArray(l.map(::JsonPrimitive)))
    Column(modifier) {
        if (a.prontas.isNotEmpty()) for ((x, n) in a.prontas) Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) { T(n, Modifier.weight(1f)); Interruptor(x in a.itens, n) { on -> poe(a.prontas.map { it.first }.filter { if (it == x) on else it in a.itens }) } }
        else { for (x in a.itens) key(x) { Row(Modifier.surge().fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { T(x, Modifier.weight(1f)); BotaoIcone(Icone.x, "Tirar $x", Modifier.offset(x = 12.dp), 18.dp, Cor.t2) { poe(a.itens - x) } } }
            Juntar("Adicionar", Modifier.padding(top = 6.dp)) { x -> if (x in a.itens) { c.aviso("Já está na lista."); false } else { poe(a.itens + x); true } } }
    }
}

/* ---------- histórico ---------- */
/** Acende por um instante a linha que acabou de nascer e apaga em 700 ms. */
@Composable internal fun Modifier.acende(k: EstadoDoControle, chave: String): Modifier { val sim by remember(chave) { derivedStateOf { k.acesa == chave } }; val luz = remember { Animatable(0f) }; LaunchedEffect(sim) { if (sim) luz.snapTo(1f) else if (luz.value > 0f) luz.animateTo(0f, tween(700)) }; val bu = Cor.bu
    return drawBehind { val x = luz.value; if (x > 0f) { val f = 14.dp.toPx(); drawRoundRect(bu, Offset(-f, 0f), Size(size.width + 2 * f, size.height), CornerRadius(20.dp.toPx()), alpha = x) } } }
@Composable internal fun DePara(h: Mudanca, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (h.de.isNotEmpty()) { T(h.de, Modifier.weight(1f, false), cor = Cor.t2, linhas = 1); Ic(Icone.arrowRight, 15.dp, Cor.t2) }; T(h.para, Modifier.weight(1f, false), if (h.desfeita) Letra.texto.copy(textDecoration = TextDecoration.LineThrough) else Letra.texto, linhas = 1) }
@Composable private fun DeParaCorrido(h: Mudanca) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { if (h.de.isNotEmpty()) { T(h.de, Modifier.weight(1f, false), cor = Cor.t2, linhas = 2); Ic(Icone.arrowRight, 14.dp, Cor.t2) }; T(h.para, Modifier.weight(1f, false), if (h.desfeita) Letra.texto.copy(textDecoration = TextDecoration.LineThrough) else Letra.texto, linhas = 2) }
/** Uma mudança. estreita: três linhas, com o desfazer em ícone (celular e coluna do ultrawide). larga: hora, nome, de e para lado a lado. */
@Composable internal fun LinhaHist(k: EstadoDoControle, h: Mudanca, estreita: Boolean, modifier: Modifier = Modifier) { val c = LocalCasca.current; val pc = LocalPc.current; val on by remember(h.ajuste) { derivedStateOf { h.ajuste.isNotEmpty() && k.aoLado == h.ajuste } }; val i = remember { MutableInteractionSource() }; val passa by i.collectIsHoveredAsState(); val v = vibrador()
    val tocar: (() -> Unit)? = if (h.ajuste.isNotEmpty() && k.aj(h.ajuste) != null) ({ c.abrirAjuste(k, h.ajuste) }) else null; val apaga = Modifier.graphicsLayer { alpha = if (h.desfeita) .55f else 1f }
    Row(modifier.fillMaxWidth().acende(k, h.chave).then(if (pc) Modifier.hoverable(i) else Modifier).linha(on && pc, 20.dp, tocar).heightIn(min = if (estreita) 84.dp else 68.dp).padding(vertical = 6.dp), Arrangement.spacedBy(if (estreita) 8.dp else 14.dp), Alignment.CenterVertically) {
        if (!estreita) S(horaDe(h.em), Modifier.width(48.dp), estilo = Letra.s.coluna())
        Column(Modifier.weight(1f)) { T(h.nome, apaga, linhas = 1); if (estreita) DePara(h, apaga); S(apoioDaMudanca(h, estreita), linhas = 2) }
        if (!estreita) { DePara(h, apaga.widthIn(max = 340.dp)); Box(Modifier.width(118.dp).graphicsLayer { alpha = if (passa || on) 1f else 0f }, Alignment.CenterEnd) { if (h.desfaz) Acao("Desfazer") { k.desfazer(c, h.n) } } }
        else if (h.desfaz) { if (pc) BotaoPc(Icone.arrowUUpLeft, "Desfazer ${h.nome}", tamanho = 20.dp, cor = Cor.t2) { k.desfazer(c, h.n) } else BotaoIcone(Icone.arrowUUpLeft, "Desfazer ${h.nome}", tamanho = 20.dp, cor = Cor.t2) { v(Vibra.LEVE); k.desfazer(c, h.n) } }
    }
}
/** 0 tudo, 1 ele, 2 a Rami e o que veio de fora. */
internal fun filtrar(l: List<Mudanca>, quem: Int, q: String): List<Mudanca> { val n = app.minhavida.nucleo.norm(q.trim()); return l.filter { (quem == 0 || (it.quem == "dono") == (quem == 1)) && (n.isEmpty() || app.minhavida.nucleo.norm("${it.nome} ${it.para} ${it.porque}").contains(n)) } }

/** Pergunta antes do perigoso. Os botões ficam um embaixo do outro quando os textos não cabem lado a lado. */
internal fun Casca.confirmaPerigo(titulo: String, texto: String, sim: String, aoConfirmar: () -> Unit) { janela(titulo, 460.dp) { f -> val v = vibrador(); val nao = "Deixar como está"; val juntos = LocalPc.current && sim.length + nao.length < 34; T(titulo, Modifier.padding(end = if (LocalPc.current) 36.dp else 0.dp).semantics { heading() }, Letra.t1); if (texto.isNotEmpty()) T(texto, Modifier.padding(top = 6.dp), cor = Cor.t2)
    val certo = { v(Vibra.MEDIO); f.fechar(); aoConfirmar() }; if (juntos) Row(Modifier.padding(top = 22.dp), Arrangement.spacedBy(8.dp)) { Botao(sim, certo, Modifier.weight(1f), Tom.TINTA); Botao(nao, { f.fechar() }, Modifier.weight(1f)) } else Column(Modifier.padding(top = 22.dp), Arrangement.spacedBy(8.dp)) { Botao(sim, certo, Modifier.fillMaxWidth(), Tom.TINTA); Botao(nao, { f.fechar() }, Modifier.fillMaxWidth()) } } }
