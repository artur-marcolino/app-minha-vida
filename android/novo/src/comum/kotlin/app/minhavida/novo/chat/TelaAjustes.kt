package app.minhavida.novo.chat

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.minhavida.App
import app.minhavida.BuildConfig
import app.minhavida.avisos.Avisos
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Quem a pessoa vê quando o servidor recusa uma mudança. */
private val NOMES = mapOf("notes" to "notas", "events" to "compromissos", "tasks" to "tarefas", "tx" to "lançamentos", "bills" to "contas fixas", "habits" to "hábitos", "decks" to "baralhos", "cards" to "cards", "revlog" to "resumo do estudo", "hist" to "histórico do estudo", "zzz" to "ZZZ", "bank" to "banco", "prefs" to "preferências")

@Composable internal fun TelaAjustes(t: TelaViva, pc: Boolean = false) {
    val ctx = LocalContext.current; val app = ctx.applicationContext as App; val mv = LocalMv.current; val cs = Conversas.de(ctx); val c = t.casca; val a = LocalAparencia.current; val e = mv.escopo; val v = vibrador()
    val eu by mv.eu.collectAsState(); val sit by mv.sincronia.situacao.collectAsState(); val pend by mv.sincronia.pendentes.collectAsState(); val google by mv.google.estado.collectAsState(); val oculto by mv.oculto.collectAsState()
    LaunchedEffect(Unit) { launch { cs.lerStatus() }; launch { cs.porta.ler() }; if (google == EstadoGoogle.CARREGANDO) mv.google.atualizar() }

    /* avisos */
    var avisos by remember { mutableStateOf(mv.prefs.getBoolean("avisos", Avisos.DE_FABRICA) && Avisos.permitido(ctx)) }
    fun ligar() { mv.prefs.edit().putBoolean("avisos", true).apply(); avisos = true; e.launch { Avisos.registrar(app)?.let { c.aviso(it) } } }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) ligar() else c.aviso("O Android está bloqueando os avisos deste app.", "Abrir") { runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } }
    fun mudarAvisos(on: Boolean) { if (!on) { mv.prefs.edit().putBoolean("avisos", false).apply(); avisos = false; e.launch { Avisos.desligar(app) } } else if (Avisos.permitido(ctx)) ligar() else if (Build.VERSION.SDK_INT >= 33) pedir.launch(Manifest.permission.POST_NOTIFICATIONS) }

    /* versão */
    val versao = remember { EstadoDaVersao(mv) }; LaunchedEffect(versao) { versao.procurar() }
    val copia = copiaDeSeguranca(c); val dedo = remember { Dedo() }

    val textoGoogle = when (google) { EstadoGoogle.OK -> "ligado"; EstadoGoogle.CARREGANDO -> "lendo"; EstadoGoogle.CONECTAR -> "ligar"; EstadoGoogle.FALHOU -> "sem conexão" }
    fun tocaGoogle() { if (google == EstadoGoogle.CONECTAR) { if (!abrirLogin(ctx, mv)) c.aviso("Este aparelho não tem navegador para isso.") } else e.launch { mv.google.atualizar(true); if (mv.google.estado.value == EstadoGoogle.OK) c.aviso("Google Agenda em dia", ms = 2200) else if (mv.google.estado.value == EstadoGoogle.FALHOU) c.aviso("Não consegui falar com o Google Agenda.") } }
    val copiado = mv.prefs.getLong("novo.copia", 0).takeIf { it > 0 }?.let { quandoConversa(it, mv.hoje.value) }.orEmpty(); val planoAgora = mostradorDoPlano(cs.status?.get("uso").obj(), System.currentTimeMillis()).marcas.firstOrNull()?.pct
    if (pc) return MolduraDosAjustes(t, listOf<@Composable () -> Unit>({
        Bloco("Conta") { LinhaLista(eu?.txt("name").orEmpty().ifEmpty { "Conta" }, fim = { T(eu?.txt("email").orEmpty(), Modifier.widthIn(max = 210.dp), cor = Cor.t2, linhas = 1) }, aoTocar = null); LinhaDeAjuste("Google Agenda", textoGoogle, google == EstadoGoogle.CONECTAR, aoTocar = ::tocaGoogle); Sincronizar(c, sit, pend)
            LinhaLista("Sair", fim = { Ic(Icone.signOut, 20.dp, Cor.t2) }) { pedirParaSair(c, mv, false) }; LinhaLista("Sair de todos os aparelhos") { pedirParaSair(c, mv, true) } }
        Bloco("Cópia de segurança") { LinhaDeAjuste("Salvar uma cópia", copiado) { copia.salvar() }; LinhaDeAjuste("Restaurar uma cópia", "") { copia.restaurar() } }
        Bloco("Este programa") { LinhaDaVersao(versao, c) }
    }, {
        Bloco("Aparência") {
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).then(dedo.ouve()), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T("Tema", Modifier.weight(1f)); Abas(listOf("Claro", "Escuro"), if (Cor.escuro) 1 else 0, Modifier.width(206.dp)) { a.mudarTema(if (it == 0) TemaEscolhido.CLARO else TemaEscolhido.ESCURO, dedo.onde()) } }
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T("Letra", Modifier.weight(1f)); Abas(listOf("Média", "Grande"), if (a.letra > 1f) 1 else 0, Modifier.width(206.dp)) { a.mudarLetra(if (it == 1) 1.3f else 1f) } }
            LinhaChave("Esconder valores", oculto) { mv.ocultar(it) }
        }
        Bloco("Rami") {
            CaixaUnica(c, cs)
            LinhaChave("Avisos", avisos, apoio = "Respostas, lembretes, agenda e VR, também com a janela minimizada") { mudarAvisos(it) }; LinhaChave("Ler as respostas de voz", cs.lerAuto) { cs.mudarLerAuto(it) }
            LinhaDeAjuste("Voz", RITMOS.minBy { kotlin.math.abs(it.second - cs.ritmoDaVoz) }.first) { folhaDaVoz(c, cs) }; LinhaDeAjuste("Voz da conversa", if (cs.bocaRapida) "Boca rápida" else cs.quemFala.nome) { folhaDeQuemFala(c, cs) }; LinhaChave("Bichinho na tela", a.bichinho, apoio = "Aparece em momentos") { a.mudarBichinho(it) }
            LinhaLista("Planos e uso", Modifier.abre("chat/planos"), fim = { if (planoAgora != null) { Anel(planoAgora, 20.dp); T("$planoAgora%", cor = Cor.t2, linhas = 1) }; Ic(Icone.caretRight, 16.dp, Cor.t2) }, aoTocar = null)
            c.areas.find { it.id == "controle" && it.construida }?.let { x -> LinhaLista("Tudo o que dá para mudar nela", Modifier.abre(x.inicio), "Abre o Controle", fim = { Ic(Icone.caretRight, 16.dp, Cor.t2) }, aoTocar = null) }
        }
    }))
    Pagina("Ajustes") {
        item("conta") { Column(Modifier.padding(top = 14.dp)) {
            LinhaDeAjuste("Conta", eu?.txt("email").orEmpty().ifEmpty { eu?.txt("name").orEmpty() }) { folhaDaConta(c, mv) }
            LinhaDeAjuste("Google Agenda", textoGoogle, google == EstadoGoogle.CONECTAR, aoTocar = ::tocaGoogle)
            Sincronizar(c, sit, pend)
        } }
        item("rami") { Column(Modifier.padding(top = 22.dp)) {
            c.areas.find { it.id == "controle" && it.construida }?.let { x -> LinhaDeAjuste("Controle", "modelos, skills") { c.ir(x.inicio) } }
            CaixaUnica(c, cs)
            LinhaDeAjuste("Planos e uso", planoAgora?.let { "$it%" }.orEmpty(), modifier = Modifier.abre("chat/planos"), aoTocar = null)
            LinhaChave("Avisos", avisos, apoio = if (BuildConfig.APP.isEmpty() || avisos) "Respostas, lembretes, agenda e VR" else "O app de sempre já avisa. Ligue para lembretes e VR.") { mudarAvisos(it) }
            LinhaDeAjuste("Voz da leitura", RITMOS.minBy { kotlin.math.abs(it.second - cs.ritmoDaVoz) }.first) { folhaDaVoz(c, cs) }
            LinhaDeAjuste("Voz da conversa", if (cs.bocaRapida) "Boca rápida" else cs.quemFala.nome) { folhaDeQuemFala(c, cs) }
            LinhaChave("Ler as respostas de voz", cs.lerAuto) { cs.mudarLerAuto(it) }
            LinhaDeAjuste("Rami na tela", if (a.bichinho) "Às vezes" else "Nunca") { folhaDeEscolha(c, "Rami na tela", listOf("Às vezes" to "aparece em momentos", "Nunca" to "só o retrato no menu"), { if (a.bichinho) 0 else 1 }) { a.mudarBichinho(it == 0) } }
        } }
        item("aparencia") { Column(Modifier.padding(top = 22.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).then(dedo.ouve()), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T("Tema", Modifier.weight(1f)); Abas(listOf("Claro", "Escuro"), if (Cor.escuro) 1 else 0, Modifier.width(206.dp)) { a.mudarTema(if (it == 0) TemaEscolhido.CLARO else TemaEscolhido.ESCURO, dedo.onde()) } }
            LinhaDeAjuste("Tamanho da letra", if (a.letra > 1f) "Grande" else "Médio") { folhaDaLetra(c, a) }
            LinhaChave("Esconder valores", oculto) { mv.ocultar(it) }
        } }
        item("app") { Column(Modifier.padding(top = 22.dp)) {
            LinhaDeAjuste("Cópia de segurança", copiado) { copia.abrir() }
            LinhaDaVersao(versao, c)
        } }
    }
}
/** Onde o dedo tocou, na janela: é dali que o tema novo se abre. */
private class Dedo { private var l: LayoutCoordinates? = null; private var p = Offset.Zero; fun onde() = l?.takeIf { it.isAttached }?.localToWindow(p); fun ouve() = Modifier.onPlaced { l = it }.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()?.let { p = it.position } } } }
@Composable private fun LinhaDeAjuste(nome: String, valor: String, destaque: Boolean = false, modifier: Modifier = Modifier, aoTocar: (() -> Unit)?) = LinhaLista(nome, modifier, fim = { T(valor, Modifier.widthIn(max = 210.dp), if (destaque) Letra.forte else Letra.texto, if (destaque) Cor.ac else Cor.t2, 1); Ic(Icone.caretRight, 16.dp, Cor.t2) }, aoTocar = aoTocar)

