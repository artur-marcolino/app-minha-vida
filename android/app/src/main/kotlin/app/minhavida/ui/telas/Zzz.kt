package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.serialization.json.JsonObject
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.selection.toggleable
import app.minhavida.dados.Mv
import kotlinx.coroutines.*

/** Tudo o que as telas do ZZZ precisam para desenhar e agir. */
class ZzzCena(val mv: Mv, val nav: Navegador, val c: ZzzCatalogo, val conta: ZzzConta, val teto: ZzzTeto, val abrir: (String) -> Unit) {
    val equipes = conta.equipes(teto.nivelMax)
    fun agente(id: Int) = nav.ir(Area.ZZZ, "agente:$id")
    fun mudar(f: (List<JsonObject>, Long) -> List<JsonObject>) { val t = System.currentTimeMillis(); mv.mudarItens("zzz") { f(it, t) } }
}
val ZZZ_ABAS = listOf("" to "Início", "agentes" to "Agentes", "motores" to "Motores", "bangboos" to "Bangboos", "equipes" to "Equipes", "sinais" to "Sinais", "banners" to "Banners", "relatorio" to "Relatório")

/** Hub do Zenless Zone Zero. arg: "" início, "aba:<nome>", "agente:<id>", "equipe:<id>". */
@Composable fun TelaZzz(arg: String) {
    val mv = LocalMv.current; val nav = LocalNav.current; val ctx = LocalContext.current; val dono = LocalLifecycleOwner.current
    val itens = itens("zzz"); val conta = remember(itens) { ZzzConta(itens) }
    var folha by rememberSaveable { mutableStateOf<String?>(null) }
    var tentar by remember { mutableIntStateOf(0) }
    LaunchedEffect(tentar) { ZzzArquivos.ler(ctx) }
    LaunchedEffect(dono) { dono.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { delay(1500); while (true) { ZzzHoyo.automatico(mv); delay(30_000) } } }
    val c = ZzzArquivos.pronto
    if (c == null) { Tela(Area.ZZZ, voltar = arg.isNotEmpty()) { item { Janela("ZZZ.SAV") { val e = ZzzArquivos.erro; if (e == null) Carregando("Abrindo o jogo") else { T(e); Botao("Tentar de novo", { tentar++ }, icone = Icone.sync) } } } }; return }
    val cena = remember(conta, c, nav) { ZzzCena(mv, nav, c, conta, zzzTeto(conta.interKnot, c)) { folha = it } }

    // relatório em arquivo: o Android pergunta onde guardar
    fun gravar(u: Uri?, feito: String, bytes: () -> ByteArray) { if (u != null) mv.escopo.launch { runCatching { withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(u, "wt")!!.use { it.write(bytes()) } } }.onSuccess { mv.avisar(feito) }.onFailure { mv.avisar("Não consegui gravar o arquivo.") } } }
    val csv = rememberLauncherForActivityResult(CreateDocument("text/csv")) { gravar(it, "Relatório CSV gravado") { zzzCsv(conta, c).encodeToByteArray() } }
    val pdf = rememberLauncherForActivityResult(CreateDocument("application/pdf")) { gravar(it, "Relatório PDF gravado") { zzzPdf(cena) { n -> ctx.assets.open("zzz/img/$n").use(BitmapFactory::decodeStream) } } }
    fun exportar(tipo: String) { if (conta.meusAgentes.isEmpty()) mv.avisar("Marque seus agentes antes de exportar.") else { val n = "zzz-relatorio-${mv.hoje.value.iso}.$tipo"; if (tipo == "csv") csv.launch(n) else pdf.launch(n) } }

    val id = arg.substringAfter(':', "")
    when (arg.substringBefore(':')) {
        "agente" -> ZzzTelaAgente(cena, id.toIntOrNull() ?: 0)
        "equipe" -> ZzzTelaEquipe(cena, id)
        else -> {
            val lista = rememberLazyListState()
            var filtroAg by rememberSaveable(stateSaver = ZzzFiltro.Guarda) { mutableStateOf(ZzzFiltro()) }
            Tela(Area.ZZZ, voltar = id.isNotEmpty(), lista = lista, acoes = {
                BotaoIcone(Icone.sync, if (ZzzHoyo.completa) "Sincronizando com a HoYoLAB" else "Sincronizar HoYoLAB", { ZzzHoyo.sincronizar(mv) }, giro = zzzGirando(ZzzHoyo.completa), tamanho = 20.dp)
                BotaoIcone(Icone.dots, "Mais opções do ZZZ", { folha = "menu" }, tamanho = 20.dp)
            }) {
                item(key = "abas", contentType = FAIXA_TODA) { ZzzAbas(id, nav) }
                when (id) {
                    "agentes" -> zzzAgentes(cena, filtroAg) { filtroAg = it }
                    "motores" -> zzzMotores(cena, filtroAg) { filtroAg = it }
                    "bangboos" -> zzzBangboos(cena)
                    "equipes" -> zzzEquipes(cena)
                    "sinais" -> zzzSinais(cena)
                    "banners" -> zzzBanners(cena)
                    "relatorio" -> zzzRelatorioItens(cena, ::exportar)
                    else -> zzzInicio(cena)
                }
            }
        }
    }
    folha?.let { ZzzFolhas(cena, it, ::exportar) { folha = null } }
}

