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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.sp

/* A tela de um agente e a de uma equipe. */

@OptIn(ExperimentalLayoutApi::class)
@Composable fun ZzzTelaAgente(z: ZzzCena, id: Int) {
    val a = z.c.agente[id]; val hoje = hojeAgora()
    if (a == null) { Tela(Area.ZZZ, voltar = true) { item { Janela("AGENTE.DAT") { T("Este agente não está no catálogo.") } } }; return }
    val r = z.conta.agente(id); val teto = z.teto.nivelMax
    val plano = remember(z, id, hoje) { zzzPlanoDeFarm(zzzFaltaParaAgente(a, r, ZzzAlvos(teto, 11, 6, teto), z.c), z.conta, z.c, System.currentTimeMillis(), hoje) }
    val time = z.equipes.find { id in it.agentes }; val editar = { z.abrir("agente:$id") }
    Tela(Area.ZZZ, a.nome.uppercase(), voltar = true, buscar = false, acoes = { BotaoIcone(Icone.tune, "Editar ${a.nome}", editar, tamanho = 20.dp) }) {
        item(key = "cabeca") {
            Box(Modifier.fillMaxWidth().padding(end = 5.dp).height(330.dp).sombraDura().pontilhado(zzzCorElemento(a.el).copy(alpha = .35f)).relevo(claro = Cor.azulClaro, escuro = Cor.azul).clipToBounds()) {
                ZzzArte(a.retrato, Modifier.align(Alignment.BottomEnd).fillMaxHeight().width(196.dp).padding(top = 10.dp, end = 8.dp), "Retrato de ${a.nome}", alinhar = Alignment.BottomCenter)
                CompositionLocalProvider(LocalCor provides Color.White) { Column(Modifier.fillMaxHeight().width(190.dp).padding(14.dp), Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Etiqueta("rank ${a.rank}", fundo = zzzCorRank(a.rank)); if (!r.tem) Etiqueta("não tenho", fundo = Cor.janela) }
                    T(a.nome, estilo = Letra.titulo, linhas = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).background(zzzCorElemento(a.el))); T("${z.c.elementos[a.el] ?: ""} · ${z.c.especialidades[a.esp] ?: ""}", estilo = Letra.miudo, linhas = 1) }
                    z.c.faccoes[a.fac]?.let { T(it, Modifier.width(150.dp), Letra.miudo, Cor.lilas, 2) }
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.semantics(true) { contentDescription = "Nível ${r.lv} de $teto" }, verticalAlignment = Alignment.Bottom) { T("${r.lv}", Modifier.clearAndSetSemantics {}, Letra.numero.copy(fontSize = 52.sp, lineHeight = 54.sp)); T("/$teto", Modifier.clearAndSetSemantics {}.padding(bottom = 7.dp), Letra.barra, Cor.lilas) }
                    Barra(r.lv / teto.toFloat(), Modifier.width(140.dp))
                    Row(Modifier.semantics(true) { contentDescription = "Mindscape ${r.mind} de 6" }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { T("M${r.mind}", Modifier.clearAndSetSemantics {}.width(28.dp), Letra.rotulo, Cor.ciano); for (n in 1..6) Box(Modifier.size(14.dp).background(if (r.mind >= n) Cor.ciano else Cor.fundo).border(1.dp, Cor.lilas)) }
                } }
            }
        }
        if (!r.tem) item(key = "tenho") { Botao("Tenho este agente", editar, tipo = Tipo.PRINCIPAL, icone = Icone.plus) }
        item(key = "habilidades") { Janela("HABILIDADES.DAT") {
            Row(Modifier.clickable(role = Role.Button, onClickLabel = "Editar", onClick = editar), Arrangement.spacedBy(5.dp)) { ZZZ_HABILIDADES.forEachIndexed { i, nome -> val n = r.sk.getOrNull(i) ?: 1
                Column(Modifier.weight(1f).background(Cor.campo).border(1.dp, Cor.lilas).semantics(true) { contentDescription = "$nome, nível $n" }.padding(vertical = 8.dp, horizontal = 4.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                    T("$n", Modifier.clearAndSetSemantics {}, Letra.titulo, if (n >= 11) Cor.azul else Cor.texto); Barra(n / 12f); T(if (i == 2) "Assist." else nome, Modifier.clearAndSetSemantics {}, Letra.rotulo.copy(fontSize = 12.sp), Cor.apagado, 1) } } }
            Row(Modifier.semantics(true) { contentDescription = "Núcleo ${ZZZ_NUCLEO[r.nucleo.coerceIn(0, 6)]}" }, Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { T("Núcleo", Modifier.clearAndSetSemantics {}.weight(1f), linhas = 1); for (n in 1..6) Box(Modifier.size(30.dp).background(if (r.nucleo >= n) Cor.azul else Cor.campo).relevo(r.nucleo < n), Alignment.Center) { T(ZZZ_NUCLEO[n], Modifier.clearAndSetSemantics {}, Letra.barra, if (r.nucleo >= n) Color.White else Cor.apagado) } }
        } }
        item(key = "equipamento") { val w = z.c.motor[r.motor]; val d4 = z.c.disco[r.d4]; val d2 = z.c.disco[r.d2]; val m4 = z.c.disco[r.d4g]?.takeIf { it.id != r.d4 }; val m2 = z.c.disco[r.d2g]?.takeIf { it.id != r.d2 }
            Janela("EQUIPAMENTO.DAT", acoes = { if (r.discosProntos) Etiqueta("discos prontos", Modifier.padding(end = 6.dp), Cor.janela) }) {
                Linha(onClick = { if (w != null) z.abrir("motor:${w.id}") else editar() }) { ZzzQuadro(w?.icone ?: "", 72.dp, w?.rank ?: ""); Column(Modifier.weight(1f).padding(vertical = 6.dp), Arrangement.spacedBy(5.dp)) { T(w?.nome ?: "Sem motor", linhas = 2); if (w != null) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { T("Nv. ${r.motorLv}", estilo = Letra.rotulo); T("R${r.motorRef}", estilo = Letra.rotulo, cor = Cor.azul) }; Barra(r.motorLv / 60f) } } }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for ((n, d) in listOf("4×" to d4, "2×" to d2)) Row(Modifier.weight(1f).clickable(role = Role.Button) { if (d != null) z.abrir("disco:${d.id}") else editar() }.semantics(true) {}, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { ZzzQuadro(d?.icone ?: "", 60.dp); Column { T(n, estilo = Letra.barra, cor = Cor.azul); T(d?.nome ?: "—", estilo = Letra.miudo, linhas = 2) } } }
                if (m4 != null || m2 != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Etiqueta("meta", fundo = Cor.ambar); for (d in listOfNotNull(m4, m2)) { ZzzQuadro(d.icone, 40.dp); T(d.nome, Modifier.weight(1f), Letra.miudo, linhas = 2) } }
            } }
        item(key = "materiais") { ZzzJanelaMateriais(z, "Até o nível $teto", plano, null) { zzzEnviarFarm(z.mv, a.nome, plano.dias.take(1)) } }
        if (time != null) item(key = "equipe") { Janela(time.nome, Modifier.clickable(role = Role.Button) { z.nav.ir(Area.ZZZ, "equipe:${time.id}") }) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (m in time.agentes.mapNotNull { z.c.agente[it] }) Box(Modifier.clickable(m.id != id, role = Role.Button) { z.agente(m.id) }) { ZzzQuadro(m.icone, 72.dp, m.rank, z.conta.agente(m.id).takeIf { it.tem }?.let { "Nv. ${it.lv}" }, m.nome) } } } }
    }
}