@Composable private fun Sincronizar(c: Casca, sit: Situacao, pend: Int) {
    val mv = LocalMv.current; var indo by remember { mutableStateOf(false) }; var agora by remember { mutableStateOf(false) }; val recusas = remember(pend, sit) { mv.sincronia.recusas() }
    LinhaLista("Sincronizar agora", apoio = recusas.entries.joinToString(" ") { (m, r) -> "O servidor recusou ${NOMES[m] ?: m}: $r Está guardado só neste aparelho." }, fim = {
        if (indo || sit == Situacao.ENVIANDO) Gira(18.dp) else TextoQueTroca(when { recusas.isNotEmpty() -> "tentar de novo"; pend > 0 && sit == Situacao.SEM_REDE -> "espera a rede"; pend > 0 -> "falta enviar"; sit == Situacao.SEM_REDE -> "sem conexão"; sit == Situacao.ERRO -> "falhou"; agora -> "agora"; else -> "em dia" }, estilo = Letra.texto)
    }) { if (!indo) { indo = true; mv.escopo.launch { val ok = withContext(Dispatchers.IO) { mv.rodarSincronia() }; if (ok) mv.google.atualizar(true); agora = ok; indo = false; if (!ok) c.aviso("Não consegui falar com o servidor. O que você mudou está guardado aqui.") } } }
}