@Composable fun zzzGirando(on: Boolean): Giro { var n by remember { mutableIntStateOf(0) }; if (on) LaunchedEffect(Unit) { while (true) { delay(180); n++ } }; return if (!on) Giro.NENHUM else listOf(Giro.NENHUM, Giro.CIMA, Giro.DIREITA, Giro.BAIXO)[n % 4] }

@Composable private fun ZzzAbas(atual: String, nav: Navegador) {
    val i = ZZZ_ABAS.indexOfFirst { it.first == atual }.coerceAtLeast(0)
    LazyRow(state = rememberLazyListState((i - 1).coerceAtLeast(0)), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(ZZZ_ABAS, key = { it.first }) { (k, n) -> Opcao(n, k == atual, {
            // uma aba só na pilha: Voltar sai dela para o início do ZZZ
            if (k != atual) when { atual.isEmpty() -> nav.ir(Area.ZZZ, "aba:$k"); k.isEmpty() && nav.pilha.getOrNull(nav.pilha.size - 2) == Rota(Area.ZZZ) -> nav.voltar(); else -> nav.trocar(Area.ZZZ, if (k.isEmpty()) "" else "aba:$k") }
        }) }
    }
}
/** Título de grupo sobre o fundo preto. */
@Composable fun ZzzRotulo(texto: String) = T(texto.uppercase(), Modifier.semantics { heading() }, Letra.secao, Cor.ciano, 1)

/* ---------- início ---------- */
private fun LazyListScope.zzzInicio(z: ZzzCena) {
    val erro = z.conta.cfg.txt("syncErr")
    if (erro.isNotEmpty()) item(key = "erro") { Janela("HOYOLAB.ERR", faixa = Faixa.AVISO) { T(erro); Botao("Tentar de novo", { ZzzHoyo.sincronizar(z.mv) }, icone = Icone.sync, ligado = !ZzzHoyo.completa) } }
    item(key = "bateria") { ZzzJanelaBateria(z) }
    item(key = "resets") { ZzzJanelaResets(z) }
    item(key = "banners") { ZzzJanelaBanners(z) }
    item(key = "plano") { ZzzJanelaPlano(z) }
    val abaixo = z.conta.meusAgentes.filter { z.conta.agente(it).lv < z.teto.nivelMax }.mapNotNull { z.c.agente[it] }.sortedByDescending { z.conta.agente(it.id).lv }.take(6)
    if (abaixo.isNotEmpty()) { item(key = "abaixo") { ZzzRotulo("Abaixo do nível ${z.teto.nivelMax}") }; zzzGaleria(abaixo, { "ab${it.id}" }) { a, m -> ZzzCartaoAgente(z, a, m) } }
}

