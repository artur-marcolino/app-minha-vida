package app.minhavida.novo.base

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.*
import kotlin.math.max
import kotlin.math.roundToInt

private enum class Principal(val nome: String) { VOZ("Conversar por voz"), ENVIAR("Enviar"), PARAR("Parar a resposta") }

/**
 * A caixa de escrever, uma só para o app inteiro (KIT.md, "Caixa de escrever"). Fechada: 56 de altura, tudo numa linha. Aberta: texto em cima, botões embaixo.
 * Só a altura dela muda, em 220 ms, e só ela se mede de novo: os botões de baixo não saem do lugar e o resto da tela não se refaz.
 */
@Composable internal fun CaixaDeEscrever(t: TelaViva, c: Caixa, modifier: Modifier = Modifier) {
    val campo = c.campo ?: t.escrito; val vibra = vibrador(); val teclado = LocalSoftwareKeyboardController.current; val pc = t.casca.noPc
    val inter = remember { MutableInteractionSource() }; val foco by inter.collectIsFocusedAsState()
    val vazio by remember(campo) { derivedStateOf { campo.text.isBlank() } }; val aberta = !c.simples && c.modo == null && (foco || !vazio || c.pode)
    val temTexto = !vazio || c.pode
    val qual = if (temTexto && c.enviar != null) Principal.ENVIAR else if (c.parar != null) Principal.PARAR else if (c.voz != null && !temTexto) Principal.VOZ else Principal.ENVIAR
    val temPrincipal = (c.enviar != null || c.voz != null || c.parar != null) && !c.simples && !(qual == Principal.ENVIAR && !aberta && !temTexto)
    // quando a resposta acaba, o parar vira voz no mesmo lugar: por 600 ms ele não aceita toque
    var parouEm by remember { mutableLongStateOf(0L) }; var antes by remember { mutableStateOf(qual) }; if (antes != qual) { if (antes == Principal.PARAR) parouEm = System.nanoTime(); antes = qual }
    fun envia() { val x = campo.text.toString().trim(); if (!temTexto) return; if (c.enviar?.invoke(x) != false) { vibra(Vibra.LEVE); campo.clearText() } }

    val ab by animateFloatAsState(if (aberta) 1f else 0f, muda(), label = "aberta"); val sf = Cor.sf; val ln = Cor.ln
    // o que já foi mostrado continua desenhado enquanto a caixa encolhe
    var linha by remember { mutableStateOf(c.linha) }; if (c.linha != null) linha = c.linha
    val aLinha by animateFloatAsState(if (c.linha != null && c.modo == null) 1f else 0f, some(), label = "linha")
    var modo by remember { mutableStateOf(c.modo) }; if (c.modo != null) modo = c.modo
    // saiu de vez: desmonta, para nada dela continuar vivo (a tela acesa do gravador)
    val aModo by animateFloatAsState(if (c.modo != null) 1f else 0f, some(), label = "modo") { if (it == 0f && c.modo == null) modo = null }
    val altura = remember { Animatable(-1f) }; var alvo by remember { mutableIntStateOf(0) }
    LaunchedEffect(alvo) { if (alvo > 0) if (altura.value < 0f) altura.snapTo(alvo.toFloat()) else altura.animateTo(alvo.toFloat(), muda()) }
    val esq = c.mais != null || c.lupa
    // coberto pelo ditado ou pelo gravador: o leitor de tela também não enxerga
    val coberto = if (c.modo != null) Modifier.clearAndSetSemantics { } else Modifier

    Layout({
        // 0: linha a mais
        Box(Modifier.layoutId("linha").then(coberto)) { linha?.let { l -> Row(Modifier.graphicsLayer { alpha = aLinha }.fillMaxWidth().height(52.dp).drawBehind { drawLine(ln, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(start = 18.dp).then(if (c.linha == null) Modifier.clearAndSetSemantics { } else Modifier), verticalAlignment = Alignment.CenterVertically) {
            if (l.sinal != null) { T(l.texto, Modifier.padding(end = 8.dp), linhas = 1); Box(Modifier.weight(1f)) { l.sinal.invoke() } } else T(l.texto, Modifier.weight(1f), linhas = 1); if (l.botao != null) Box(Modifier.toque { l.acao() }.heightIn(min = 48.dp).padding(horizontal = 16.dp), Alignment.Center) { T(l.botao, estilo = Letra.forte, cor = if (l.cor) Cor.ac else Cor.tx, linhas = 1) }
            if (l.fechar != null) BotaoIcone(Icone.x, "Tirar", tamanho = 18.dp) { l.fechar.invoke() }
        } } }
        // 1: anexos e a prévia do que se escreve
        Column(Modifier.layoutId("extra").then(coberto).fillMaxWidth()) { c.extra?.invoke(); if (c.previa != null && !vazio) c.previa.invoke(campo.text.toString()) }
        // 2: o texto
        Box(Modifier.layoutId("campo").then(coberto).onPlaced { t.campo = it }) {
            BasicTextField(campo, Modifier.fillMaxWidth().focusRequester(t.foco).semantics { contentDescription = c.texto }.then(if (pc) Modifier.onPreviewKeyEvent { e -> if (e.key == Key.Enter && !e.isShiftPressed && e.type == KeyEventType.KeyDown) { envia(); true } else false } else Modifier.recebeColado(campo, c.cola)),
                textStyle = Letra.texto.copy(color = Cor.tx), cursorBrush = SolidColor(Cor.ac), interactionSource = inter, enabled = c.modo == null, scrollState = rememberScrollState(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (c.simples) ImeAction.Search else ImeAction.Default), onKeyboardAction = if (c.simples) KeyboardActionHandler { teclado?.hide() } else null,
                lineLimits = if (c.simples) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(1, 6),
                decorator = { dentro -> if (campo.text.isEmpty() && t.casca.porCima == null) T(c.texto, cor = Cor.t2, linhas = 1); dentro() })
        }
        // 3: mais
        Box(Modifier.layoutId("mais").then(coberto)) { if (c.mais != null) BotaoIcone(Icone.plus, "Anexar", aoTocar = c.mais) else if (c.lupa) Box(Modifier.size(48.dp), Alignment.Center) { Ic(Icone.magnifyingGlass, 22.dp, Cor.t2) } }
        // 4: o plano, que vai da direita para a esquerda
        Box(Modifier.layoutId("plano").then(coberto)) { c.plano?.let { p -> Row(Modifier.toque("Modelo, permissão e plano: ${p.texto}", .94f) { p.acao() }.heightIn(min = 48.dp).widthIn(min = 48.dp).padding(horizontal = if (aberta) 6.dp else 13.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Anel(p.porcento); if (aberta) S(p.texto, Modifier.graphicsLayer { alpha = ab }, linhas = 1) } } }
        // 5: os da direita
        Row(Modifier.layoutId("dir").then(coberto), verticalAlignment = Alignment.CenterVertically) {
            for (b in c.botoes) key(b.nome) { BotaoIcone(b.icone, b.nome) { b.acao() } }
            if (c.simples && !vazio) BotaoIcone(Icone.x, "Limpar", tamanho = 20.dp) { campo.clearText(); t.focaCaixa() }
            if (c.mic != null) BotaoIcone(Icone.microphone, "Ditar", aoTocar = c.mic)
            if (temPrincipal) BotaoPrincipal(qual, c, temTexto) { when (qual) { Principal.ENVIAR -> envia(); Principal.PARAR -> { vibra(Vibra.LEVE); c.parar?.invoke() }; Principal.VOZ -> if (System.nanoTime() - parouEm > 600_000_000L) c.voz?.invoke() } }
        }
        // 6: quem toma a caixa inteira
        Box(Modifier.layoutId("modo")) { modo?.let { m -> Box(Modifier.graphicsLayer { alpha = aModo }.fillMaxWidth().height(m.altura).drawBehind { drawRect(sf) }.then(if (c.modo == null) Modifier.clearAndSetSemantics { } else Modifier)) { key(m.chave) { m.conteudo() } } } }
    }, modifier.fillMaxWidth().solta(Forma.cartao).clip(Forma.cartao).pointerInput(c.modo != null) { if (c.modo == null) detectTapGestures { t.focaCaixa() } }) { med, k ->
        fun de(id: String) = med.first { it.layoutId == id }
        val l = k.maxWidth; val livre = Constraints(0, l, 0, Constraints.Infinity); val dp = 1.dp.toPx(); fun px(x: Int) = (x * dp).roundToInt()
        val pLinha = de("linha").measure(livre); val pExtra = de("extra").measure(livre); val pMais = de("mais").measure(livre); val pDir = de("dir").measure(livre); val pPlano = de("plano").measure(Constraints(0, (l - px(8) - pMais.width - pDir.width).coerceAtLeast(px(48)), 0, Constraints.Infinity)); // letra grande em 360: o nome do modelo encurta, não passa por cima do microfone
        val val pModo = de("modo").measure(livre)
        val esqF = if (esq) pMais.width + px(8) else px(20); val dirF = pDir.width + (if (pPlano.width > 0) pPlano.width else 0) + px(10)
        val larg = if (aberta) l - px(36) else (l - esqF - dirF).coerceAtLeast(px(40)); val pCampo = de("campo").measure(Constraints.fixedWidth(larg))
        val yLinha = if (c.linha != null && c.modo == null) pLinha.height else 0; val yExtra = if (c.modo == null) pExtra.height else 0
        val h = if (c.modo != null) pModo.height else if (aberta) yLinha + yExtra + px(14) + pCampo.height + px(4) + px(52) else yLinha + yExtra + max(px(56), pCampo.height + px(30))
        if (alvo != h) alvo = h
        val agora = altura.value.let { if (it < 0f) h else it.roundToInt() }
        layout(l, agora) {
            // tudo se prende ao pé; o que está em cima desce ou sobe com a borda de cima
            val x = ab; val cima = agora - h
            pLinha.place(0, if (c.linha != null) 0 else -((1 - aLinha) * 0).toInt()); pExtra.place(0, yLinha)
            val yAb = yLinha + yExtra + px(14) + cima.coerceAtMost(0); val yFe = agora - (px(56) + pCampo.height) / 2
            pCampo.place(entre(esqF.toFloat(), px(18).toFloat(), x).roundToInt(), if (aberta) yAb.coerceAtLeast(0).let { entre(yFe.toFloat(), yAb.toFloat(), x).roundToInt() } else entre(yFe.toFloat(), px(14).toFloat(), x).roundToInt())
            val base = agora - px(4) - px(48); pMais.place(px(4), base + (px(48) - pMais.height) / 2); val xDir = l - px(4) - pDir.width; pDir.place(xDir, base + (px(48) - pDir.height) / 2)
            val planoE = px(4) + (if (esq) pMais.width else 0); pPlano.place(entre((xDir - pPlano.width).toFloat(), planoE.toFloat(), x).roundToInt(), base + (px(48) - pPlano.height) / 2)
            if (aModo > 0f) pModo.place(0, agora - pModo.height, if (c.modo == null) -1f else 0f) // saindo, fica por baixo: o toque já é dos botões de verdade
        }
    }
}

@Composable private fun BotaoPrincipal(q: Principal, c: Caixa, tem: Boolean, aoTocar: () -> Unit) {
    val (f, t) = when (q) { Principal.ENVIAR -> if (tem) Cor.ac to Cor.on else Cor.bu to Cor.t2; Principal.PARAR -> Cor.tx to Cor.bg; Principal.VOZ -> Cor.bu to Cor.tx }
    val fundo by animateColorAsState(f, some(), label = "fundo"); val tinta by animateColorAsState(t, some(), label = "tinta"); val rotulo = c.rotulo.takeIf { q == Principal.ENVIAR }
    Box(Modifier.toque(rotulo ?: q.nome, .94f, ligado = q != Principal.ENVIAR || tem, aoTocar = aoTocar).heightIn(min = 48.dp).widthIn(min = 48.dp), Alignment.Center) {
        Box(Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).drawBehind { drawRoundRect(fundo, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)) }.padding(horizontal = if (rotulo != null) 18.dp else 0.dp), Alignment.Center) {
            if (rotulo != null) T(rotulo, estilo = Letra.forte, cor = tinta, linhas = 1) else IcTroca(when (q) { Principal.ENVIAR -> c.iconeEnviar; Principal.PARAR -> Icone.stopF; Principal.VOZ -> Icone.waveform }, if (q == Principal.PARAR) 18.dp else 22.dp, tinta)
        }
    }
}
