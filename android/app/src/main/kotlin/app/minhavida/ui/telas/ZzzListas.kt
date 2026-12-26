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
import app.minhavida.dados.NO_COMPUTADOR
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.serialization.json.JsonObject
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId

/* As abas do hub: agentes, motores, Bangboos, equipes, sinais, banners e relatório. */

/** Busca e filtros de Agentes e Motores. tem: "", "sim", "abaixo" (do teto), "nao". */
data class ZzzFiltro(val q: String = "", val tem: String = "", val rank: String = "", val el: Int = 0, val esp: Int = 0, val cat: String = "") {
    companion object { val Guarda = listSaver<ZzzFiltro, String>({ listOf(it.q, it.tem, it.rank, "${it.el}", "${it.esp}", it.cat) }, { ZzzFiltro(it[0], it[1], it[2], it[3].toInt(), it[4].toInt(), it[5]) }) }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ZzzBusca(z: ZzzCena, f: ZzzFiltro, dica: String, agentes: Boolean, mudar: (ZzzFiltro) -> Unit) {
    var aberta by rememberSaveable { mutableStateOf(false) }
    val posse = listOf("" to "Todos", "sim" to "Tenho") + (if (agentes) listOf("abaixo" to "Abaixo do teto") else emptyList()) + ("nao" to "Não tenho")
    Column(if (NO_COMPUTADOR) Modifier.widthIn(max = PAGINA) else Modifier, Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Campo(f.q, { mudar(f.copy(q = it)) }, Modifier.weight(1f), dica = dica, teclado = KeyboardOptions(imeAction = ImeAction.Search))
            Botao(null, { aberta = true }, icone = Icone.tune, descricao = "Filtros", altura = 46.dp)
        }
        val ativos = listOfNotNull(posse.find { it.first == f.tem && f.tem.isNotEmpty() }?.let { it.second to f.copy(tem = "") }, f.rank.ifEmpty { null }?.let { "Rank $it" to f.copy(rank = "") }, z.c.elementos[f.el]?.let { it to f.copy(el = 0) }, z.c.especialidades[f.esp]?.let { it to f.copy(esp = 0) }, f.cat.ifEmpty { null }?.let { it to f.copy(cat = "") })
        if (ativos.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for ((n, sem) in ativos) Opcao(n, true, { mudar(sem) }, icone = Icone.x) }
    }
    if (aberta) Folha("FILTROS", { aberta = false }, botoes = { Botao("Limpar", { mudar(ZzzFiltro(q = f.q)) }); Spacer(Modifier.weight(1f)); Botao("Ver", { aberta = false }, tipo = Tipo.PRINCIPAL) }) {
        Opcoes(posse, f.tem) { mudar(f.copy(tem = it)) }
        Opcoes(listOf("" to "Qualquer rank", "S" to "S", "A" to "A") + if (agentes) emptyList() else listOf("B" to "B"), f.rank) { mudar(f.copy(rank = it)) }
        if (agentes) { Secao("Atributo"); Opcoes(listOf(0 to "Todos") + z.c.elementos.toList(), f.el) { mudar(f.copy(el = it)) } }
        Secao("Especialidade"); Opcoes(listOf(0 to "Todas") + z.c.especialidades.toList(), f.esp) { mudar(f.copy(esp = it)) }
        if (!agentes) { Secao("Como obter"); Opcoes(listOf("" to "Todas") + z.c.obtencao.values.map { it.cat }.distinct().sorted().map { it to it }, f.cat) { mudar(f.copy(cat = it)) } }
    }
}
private fun ordemRank(r: String) = "SAB".indexOf(r)