@Composable private fun ZzzJanelaBateria(z: ZzzCena) {
    val relogio = zzzRelogio(); val cfg = z.conta.cfg; val h = hojeAgora().iso
    // só redesenha quando o número muda; a contagem anda sozinha
    val mudou by remember(cfg) { derivedStateOf { zzzBateria(cfg, z.c.regras, relogio.value).let { Triple(it.atual, it.daConta, it.faltaMs > 0) } } }
    val bat = remember(cfg, mudou, h, minutoAgora()) { zzzBateria(cfg, z.c.regras, System.currentTimeMillis()) }; val n = bat.nota.takeIf { bat.daConta }
    Janela("BATERIA.SAV") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ZzzArte("it/501.webp", Modifier.size(84.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Row(Modifier.semantics(true) { contentDescription = "Bateria ${bat.atual} de ${bat.max}" }, verticalAlignment = Alignment.Bottom) { T("${bat.atual}", Modifier.clearAndSetSemantics {}, Letra.numero.copy(fontSize = 46.sp, lineHeight = 48.sp), linhas = 1); T("/${bat.max}", Modifier.clearAndSetSemantics {}.padding(bottom = 6.dp), Letra.barra, Cor.apagado, 1) }
                T(zzzHoraCheia(bat.cheiaEm, System.currentTimeMillis()).replaceFirstChar { it.uppercase() }, estilo = Letra.barra, linhas = 1)
                if (bat.faltaMs > 0) ZzzContagem(bat.cheiaEm, relogio, cor = Cor.azul)
            }
        }
        Barra(bat.atual / bat.max.toFloat(), descricao = "Bateria")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (bat.daConta) Botao(if (ZzzHoyo.nota) "Lendo" else "Atualizar", { ZzzHoyo.lerNota(z.mv, true) }, icone = Icone.sync, giro = zzzGirando(ZzzHoyo.nota), ligado = !ZzzHoyo.nota)
            else {
                for (d in listOf(-40, -60)) Botao("−${-d}", { z.mudar { l, t -> zzzSomarBateria(l, d, z.c.regras, t) } }, descricao = "Gastar ${-d} de bateria")
                Botao("+60 Café", { z.mudar { l, t -> zzzSomarBateria(l, 60, z.c.regras, t) } })
                Botao(null, { z.abrir("bateria") }, icone = Icone.tune, descricao = "Ajustar a bateria")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Locadora e Raspadinha vêm da HoYoLAB quando ela manda; o Café só o dono sabe
            val vhs = n?.txt("vhs").orEmpty(); val rasp = n?.txt("cardSign").orEmpty()
            for ((k, nome, ic) in listOf(Triple("cafe", "Café", Icone.fire), Triple("vhs", "Locadora", Icone.disk), Triple("scratch", "Raspadinha", Icone.star))) {
                val daConta = (k == "vhs" && vhs.isNotEmpty()) || (k == "scratch" && rasp.isNotEmpty())
                val feita = if (!daConta) zzzDiaria(cfg, k, h) else if (k == "vhs") vhs == "SaleStateDoing" else rasp == "CardSignDone"
                ZzzDiariaBotao(nome, ic, feita, if (k == "vhs" && vhs == "SaleStateDone") "coletar" else null, Modifier.weight(1f)) {
                    if (daConta) ZzzHoyo.lerNota(z.mv, true) else z.mudar { l, t -> zzzMarcarDiaria(l, k, it, h, t) }
                }
            }
        }
        if (n != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            fun par(k: String) = n[k].obj()?.let { it.int("cur") to it.int("max") }
            for ((t, v) in listOf("Atividade" to (n.int("vit") to n.int("vitMax")), "Comissões" to par("bounty"), "Semanal" to par("weekly"))) if (v != null && v.second > 0) Etiqueta("$t ${v.first}/${v.second}", fundo = if (v.first >= v.second) Cor.azul else Color.Transparent)
            T("lido " + planosHa(n.longo("at"), System.currentTimeMillis()), Modifier.align(Alignment.CenterVertically), Letra.miudo, Cor.apagado, 1)
        }
    }
}
@Composable private fun ZzzDiariaBotao(nome: String, icone: Icone, feita: Boolean, aviso: String?, modifier: Modifier, aoMudar: (Boolean) -> Unit) =
    Column(modifier.background(if (feita) Cor.azul else Cor.campo).relevo(feita).toggleable(feita, role = Role.Checkbox, onValueChange = aoMudar).semantics { contentDescription = nome + (aviso?.let { ", $it" } ?: "") }.heightIn(min = 72.dp).padding(6.dp), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Pixel(if (feita) Icone.check else icone, 24.dp, if (feita) Color.White else Cor.azul)
        if (aviso != null) Etiqueta(aviso, Modifier.clearAndSetSemantics {}, Cor.ambar) else T(nome, Modifier.clearAndSetSemantics {}, Letra.miudo, if (feita) Color.White else Cor.texto, 1)
    }

