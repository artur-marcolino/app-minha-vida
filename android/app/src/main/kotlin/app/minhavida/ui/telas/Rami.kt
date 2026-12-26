package app.minhavida.ui.telas

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime

/** Letra do terminal da conversa (VT323 19). */
internal val Vt = Letra.terminal.copy(fontSize = 19.sp, lineHeight = 24.sp)
internal val CorHermes = Color(0xFFDADBFF); internal val CorHermesNome = Color(0xFF8F91FF)

/** arg: "" entrada, "lista" conversas, "agentes" lista de agentes, "agente:id" um deles, "nova" (envia o texto de rami.enviar), "voz" (já ditando) ou "conversa:id". */
@Composable fun TelaRami(arg: String) {
    val cs = Conversas.de(LocalContext.current)
    when { arg == "lista" -> TelaConversas(cs); arg == "agentes" -> TelaAgentes(cs); arg.startsWith("agente:") -> TelaAgente(cs, arg.substringAfter(':')); else -> TelaConversa(cs, arg) }
}

/** O que as peças da conversa precisam para agir. */
internal class Acoes(val cs: Conversas, val c: ConversaAberta, val ver: (ArquivoConversa) -> Unit, val menu: (Turno) -> Unit, val refazer: (Turno) -> Unit, val abrirTrabalho: (String) -> Unit)

@Composable private fun TelaConversa(cs: Conversas, arg: String) {
    val nav = LocalNav.current; val mv = LocalMv.current; val vida = LocalLifecycleOwner.current; val lugar = LocalLugar.current
    val id = arg.substringAfter("conversa:", ""); val c = remember(cs, id) { cs.aberta(id, lugar.gaveta) }
    val lista = rememberLazyListState()
    var vendo by remember { mutableStateOf<ArquivoConversa?>(null) }; var menuDe by remember { mutableStateOf<String?>(null) }
    var opcoes by rememberSaveable { mutableStateOf(false) }
    val aoCriar = { novo: String -> if (nav.atual == Rota(Area.RAMI, arg)) { if (arg.isEmpty()) nav.ir(Area.RAMI, "conversa:$novo") else nav.trocar(Area.RAMI, "conversa:$novo") } }
    // depois de abrir por "voz", a rota vira "nova": voltar para cá não começa outro ditado
    val microfone = pedirMicrofone(c, { if (arg == "voz" && nav.atual == Rota(Area.RAMI, "voz")) nav.trocar(Area.RAMI, "nova") }) { cs.ditar(c) }
    val gravar = pedirMicrofone(c, {}) { cs.gravar(c) }
    val conversar = pedirMicrofone(c, {}) { cs.conversarPorVoz(c) }

    DisposableEffect(c) {
        cs.aVista += c
        if (arg.isNotEmpty()) cs.lembrarAberta(id.ifEmpty { null })
        onDispose { cs.sairDaTela(c) }
    }
    LaunchedEffect(c, vida) {
        vida.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { while (true) { cs.lerStatus(); delay(60_000) } }; launch { if (cs.opcoes == null) cs.lerPref() } // o uso do plano muda enquanto a conversa está aberta
            if (id.isNotEmpty()) cs.vigiar(c) else { cs.carregarLista(); if (arg.isEmpty()) { cs.aRetomar()?.let { if (nav.atual == Rota(Area.RAMI)) nav.ir(Area.RAMI, "conversa:$it") }; cs.vigiarLista() } }
        }
    }
    LaunchedEffect(Unit) {
        if (arg == "voz") microfone()
        // a chave some antes do envio: é ela que garante uma vez só
        if (arg == "nova") mv.prefs.getString("rami.enviar", null)?.let { t -> mv.prefs.edit { remove("rami.enviar") }; if (t.isNotBlank()) cs.enviarDaHoje(t, aoCriar) }
    }

    val acoes = remember(c) { Acoes(cs, c, { vendo = it }, { menuDe = it.id }, { t ->
        // a pergunta desta resposta volta para o campo, sem enviar e sem apagar o que já foi escrito
        val p = perguntaDe(c, t); val atual = c.texto.trim()
        if (atual.isNotEmpty() && atual != p) c.recado = Recado("Já existe texto no campo. Envie ou limpe antes de carregar outra pergunta.") else { c.escrever(p); c.recado = Recado("Pergunta no campo. Revise antes de enviar.", false) }
    }, { nav.ir(Area.RAMI, (if (cs.una) "agente:" else "conversa:") + it) }) }

    val voz = cs.porVoz?.takeIf { it.c === c }; SideEffect { voz?.aoCriar = aoCriar }
    if (voz != null) { TelaVoz(cs, voz, acoes); vendo?.let { VerArquivo(cs, it) { vendo = null } }; return }
    val aoLado = lugar.agentesAoLado(); val unica = lugar.fechar() == null
    Column(Modifier.fillMaxSize().imePadding()) {
        // no celular o nome da conversa fica com o espaço todo: a barra tem três botões
        BarraTela(if (id.isEmpty()) "RAMI.SYS" + if (cs.una) "" else " · conversa" else if (cs.una && (!aoLado || !unica)) c.titulo else "RAMI.SYS · ${c.titulo}", id.isNotEmpty() || arg.isNotEmpty(), Faixa.RAMI) {
            if (cs.una && !aoLado) BotaoIcone(Icone.bolt, "Agentes", { nav.ir(Area.RAMI, "agentes") }, tamanho = 20.dp)
            BotaoIcone(Icone.menu, "Conversas", { nav.ir(Area.RAMI, "lista") }, tamanho = 20.dp)
            if (id.isEmpty()) BotaoIcone(Icone.search, "Buscar ou criar", { nav.ir(Area.BUSCA) }, tamanho = 20.dp) else BotaoIcone(Icone.dots, "Opções da conversa", { opcoes = true }, tamanho = 20.dp)
        }
        LinhaDoPlano(cs) { nav.ir(Area.PLANOS) }
        CompositionLocalProvider(LocalCor provides Cor.ciano, LocalUna provides cs.una) {
            Mensagens(cs, c, lista, acoes, Modifier.weight(1f)) {
                LinhaDoSistema()
                if (arg.isEmpty()) Entrada(cs)
            }
        }
        Escrita(cs, c, microfone, gravar, conversar, aoCriar) { l -> if (l.size == 1) ({ nav.ir(Area.RAMI, "agente:${l[0]}") }) else if (aoLado) null else ({ nav.ir(Area.RAMI, "agentes") }) }
    }
    vendo?.let { VerArquivo(cs, it) { vendo = null } }
    menuDe?.let { m -> val t = c.turnos.find { it.id == m }; if (t != null) MenuDaResposta(acoes, t) { menuDe = null } else SideEffect { menuDe = null } }
    if (opcoes) MenuDaConversa(cs, c, { opcoes = false }, { vendo = it }) { opcoes = false; nav.voltar() }
}

