package app.minhavida.novo.mesa

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.*
import app.minhavida.novo.quadro.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*
import androidx.compose.foundation.lazy.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.minhavida.novo.pc.*

/** Alto de 52, peças em lista com 16 de margem e 12 de vão, os assuntos numa tira de 64 e a caixa no pé. Mesmas peças do computador, arrumação própria. */
@Composable internal fun MesaNoCelular(t: TelaViva, cs: Conversas) {
    val est = EstadoDaMesa.de(cs, "celular"); val casca = t.casca; val dens = LocalDensity.current; val e = rememberCoroutineScope(); val vibra = vibrador(); val mao = remember(est) { Mao(est, e, vibra) }; mao.calmo = LocalCalmo.current; mao.densidade = dens.density; val cx = est.caixa; val foco = LocalFocusManager.current
    VidaDaMesa(t, cs, est); est.abrirConversa = { abreConversaDaMesa(t, it) }; LaunchedEffect(est) { est.mede(1, 99) }; var gaveta by remember { mutableStateOf<String?>(null) }; val raiz = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val mic = microfone(casca); val abrir = seletores(cs, cx); val ditado = cx.ditado; val vai = { x: String -> mandaDaCaixa(t, est, x).also { if (it) foco.clearFocus() } }
    val ctx = LocalContext.current; val colar: (List<android.net.Uri>) -> Unit = { l -> if (l.isEmpty()) casca.aviso(NAO_LEU_A_COPIADA) else { cs.mv.escopo.launch { cs.anexador.juntar(cx, l) } } }
    t.UsaCaixa(Caixa(if (est.sel.isEmpty()) "Escreva ou fale" else "O que fazer com isso?", vai, mais = { folhaDeAnexar(casca, cx, abrir, if (temImagemCopiada(ctx)) ({ colar(imagensCopiadas(ctx)) }) else null) { mic { cs.gravar(cx) } } }, cola = colar, mic = { mic { cx.escrever(t.escrito.text.toString()); cs.ditar(cx) } }, voz = { mic { t.ir("chat/voz", "id" to est.abreVoz().id) } }, parar = if (est.atual?.execucao != null && est.atual?.execucao?.parando != true) ({ est.paraEla(); Unit }) else null, linha = linhaDaMesa(t, cs, est),
        plano = planoDaCaixa(cs, est.atual ?: cx) { folhaDoPlano(casca, cs, est.atual ?: cx) }, extra = if (est.sel.isEmpty() && cx.anexos.isEmpty()) null else ({ Column { if (est.sel.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, top = 8.dp)) { Apontadas(est, 210.dp) }; if (cx.anexos.isNotEmpty()) AnexosDaCaixa(cs, cx) } }),
        pode = cx.anexos.isNotEmpty() && cx.anexos.none { it.estado == Anexo.Estado.ENVIANDO }, modo = if (cs.gravador.gravandoEm === cx) modoGravador(cs) else if (ditado != null) modoDitado(cs, cx, ditado) { if (vai(cx.texto.trim())) t.escreve("") } else null))
    t.UsaAlto(AltoDaTela(ponto = false)); t.AoVoltar(est.sel.isNotEmpty() || gaveta != null || est.lendo) { if (gaveta != null) gaveta = null else if (est.sel.isNotEmpty()) est.soltaTudo() else est.recolhe(); true }; DisposableEffect(est) { onDispose { mao.larga(false) } }
    val topo = if (NO_COMPUTADOR) 0.dp else topoDaTela(); val pe = if (NO_COMPUTADOR) 24.dp else rodape(); val teclado = alvoDoTeclado(); val sobe = with(dens) { if (teclado > 0) maxOf(0.dp, teclado.toDp() - pe + 8.dp) else 0.dp }; val abre = { p: PecaDaMesa -> abridorDaPeca(t, cs, p)?.invoke(); Unit }
    CompositionLocalProvider(LocalAbrePeca provides abre, LocalAbreImagens provides { l, i -> abreImagens(t, cs, l, i) }) { Box(Modifier.fillMaxSize().onPlaced { raiz[0] = it }) { Column(Modifier.fillMaxSize().padding(top = topo + 6.dp, bottom = pe + with(dens) { casca.caixaPx.toDp() } + 8.dp + sobe)) {
        val pede = est.esperam; Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 72.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) { val ac = Cor.ac
            if (est.pronta) if (pede.isEmpty()) S("Nada espera você", linhas = 1) else Row(Modifier.toque { est.trazEspera(); pede.firstOrNull()?.let { p -> if (est.lugares[p.id]?.t == Tam.P) est.abreAqui(p.id, Tam.M) } }.height(48.dp).padding(end = 12.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Spacer(Modifier.size(10.dp).drawBehind { drawCircle(ac) }); T(if (pede.size == 1) "1 espera você" else "${pede.size} esperam você", estilo = TITULO_DA_PECA, linhas = 1) } }
        ALista(est, mao, Modifier.weight(1f).fillMaxWidth().zIndex(if (mao.id != null) 2f else 0f))
        if (teclado == 0) { Gaveta(est, mao, gaveta) { gaveta = null }; Tira(est, mao, gaveta) { gaveta = if (gaveta == it) null else it }
            est.trabalhando.firstOrNull()?.let { Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp)) { Trabalho(est, it, false) } }
            Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = 18.dp).onPlaced { mao.fala = it }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { if (est.lendo) Leitura(est, t.altura * .66f, Modifier.weight(1f).heightIn(min = 62.dp)) else { Forma(est, 60.dp); Dito(est, Letra.h.copy(fontSize = 19.sp, lineHeight = 25.sp), 5, Modifier.weight(1f)) } } }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp)) { if (est.comprida && !est.lendo && teclado == 0) Sugestao("Ler inteira", 44.dp) { est.leInteira() }; Desfazer(est, 44.dp, 210.dp); for (x in est.sugestoes()) key(x) { Sugestao(x, 44.dp) { vai(x) } } }
    }; Selo(mao) { raiz[0] } } }
}