@Composable private fun ZzzJanelaResets(z: ZzzCena) {
    val relogio = zzzRelogio(); val cal = z.conta.cal
    val rs by remember(cal) { derivedStateOf { zzzResets(z.c.regras, cal, relogio.value / 60_000 * 60_000) } }
    val r = rs; val feitas = zzzCacas(z.conta.cfg, r.semanal); val t = ZzzTiros(z.conta.gacha)
    Janela("RESETS.CLK") {
        for (par in listOf(listOf("Diário" to r.diario, "Semanal" to r.semanal), listOf("Shiyu Defense" to r.shiyu, "Deadly Assault" to r.deadly))) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((nome, ate) in par) Column(Modifier.weight(1f).telaTerminal().border(1.dp, Cor.azul).padding(horizontal = 10.dp, vertical = 8.dp)) { T(nome, estilo = Letra.miudo, cor = Cor.lilas, linhas = 1); ZzzContagem(ate, relogio, estilo = Letra.terminal.copy(fontSize = 22.sp), cor = Cor.ciano) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            T("Caça Notória", Modifier.weight(1f), linhas = 1)
            for (n in 1..3) Box(Modifier.size(48.dp).toggleable(feitas >= n, role = Role.Checkbox) { z.mudar { l, a -> zzzMarcarCacas(l, if (feitas == n) n - 1 else n, r.semanal, a) } }.semantics { contentDescription = "Caça Notória grátis $n" }, Alignment.Center) { Box(Modifier.size(40.dp).background(if (feitas >= n) Cor.azul else Cor.campo).relevo(feitas >= n), Alignment.Center) { Pixel(if (feitas >= n) Icone.check else Icone.fire, 20.dp, if (feitas >= n) Color.White else Cor.apagado) } }
        }
        val daConta = z.conta.gacha.longo("syncAt") > 0 || z.conta.cfg["syncNote"].obj()?.get("member").obj() != null
        Linha(ultima = true, onClick = if (daConta) null else { { z.mudar { l, a -> zzzMudarGacha(l, a) { it.com("interKnotPass" to !it.sim("interKnotPass")) } } } }) {
            T("Membership", Modifier.weight(1f), linhas = 1)
            if (t.membro && t.membroAte > 0) T("até " + curta(diaDe(t.membroAte)), estilo = Letra.miudo, cor = Cor.apagado)
            Etiqueta(if (t.membro) "ativa" else "inativa", fundo = if (t.membro) Cor.azul else Color.Transparent)
        }
    }
}

@Composable private fun ZzzJanelaBanners(z: ZzzCena) {
    val relogio = zzzRelogio(); val minuto by remember { derivedStateOf { relogio.value / 60_000 } }
    val l = remember(z, minuto) { z.conta.banners(z.c).map { it to zzzFase(it, minuto * 60_000) }.filter { it.second != ZzzFase.FIM }.sortedBy { it.second } }
    Janela("BANNERS.CAL", acoes = { BotaoIcone(Icone.left, "Ver banners e eventos", { z.nav.ir(Area.ZZZ, "aba:banners") }, giro = Giro.DIREITA) }) {
        if (l.isEmpty()) T("Nenhum banner agora.", cor = Cor.apagado)
        else Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) { for ((b, f) in l) key(b.id) { ZzzCartazBanner(z, b, f, relogio) } }
    }
}
/** O retrato do agente em destaque, com o motor dele e a contagem. */
@Composable private fun ZzzCartazBanner(z: ZzzCena, b: ZzzBanner, f: ZzzFase, relogio: State<Long>) {
    val a = b.agentesS.firstNotNullOfOrNull { z.c.agente[it] }; val quero = z.conta.gacha.txt("alvo") == b.id
    Column(Modifier.width(152.dp).background(Cor.fundo).border(if (quero) 3.dp else 1.dp, if (quero) Cor.ambar else Cor.azul)) {
        Box(Modifier.fillMaxWidth().height(196.dp).background(zzzCorElemento(a?.el ?: 0).copy(alpha = .55f)).clipToBounds().then(if (a != null) Modifier.clickable(role = Role.Button, onClickLabel = "Abrir agente") { z.agente(a.id) } else Modifier)) {
            ZzzArte(a?.retrato ?: "", Modifier.fillMaxSize(), b.titulo, escala = ContentScale.Crop, alinhar = Alignment.TopCenter)
            b.motoresS.firstNotNullOfOrNull { z.c.motor[it] }?.let { w -> Box(Modifier.align(Alignment.BottomStart).padding(4.dp).clickable(role = Role.Button) { z.abrir("motor:${w.id}") }) { ZzzQuadro(w.icone, 48.dp, w.rank, descricao = "Motor ${w.nome}") } }
            Box(Modifier.align(Alignment.TopEnd)) { ZzzQuero(z, b, quero) }
        }
        Column(Modifier.padding(8.dp)) { T(b.titulo, estilo = Letra.barra, cor = Color.White, linhas = 1); T(if (f == ZzzFase.BREVE) "começa em" else "termina em", estilo = Letra.miudo, cor = Cor.lilas, linhas = 1); ZzzContagem(zzzInstante(if (f == ZzzFase.BREVE) b.inicio else b.fim) ?: 0, relogio, cor = if (f == ZzzFase.BREVE) Cor.lilas else Cor.ciano) }
    }
}
@Composable fun ZzzQuero(z: ZzzCena, b: ZzzBanner, quero: Boolean) = Box(Modifier.size(48.dp).toggleable(quero, role = Role.Checkbox) { on -> z.mudar { l, a -> zzzMudarGacha(l, a) { it.com("alvo" to if (on) b.id else "") } } }.semantics { contentDescription = "Quero ${b.titulo}" }, Alignment.Center) { Box(Modifier.size(32.dp).background(if (quero) Cor.ambar else Cor.fundo).border(1.dp, if (quero) Color.Black else Cor.lilas), Alignment.Center) { Pixel(Icone.star, 18.dp, if (quero) Cor.fundo else Cor.lilas) } }

