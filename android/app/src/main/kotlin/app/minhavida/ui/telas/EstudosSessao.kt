package app.minhavida.ui.telas

import android.content.Context
import android.speech.tts.TextToSpeech
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import app.minhavida.dados.Mv
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.util.Locale

/** A voz do Android, ligada só quando o baralho pede. */
private class Voz(private val ctx: Context, private val mv: Mv) {
    private var tts: TextToSpeech? = null; private var pronta: Boolean? = null; private var espera: Pair<String, String>? = null
    fun falar(texto: String, lingua: String) {
        if (texto.isBlank()) return
        if (tts == null) { espera = texto to lingua; tts = TextToSpeech(ctx.applicationContext) { s -> pronta = s == TextToSpeech.SUCCESS; espera?.let { (t, l) -> espera = null; dizer(t, l) } }; return }
        if (pronta == null) espera = texto to lingua else dizer(texto, lingua)
    }
    private fun dizer(texto: String, lingua: String) {
        val t = tts
        if (pronta != true || t == null) { mv.avisar("Este aparelho está sem voz instalada"); fechar(); return }
        if (t.setLanguage(Locale.forLanguageTag(lingua)) < TextToSpeech.LANG_AVAILABLE) { mv.avisar("A voz em ${VOZES.find { it.first == lingua }?.second?.lowercase() ?: lingua} não está instalada neste aparelho"); return }
        t.setSpeechRate(.95f); t.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "card")
    }
    fun calar() { espera = null; tts?.stop() }
    fun fechar() { tts?.shutdown(); tts = null; pronta = null }
}

/**
 * A sessão de estudo, em tela cheia. Cada resposta muda a sessão na hora e vai para a GuardaEstudos, que grava as quatro partes fora da
 * thread da tela. Quem dá a nota é sempre a pessoa: nem a resposta digitada recebe veredito.
 */