@Composable private fun ALista(est: EstadoDaMesa, mao: Mao, modifier: Modifier) { val rola = rememberScrollState(); val d = LocalDensity.current; val dp = d.density; val margem = 16 * dp; val vao = 12 * dp
    // perto da borda com uma peça na mão, a lista anda
    if (mao.id != null && mao.pega != Pega.DESLIZA) LaunchedEffect(Unit) { while (true) { withFrameNanos { }; val y = mao.dedo.y - rola.value; val v = if (y < 56 * dp) -7 * dp else if (y > rola.viewportSize - 56 * dp) 7 * dp else 0f; if (v != 0f) { val foi = rola.scrollBy(v); if (foi != 0f) mao.leva(mao.dedo + Offset(0f, foi)) } } }
    BoxWithConstraints(modifier) { val w = maxWidth; val W = constraints.maxWidth - 2 * margem
        val vis = est.visiveis; val solta = mao.trazida?.takeIf { i -> vis.none { it.id == i } }?.let { LugarNaMesa(it) }; val todas = if (solta != null) vis + solta else vis; val (saem, saiu) = rememberSaindo(todas); SideEffect { if (est.pronta) mao.abriu = true }
        if (todas.isEmpty()) { MesaVazia(est, 28); if (saem.isEmpty()) return@BoxWithConstraints }
        val ordem = mao.ordem ?: todas.map { it.id }; val ys = HashMap<String, Float>(); var y = 4 * dp; for (i in ordem) { ys[i] = y; y += max(60 * dp, (mao.alturas[i] ?: 0).toFloat()) + vao }
        Box(Modifier.fillMaxSize().verticalScroll(rola)) { Box(Modifier.width(w).then(if (vis.isNotEmpty()) Modifier.naoPuxaMenu() else Modifier).height(with(d) { (y + 8 * dp).toDp() }).onPlaced { mao.mesa = it }) {
            for (l in saem + todas) key(l.id) { val sai = l in saem; val h = max(60 * dp, (mao.alturas[l.id] ?: 0).toFloat())
                PecaNaTela(est, mao, l, Rect(Offset(margem, ys[l.id] ?: mao.corpos[l.id]?.y?.value ?: 0f), Size(W, h)), 1f, sai, false, { saiu(l.id) }) { soma ->
                    // tocar abre e aponta; tocar de novo recolhe e solta
                    if (soma || est.maisUma) est.aponta(l.id, true) else if (l.t == Tam.P) { est.abreAqui(l.id, Tam.M); if (est.sel != listOf(l.id)) est.aponta(l.id, false) } else if (est.sel == listOf(l.id)) { est.abreAqui(l.id, Tam.P); est.soltaTudo() } else est.aponta(l.id, false) } }
        } }
    } }

/** Os assuntos. Tocar abre a gaveta deles; soltar uma peça aqui a guarda. */
@Composable private fun Tira(est: EstadoDaMesa, mao: Mao, aberta: String?, aoTocar: (String) -> Unit) { val l = est.lugaresDaLista; if (l.all { it.second.isEmpty() } && mao.id == null) return; val pega = mao.id != null && mao.pega == Pega.PECA
    BoxWithConstraints(Modifier.padding(horizontal = 8.dp).fillMaxWidth().onPlaced { mao.lista = it }.then(if (pega) Modifier.background(if (mao.guarda) Cor.tr else Cor.bu, RoundedCornerShape(20.dp)) else Modifier)) { val com = l.filter { it.second.isNotEmpty() || pega }.map { it.first }; val largura = if (com.size <= 5) maxWidth / max(1, com.size) else 74.dp
        Row(Modifier.horizontalScroll(rememberScrollState())) { for (a in com) key(a.id) { val on = aberta == a.id
            Column(Modifier.width(largura).toque("${a.titulo}, ${l.find { it.first.id == a.id }?.second?.size ?: 0} guardadas") { aoTocar(a.id) }.semantics { selected = on }.height(64.dp).then(if (on) Modifier.background(Cor.bu, RoundedCornerShape(16.dp)) else Modifier).padding(horizontal = 4.dp).padding(bottom = 5.dp), Arrangement.spacedBy(3.dp, Alignment.Bottom), Alignment.CenterHorizontally) { RoboDoAssunto(est, a, 34.dp); S(a.titulo, linhas = 1, cor = if (on) Cor.tx else Cor.t2, estilo = Letra.s.copy(lineHeight = 18.sp)) } } }
    } }
@Composable private fun Gaveta(est: EstadoDaMesa, mao: Mao, aberta: String?, fecha: () -> Unit) { val l = est.lugaresDaLista.find { it.first.id == aberta } ?: return
    Column(Modifier.zIndex(3f).padding(start = 12.dp, end = 12.dp, bottom = 8.dp).fillMaxWidth().solta(RoundedCornerShape(22.dp), altura = 14.dp).heightIn(max = 264.dp).verticalScroll(rememberScrollState()).padding(8.dp)) {
        S(l.first.titulo, Modifier.padding(start = 10.dp, top = 6.dp, bottom = 4.dp), linhas = 1, estilo = Letra.sForte); if (l.second.isEmpty()) S("Tudo deste assunto está na mesa.", Modifier.padding(12.dp)); for (p in l.second) key(p.id) { LinhaDaLista(est, mao, p, false, fecha) } } }