/* ---------- agentes, motores, Bangboos ---------- */
@Composable fun ZzzCartaoAgente(z: ZzzCena, a: ZzzAgente, m: Modifier) { val r = z.conta.agente(a.id); ZzzCartao(a.icone, a.nome, a.rank, if (r.tem) "Nv. ${r.lv}" else null, r.tem, m, zzzCorElemento(a.el)) { z.agente(a.id) } }
fun LazyListScope.zzzAgentes(z: ZzzCena, f: ZzzFiltro, mudar: (ZzzFiltro) -> Unit) {
    item(key = "busca", contentType = FAIXA_TODA) { ZzzBusca(z, f, "Buscar agente ou facção", true, mudar) }
    val q = norm(f.q.trim())
    val l = z.c.agentes.filter { a -> val r = z.conta.agente(a.id)
        (when (f.tem) { "sim" -> r.tem; "nao" -> !r.tem; "abaixo" -> r.tem && r.lv < z.teto.nivelMax; else -> true }) && (f.rank.isEmpty() || a.rank == f.rank) && (f.el == 0 || a.el == f.el) && (f.esp == 0 || a.esp == f.esp) && (q.isEmpty() || q in norm("${a.nome} ${a.en} ${z.c.faccoes[a.fac] ?: ""}"))
    }.sortedWith(compareBy({ !z.conta.agente(it.id).tem }, { ordemRank(it.rank) }, { norm(it.nome) }))
    if (l.isEmpty()) item(key = "nada") { ZzzNada("Nenhum agente com esses filtros.") }
    zzzGaleria(l, { it.id }) { a, m -> ZzzCartaoAgente(z, a, m) }
}
fun LazyListScope.zzzMotores(z: ZzzCena, f: ZzzFiltro, mudar: (ZzzFiltro) -> Unit) {
    item(key = "busca", contentType = FAIXA_TODA) { ZzzBusca(z, f, "Buscar motor ou como obter", false, mudar) }
    val q = norm(f.q.trim())
    val l = z.c.motores.filter { w -> val tem = z.conta.temMotor(w.id); val o = z.c.obtencao[w.id]
        (when (f.tem) { "sim" -> tem; "nao" -> !tem; else -> true }) && (f.rank.isEmpty() || w.rank == f.rank) && (f.esp == 0 || w.esp == f.esp) && (f.cat.isEmpty() || o?.cat == f.cat) && (q.isEmpty() || q in norm("${w.nome} ${w.en} ${o?.texto ?: ""}"))
    }.sortedWith(compareBy({ !z.conta.temMotor(it.id) }, { ordemRank(it.rank) }, { norm(it.nome) }))
    if (l.isEmpty()) item(key = "nada") { ZzzNada("Nenhum motor com esses filtros.") }
    zzzGaleria(l, { it.id }) { w, m -> val r = z.conta.motor(w.id); val tem = r?.sim("owned") == true; ZzzCartao(w.icone, w.nome, w.rank, if (tem) "Nv. ${r!!.int("lv", 1)} R${r.int("ref", 1)}" else null, tem, m) { z.abrir("motor:${w.id}") } }
}
fun LazyListScope.zzzBangboos(z: ZzzCena) = zzzGaleria(z.c.bangboos.sortedWith(compareBy({ !z.conta.temBangboo(it.id) }, { ordemRank(it.rank) }, { norm(it.nome) })), { it.id }) { b, m ->
    val r = z.conta.bangboo(b.id); val tem = r?.sim("owned") == true; ZzzCartao(b.icone, b.nome, b.rank, if (tem) "Nv. ${r!!.int("lv", 1)}" else null, tem, m) { z.abrir("bangboo:${b.id}") }
}
@Composable fun ZzzNada(s: String) = T(s, Modifier.fillMaxWidth().padding(vertical = 24.dp), cor = Cor.lilas, alinhar = TextAlign.Center)

/* ---------- equipes ---------- */
fun LazyListScope.zzzEquipes(z: ZzzCena) {
    item(key = "nova", contentType = FAIXA_TODA) { Botao("Nova equipe", { z.abrir("equipe:nova") }, tipo = Tipo.PRINCIPAL, icone = Icone.plus) }
    if (z.equipes.isEmpty()) item(key = "vazio") { Janela("EQUIPES.DAT") { T("Junte até três agentes e veja o que falta farmar.") } }
    items(z.equipes, key = { it.id }) { t ->
        val ags = t.agentes.mapNotNull { z.c.agente[it] }
        Janela(t.nome, Modifier.clickable(role = Role.Button, onClickLabel = "Abrir equipe") { z.nav.ir(Area.ZZZ, "equipe:${t.id}") }, recheio = 10.dp, acoes = { BotaoIcone(Icone.tune, "Editar ${t.nome}", { z.abrir("equipe:${t.id}") }) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (a in ags) { val r = z.conta.agente(a.id); Box(Modifier.weight(1f)) { BoxWithConstraints { ZzzQuadro(a.icone, maxWidth, a.rank, if (r.tem) "Nv. ${r.lv}" else null, a.nome, !r.tem) } } }
                repeat(3 - ags.size) { Spacer(Modifier.weight(1f)) }
                Box(Modifier.weight(1f)) { z.c.bangboo[t.bangboo]?.let { b -> BoxWithConstraints { ZzzQuadro(b.icone, maxWidth, b.rank, descricao = b.nome) } } }
            }
            if (t.daConta) Etiqueta("da conta")
        }
    }
}