/** O que falta, pela imagem. Tocar num material diz onde conseguir. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ZzzJanelaMateriais(z: ZzzCena, titulo: String, p: ZzzPlano, equipe: String?, enviar: () -> Unit) {
    var aberto by rememberSaveable { mutableStateOf<Int?>(null) }
    Janela("MATERIAIS.DAT", acoes = { BotaoIcone(Icone.disk, "Meu inventário", { z.abrir("inventario:${equipe ?: ""}") }) }) {
        if (p.falta.isEmpty()) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Pixel(Icone.check, 20.dp, Cor.azul); T("Nada falta.", estilo = Letra.barra) }; return@Janela }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { T(titulo, Modifier.weight(1f), linhas = 1); ZzzArte("it/501.webp", Modifier.size(28.dp), "bateria"); T(zzzNumero(p.bateria), estilo = Letra.barra); T("· ${p.dias.size} ${plural(p.dias.size, "dia")}", estilo = Letra.miudo, cor = Cor.apagado) }
        BoxWithConstraints { val lado = (maxWidth - 24.dp) / 5; FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for ((id, q) in p.falta.entries.sortedBy { e -> p.tarefas.find { it.material == e.key }?.prio ?: 9 }) ZzzMaterialQuadro(z, id, q, lado) { aberto = id } } }
        Botao("Enviar para Tarefas", enviar, tipo = Tipo.PRINCIPAL, icone = Icone.check, ligado = p.dias.isNotEmpty())
    }
    aberto?.let { id -> val m = z.c.materiais[id]; val t = p.tarefas.filter { it.material == id }
        Folha("MATERIAL", { aberto = null }) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { ZzzQuadro(m?.icone ?: "", 72.dp); Column { T(m?.nome ?: "Item $id", estilo = Letra.barra); T("faltam ${zzzNumero(p.falta[id] ?: 0.0)}") } }
            Column { for (x in t) Linha { Column(Modifier.weight(1f).padding(vertical = 8.dp)) { T(x.local); if (z.c.fonte(id)?.chefe?.isNotEmpty() == true) T(z.c.fonte(id)!!.chefe, estilo = Letra.miudo, cor = Cor.apagado) }; if (x.lutas > 0) { T("${x.lutas}×", estilo = Letra.rotulo); ZzzCusto(x.bateria) } } }
            t.firstOrNull { it.dica.isNotEmpty() }?.let { T(it.dica, estilo = Letra.miudo, cor = Cor.apagado) }
        } }
}
@Composable fun ZzzMaterialQuadro(z: ZzzCena, id: Int, q: Double, lado: androidx.compose.ui.unit.Dp, onClick: (() -> Unit)? = null) { val m = z.c.materiais[id]
    Column(Modifier.width(lado).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).semantics(true) { contentDescription = "${m?.nome ?: id}, ${zzzNumero(q)}" }, horizontalAlignment = Alignment.CenterHorizontally) {
        ZzzQuadro(m?.icone ?: "", lado, when (m?.rank) { "3" -> "A"; "2" -> "B"; "4" -> "S"; else -> "" }); T(zzzCompacto(q), Modifier.clearAndSetSemantics {}.padding(top = 2.dp), Letra.rotulo, linhas = 1)
    } }
/** "2,3 mi", "450 mil", "60". */
fun zzzCompacto(q: Double): String = when { q >= 1e6 -> "%.1f mi".format(PT, q / 1e6); q >= 10_000 -> "${(q / 1000).toInt()} mil"; else -> zzzNumero(q) }