private val RITMOS = listOf("Calma" to .9f, "Clara" to 1.05f, "Rápida" to 1.25f)
/** A voz é a do próprio aparelho; o que muda é o passo dela. */
private fun folhaDaVoz(c: Casca, cs: Conversas) { c.folha("Voz da leitura", aoFechar = { cs.leitor.parar() }) { val v = vibrador(); val on = RITMOS.minBy { kotlin.math.abs(it.second - cs.ritmoDaVoz) }
    T("Voz da leitura", Modifier.padding(bottom = 12.dp), Letra.t1)
    fun prova() { cs.leitor.parar(); cs.leitor.ler("prova-da-voz", "Oi! É assim que eu leio as respostas para você.") }
    for ((x, apoio) in RITMOS.zip(listOf("devagar", "como hoje", "para quem tem pressa"))) LinhaDeEscolha(x.first, apoio, x == on) { v(Vibra.LEVE); cs.mudarRitmoDaVoz(x.second); prova() }
    val lendo = cs.leitor.lendo == "prova-da-voz"; Botao(if (lendo) "Parar" else "Ouvir a voz", { if (lendo) cs.leitor.parar() else prova() }, Modifier.fillMaxWidth().padding(top = 14.dp), icone = if (lendo) Icone.stopF else Icone.speakerHigh)
    S("É a voz em português do seu aparelho. Funciona sem internet.", Modifier.padding(top = 12.dp))
} }
/** A voz de quando os dois conversam sem digitar. O crédito é exigido pela licença da voz (CC BY 4.0) e mora aqui. */
internal fun folhaDeQuemFala(c: Casca, cs: Conversas) { c.folha("Voz da conversa") { val v = vibrador(); val abrir = androidx.compose.ui.platform.LocalUriHandler.current
    T("Voz da conversa", Modifier.padding(bottom = 12.dp), Letra.t1)
    S("Quem responde", Modifier.semantics { heading() }, estilo = Letra.sForte)
    LinhaDeEscolha("Só Opus", "pensa em tudo, como sempre", !cs.bocaRapida) { v(Vibra.LEVE); cs.mudarBocaRapida(false) }
    LinhaDeEscolha("Boca rápida", "o Sonnet cuida do papo leve e avisa que vai olhar; o resto é do Opus", cs.bocaRapida) { v(Vibra.LEVE); cs.mudarBocaRapida(true) }
    AbreEFecha(cs.bocaRapida) { S("O Sonnet respondeu algo que era do Opus? Diga \"passa para o Opus\".", Modifier.padding(top = 2.dp, bottom = 10.dp)) }
    LinhaChave("Resposta adiantada", cs.adiantada, apoio = "Começa nas suas pausas, e gasta um pouco mais.") { cs.mudarAdiantada(it) }
    S("Quem fala", Modifier.padding(top = 18.dp).semantics { heading() }, estilo = Letra.sForte)
    for ((q, apoio) in listOf(QuemFala.RAMI to "feita no seu notebook", QuemFala.APARELHO to "a de antes")) LinhaDeEscolha(q.nome, apoio, cs.quemFala == q) { v(Vibra.LEVE); cs.mudarQuemFala(q) }
    S("Se o notebook demorar, a do aparelho continua a resposta.", Modifier.padding(top = 12.dp))
    S("Voz da Rami: $CREDITO_DA_VOZ, licença $LICENCA_DA_VOZ.", Modifier.padding(top = 6.dp).toque("Abrir a página da voz") { runCatching { abrir.openUri(ENDERECO_DA_VOZ) } })
} }
@Composable internal fun LinhaDeEscolha(nome: String, apoio: String, on: Boolean, aoTocar: () -> Unit) = Row(Modifier.fillMaxWidth().escolha(on, aoTocar = aoTocar).heightIn(min = 64.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(nome); if (apoio.isNotEmpty()) S(apoio) }; Marca(on) }
private fun folhaDeEscolha(c: Casca, titulo: String, l: List<Pair<String, String>>, on: @Composable () -> Int, escolher: (Int) -> Unit) { c.folha(titulo) { val v = vibrador(); val x = on(); T(titulo, Modifier.padding(bottom = 12.dp), Letra.t1); l.forEachIndexed { i, (n, s) -> LinhaDeEscolha(n, s, i == x) { v(Vibra.LEVE); escolher(i) } } } }
private fun folhaDaLetra(c: Casca, a: Aparencia) { c.folha("Tamanho da letra") { T("Tamanho da letra", Modifier.padding(bottom = 14.dp), Letra.t1); Abas(listOf("Médio", "Grande"), if (a.letra > 1f) 1 else 0) { a.mudarLetra(if (it == 1) 1.3f else 1f) }; S("Também segue o tamanho escolhido no Android.", Modifier.padding(top = 14.dp)) } }
private fun folhaDaConta(c: Casca, mv: Mv) { c.folha("Conta") { f -> val eu by mv.eu.collectAsState()
    T(eu?.txt("name").orEmpty().ifEmpty { "Sua conta" }, estilo = Letra.t1); eu?.txt("email")?.takeIf { it.isNotEmpty() }?.let { S(it, Modifier.padding(bottom = 12.dp)) }
    LinhaIc("Sair", icone = Icone.signOut) { f.fechar(); pedirParaSair(c, mv, false) }; LinhaIc("Sair de todos os aparelhos", icone = Icone.signOut) { f.fechar(); pedirParaSair(c, mv, true) }
} }
private fun pedirParaSair(c: Casca, mv: Mv, todos: Boolean) { val pend = mv.sincronia.pendentes.value; c.confirma(if (todos) "Sair de todos os aparelhos?" else "Sair da conta?", (if (pend > 0) "Há mudanças que ainda não subiram e vão se perder. " else "") + "Os dados saem deste aparelho. Os da conta ficam.", "Sair", perigo = true) { mv.escopo.launch { mv.sair(todos) } } }