internal fun perguntaDe(c: ConversaAberta, t: Turno): String { if (t.noticia) return ""; val i = c.turnos.indexOfFirst { it.id == t.id }; return if (i <= 0) "" else c.turnos.take(i).lastOrNull { it.dono }?.let { semMarcadores(it.texto) } ?: "" }
internal fun copiar(ctx: Context, t: String) = ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("conversa", t))

/** Pede o microfone só na hora de usar. depois roda com ou sem permissão. */
@Composable private fun pedirMicrofone(c: ConversaAberta, depois: () -> Unit, gravar: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) gravar() else c.recado = Recado("Sem permissão para usar o microfone." + if (NO_COMPUTADOR) "" else " Libere em Configurações, Apps, Minha Vida, Permissões."); depois() }
    return { if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { gravar(); depois() } else pedir.launch(Manifest.permission.RECORD_AUDIO) }
}

@Composable private fun LinhaDoSistema() {
    val h = hojeAgora(); val m = minutoAgora()
    T("RAMI.SYS v1.0 · ${SEMANA[h.dow].take(3)} %02d/%02d ".format(h.dayOfMonth, h.monthValue) + m, estilo = Vt, cor = Cor.lilas)
}

/** Sem conversa aberta: a saudação e as três últimas. */
@Composable private fun Entrada(cs: Conversas) {
    val nav = LocalNav.current; val h = hojeAgora(); val nome = LocalMv.current.eu.collectAsState().value?.txt("name").orEmpty().substringBefore(' ')
    val s = when (LocalTime.now().hour) { in 5..11 -> "Bom dia"; in 12..17 -> "Boa tarde"; else -> "Boa noite" }
    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(2.dp)) {
        Row { Nome(RAMI); T("$s${if (nome.isEmpty()) "" else ", $nome"}. Em que posso ajudar?", estilo = Vt.copy(shadow = brilho(Cor.rosa)), cor = Cor.rosa) }
        val l = cs.lista
        if (l == null) { if (cs.erroLista.isNotEmpty()) T("[ERRO] ${cs.erroLista}", Modifier.padding(top = 12.dp), Vt, Cor.ambar) }
        else if (l.isNotEmpty()) {
            Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T("[CONVERSAS RECENTES]", estilo = Vt, cor = Cor.lilas); Etiquetinha("ver todas") { nav.ir(Area.RAMI, "lista") } }
            for (x in recentesDaEntrada(l)) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { nav.ir(Area.RAMI, "conversa:${x.id}") }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                T(">", Modifier.padding(start = 6.dp), Vt); T(x.titulo, Modifier.weight(1f), Vt.copy(shadow = brilho(Cor.ciano)), linhas = 1)
                if (x.ativa) MarcaNoTerminal(x) else T(quandoConversa(x.quando, h), estilo = Vt, cor = Cor.lilas, linhas = 1)
            }
        }
    }
}