/* ---------- banners e eventos ---------- */
private fun dataCurta(iso: String) = zzzInstante(iso)?.let { val d = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()); "${curta(d.toLocalDate())}, %02d:%02d".format(d.hour, d.minute) } ?: ""
fun LazyListScope.zzzBanners(z: ZzzCena) {
    val agora = System.currentTimeMillis(); val l = z.conta.banners(z.c).map { it to zzzFase(it, agora) }
    if (l.none { it.second != ZzzFase.FIM }) item(key = "nada") { ZzzNada("Nenhum banner agora.") }
    for ((fase, nome) in listOf(ZzzFase.ATIVO to "Agora", ZzzFase.BREVE to "Próximos")) { val g = l.filter { it.second == fase }; if (g.isNotEmpty()) { item(key = nome) { ZzzRotulo(nome) }; items(g, key = { it.first.id }) { ZzzJanelaBanner(z, it.first, fase) } } }
    val ev = z.conta.eventos.filter { it.fim > agora }.sortedWith(compareBy({ it.falta == 0 }, { it.fim }))
    if (ev.isNotEmpty()) item(key = "eventos") { val relogio = zzzRelogio()
        Janela("EVENTOS.CAL") { Column { ev.forEachIndexed { i, e -> val comecou by remember(e.ini) { derivedStateOf { relogio.value >= e.ini } }
            Linha(ultima = i == ev.lastIndex) { ZzzArte("it/100941.webp", Modifier.size(40.dp), apagada = e.falta == 0); Column(Modifier.weight(1f).padding(vertical = 8.dp)) { T(e.nome, linhas = 2, cor = if (e.falta == 0) Cor.apagado else Cor.texto); ZzzContagem(if (comecou) e.fim else e.ini, relogio, estilo = Letra.miudo, cor = Cor.apagado, antes = if (comecou) "termina em " else "começa em ", fim = "encerrado") }
                if (e.falta == 0) Etiqueta("feito", fundo = Cor.azul) else T("+${zzzNumero(e.falta)}", estilo = Letra.barra, cor = Cor.azul) } } } } }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ZzzJanelaBanner(z: ZzzCena, b: ZzzBanner, f: ZzzFase) {
    val relogio = zzzRelogio(); val a = b.agentesS.firstNotNullOfOrNull { z.c.agente[it] }; val quero = z.conta.gacha.txt("alvo") == b.id; val breve = f == ZzzFase.BREVE
    Row(Modifier.fillMaxWidth().padding(end = 5.dp).sombraDura().background(Cor.fundo).border(if (quero) 3.dp else 1.dp, if (quero) Cor.ambar else Cor.azul).height(IntrinsicSize.Min)) {
        Box(Modifier.width(132.dp).heightIn(min = 210.dp).fillMaxHeight().background(zzzCorElemento(a?.el ?: 0).copy(alpha = .55f)).clipToBounds().then(if (a != null) Modifier.clickable(role = Role.Button, onClickLabel = "Abrir agente") { z.agente(a.id) } else Modifier)) { ZzzArte(a?.retrato ?: "", Modifier.matchParentSize(), b.titulo, escala = ContentScale.Crop, alinhar = Alignment.TopCenter) }
        CompositionLocalProvider(LocalCor provides Cor.janela) { Column(Modifier.weight(1f).padding(start = 12.dp, top = 6.dp, bottom = 10.dp), Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { T(b.titulo, Modifier.weight(1f), Letra.barra.copy(fontSize = 18.sp, lineHeight = 22.sp), Color.White, 2); ZzzQuero(z, b, quero) }
            if (a != null) T("${z.c.elementos[a.el] ?: ""} · ${z.c.especialidades[a.esp] ?: ""}", estilo = Letra.miudo, linhas = 1)
            ZzzContagem(zzzInstante(if (breve) b.inicio else b.fim) ?: 0, relogio, estilo = Letra.terminal.copy(fontSize = 22.sp), cor = if (breve) Cor.lilas else Cor.ciano)
            T((if (breve) "começa " else "até ") + dataCurta(if (breve) b.inicio else b.fim), estilo = Letra.miudo, cor = Cor.lilas, linhas = 1)
            FlowRow(Modifier.padding(end = 8.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
                for (w in (b.motoresS + b.motoresA).mapNotNull { z.c.motor[it] }) Box(Modifier.clickable(role = Role.Button) { z.abrir("motor:${w.id}") }) { ZzzQuadro(w.icone, 48.dp, w.rank, descricao = "Motor ${w.nome}") }
                for (x in (b.agentesS.drop(1) + b.agentesA).mapNotNull { z.c.agente[it] }) Box(Modifier.clickable(role = Role.Button) { z.agente(x.id) }) { ZzzQuadro(x.icone, 48.dp, x.rank, descricao = x.nome) }
            }
            if (b.nota.isNotEmpty()) T(b.nota, Modifier.padding(end = 8.dp), Letra.miudo, Cor.lilas)
        } }
    }
}

/* ---------- sinais ---------- */
@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.zzzSinais(z: ZzzCena) {
    val g = z.conta.gacha; val t = ZzzTiros(g); val daConta = g.longo("syncAt") > 0
    item(key = "pity") { Janela("PITY.DAT", acoes = { if (!daConta) BotaoIcone(Icone.tune, "Ajustar moedas e pity", { z.abrir("sinais") }) }) {
        val l = listOfNotNull(Triple("Agente", t.pity, 90) to t.garantido as Boolean?, t.pityMotor?.let { Triple("Motor", it, 80) to t.motorGarantido }, t.pityEstavel?.let { Triple("Estável", it, 90) to null }, t.pityBangboo?.let { Triple("Bangboo", it, 80) to null })
        for (par in l.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((x, gar) in par) Column(Modifier.weight(1f).background(Cor.campo).border(1.dp, Cor.lilas).padding(10.dp), Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { T(x.first, Modifier.weight(1f), Letra.rotulo, Cor.apagado, 1); if (gar != null) Etiqueta(if (gar) "garantido" else if (x.first == "Motor") "75/25" else "50/50", fundo = if (gar) Cor.azul else Color.Transparent) }
            Row(verticalAlignment = Alignment.Bottom) { T("${x.second}", estilo = Letra.numero); T("/${x.third}", Modifier.padding(bottom = 4.dp), Letra.rotulo, Cor.apagado) }
            Barra(x.second / x.third.toFloat(), cor = if (x.second >= x.third * .82f) Cor.ambarEscuro else Cor.azul, descricao = "Pity de ${x.first}")
        }; if (par.size == 1) Spacer(Modifier.weight(1f)) }
    } }
    item(key = "tiros") { ZzzJanelaTiros(z, t) }
    item(key = "desejos") { Janela("DESEJOS.LST", acoes = { BotaoIcone(Icone.plus, "Adicionar desejo", { z.abrir("desejo") }) }) {
        val l = z.conta.desejos; if (l.isEmpty()) Botao("Adicionar", { z.abrir("desejo") }, icone = Icone.plus)
        Column { l.forEachIndexed { i, w -> val motor = w.tipo == "wp"; val a = z.c.agente[w.item]; val m = z.c.motor[w.item]; val nome = (if (motor) m?.nome else a?.nome) ?: return@forEachIndexed; val tem = if (motor) z.conta.temMotor(w.item) else z.conta.agente(w.item).tem
            Linha(onClick = { if (motor) z.abrir("motor:${w.item}") else z.agente(w.item) }, ultima = i == l.lastIndex) {
                ZzzQuadro((if (motor) m?.icone else a?.icone) ?: "", 48.dp, (if (motor) m?.rank else a?.rank) ?: "", modifier = Modifier.padding(vertical = 4.dp))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) { T(nome, linhas = 1); if (w.nota.isNotEmpty()) T(w.nota, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) }
                if (tem) Etiqueta("tenho", fundo = Cor.azul) else if (w.prio == 1) Etiqueta("alta", fundo = Cor.ambar)
                BotaoIcone(Icone.x, "Remover $nome", { var tirado: JsonObject? = null; var onde = 0
                    z.mudar { l2, ag -> zzzMudarDesejos(l2, ag) { d -> onde = d.indexOfFirst { it.id == w.id }; tirado = d.getOrNull(onde); d.filter { it.id != w.id } } }
                    z.mv.avisar("Removido dos desejos", "Desfazer") { tirado?.let { x -> z.mudar { l2, ag -> zzzMudarDesejos(l2, ag) { d -> if (d.any { it.id == x.id }) d else d.toMutableList().apply { add(onde.coerceIn(0, size), x) } } } } }
                })
            } } }
    } }
    item(key = "historico") { ZzzJanelaHistorico(z) }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ZzzJanelaTiros(z: ZzzCena, t: ZzzTiros) {
    val minuto = minutoAgora(); val banners = remember(z) { z.conta.banners(z.c) }; val o = remember(z, minuto) { zzzObjetivo(z.conta, banners, System.currentTimeMillis()) }
    Janela("TIROS.DAT") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Quadro("${t.agora}", "tiros agora", Modifier.weight(1f), Cor.azul); Quadro("${t.ateCerto}", "até o S", Modifier.weight(1f)); Quadro("${t.ateGarantido}", "garantido", Modifier.weight(1f)) }
        T(listOfNotNull("${zzzNumero(t.poly)} Poli", if (t.mono > 0) "${zzzNumero(t.mono)} Mono" else null, "${t.fitas} fitas", if (t.fitasEstavel > 0) "${t.fitasEstavel} estáveis" else null, if (t.boopon > 0) "${t.boopon} Boopon" else null).joinToString(" · "), estilo = Letra.miudo, cor = Cor.apagado)
        Secao("Objetivo", acao = "Trocar") { z.abrir("alvo") }
        if (o == null) T("Nenhum banner em andamento.", cor = Cor.apagado) else {
            val a = o.banner.agentesS.firstNotNullOfOrNull { z.c.agente[it] }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                ZzzQuadro(a?.icone ?: "", 72.dp, "S")
                Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
                    Row { T(o.banner.titulo, Modifier.weight(1f), Letra.barra, linhas = 1); T("${o.dias} ${plural(o.dias, "dia")}", estilo = Letra.miudo, cor = Cor.apagado) }
                    Barra(if (t.ateGarantido == 0) 1f else o.total / t.ateGarantido.toFloat(), descricao = "Tiros até o fim do banner")
                    T("${o.total} ${plural(o.total, "tiro")} até o fim", estilo = Letra.miudo, linhas = 1)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Etiqueta(if (o.faltaCerto == 0) "chega ao S" else "faltam ${o.faltaCerto} p/ o S", fundo = if (o.faltaCerto == 0) Cor.azul else Cor.ambar)
                if (!t.garantido) Etiqueta(if (o.faltaGarantido == 0) "chega ao garantido" else "faltam ${o.faltaGarantido} p/ garantir", fundo = if (o.faltaGarantido == 0) Cor.azul else Cor.ambar)
            }
        }
    }
}
@Composable private fun ZzzJanelaHistorico(z: ZzzCena) {
    val l = z.conta.puxadas; var filtro by rememberSaveable { mutableStateOf("") }; var quantas by rememberSaveable { mutableIntStateOf(30) }
    val f = filtro.ifEmpty { if (l.any { it.rank == "S" }) "S" else "todos" }
    val tiros = remember(l) { zzzTiroDoS(l) }
    val vistas = remember(l, f) { l.indices.filter { i -> when (f) { "S" -> l[i].rank == "S"; "ag" -> l[i].item in z.c.agente || Regex("avatar|agent|personag", RegexOption.IGNORE_CASE).containsMatchIn(l[i].tipo); else -> true } } }
    Janela("SINAIS.LOG", acoes = { BotaoIcone(Icone.import, "Importar por link", { z.abrir("importar") }) }) {
        Opcoes(listOf("S" to "Rank S", "ag" to "Agentes", "todos" to "Todos"), f) { filtro = it; quantas = 30 }
        if (vistas.isEmpty()) T(if (l.isEmpty()) "Nenhuma puxada ainda." else "Nada neste filtro.", cor = Cor.apagado)
        Column { for (i in vistas.take(quantas)) { val p = l[i]; val a = z.c.agente[p.item]; val w = z.c.motor[p.item]; val b = z.c.bangboo[p.item]
            Linha(onClick = if (a != null) { { z.agente(a.id) } } else if (w != null) { { z.abrir("motor:${w.id}") } } else null) {
                ZzzQuadro(a?.icone ?: w?.icone ?: b?.icone ?: "", 48.dp, p.rank, modifier = Modifier.padding(vertical = 4.dp)); Column(Modifier.weight(1f).padding(vertical = 7.dp)) { T(a?.nome ?: w?.nome ?: b?.nome ?: p.nome, linhas = 1); T((ZZZ_CANAIS[p.canal] ?: "Outro") + (data(p.quando.take(10))?.let { " · ${curta(it)} ${it.year}" } ?: ""), estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) }
                T(tiros[i] ?: p.rank, estilo = Letra.barra, cor = if (p.rank == "S") Cor.azul else Cor.apagado)
            } } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Botao(if (ZzzHoyo.sinais) "Puxando" else "Puxar HoYoLAB", { ZzzHoyo.lerSinais(z.mv, true) }, tipo = Tipo.PRINCIPAL, icone = Icone.sync, giro = zzzGirando(ZzzHoyo.sinais), ligado = !ZzzHoyo.sinais)
            if (vistas.size > quantas) Botao("Ver mais", { quantas += 60 })
        }
    }
}