/* ---------- versão nova ---------- */
@Stable internal class EstadoDaVersao(private val mv: Mv) {
    var nova by mutableStateOf<Versao?>(null); private set; var quanto by mutableStateOf<Float?>(null); private set; var olhou by mutableStateOf(false); private set; var semRede by mutableStateOf(false); private set
    suspend fun procurar() { try { nova = Atualizacao.procurar(mv); olhou = true; semRede = false } catch (e: CancellationException) { throw e } catch (_: Exception) { semRede = true } }
    fun baixar(ctx: android.content.Context, aoFalhar: (String) -> Unit, pronto: () -> Unit) { val v = nova ?: return; if (quanto != null) return; quanto = 0f; mv.escopo.launch { try { Atualizacao.baixarEInstalar(ctx, mv, v) { quanto = it }; pronto() } catch (e: CancellationException) { throw e } catch (e: Exception) { aoFalhar(if (e is SemRede) "Sem conexão. A versão não terminou de baixar." else e.message ?: "Não consegui baixar.") } finally { quanto = null } } }
}
@Composable private fun LinhaDaVersao(x: EstadoDaVersao, c: Casca) { val ctx = LocalContext.current; val v = vibrador(); val n = x.nova; val q = x.quanto; val eu = "Versão ${n?.nome ?: BuildConfig.VERSION_NAME}"
    LinhaLista(eu, apoio = if (n != null) { if (q != null) "baixando" else "nova, ${tamanho(n.tamanho)}" } else if (BuildConfig.APP.isNotEmpty()) "App de teste, ao lado do atual" else "", fim = {
        if (n != null) { val tr = Cor.tr; val a by animateFloatAsState(q ?: 0f, some(110), label = "baixou"); val bu = Cor.bu
            Box(Modifier.toque("Atualizar", ligado = q == null) { x.baixar(ctx, { c.aviso(it) }) { v(Vibra.PRONTO) } }.clip(Forma.pilula).drawBehind { drawRect(bu); drawRect(tr, size = Size(size.width * a, size.height)) }.heightIn(min = 48.dp).widthIn(min = 112.dp).padding(horizontal = 20.dp), Alignment.Center) { T(if (q == null) "Atualizar" else "${(q * 100).toInt()}%", estilo = Letra.botao.coluna()) } }
        else T(if (x.semRede) "sem conexão" else if (x.olhou) "em dia" else "", cor = Cor.t2)
    }, aoTocar = null)
}