/* ---------- mensagens ---------- */
/**
 * A lista só acompanha o texto que chega se o dono está no fim dela. Quem subiu para ler não é puxado de volta: aparece o
 * botão de descer.
 */
@Composable private fun Mensagens(cs: Conversas, c: ConversaAberta, lista: LazyListState, acoes: Acoes, modifier: Modifier, topo: @Composable ColumnScope.() -> Unit) {
    var grudada by remember(c) { mutableStateOf(true) }
    val turnos = c.turnos; val viva = c.viva; val e = rememberCoroutineScope()
    val antigas = remember(turnos, viva == null) { turnos.flatMapIndexed { i, t -> itensDoTurno(t, i, viva == null && i == turnos.lastIndex) } }
    val vivas = remember(viva, turnos.size) { viva?.let { itensDoTurno(it, turnos.size, true) }.orEmpty() }
    val total = 1 + antigas.size + vivas.size + 1
    val dedo = remember(lista) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) { if (consumed.y > 0) grudada = false else if (!lista.canScrollForward) grudada = true }
                return Offset.Zero
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity { if (!lista.canScrollForward) grudada = true; return Velocity.Zero }
        }
    }
    // no mesmo quadro em que o conteúdo cresce, sem piscar
    LaunchedEffect(antigas, vivas, grudada) { if (grudada && total > 2) lista.requestScrollToItem(total - 1) }
    // teclado, barra de escrita, imagem que terminou de carregar
    LaunchedEffect(lista) { snapshotFlow { lista.layoutInfo.viewportSize to lista.canScrollForward }.collect { if (grudada && lista.canScrollForward) lista.requestScrollToItem(maxOf(0, lista.layoutInfo.totalItemsCount - 1)) } }
    LaunchedEffect(c.envios) { grudada = true }

    Box(modifier.fillMaxWidth().telaTerminal()) {
        ComMargemDePagina { m -> LazyColumn(Modifier.fillMaxSize().nestedScroll(dedo), lista, PaddingValues(start = 14.dp + m, top = 12.dp, end = 14.dp + m)) {
            item("topo") { Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), content = topo) }
            items(antigas, { it.chave }, { it::class }) { ItemDaLinha(it, acoes) }
            items(vivas, { it.chave }, { it::class }) { ItemDaLinha(it, acoes) }
            item("fim") {
                Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                    if (turnos.isEmpty() && viva == null && c.id.isNotEmpty()) when {
                        c.erro.isNotEmpty() -> { T("[ERRO] ${c.erro}", Modifier.padding(top = 8.dp), Vt, Cor.ambar); Botao("Tentar de novo", { e.launch { cs.carregar(c); cs.conferir(c) } }) }
                        !c.carregada -> Carregando("Carregando mensagens", Cor.lilas)
                        else -> T("Comece a conversar com a Rami.", Modifier.padding(top = 8.dp), Vt, Cor.lilas)
                    }
                    if (cs.una) PedidosDosAgentes(cs, c)
                }
            }
        } }
        if (!grudada && lista.canScrollForward) {
            Box(Modifier.align(Alignment.BottomEnd).padding(12.dp).size(48.dp).background(Cor.janela).relevo().clickable(role = Role.Button) { grudada = true; e.launch { lista.scrollToItem(maxOf(0, lista.layoutInfo.totalItemsCount - 1)) } }.semantics { contentDescription = "Ir para a mensagem mais recente" }, Alignment.Center) {
                Pixel(Icone.left, 18.dp, Cor.texto, Giro.BAIXO)
                if (viva != null) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(8.dp).background(Cor.rosa))
            }
        }
    }
}

