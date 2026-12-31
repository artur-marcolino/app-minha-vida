package app.minhavida.novo.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import app.minhavida.dados.*
import app.minhavida.novo.agenda.abrirFora
import app.minhavida.novo.base.*
import app.minhavida.novo.pc.MesaPc
import app.minhavida.novo.pc.prendeFoco
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import java.io.File

/* Uma página HTML da conversa, já funcionando, na tela inteira. Quem a mostra é o motor do aparelho (MotorDaPagina: PaginaNoCelular.kt e PaginaPc.kt), sempre trancado: as regras são as de nucleo/Pagina.kt. */

/** O que o motor conta. LINK: ele tocou num link, já conferido. CAIU: não abriu ou parou, com a frase para ele. */
internal enum class DaPagina { PRONTA, LINK, VOLTAR, CAIU }
/** Nas provas de tela, um motor de mentira no lugar do de verdade. */
internal var motorDeProva: (@Composable (File, Boolean, Modifier, (DaPagina, String) -> Unit) -> Unit)? = null

/** rede: a internet vale só para esta vez; fechou a página, volta a desligada. vez: muda para recarregar. */
@Stable internal class PaginaAberta(val cs: Conversas, val q: ArquivoConversa) {
    var codigo by mutableStateOf(false); var rede by mutableStateOf(false); var vez by mutableIntStateOf(0); var caiu by mutableStateOf<String?>(null); var pede by mutableStateOf(false); var tentativa by mutableIntStateOf(0)
    /** Celular: tira o cursor da página antes de ela sair. Senão o Android o devolve à caixa da conversa, escondida atrás, e abre o teclado. */ var solta: () -> Unit = {}
    fun recarregar() { solta(); caiu = null; codigo = false; vez++ }
    fun verCodigo() { solta(); codigo = true }
    fun internet(v: Boolean) { rede = v; recarregar() }
}
private sealed interface Chegou { class Sim(val f: File) : Chegou; class Nao(val m: String) : Chegou }

@Composable internal fun CorpoDaPagina(p: PaginaAberta, modifier: Modifier, comeca: Boolean, topoDoCodigo: Dp, meio: Dp, faixa: Boolean, aviso: (String) -> Unit, voltar: () -> Unit) {
    val ctx = LocalContext.current
    val a by produceState<Chegou?>(null, p.q.id, p.tentativa) { value = null; value = try { val f = p.cs.anexador.baixar(p.q); p.pede = withContext(Dispatchers.IO) { pedeInternet(f.readText()) }; Chegou.Sim(f) } catch (e: CancellationException) { throw e } catch (e: Exception) { Chegou.Nao(if (e is SemRede || e is ErroServidor) e.message!! else "Não consegui abrir a página.") } }
    fun ouve(q: DaPagina, s: String) { when (q) { DaPagina.PRONTA -> {}; DaPagina.CAIU -> p.caiu = s; DaPagina.VOLTAR -> voltar(); DaPagina.LINK -> linkDaPagina(s)?.let { if (!abrirFora(ctx, it)) aviso("Não consegui abrir o navegador.") } } }
    Column(modifier) {
        val x = a; val caiu = p.caiu
        when {
            p.codigo -> Box(Modifier.weight(1f).fillMaxWidth()) { TextoDoArquivo(p.cs, p.q, topoDoCodigo, meio) }
            x == null || !comeca -> Demorando { Esqueleto(6, Modifier.padding(start = meio, end = meio, top = topoDoCodigo)) }
            x is Chegou.Nao -> Recado(x.m, "Tentar", Modifier.padding(start = meio, end = meio, top = topoDoCodigo)) { p.tentativa++ }
            caiu != null -> Vazio("A página não abriu", caiu, Modifier.padding(start = meio, end = meio, top = topoDoCodigo + 80.dp), "Tentar de novo") { p.recarregar() }
            x is Chegou.Sim -> key(p.vez, p.rede) { val m = Modifier.weight(1f).fillMaxWidth().background(Color.White); motorDeProva?.invoke(x.f, p.rede, m, ::ouve) ?: MotorDaPagina(x.f, p.rede, m, ::ouve) }
        }
        if (faixa && p.pede && !p.rede && !p.codigo && caiu == null) Recado("Esta página busca coisas na internet.", "Permitir", Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { p.internet(true) }
    }
}

/** No celular: voltar, o nome, recarregar e as opções em cima; o resto da tela é da página. */
@Composable internal fun TelaPagina(t: TelaViva, cs: Conversas, q: ArquivoConversa, fazer: (suspend () -> Unit) -> Unit, salvar: () -> Unit) {
    val ctx = LocalContext.current; val c = t.casca; val p = remember(q.id) { PaginaAberta(cs, q) }; val topo = topoDaTela(); val foco = LocalFocusManager.current; p.solta = { foco.clearFocus(true) }; if (!t.naFrente) LaunchedEffect(Unit) { p.solta() }
    t.UsaAlto(AltoDaTela(ponto = false, esquerda = BotaoAlto(Icone.arrowLeft, "Voltar") { c.voltar() }, direita = listOf(BotaoAlto(Icone.arrowClockwise, "Recarregar") { p.recarregar() }, BotaoAlto(Icone.dotsThree, "Opções da página") {
        c.opcoes(q.nome, listOf(
            if (p.codigo) Opcao(Icone.browser, "Ver a página") { p.codigo = false } else Opcao(Icone.code, "Ver código") { p.verCodigo() },
            Opcao(Icone.arrowUpRight, "Abrir no navegador") { fazer { ctx.startActivity(cs.anexador.abrirFora(q)) } },
            if (p.rede) Opcao(Icone.wifiSlash, "Desligar a internet") { p.internet(false) } else Opcao(Icone.wifiHigh, "Permitir internet", apoio = "Só enquanto ela estiver aberta") { p.internet(true) },
            Opcao(Icone.shareNetwork, "Compartilhar") { fazer { ctx.startActivity(cs.anexador.compartilhar(q)) } }, Opcao(Icone.downloadSimple, "Salvar") { salvar() }))
    })))
    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.fillMaxWidth().height(topo + 62.dp).padding(start = 76.dp, end = 132.dp, top = topo + 6.dp, bottom = 8.dp), Alignment.CenterStart) { T(q.nome, Modifier.semantics { heading() }, Letra.forte, linhas = 1) }
        CorpoDaPagina(p, Modifier.weight(1f).fillMaxWidth().navigationBarsPadding(), t.assentada, 8.dp, 24.dp, true, { c.aviso(it) }) { c.voltar() }
    }
}