/* ---------- cópia de segurança ---------- */
/** Os seis módulos que uma cópia precisa ter para ser aceita (como no app web). */
private val OBRIGATORIOS = listOf("notes", "events", "tasks", "tx", "bills", "habits")
internal class Copia(val salvar: () -> Unit, val restaurar: () -> Unit, val abrir: () -> Unit)
@Composable private fun copiaDeSeguranca(c: Casca): Copia {
    val ctx = LocalContext.current; val mv = LocalMv.current; val e = mv.escopo
    fun fazer(f: suspend () -> Unit) { e.launch { try { f() } catch (x: CancellationException) { throw x } catch (x: Exception) { c.aviso(x.message ?: "Não deu certo.") } } }
    val guardar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> if (u != null) fazer {
        val o = JsonObject(mv.sincronia.docs.value.mapValues { it.value } + ("exportado" to json(System.currentTimeMillis())))
        withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(u, "wt")!!.use { it.write(o.toString().encodeToByteArray()) } }; mv.prefs.edit().putLong("novo.copia", System.currentTimeMillis()).apply(); c.aviso("Cópia salva")
    } }
    val ler = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) fazer {
        val o = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(u)!!.use { it.readBytes().decodeToString() } }.let { s -> withContext(Dispatchers.Default) { runCatching { lerJson(s).obj() }.getOrNull() } }
        // o app web grava as listas direto; este grava o documento inteiro. Aceita os dois.
        val docs = o?.let { x -> MODULOS.mapNotNull { m -> when (val v = x[m]) { is JsonArray -> m to objeto("items" to v).let { d -> if (m == "notes" && x["ngroups"] is JsonArray) d.com("groups" to x["ngroups"]) else d }; is JsonObject -> m to v; else -> null } }.toMap() }
        if (docs == null || OBRIGATORIOS.any { it !in docs }) c.aviso("Este arquivo não é uma cópia do Minha Vida.")
        else c.confirma("Trocar tudo por esta cópia?", "O que está na conta hoje é substituído, em todos os aparelhos.", "Restaurar", perigo = true) { for ((m, d) in docs) if (m != "bank" && m != "prefs") mv.mudarDoc(m) { (d as JsonObject).com("at" to null) }; c.aviso("Cópia restaurada") }
    } }
    fun tentar(f: () -> Unit) = try { f() } catch (_: android.content.ActivityNotFoundException) { c.aviso("Este aparelho não tem onde guardar arquivos.") }
    fun salvarAgora() = tentar { guardar.launch("minha-vida-${mv.hoje.value}.json") }
    fun restaurar() = tentar { ler.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
    return Copia(::salvarAgora, ::restaurar) { c.folha("Cópia de segurança") { f ->
        T("Cópia de segurança", estilo = Letra.t1); S("Um arquivo com tudo o que está no app. O servidor também guarda cópias sozinho.", Modifier.padding(top = 4.dp, bottom = 12.dp))
        LinhaIc("Salvar uma cópia", icone = Icone.downloadSimple) { f.fechar(); salvarAgora() }
        LinhaIc("Restaurar uma cópia", icone = Icone.uploadSimple) { f.fechar(); restaurar() }
    } }
}