/* ---------- relatório ---------- */
fun LazyListScope.zzzRelatorioItens(z: ZzzCena, exportar: (String) -> Unit) {
    val l = zzzRelatorio(z.conta, z.c)
    item(key = "resumo") { Janela("CONTA.DAT") {
        val n = listOf("${z.conta.interKnot}" to "Inter-Knot", "${l.size}/${z.c.agentes.size}" to "agentes", "${l.count { it.noTeto }}/${l.size}" to "no nível ${z.teto.nivelMax}", "${z.conta.itens.count { it.txt("tipo") == "wp" && it.sim("owned") }}" to "motores", "${z.conta.itens.count { it.txt("tipo") == "bb" && it.sim("owned") }}/${z.c.bangboos.size}" to "Bangboos", "${z.conta.cfg.int("activeDays")}" to "dias ativos")
        for (t in n.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((v, k) in t) Quadro(v, k, Modifier.weight(1f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Botao("CSV", { exportar("csv") }, icone = Icone.disk); Botao("PDF", { exportar("pdf") }, icone = Icone.disk) }
    } }
    items(l, key = { it.a.id }) { x ->
        Row(Modifier.fillMaxWidth().padding(end = 3.dp).sombraDura(3.dp).background(Cor.janela).relevo().clickable(role = Role.Button) { z.agente(x.a.id) }.padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            ZzzQuadro(x.a.icone, 64.dp, x.a.rank, "${x.r.lv}")
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { T(x.a.nome, estilo = Letra.barra, linhas = 1); T("M${x.r.mind} · Núcleo ${ZZZ_NUCLEO[x.r.nucleo.coerceIn(0, 6)]}", estilo = Letra.miudo, linhas = 1); T(x.r.sk.joinToString(" "), Modifier.semantics { contentDescription = "Habilidades " + x.r.sk.joinToString(", ") }, Letra.rotulo, Cor.azul, 1) }
            x.motor?.let { ZzzQuadro(it.icone, 44.dp, it.rank, descricao = "Motor ${it.nome}") }
            (x.d4 ?: x.d2)?.let { ZzzQuadro(it.icone, 44.dp, descricao = "Discos ${it.nome}") }
        }
    }
}