/** No computador: por cima da mesa inteira. Os botões têm nome escrito porque a página é uma janela do sistema, e uma dica ou um aviso ficaria embaixo dela. */
internal fun abrirPagina(m: MesaPc, cs: Conversas, q: ArquivoConversa) { m.porCima = { PaginaNaMesa(m, cs, q) } }
@Composable private fun PaginaNaMesa(m: MesaPc, cs: Conversas, q: ArquivoConversa) {
    val ctx = LocalContext.current; val e = rememberCoroutineScope(); val p = remember(q.id) { PaginaAberta(cs, q) }; var recado by remember { mutableStateOf("") }; LaunchedEffect(recado) { if (recado.isNotEmpty()) { delay(5000); recado = "" } }
    fun fechar() { m.porCima = null; m.devolveFoco() }
    fun fazer(f: suspend () -> Unit) { e.launch { try { f() } catch (x: CancellationException) { throw x } catch (x: Exception) { recado = if (x is SemRede || x is ErroServidor) x.message!! else "Não consegui abrir o arquivo." } } }
    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(q.tipo.ifEmpty { "text/html" })) { u -> if (u != null) fazer { cs.anexador.salvar(q, u); recado = "Arquivo salvo" } }
    Column(Modifier.fillMaxSize().background(Cor.bg).semantics { paneTitle = q.nome; isTraversalGroup = true }.prendeFoco().pointerInput(Unit) { detectTapGestures { } }) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
            Botao("Voltar", ::fechar, tom = Tom.TEXTO, icone = Icone.arrowLeft, altura = 44.dp)
            T(q.nome, Modifier.weight(1f).padding(horizontal = 10.dp).semantics { heading() }, Letra.forte, linhas = 1)
            S(recado.ifEmpty { if (p.pede && !p.rede && !p.codigo) "Esta página busca coisas na internet." else "" }, Modifier.padding(end = 6.dp), linhas = 1)
            if (p.rede) Botao("Desligar a internet", { p.internet(false) }, tom = Tom.TEXTO, icone = Icone.wifiSlash, altura = 44.dp) else Botao("Permitir internet", { p.internet(true) }, tom = if (p.pede) Tom.NEUTRO else Tom.TEXTO, icone = Icone.wifiHigh, altura = 44.dp)
            Botao("Recarregar", { p.recarregar() }, tom = Tom.TEXTO, icone = Icone.arrowClockwise, altura = 44.dp)
            if (p.codigo) Botao("Ver a página", { p.codigo = false }, tom = Tom.TEXTO, icone = Icone.browser, altura = 44.dp) else Botao("Ver código", { p.codigo = true }, tom = Tom.TEXTO, icone = Icone.code, altura = 44.dp)
            Botao("Abrir no navegador", { fazer { ctx.startActivity(cs.anexador.abrirFora(q)) } }, tom = Tom.TEXTO, icone = Icone.arrowUpRight, altura = 44.dp)
            Botao("Salvar", { salvar.launch(q.nome) }, tom = Tom.TEXTO, icone = Icone.downloadSimple, altura = 44.dp)
        }
        CorpoDaPagina(p, Modifier.weight(1f).fillMaxWidth(), true, 16.dp, 28.dp, false, { recado = it }, ::fechar)
    }
}
