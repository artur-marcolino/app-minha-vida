package app.minhavida.novo.pc

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import kotlin.math.roundToInt

/** Um botão da barra com texto ao lado do ícone. */
@Composable fun ControlePc(nome: String?, modifier: Modifier = Modifier, marcado: Boolean = false, aoTocar: () -> Unit, conteudo: @Composable RowScope.() -> Unit) = CompositionLocalProvider(LocalTinta provides Cor.t2) {
    Row(modifier.height(44.dp).then(if (marcado) Modifier.background(Cor.passa, Forma.pilula) else Modifier).toquePc(nome, aoTocar = aoTocar).padding(horizontal = 14.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically, conteudo)
}

/** Altura que abre e fecha sem espremer o conteúdo: ele fica preso no pé e é recortado. O que já foi mostrado continua desenhado enquanto fecha. */
@Composable fun <X : Any> Abre(o: X?, modifier: Modifier = Modifier, ms: Int = Tempo.T3, conteudo: @Composable (X) -> Unit) {
    var visto by remember { mutableStateOf(o) }; if (o != null) visto = o; val a = remember { Animatable(if (o != null) 1f else 0f) }
    LaunchedEffect(o != null) { a.animateTo(if (o != null) 1f else 0f, muda(ms)); if (o == null) visto = null }
    visto?.let { v -> Box(modifier.clipToBounds().layout { m, k -> val p = m.measure(k.copy(minHeight = 0)); val h = (p.height * a.value).roundToInt(); layout(p.width, h) { p.place(0, h - p.height) } }.then(if (o == null) Modifier.clearAndSetSemantics { } else Modifier)) { conteudo(v) } }
}

/**
 * A caixa de escrever do computador. Recebe a mesma Caixa do celular. aberta: texto em cima e barra embaixo (a conversa); senão, uma linha só (as áreas).
 * A mesa já a põe no pé da tela de quem chama t.UsaCaixa. Para outro lugar, não chame UsaCaixa e ponha esta peça onde quiser.
 */
@Composable fun CaixaPc(t: TelaViva, c: Caixa, modifier: Modifier = Modifier, aberta: Boolean = false) {
    val campo = c.campo ?: t.escrito; val mesa = LocalCasca.current.mesa; val inter = remember { MutableInteractionSource() }; val foco by inter.collectIsFocusedAsState()
    val vazio by remember(campo) { derivedStateOf { campo.text.isBlank() } }; val tem = !vazio || c.pode; val parar = c.parar != null && !tem
    fun envia() { if (!tem) return; if (c.enviar?.invoke(campo.text.toString().trim()) != false) campo.clearText() }
    // Esc: para a resposta; na caixa de uma linha, limpa o que foi escrito; senão, segue para a mesa
    fun esc(): Boolean { if (parar) { c.parar?.invoke(); return true }; if (!vazio && !aberta) { campo.clearText(); return true }; return false }
    val anel by animateFloatAsState(if (foco) 1f else 0f, some(120), label = "anel"); val tr = Cor.tr; val ln = Cor.ln
    val chave = c.modo; var modo by remember { mutableStateOf(chave) }; if (chave != null) modo = chave; val aModo by animateFloatAsState(if (chave != null) 1f else 0f, some(), label = "modo")
    // só a troca de forma (ditado, gravação, voz) anima a altura; crescer com o texto é na hora, como em qualquer campo. medida: [altura parada, altura que o conteúdo quer]
    val medida = remember { intArrayOf(0, 0) }; var forma by remember { mutableStateOf(chave?.chave) }; var anda by remember { mutableStateOf<Animatable<Float, AnimationVector1D>?>(null) }
    if (forma != chave?.chave) { forma = chave?.chave; if (medida[0] > 0 && mesa?.calmo != true) anda = Animatable(anda?.value ?: medida[0].toFloat()) }
    LaunchedEffect(anda) { val a = anda ?: return@LaunchedEffect; withFrameNanos { }; a.animateTo(medida[1].toFloat(), muda(200)); anda = null }

    val prancheta = pranchetaDaCaixa { t.aoColar() }; if (mesa != null) DisposableEffect(t, prancheta) { t.cola = { t.focaCaixa(); prancheta.getClipEntry() }; onDispose { t.cola = null } }
    @Composable fun Texto(m: Modifier) = Box(m.onPlaced { t.campo = it }) { CompositionLocalProvider(LocalClipboard provides prancheta) {
        BasicTextField(campo, Modifier.fillMaxWidth().focusRequester(t.foco).onFocusChanged { if (it.isFocused) mesa?.caixaComFoco = t }.semantics { contentDescription = c.texto }
            .onPreviewKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Enter, Key.NumPadEnter -> if (e.isShiftPressed || e.isCtrlPressed || e.isAltPressed) false else { envia(); true }; Key.Escape -> esc()
                Key.Z -> campo.text.isEmpty() && e.isCtrlPressed && !e.isShiftPressed && !e.isAltPressed && mesa?.desfaz() == true // vazia: é do aviso na tela, e não do texto que já foi
                Key.Backspace -> campo.text.isEmpty() && c.apagaVazia?.invoke() == true
                else -> false } },
            textStyle = Letra.texto.copy(color = Cor.tx), cursorBrush = SolidColor(Cor.ac), interactionSource = inter, enabled = c.modo == null, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            lineLimits = if (c.simples) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(1, if (aberta) 8 else 5),
            decorator = { dentro -> if (campo.text.isEmpty() && t.casca.porCima == null) T(c.texto, cor = Cor.t2, linhas = 1); dentro() })
    } }
    val oMais = rememberOrigem(); val oPlano = rememberOrigem()
    @Composable fun Esquerda() { if (c.mais != null) BotaoPc(Icone.plus, "Anexar", Modifier.origem(oMais)) { mesa?.botao = oMais.agora(); c.mais() }; c.plano?.let { p -> ControlePc("Modelo, permissão e plano: ${p.texto}", Modifier.origem(oPlano), aoTocar = { mesa?.botao = oPlano.agora(); p.acao() }) { Anel(p.porcento, 20.dp, cor = Cor.tx); S(p.texto, linhas = 1); Ic(Icone.caretDown, 14.dp) } } }
    @Composable fun Direita() {
        for (b in c.botoes) key(b.nome) { BotaoPc(b.icone, b.nome, aoTocar = b.acao) }
        if (c.mic != null) BotaoPc(Icone.microphone, "Ditar", aoTocar = c.mic); if (c.voz != null) BotaoPc(Icone.waveform, "Conversar por voz", aoTocar = c.voz)
        if (c.enviar != null || c.parar != null) { if (aberta || tem || parar) BotaoDeEnviar(c, tem, parar) { if (parar) c.parar?.invoke() else envia() } } else if (c.simples && !vazio) BotaoPc(Icone.x, "Limpar", tamanho = 20.dp) { campo.clearText(); t.focaCaixa() }
    }
    val col = LocalColuna.current; DisposableEffect(col, t) { onDispose { if (col != null && col.tela === t) col.altoDaCaixa = null } }
    CompositionLocalProvider(LocalTinta provides Cor.tx) {
        Box(modifier.fillMaxWidth().onGloballyPositioned { t.casca.caixaPx = it.size.height; if (col?.tela === t) col.altoDaCaixa = it.boundsInWindow().top }.drawBehind { if (anel > 0f) drawRoundRect(tr, Offset(-1.5f * density, -1.5f * density), androidx.compose.ui.geometry.Size(size.width + 3 * density, size.height + 3 * density), CornerRadius(29.5.dp.toPx()), alpha = anel) }.solta(Forma.cartao).clip(Forma.cartao)
            .layout { m, k -> val p = m.measure(k); medida[1] = p.height; val h = anda?.value?.roundToInt() ?: p.height.also { medida[0] = it }; layout(p.width, h) { p.place(0, h - p.height) } }
            .pointerInput(c.modo != null) { if (c.modo == null) detectTapGestures { t.focaCaixa() } }) {
            if (c.modo != null) Box(Modifier.fillMaxWidth().graphicsLayer { alpha = aModo }.height(c.modo.altura)) { key(c.modo.chave) { c.modo.conteudo() } }
            else Column(Modifier.fillMaxWidth()) {
                Abre(c.linha) { l -> Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).drawBehind { drawLine(ln, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(start = 26.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (l.sinal == null) T(l.texto, Modifier.weight(1f), linhas = 1) else Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(l.texto, linhas = 1); Box(Modifier.weight(1f, false)) { l.sinal.invoke() } }; if (l.botao != null) Box(Modifier.toquePc(aoTocar = l.acao).height(44.dp).padding(horizontal = 18.dp), Alignment.Center) { T(l.botao, estilo = Letra.botao, cor = if (l.cor) Cor.ac else Cor.tx, linhas = 1) }
                    if (l.fechar != null) BotaoPc(Icone.x, "Tirar", tamanho = 18.dp, aoTocar = l.fechar)
                } }
                c.extra?.invoke()
                if (c.previa != null) Abre(campo.text.toString().takeIf { it.isNotBlank() }) { x -> Box(Modifier.padding(start = 26.dp, end = 26.dp, top = 12.dp, bottom = 4.dp)) { c.previa.invoke(x) } }
                if (aberta) {
                    Texto(Modifier.padding(start = 26.dp, end = 26.dp, top = 18.dp))
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) { CompositionLocalProvider(LocalTinta provides Cor.t2) { Esquerda(); Spacer(Modifier.weight(1f)); Direita() } }
                } else Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.Bottom) {
                    CompositionLocalProvider(LocalTinta provides Cor.t2) { Row(Modifier.height(56.dp), verticalAlignment = Alignment.CenterVertically) { Esquerda(); c.comeco?.invoke() } }
                    Texto(Modifier.weight(1f).padding(start = if (c.mais == null && c.plano == null) 18.dp else 10.dp, end = 8.dp, top = 15.dp, bottom = 15.dp))
                    CompositionLocalProvider(LocalTinta provides Cor.t2) { Row(Modifier.height(56.dp), verticalAlignment = Alignment.CenterVertically) { Direita() } }
                }
            }
        }
    }
}
/** Quem recebe imagem ou arquivo colado nesta tela: o mesmo que recebe o arquivo solto em cima dela. */
private fun TelaViva.aoColar(): ((List<android.net.Uri>) -> Unit)? { val r = casca.mesa?.recebeEm(this) ?: return null; return { l -> if (l.isEmpty()) casca.aviso(NAO_LEU_A_COPIADA) else r.fn(l) } }
internal const val NAO_LEU_A_COPIADA = "Não consegui ler a imagem copiada. Copie de novo e cole."

@Composable private fun BotaoDeEnviar(c: Caixa, tem: Boolean, parar: Boolean, aoTocar: () -> Unit) {
    val fundo by animateColorAsState(if (parar) Cor.tx else if (tem) Cor.ac else Cor.bu, some(), label = "fundo"); val tinta by animateColorAsState(if (parar) Cor.bg else if (tem) Cor.on else Cor.t2, some(), label = "tinta")
    val nome = if (parar) "Parar a resposta" else c.rotulo ?: "Enviar"
    Box(Modifier.padding(start = 4.dp).dica(nome, if (parar) "Esc" else if (c.rotulo == null) "Enter" else "").toque(nome, .94f, ligado = parar || tem, aoTocar = aoTocar).height(44.dp).widthIn(min = 44.dp).drawBehind { drawRoundRect(fundo, cornerRadius = CornerRadius(size.height / 2)) }.padding(horizontal = if (c.rotulo != null && !parar) 18.dp else 0.dp), Alignment.Center) {
        if (c.rotulo != null && !parar) T(c.rotulo, estilo = Letra.botao, cor = tinta, linhas = 1) else IcTroca(if (parar) Icone.stopF else c.iconeEnviar, if (parar) 18.dp else 22.dp, tinta)
    }
}