/* ---------- menus da resposta ---------- */
private val FERRAMENTAS = mapOf(
    "terminal" to "computador", "bash" to "computador", "shell" to "computador", "skill_view" to "guia", "browser_cdp" to "página", "read_file" to "leitura de arquivo", "write_file" to "escrita de arquivo", "edit_file" to "edição de arquivo",
    "patch" to "edição de arquivo", "search_files" to "busca em arquivos", "list_files" to "arquivos", "browser_exec" to "navegador", "browser_navigate" to "navegador", "browser_snapshot" to "navegador", "browser_click" to "navegador",
    "web_search" to "pesquisa", "web_extract" to "leitura de página", "fetch" to "web", "memory" to "memória", "execute_code" to "análise", "delegate_task" to "subagente", "schedule_cronjob" to "agendamento", "vision_analyze" to "imagem",
)
@Composable private fun MenuDaResposta(a: Acoes, t: Turno, fechar: () -> Unit) {
    var custoAberto by rememberSaveable { mutableStateOf(false) }; val ctx = LocalContext.current; val cs = a.cs; val k = t.custo
    val texto = semMarcadores(t.texto); val pergunta = perguntaDe(a.c, t); val usou = t.ferramentas.map { FERRAMENTAS[it] ?: "apoio" }.distinct(); val valor = custo(k?.num("usd"))
    if (custoAberto && k != null) Folha("CUSTO.DAT", fechar) {
        T(valor, estilo = Letra.titulo)
        Column {
            for ((n, v) in listOfNotNull("Modelo" to k.txt("modelo"), "Entrada" to tokens(k.num("entrada")) + " tokens", ("Cache lido" to tokens(k.num("cacheLido")) + " tokens").takeIf { (k.num("cacheLido") ?: 0.0) > 0 }, ("Cache gravado" to tokens(k.num("cacheGravado")) + " tokens").takeIf { (k.num("cacheGravado") ?: 0.0) > 0 },
                "Saída" to tokens(k.num("saida")) + " tokens", ("Total desta conversa" to custo(a.c.custoTotal)).takeIf { a.c.custoTotal > 0 })) Linha { T(n, Modifier.weight(1f)); T(v, cor = Cor.apagado) }
        }
        T("Quanto esta resposta custaria pagando a API. Não é cobrança: você usa o seu plano.", estilo = Letra.miudo, cor = Cor.apagado)
    } else Folha("RESPOSTA.MNU", fechar) {
        T(listOfNotNull(t.em?.let { em -> diaDe(em).let { d -> (if (d == hojeAgora()) "" else "%02d/%02d ".format(d.dayOfMonth, d.monthValue)) + horaDe(em) } }, if (usou.isEmpty()) null else "usou ${usou.joinToString(", ")}").joinToString(" · "), estilo = Letra.miudo, cor = Cor.apagado)
        Column {
            if (texto.isNotEmpty()) ItemMenu("Copiar resposta", Icone.note, { copiar(ctx, texto); a.c.recado = Recado("Copiado", false); fechar() })
            if (pergunta.isNotEmpty()) ItemMenu("Editar pergunta e mandar de novo", Icone.sync, { a.refazer(t); fechar() })
            if (texto.isNotEmpty()) ItemMenu(if (cs.leitor.lendo == t.id) "Parar leitura" else "Ouvir resposta", Icone.voice, { cs.leitor.ler(t.id, t.texto); fechar() })
            if (valor.isNotEmpty()) ItemMenu("Custo estimado", Icone.coin, { custoAberto = true }, valor)
        }
    }
}