@OptIn(ExperimentalLayoutApi::class)
@Composable fun ZzzTelaEquipe(z: ZzzCena, id: String) {
    val t = z.equipes.find { it.id == id }; val hoje = hojeAgora()
    // apagada (aqui ou em outro aparelho): volta
    if (t == null) { LaunchedEffect(id) { z.nav.voltar() }; Tela(Area.ZZZ, voltar = true) { }; return }
    val plano = remember(z, id, hoje) { zzzPlanoDeFarm(zzzFaltaParaEquipe(t, z.conta, z.c), z.conta, z.c, System.currentTimeMillis(), hoje) }
    val ags = t.agentes.mapNotNull { z.c.agente[it] }; var dias by rememberSaveable { mutableIntStateOf(3) }; var condicao by rememberSaveable { mutableStateOf(false) }
    val cafe = z.conta.cfg["cafe"] != kotlinx.serialization.json.JsonPrimitive(false)
    Tela(Area.ZZZ, t.nome.uppercase(), voltar = true, buscar = false, acoes = { BotaoIcone(Icone.tune, "Editar equipe", { z.abrir("equipe:$id") }, tamanho = 20.dp) }) {
        item(key = "time") { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (a in ags) { val r = z.conta.agente(a.id); val s = zzzSinergia(a, ags)
                Column(Modifier.weight(1f).height(228.dp).background(Cor.fundo).border(2.dp, zzzCorRank(a.rank)).clickable(role = Role.Button) { z.agente(a.id) }) {
                    Box(Modifier.fillMaxWidth().weight(1f).background(zzzCorElemento(a.el).copy(alpha = .5f)).clipToBounds()) { ZzzArte(a.retrato, Modifier.fillMaxSize(), escala = ContentScale.Crop, alinhar = Alignment.TopCenter, apagada = !r.tem); if (r.tem) T("Nv. ${r.lv}", Modifier.align(Alignment.BottomEnd).background(Cor.fundo).padding(horizontal = 5.dp, vertical = 2.dp), Letra.rotulo, Color.White) }
                    Column(Modifier.fillMaxWidth().padding(6.dp), Arrangement.spacedBy(4.dp)) { T(a.nome, estilo = Letra.rotulo, cor = Color.White, linhas = 1); Etiqueta(when (s) { ZzzSinergia.ATIVA -> "ativa"; ZzzSinergia.INATIVA -> "inativa"; else -> "conferir" }, fundo = when (s) { ZzzSinergia.ATIVA -> Cor.azul; ZzzSinergia.INATIVA -> Cor.ambar; else -> Cor.janela }) }
                } }
            repeat(3 - ags.size) { Spacer(Modifier.weight(1f)) }
        } }
        item(key = "metas") { Janela("METAS.DAT") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                z.c.bangboo[t.bangboo]?.let { b -> Box(Modifier.clickable(role = Role.Button) { z.abrir("bangboo:${b.id}") }) { ZzzQuadro(b.icone, 64.dp, b.rank, descricao = b.nome) } }
                FlowRow(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { for (s in listOf("Nv. ${t.alvos.lv}", "Hab. ${t.alvos.sk}", "Núcleo ${ZZZ_NUCLEO[t.alvos.nucleo.coerceIn(0, 6)]}", "Motor ${t.alvos.motorLv}")) Etiqueta(s) }
                Botao(null, { condicao = true }, icone = Icone.eye, descricao = "Condições das habilidades adicionais")
            }
            Interruptor("Café todo dia", cafe, { on -> z.mudar { l, a -> zzzMudarCfg(l, a) { it.com("cafe" to on) } } })
        } }
        item(key = "farm") { Janela("FARM.LOG") {
            if (plano.dias.isEmpty()) T("Metas atingidas.", estilo = Letra.barra)
            for (d in plano.dias.take(dias)) Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { T(relativa(d.data, hoje), Modifier.width(64.dp), Letra.barra, Cor.azul, 1); Barra(d.usada / d.max.toFloat(), Modifier.weight(1f), descricao = "Bateria do dia"); T("${d.usada}/${d.max}", estilo = Letra.rotulo) }
                ZzzPassos(z, d.passos)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (plano.dias.isNotEmpty()) { Botao("Enviar hoje", { zzzEnviarFarm(z.mv, t.nome, plano.dias.take(1)) }, tipo = Tipo.PRINCIPAL, icone = Icone.check); Botao("Enviar 7 dias", { zzzEnviarFarm(z.mv, t.nome, plano.dias.take(7)) }) }
                if (plano.dias.size > dias) Botao("Ver ${if (dias < 7) "7 dias" else "todos"}", { dias = if (dias < 7) 7 else 90 })
            }
        } }
        item(key = "materiais") { ZzzJanelaMateriais(z, "Para as metas", plano, id) { zzzEnviarFarm(z.mv, t.nome, plano.dias.take(1)) } }
    }
    if (condicao) Folha("HABILIDADES ADICIONAIS", { condicao = false }) { for (a in ags) Linha { ZzzQuadro(a.icone, 48.dp, a.rank); Column(Modifier.weight(1f).padding(vertical = 8.dp)) { T(a.nome, estilo = Letra.barra); T(a.adicional?.texto?.ifEmpty { null } ?: "Condição não identificada", estilo = Letra.miudo, cor = Cor.apagado) } } }
}
