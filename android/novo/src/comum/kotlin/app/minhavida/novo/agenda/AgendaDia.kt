package app.minhavida.novo.agenda

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.minhavida.dados.Conversas
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.ditadoNaCaixa
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

/** A Agenda no celular: título, semana que vira mês, dias que passam com o dedo, a lista do dia e a caixa. */
@Composable internal fun AgendaDoCelular(t: TelaViva) {
    val m = aMesa(); val c = t.casca; val v = vibrador(); val calmo = LocalCalmo.current; val escopo = rememberCoroutineScope(); val dens = LocalDensity.current; val foco = LocalFocusManager.current; val rolagem = rememberScrollState()
    var guardado by rememberSaveable { mutableStateOf(t.txt("d").ifEmpty { m.hoje }) }; val s = remember { DiaNoCelular(guardado, escopo, calmo, v, rolagem) }; SideEffect { guardado = s.d }
    val agora = rememberUpdatedState(m); var luz by remember { mutableStateOf(emptySet<String>()) }; val larg = with(dens) { t.largura.toPx() }; val alt = with(dens) { t.altura.toPx() }
    val regua = remember { Regua(s, c, dens, v) }; SideEffect { regua.larg = larg; regua.alt = alt }; AvisaRecusa(m)
    LaunchedEffect(s.n) { m.viva.passou(s.d); m.viva.marcados.clear() }
    // meia-noite com o app aberto no dia de hoje: a tela vai junto
    var hojeAntes by remember { mutableStateOf(m.hoje) }; LaunchedEffect(m.hoje) { if (m.hoje != hojeAntes) { if (s.d == hojeAntes) s.vai(m.hoje); hojeAntes = m.hoje } }

    /* ---------- escrever: o dia de trás acompanha o que a caixa entendeu ---------- */
    val texto by remember(t) { derivedStateOf { t.escrito.text.toString() } }; var base by rememberSaveable { mutableStateOf("") }; var ras by remember { mutableStateOf(Correcoes()) }; val escreve = texto.isNotBlank()
    val lido = remember(texto, ras, base, m) { if (texto.isBlank()) null else entender(texto, base.ifEmpty { s.d }, m, ras) }
    LaunchedEffect(lido?.dia, escreve) { if (lido != null) { if (base.isEmpty()) base = s.d; if (lido.dia != s.d) s.vai(lido.dia) } else if (base.isNotEmpty()) { if (base != s.d) s.vai(base); base = ""; ras = Correcoes() } }
    suspend fun mostra(id: String) { val r = s.lugares.linha(id)?.daLinha() ?: return; val ime = with(dens) { 0.dp.toPx() }; val piso = alt - ime - c.caixaPx - 40 * dens.density; val teto = 84 * dens.density; val q = if (r.bottom > piso) r.bottom - piso else if (r.top < teto) r.top - teto else 0f; if (kotlin.math.abs(q) > 1) rolagem.animateScrollTo((rolagem.value + q).toInt().coerceAtLeast(0), muda(260)) }
    fun acende(d: String, novos: Set<String>) { s.vai(d); luz = novos; if (novos.isNotEmpty()) escopo.launch { delay(320); for (n in novos) mostra(n); delay(1200); luz = emptySet() } }
    DisposableEffect(s) { IR_PARA.vai = ::acende; onDispose { IR_PARA.vai = null } }
    fun marca(e: Entendido) { base = ""; ras = Correcoes(); foco.clearFocus(); v(Vibra.MEDIO); val f = if (e.lembrete) m.viva.lembrar(e.titulo.ifEmpty { "Lembrete" }, e.dia, e.hora) else m.viva.criar(e.agenda, e.campos()); acende(e.dia, f.novos); c.aviso(if (e.lembrete) "Lembrete guardado" else "Marcado ${emQue(e.dia)}", desfazer = f.volta) }

    /* ---------- a caixa ---------- */
    val mais = rememberMenuzinho(); val linha = linhaDoGoogle(m); val conversas = Conversas.de(LocalContext.current); val rascunho = remember { conversas.aberta("agenda-ditado") }
    val dit = ditadoNaCaixa(t, conversas, rascunho) { x -> marca(entender(x, s.d, agora.value, Correcoes())) }
    t.UsaCaixa(Caixa("Marcar ${emQue(s.d)}", { x -> marca(entender(x, base.ifEmpty { s.d }, agora.value, ras)); true }, "Marcar", { x -> val e = lido ?: remember(x) { entender(x, s.d, agora.value, ras) }; Previa(m, e, ras) { ras = it } }, linha = linha, mic = dit.mic, modo = if (regua.aberta) modoDaRegua(regua) else dit.modo,
        mais = { val r = t.lugarDoCampo(); mais.abre(if (r == null) null else Rect(16 * dens.density, r.center.y - 28 * dens.density, 64 * dens.density, r.center.y + 28 * dens.density)) }))
    mais.Itens(listOf(Op(Icone.calendarPlus, "Novo compromisso") { c.abrirForm(m.viva, FormAgenda.novo(m, s.d)) }, Op(Icone.checkCircle, "Novo lembrete") { c.abrirForm(m.viva, FormAgenda.novo(m, s.d, lembrete = true)) }, null, Op(Icone.clock, "Ajustar horários") { regua.abre(m, s.d, null, null) }, Op(Icone.rows, "Próximas duas semanas") { c.abrirDuasSemanas { e -> s.vai(e.dia); escopo.launch { delay(360); c.abrirEvento(m.viva, e.id, e.dia, s.lugares.linha(e.id)) { s.lugares.linha(e.id) } } } },
        Op(Icone.calendarDots, "Ir para uma data") { c.irParaData(s.d) { s.vai(it) } }, Op(Icone.palette, "Agendas") { c.abrirAgendas() }), "Mais", cima = true, esquerda = true)

    /* ---------- o que as linhas fazem ---------- */
    fun abre(e: Evento, de: DeOnde?) { c.abrirEvento(m.viva, e.id, e.dia, de) { s.lugares.linha(e.id) } }
    val seg = remember(regua) { object : SeguraEvento {
        override fun pode(e: Evento): Boolean { if (regua.aberta) return false; if (!e.podeEditar) { v(Vibra.ERRO); c.aviso("Só quem organizou pode mudar"); return false }; if (e.noAlto) { v(Vibra.MEDIO); abre(e, s.lugares.linha(e.id)); return false }; return true }
        override fun comeca(e: Evento, dedo: androidx.compose.ui.geometry.Offset) { v(Vibra.MEDIO); foco.clearFocus(); c.semBichinho(); regua.abre(agora.value, s.d, e, dedo) }
        override fun move(dedo: androidx.compose.ui.geometry.Offset) = regua.segue(dedo); override fun solta(cancelado: Boolean) = regua.solta(cancelado) } }
    val toques = ToquesDoDia(::abre, { l -> c.abrirForm(m.viva, FormAgenda.deLembrete(m, l)) }, m.viva::marcar, { h -> c.abrirForm(m.viva, FormAgenda.novo(m, s.d, h)) }, { if (c.existe("financas/inicio")) c.trocar("financas/inicio") else c.aviso("Finanças ainda está em construção.") }, seg)

    /* ---------- voltar, endereços, bichinho ---------- */
    t.AoVoltar(regua.aberta || s.mesAberto) { if (regua.aberta) regua.sai() else s.abreMes(false); true }
    LaunchedEffect(t.assentada) { if (!t.assentada) return@LaunchedEffect; if (t.txt("abre").isNotEmpty()) { delay(120); agora.value.achar(t.txt("abre"), s.d)?.let { if (it.dia != s.d) { s.vai(it.dia); delay(400) }; abre(it, s.lugares.linha(it.id)) } }; if (t.txt("texto").isNotEmpty()) { t.escreve(t.txt("texto")); t.focaCaixa() }; if (t.txt("mes").isNotEmpty()) s.abreMes(true); if (t.txt("horas").isNotEmpty()) regua.abre(agora.value, s.d, null, null); if (t.txt("novo").isNotEmpty()) c.abrirForm(m.viva, FormAgenda.novo(agora.value, s.d)) }
    val vazio = !m.carregando && m.dia(s.d).isEmpty() && s.d >= m.hoje && linha == null && !escreve && !regua.aberta && t.assentada && t.naFrente && c.folhaAtual == null
    LaunchedEffect(vazio, s.n) { if (vazio) { delay(420); c.espia(Humor.DORMINDO, fica = true) } else c.semBichinho() }

    /* ---------- a tela ---------- */
    val pe = rodape(); val topoTela = topoDaTela(); val aberta by animateFloatAsState(if (s.mesAberto) 1f else 0f, muda(1), label = "x"); val alto = t.altura - topoTela - 6.dp - 48.dp - 18.dp - (if (s.mesAberto) (s.linhas(s.mesVisto.toFloat()) * 48 + 28).dp else 64.dp) - 104.dp
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rolagem, enabled = !regua.aberta).padding(top = topoTela + 6.dp, bottom = pe + with(dens) { c.caixaPx.toDp() } + 28.dp)) {
            Row(Modifier.padding(start = 76.dp, end = 24.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) { TituloDoDia(s, Modifier.weight(1f)); BotaoDoMes(s, m.hoje) }
            SemanaEMes(s, m, Modifier.padding(top = 18.dp))
            Paginas(s.pg, Modifier.fillMaxWidth().onPlaced { s.lista = it }.graphicsLayer { alpha = regua.listaAlfa() }.then(if (regua.aberta) Modifier.clearAndSetSemantics { } else Modifier), vizinhas = t.assentada, pode = { !regua.aberta }, pegou = { foco.clearFocus() }) { k -> val d = s.dn(k)
                Box(Modifier.fillMaxWidth().heightIn(min = max(240f, alto.value).dp).padding(start = 24.dp, end = 24.dp, top = 12.dp)) { if (m.carregando && m.dia(d).isEmpty()) Esqueleto(5) else DiaEmLista(m, d, toques, nova = lido?.nova?.takeIf { lido.dia == d }, luz = if (k == s.n) luz else emptySet(), lugares = if (k == s.n) s.lugares else remember { LugaresDoDia() }) }
            }
        }
        DesenhoDaRegua(regua, m); BotaoHoje(t, s, m, regua.aberta || escreve)
    }
}
/** Hoje: só existe fora de hoje, em cima da caixa, à esquerda, e anda junto com ela. */
@Composable private fun BoxScope.BotaoHoje(t: TelaViva, s: DiaNoCelular, m: Mesa, escondido: Boolean) {
    val c = t.casca; val fora = s.d != m.hoje || s.mesAberto && s.mesVisto != s.mi(m.hoje); val on = fora && !escondido && c.barraCaixa; val x by animateFloatAsState(if (on) 1f else 0f, some(Tempo.T3), label = "hoje"); if (x == 0f && !on) return; val v = vibrador(); val pe = rodape(); val frente = s.d > m.hoje || s.d == m.hoje && s.im(s.mesVisto) > m.hoje; val dens = LocalDensity.current
    Row(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = pe + with(dens) { c.caixaPx.toDp() } + 12.dp).graphicsLayer { alpha = x; translationY = (1 - x) * 10.dp.toPx(); val e = .96f + .04f * x; scaleX = e; scaleY = e }.toque("Voltar para hoje") { v(Vibra.LEVE); s.vai(m.hoje) }.height(48.dp).solta(Forma.pilula).padding(start = 14.dp, end = 18.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Ic(if (frente) Icone.arrowLeft else Icone.arrowRight, 18.dp); T("Hoje", Modifier.clearAndSetSemantics { }, Letra.forte, linhas = 1) }
}