@Composable private fun ZzzJanelaPlano(z: ZzzCena) {
    val c = z.c; val conta = z.conta; val hoje = hojeAgora(); val teto = z.teto.nivelMax; val time = z.equipes.firstOrNull()
    // quem está em foco: o primeiro da equipe que você tem abaixo do teto; depois, qualquer um seu abaixo do teto
    val ags = time?.agentes.orEmpty().mapNotNull { c.agente[it] }.filter { conta.agente(it.id).tem }
    val foco = ags.find { conta.agente(it.id).lv < teto } ?: ags.firstOrNull() ?: conta.meusAgentes.sortedBy { conta.agente(it).lv >= teto }.firstNotNullOfOrNull { c.agente[it] }
    val dia = remember(z, hoje) { time?.let { zzzPlanoDeFarm(zzzFaltaParaEquipe(it, conta, c), conta, c, System.currentTimeMillis(), hoje).dias.firstOrNull() } }
    Janela("PLANO.DAT") {
        if (conta.cfg.longo("ikAt") > 0) Linha { T("Inter-Knot", Modifier.weight(1f)); T(z.teto.patente, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1); T("${conta.interKnot}", estilo = Letra.titulo) }
        else ZzzAjuste("Inter-Knot", conta.interKnot, 1..60) { v -> z.mudar { l, a -> zzzMudarCfg(l, a) { it.com("interKnot" to v) } } }
        if (foco != null) { val lv = conta.agente(foco.id).lv
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { z.agente(foco.id) }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                ZzzQuadro(foco.icone, 64.dp, foco.rank); Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { Row { T(foco.nome, Modifier.weight(1f), Letra.barra, linhas = 1); T("Nv. $lv/$teto", estilo = Letra.rotulo) }; Barra(lv / teto.toFloat()) }; Pixel(Icone.left, 14.dp, Cor.apagado, Giro.DIREITA)
            }
        }
        if (dia != null) { Secao("Farm de hoje", acao = "Ver tudo") { z.nav.ir(Area.ZZZ, "equipe:${time!!.id}") }; ZzzPassos(z, dia.passos) }
        if (time == null) Botao("Montar equipe", { z.abrir("equipe:nova") }, tipo = Tipo.PRINCIPAL, icone = Icone.plus)
        else if (dia != null) Botao("Enviar para Tarefas", { zzzEnviarFarm(z.mv, time.nome, listOf(dia)) }, tipo = Tipo.PRINCIPAL, icone = Icone.check)
    }
}
/** Os passos de um dia: material, nome curto, lutas e bateria. */
@Composable fun ZzzPassos(z: ZzzCena, passos: List<ZzzPasso>) = Column {
    passos.forEachIndexed { i, p -> Linha(ultima = i == passos.lastIndex) { ZzzArte(p.icone, Modifier.size(32.dp)); T(zzzPassoCurto(p.titulo), Modifier.weight(1f), linhas = 1); T("${p.lutas}×", estilo = Letra.rotulo); ZzzCusto(p.bateria) } }
}
@Composable fun ZzzCusto(bateria: Int) = Row(Modifier.widthIn(min = 56.dp), Arrangement.End, Alignment.CenterVertically) { if (bateria > 0) { ZzzArte("it/501.webp", Modifier.size(20.dp), "bateria"); T(zzzNumero(bateria), estilo = Letra.rotulo) } else T("grátis", estilo = Letra.miudo, cor = Cor.azul) }