@Composable internal fun TelaSessaoEstudo(alvo: String, adiantar0: Int) {
    val nav = LocalNav.current
    Dialog({ nav.voltar() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // cobre a barra de abas e a faixa da Rami; o fundo não precisa escurecer
        val janela = (LocalView.current.parent as? DialogWindowProvider)?.window; val v = LocalView.current
        SideEffect { janela?.let { it.setDimAmount(0f); it.setWindowAnimations(0); WindowCompat.getInsetsController(it, v).run { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false } } }
        Box(Modifier.fillMaxSize().pontilhado().navigationBarsPadding().imePadding()) { Sessao(alvo, adiantar0) }
    }
}

@Composable private fun Sessao(alvo: String, adiantar0: Int) {
    val mv = LocalMv.current; val nav = LocalNav.current; val guarda = guardaEstudos(); val ctx = LocalContext.current; val v = LocalView.current
    var s by remember { mutableStateOf<SessaoEstudo?>(null) }; var versao by remember { mutableIntStateOf(0) }
    var adiantar by rememberSaveable { mutableIntStateOf(adiantar0) }; var vez by remember { mutableIntStateOf(0) }
    var feitas by rememberSaveable { mutableIntStateOf(0) }; var certas by rememberSaveable { mutableIntStateOf(0) }; var ms by rememberSaveable { mutableLongStateOf(0) }
    var texto by rememberSaveable { mutableStateOf("") }; var folha by rememberSaveable { mutableStateOf("") }; var acoes by rememberSaveable { mutableStateOf(false) }
    var escrever by remember { mutableStateOf(mv.prefs.getBoolean("estudos.escrever", false)) }
    var trava by remember { mutableLongStateOf(0) } // toque duplo não vira o card e já dá a nota
    var tirado by remember { mutableStateOf<(() -> Unit)?>(null) } // devolve o card adiado, suspenso ou apagado por último
    val voz = remember { Voz(ctx, mv) }
    DisposableEffect(Unit) { onDispose { voz.fechar(); guarda.podar() } }

    LaunchedEffect(vez) {
        val nova = withContext(guarda.fila) {
            val d = guarda.dados(); val agora = System.currentTimeMillis()
            SessaoEstudo(if (alvo == "todos") d.decks.map { it.id } else listOf(alvo), d.decks, d.cards, d.revlog, d.hist, agora, adiantar).also { it.proximo(agora) }
        }
        nova.retomar(feitas, certas, ms); s = nova; versao++
    }
    // edição na própria sessão, desfazer de uma ação ou mudança vinda de outro aparelho
    LaunchedEffect(s) {
        val x = s ?: return@LaunchedEffect; var antes = mv.sincronia.docs.value
        combine(mv.sincronia.docs, guarda.gravou) { d, _ -> d }.collect { d ->
            if (guarda.emDia && listOf("decks", "cards", "revlog", "hist").any { d[it] !== antes[it] }) { antes = d; DadosEstudo(d).let { x.trocarDados(it.decks, it.cards, it.revlog, it.hist) }; x.conferir(System.currentTimeMillis()); versao++ }
        }
    }
    val x = s
    if (x == null) { Column { BarraTela("Estudando", true); Carregando(cor = Cor.azulClaro) }; return }
    versao.let { } // redesenha a cada passo da sessão
    val atual = x.atual; val o = x.opcoes; val nota = x.nota; val card = x.card
    fun passo(op: Operacao) { guarda.gravar(op); tirado = null; feitas = x.feitas; certas = x.certas; ms = x.ms; texto = ""; trava = System.currentTimeMillis(); voz.calar(); versao++ }
    fun falar() { val n = x.nota ?: return; val r = x.atual ?: return; if (o.voz.isEmpty() || (n.txt("t") == "r" && r.o == 1 && !x.virado)) return; voz.falar(textoDaVoz(n, r.o, x.virado), o.voz) }
    fun virar() { if (System.currentTimeMillis() - trava < 250) return; x.virar(); trava = System.currentTimeMillis(); versao++ }
    fun responder(g: Int) {
        if (!x.virado || System.currentTimeMillis() - trava < 250) return
        val c = x.card ?: return; val st = c.int("st"); val r = x.atual!!
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        val op = x.responder(g, System.currentTimeMillis()); passo(op)
        op.find { it.mod == "cards" && it.id == r.nota && it.o == r.o }?.depois?.let { if (g == 1 && st == 2 && it.sim("leech")) mv.avisar("Esse card já foi esquecido ${it.int("lap")} vezes. Vale reescrever ou dividir em dois.") }
    }
    // um Desfazer só: volta a última coisa feita, seja uma resposta ou tirar o card da vez
    fun desfazer() { val t = tirado; if (t != null) t() else if (x.podeDesfazer) passo(x.desfazer(System.currentTimeMillis())) }
    /** Tira o card da vez, com Desfazer que o traz de volta à tela. */
    fun tirar(op: Operacao, r: Ref, aviso: String) {
        passo(op)
        var usado = false
        val voltar = { if (!usado) { usado = true; tirado = null; val volta = op.inversa(); x.voltarPara(r, volta, System.currentTimeMillis()); guarda.gravar(volta); trava = 0; versao++; mv.aviso.value?.let { if (it.texto == aviso) mv.fecharAviso(it) } } }
        tirado = voltar; mv.avisar(aviso, "Desfazer", voltar)
    }
    fun recomecar(novo: Int) { adiantar = novo; folha = ""; acoes = false; vez++ }

    // ler sozinho: a frente quando aparece, ou o outro lado quando a frente é que foi pedida
    LaunchedEffect(atual, x.virado, x.feitas) {
        if (atual == null || nota == null || !o.vozSozinha || o.voz.isEmpty()) return@LaunchedEffect
        val inverso = nota.txt("t") == "r" && atual.o == 1
        if (inverso == x.virado) { delay(200); falar() }
    }

    Column(Modifier.fillMaxSize()) {
        BarraTela(if (alvo == "todos") "Estudando" else x.baralho?.txt("name") ?: "Estudando", true) { if (atual != null) BotaoIcone(Icone.dots, "Ações do card", { acoes = true }, tamanho = 20.dp) }
        Column(Modifier.weight(1f).fillMaxWidth().padding(12.dp).padding(end = 5.dp, bottom = 5.dp).sombraDura().background(Cor.janela).relevo().padding(12.dp), Arrangement.spacedBy(10.dp)) {
            if (atual == null || nota == null || card == null) FimDaSessao(x, tirado != null || x.podeDesfazer, { x.forcar = true; x.proximo(System.currentTimeMillis()); trava = 0; versao++ }, { folha = "mais:$alvo" }, ::desfazer) { nav.voltar() }
            else {
                val resta = x.restam(); val total = x.feitas + resta.total; val feitoAntes = x.feitas
                Row(Modifier.fillMaxWidth().leitura("Card ${feitoAntes + 1} de $total. ${resta.novos} novos, ${resta.aprendendo} aprendendo, ${resta.revisoes} revisões"), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    T("%02d/%d".format(feitoAntes + 1, total), estilo = Letra.terminal, linhas = 1); Barra(feitoAntes / total.toFloat(), Modifier.weight(1f)); ContasHoje(resta)
                }
                val digitar = nota.txt("t") == "y"; val campo = digitar || escrever
                key(atual, x.feitas) { AreaDoCard(nota, atual.o, card.int("st"), x.virado, if (campo) texto.trim() else "", o.tolerancia, x.baralho?.txt("name").takeIf { alvo == "todos" }, Modifier.weight(1f)) }
                if (!x.virado) {
                    if (campo) key(atual, x.feitas) {
                        val foco = remember { FocusRequester() }; LaunchedEffect(Unit) { delay(80); runCatching { foco.requestFocus() } }
                        Campo(texto, { texto = it }, Modifier.focusRequester(foco), dica = if (digitar) "Digite a resposta" else "Escreva a sua resposta", teclado = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done), acoes = KeyboardActions { virar() })
                    }
                    BotaoLargo("Mostrar a resposta", ::virar)
                } else {
                    val prev = remember(atual, x.feitas, versao) { x.previsao(System.currentTimeMillis()) }
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
                        NOTAS_RESPOSTA.forEachIndexed { i, nome -> BotaoAlto({ responder(i + 1) }, Modifier.weight(1f), if (i == 0) Tipo.PERIGO else if (i == 2) Tipo.PRINCIPAL else Tipo.NORMAL, 58.dp, "$nome, volta em ${prev.getOrElse(i) { "" }}") {
                            T(nome, estilo = Letra.barra, linhas = 1); T(prev.getOrElse(i) { "" }, estilo = Letra.miudo, linhas = 1)
                        } }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Botao("Desfazer", ::desfazer, icone = Icone.left, ligado = tirado != null || x.podeDesfazer, descricao = "Desfazer a última ação")
                    if (!digitar) Botao("Escrever", { escrever = !escrever; mv.prefs.edit { putBoolean("estudos.escrever", escrever) }; if (!escrever) texto = "" }, apertado = escrever, tipo = if (escrever) Tipo.PRINCIPAL else Tipo.NORMAL, descricao = "Escrever a resposta antes de ver")
                    if (o.voz.isNotEmpty() && (x.virado || !(nota.txt("t") == "r" && atual.o == 1))) Botao(null, ::falar, icone = Icone.voice, descricao = "Ouvir o card")
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) { AvisoDaTela(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 58.dp, start = 12.dp, end = 16.dp)) }

    if (acoes && atual != null && nota != null) Folha("AÇÕES DO CARD", { acoes = false }) {
        fun ir(f: () -> Unit) { acoes = false; f() }
        Column {
            ItemMenu("Editar", Icone.note, { ir { folha = "card:${nota.id}" } })
            ItemMenu(if (nota.sim("fl")) "Desmarcar" else "Marcar para rever", Icone.star, { ir { guarda.gravarComVolta(marcarNota(nota), if (nota.sim("fl")) "Marca tirada" else "Card marcado") } })
            ItemMenu("Deixar para amanhã", Icone.cal, { ir { tirar(x.adiar(System.currentTimeMillis()), atual, "Volta amanhã") } })
            ItemMenu("Suspender", Icone.lock, { ir { tirar(x.suspender(System.currentTimeMillis()), atual, "Card suspenso") } })
            ItemMenu("Detalhes", Icone.eye, { ir { folha = "detalhes:${nota.id}:${atual.o}" } })
            ItemMenu("Apagar", Icone.trash, { ir {
                val onde = guarda.dados().cards.indexOfFirst { it.id == nota.id }
                tirar(x.apagar(System.currentTimeMillis(), onde), atual, "Card apagado")
            } })
        }
    }
    FolhasEstudo(folha, { folha = it }, { a -> recomecar(a.substringAfter(':', "").toIntOrNull() ?: 0) })
}

/** O cartão branco: a situação, a frente e, depois de virar, o que você escreveu e a resposta. */
@Composable private fun AreaDoCard(n: kotlinx.serialization.json.JsonObject, o: Int, st: Int, virado: Boolean, escrito: String, tolerancia: String, baralho: String?, modifier: Modifier) {
    val rolagem = rememberScrollState()
    BoxWithConstraints(modifier.fillMaxWidth().background(Cor.campo).relevo(true).padding(2.dp)) {
        val alto = maxHeight
        LaunchedEffect(virado) { if (virado) { delay(60); if (rolagem.maxValue > 0) rolagem.animateScrollTo(rolagem.maxValue) } }
        Column(Modifier.fillMaxWidth().verticalScroll(rolagem).heightIn(min = alto).padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (n.sim("fl")) Pixel(Icone.star, 14.dp, Cor.azul, descricao = "marcado")
                Etiqueta(listOfNotNull(baralho?.let { encurtarTexto(it, 24) }, SITUACOES.getOrElse(st) { "novo" }).joinToString(" · "))
            }
            Spacer(Modifier.weight(1f))
            FaceDoCard(frenteDe(n, o), Modifier.fillMaxWidth())
            if (virado) {
                Dobra()
                if (n.txt("t") == "y") RespostaDigitada(escrito, semMarcas(n.txt("b")), tolerancia)
                else {
                    if (escrito.isNotEmpty()) Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) { Etiqueta("você escreveu", fundo = Cor.azul); T(escrito, estilo = letraDoCard(escrito).let { if (escrito.length <= 40) Letra.titulo else it }, alinhar = TextAlign.Center) }
                    FaceDoCard(versoDe(n, o), Modifier.fillMaxWidth())
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

/** Os dois textos, um sob o outro, com as letras que diferem destacadas; a tolerância do baralho decide o que conta como diferença. */
@Composable private fun RespostaDigitada(escrito: String, verso: String, tolerancia: String) {
    val c = remember(escrito, verso, tolerancia) { comparar(escrito, verso, tolerancia) }
    val d = remember(c) { if (c.tipo == "quase" || c.tipo == "diferente") diferenca(escrito, c.resposta) else null }
    fun pintar(l: List<Pair<String, Boolean>>, estilo: SpanStyle): AnnotatedString = buildAnnotatedString { for ((t, igual) in l) if (igual) append(t) else withStyle(estilo) { append(t) } }
    @Composable fun linha(rotulo: String, t: AnnotatedString, azul: Boolean = false) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
        Etiqueta(rotulo, fundo = if (azul) Cor.azul else Color.Transparent)
        androidx.compose.foundation.text.BasicText(t, style = letraDoCard(t.text).copy(color = Cor.texto, textAlign = TextAlign.Center))
    }
    if (escrito.isNotEmpty()) linha("você digitou", d?.let { pintar(it.digitado, SpanStyle(background = Cor.ambar)) } ?: AnnotatedString(escrito), true)
    linha("resposta", d?.let { pintar(it.certo, SpanStyle(color = Cor.azul, textDecoration = TextDecoration.Underline)) } ?: AnnotatedString(c.resposta))
    if (c.resposta != verso.trim().replace(Regex("\\s+"), " ")) T(verso.trim(), cor = Cor.apagado, alinhar = TextAlign.Center)
}

@Composable private fun ColumnScope.FimDaSessao(x: SessaoEstudo, podeDesfazer: Boolean, continuar: () -> Unit, mais: () -> Unit, desfazer: () -> Unit, fechar: () -> Unit) {
    minutoAgora(); val agora = System.currentTimeMillis(); val prox = x.proximoAprender; val amanha = remember(x.feitas) { x.amanha(agora) }
    Column(Modifier.weight(1f).fillMaxWidth().background(Cor.campo).relevo(true).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Rami(if (x.feitas > 0) Humor.comemorando else Humor.dormindo, 96.dp)
        T(if (x.feitas > 0) "Por agora é só." else "Nada para revisar agora.", estilo = Letra.titulo, alinhar = TextAlign.Center)
        if (x.feitas > 0) T("${x.feitas} ${plural(x.feitas, "resposta")} · ${Math.round(x.certas * 100.0 / x.feitas)}% de acertos · ${maxOf(1, Math.round(x.ms / 60000.0))} min", estilo = Letra.terminal, alinhar = TextAlign.Center)
        if (prox != null) T("${x.aprendendo} ${plural(x.aprendendo, "card em aprendizado volta", "cards em aprendizado voltam")} " + if (prox <= agora) "agora." else "em ${rotuloMinutos((prox - agora) / MINUTO.toDouble())}.", cor = Cor.apagado, alinhar = TextAlign.Center)
        if (amanha > 0) T("Amanhã: $amanha ${plural(amanha, "revisão", "revisões")}.", cor = Cor.apagado, alinhar = TextAlign.Center)
    }
    if (prox != null) BotaoLargo("Estudar os que faltam", continuar)
    BotaoLargo("Fechar", fechar, tipo = if (prox != null) Tipo.NORMAL else Tipo.PRINCIPAL)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (podeDesfazer) Botao("Desfazer", desfazer, icone = Icone.left, descricao = "Desfazer a última ação"); Botao("Estudar mais", mais, icone = Icone.plus) }
}
