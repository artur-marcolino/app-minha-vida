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
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import java.io.ByteArrayOutputStream

/* As folhas do ZZZ. O nome da folha aberta fica guardado: "motor:14001", "agente:1601", "equipe:nova"... */

@Composable fun ZzzFolhas(z: ZzzCena, qual: String, exportar: (String) -> Unit, fechar: () -> Unit) {
    val id = qual.substringAfter(':', ""); val n = id.toIntOrNull() ?: 0
    when (qual.substringBefore(':')) {
        "menu" -> ZzzMenu(z, exportar, fechar)
        "bateria" -> ZzzFolhaBateria(z, fechar)
        "agente" -> z.c.agente[n]?.let { ZzzFolhaAgente(z, it, fechar) } ?: fechar()
        "motor" -> z.c.motor[n]?.let { ZzzFolhaMotor(z, it, fechar) } ?: fechar()
        "bangboo" -> z.c.bangboo[n]?.let { b -> val r = z.conta.bangboo(n); Folha("BANGBOO", fechar) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { ZzzQuadro(b.icone, 112.dp, b.rank); Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { T(b.nome, estilo = Letra.barra); if (r?.sim("owned") == true) { Etiqueta("Nv. ${r.int("lv", 1)}", fundo = Cor.azul); Row(Modifier.semantics(true) { contentDescription = "${r.int("star")} estrelas" }) { repeat(r.int("star").coerceIn(0, 6)) { Pixel(Icone.star, 18.dp, Cor.ambarEscuro) } } } else Etiqueta("não tenho") } }; if (b.desc.isNotEmpty()) T(b.desc) } } ?: fechar()
        "disco" -> z.c.disco[n]?.let { d -> Folha("DISCOS", fechar) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { ZzzQuadro(d.icone, 96.dp); T(d.nome, estilo = Letra.barra) }; Secao("2 peças"); T(d.p2); Secao("4 peças"); T(d.p4) } } ?: fechar()
        "equipe" -> ZzzFolhaEquipe(z, z.equipes.find { it.id == id }, fechar)
        "desejo" -> ZzzFolhaDesejo(z, fechar)
        "sinais" -> ZzzFolhaSinais(z, fechar)
        "alvo" -> ZzzFolhaAlvo(z, fechar)
        "importar" -> ZzzFolhaImportar(z, fechar)
        "inventario" -> ZzzFolhaInventario(z, z.equipes.find { it.id == id }, fechar)
        else -> fechar()
    }
}

@Composable private fun ZzzMenu(z: ZzzCena, exportar: (String) -> Unit, fechar: () -> Unit) = Folha("ZZZ", fechar) { Column {
    val lida = z.conta.cfg.longo("syncAt")
    ItemMenu("Sincronizar HoYoLAB", Icone.sync, { fechar(); ZzzHoyo.sincronizar(z.mv) }, if (lida > 0) "última vez " + planosHa(lida, System.currentTimeMillis()) else null)
    if (lida > 0) ItemMenu("Atualizar bateria e diárias", Icone.bolt, { fechar(); ZzzHoyo.lerNota(z.mv, true) })
    ItemMenu("Inventário de materiais", Icone.disk, { z.abrir("inventario:") })
    ItemMenu("Nova equipe", Icone.plus, { z.abrir("equipe:nova") })
    ItemMenu("Adicionar desejo", Icone.star, { z.abrir("desejo") })
    ItemMenu("Importar sinais por link", Icone.import, { z.abrir("importar") })
    ItemMenu("Relatório em CSV", Icone.disk, { fechar(); exportar("csv") })
    ItemMenu("Relatório em PDF", Icone.disk, { fechar(); exportar("pdf") })
} }

@Composable private fun ZzzFolhaBateria(z: ZzzCena, fechar: () -> Unit) {
    var v by rememberSaveable { mutableIntStateOf(zzzBateria(z.conta.cfg, z.c.regras, System.currentTimeMillis()).atual) }
    Folha("BATERIA", fechar, botoes = { Spacer(Modifier.weight(1f)); Botao("Salvar", { z.mudar { l, t -> zzzPorBateria(l, v, t) }; fechar() }, tipo = Tipo.PRINCIPAL) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { ZzzArte("it/501.webp", Modifier.size(64.dp)); ZzzAjuste("Bateria agora", v, 0..240) { v = it } }
    }
}

/* ---------- agente ---------- */
private val ZzzFichaGuarda = androidx.compose.runtime.saveable.listSaver<ZzzFormAgente, Int>({ f -> listOf(if (f.tem) 1 else 0, f.lv, f.promo, f.mind, f.nucleo) + List(5) { f.sk.getOrNull(it) ?: 1 } + listOf(f.motor, f.motorLv, f.motorRef, f.d4, f.d2, f.d4g, f.d2g, if (f.prontos) 1 else 0) },
    { ZzzFormAgente(it[0] == 1, it[1], it[2], it[3], it[4], it.subList(5, 10).toList(), it[10], it[11], it[12], it[13], it[14], it[15], it[16], it[17] == 1) })
@Composable private fun ZzzFolhaAgente(z: ZzzCena, a: ZzzAgente, fechar: () -> Unit) {
    val r = z.conta.agente(a.id); val inicial = remember { ZzzFormAgente.de(r) }
    // quem abre a edição de um agente que não tem quer marcar que tem
    var f by rememberSaveable(stateSaver = ZzzFichaGuarda) { mutableStateOf(if (r.tem) inicial else inicial.copy(tem = true)) }
    var escolher by rememberSaveable { mutableStateOf("") }; val hl = r.daConta; val teto = z.teto.nivelMax
    fun disco(id: Int) = z.c.disco[id]
    Folha(a.nome.uppercase(), fechar, mudou = f != inicial && (r.tem || f != inicial.copy(tem = true)), botoes = {
        if (!hl) Botao("No nível $teto", { f = f.copy(lv = teto, promo = zzzPromo(teto - 1)) })
        Spacer(Modifier.weight(1f)); Botao("Salvar", { z.mudar { l, _ -> zzzSalvarAgente(l, a.id, f) }; z.mv.avisar("${a.nome} salvo"); fechar() }, tipo = Tipo.PRINCIPAL)
    }) {
        if (hl) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Etiqueta("da conta", fundo = Cor.azul); T("Só as metas de discos mudam aqui.", estilo = Letra.miudo, cor = Cor.apagado) }
        else Interruptor("Tenho este agente", f.tem, { f = f.copy(tem = it) })
        Column {
            ZzzAjuste("Nível", f.lv, 1..60, travado = hl) { f = f.copy(lv = it) }
            ZzzAjuste("Promoção", f.promo, 0..5, travado = hl, digita = false) { f = f.copy(promo = it) }
            ZzzAjuste("Mindscape", f.mind, 0..6, travado = hl, digita = false) { f = f.copy(mind = it) }
            ZzzAjuste("Núcleo", f.nucleo, 0..6, travado = hl, digita = false, mostrar = { ZZZ_NUCLEO[it.coerceIn(0, 6)] }) { f = f.copy(nucleo = it) }
        }
        Column { Secao("Habilidades"); ZZZ_HABILIDADES.forEachIndexed { i, n -> ZzzAjuste(n, f.sk.getOrNull(i) ?: 1, 1..12, travado = hl, digita = false) { v -> f = f.copy(sk = List(5) { k -> if (k == i) v else f.sk.getOrNull(k) ?: 1 }) } } }
        Column { Secao("Motor"); val w = z.c.motor[f.motor]
            ZzzCampoArte("Equipado", w?.icone, w?.nome ?: "Nenhum", w?.rank ?: "", hl) { escolher = "motor" }
            if (w != null) { ZzzAjuste("Nível do motor", f.motorLv, 1..60, travado = hl) { f = f.copy(motorLv = it) }; ZzzAjuste("Refinamento", f.motorRef, 1..5, travado = hl, digita = false) { f = f.copy(motorRef = it) } } }
        Column { Secao("Discos")
            for ((k, rot, id) in listOf(Triple("d4", "Em uso · 4 peças", f.d4), Triple("d2", "Em uso · 2 peças", f.d2), Triple("d4g", "Meta · 4 peças", f.d4g), Triple("d2g", "Meta · 2 peças", f.d2g))) ZzzCampoArte(rot, disco(id)?.icone, disco(id)?.nome ?: "Nenhum", travado = hl && !k.endsWith("g")) { escolher = k }
            Interruptor("Discos prontos", f.prontos, { f = f.copy(prontos = it) }) }
    }
    if (escolher == "motor") ZzzEscolher("MOTOR", remember { zzzOpcoesMotor(z, a.esp) }, f.motor, { escolher = "" }, "Nenhum") { f = f.copy(motor = it) }
    else if (escolher.isNotEmpty()) ZzzEscolher("DISCOS", remember { z.c.discos.map { ZzzOpcao(it.id, it.nome, it.icone) } }, when (escolher) { "d4" -> f.d4; "d2" -> f.d2; "d4g" -> f.d4g; else -> f.d2g }, { escolher = "" }, "Nenhum") { v -> f = when (escolher) { "d4" -> f.copy(d4 = v); "d2" -> f.copy(d2 = v); "d4g" -> f.copy(d4g = v); else -> f.copy(d2g = v) } }
}
/** Motores da especialidade primeiro, depois por rank. */
private fun zzzOpcoesMotor(z: ZzzCena, esp: Int) = z.c.motores.sortedWith(compareBy({ it.esp != esp }, { "SAB".indexOf(it.rank) }, { norm(it.nome) })).map { w -> val tem = z.conta.temMotor(w.id); ZzzOpcao(w.id, w.nome, w.icone, w.rank, true, if (tem) "tenho" else null, "${w.nome} ${w.en}") }
private fun zzzOpcoesAgente(z: ZzzCena) = z.c.agentes.sortedWith(compareBy({ !z.conta.agente(it.id).tem }, { -z.conta.agente(it.id).lv }, { norm(it.nome) })).map { a -> val r = z.conta.agente(a.id); ZzzOpcao(a.id, a.nome, a.icone, a.rank, r.tem, if (r.tem) "Nv. ${r.lv}" else null, "${a.nome} ${a.en} ${z.c.elementos[a.el]} ${z.c.especialidades[a.esp]}") }

/* ---------- motor ---------- */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ZzzFolhaMotor(z: ZzzCena, w: ZzzMotor, fechar: () -> Unit) {
    val r = z.conta.motor(w.id); val i0 = listOf(if (r?.sim("owned") == true) 1 else 0, r?.int("lv", 1) ?: 1, r?.int("ref", 1) ?: 1, r?.int("qty", 1) ?: 1)
    var tem by rememberSaveable { mutableStateOf(i0[0] == 1) }; var lv by rememberSaveable { mutableIntStateOf(i0[1]) }; var ref by rememberSaveable { mutableIntStateOf(i0[2]) }; var qtd by rememberSaveable { mutableIntStateOf(i0[3]) }
    var tudo by rememberSaveable { mutableStateOf(false) }; val inicial = remember { i0 }; val o = z.c.obtencao[w.id]
    Folha("MOTOR", fechar, mudou = listOf(if (tem) 1 else 0, lv, ref, qtd) != inicial, botoes = { Spacer(Modifier.weight(1f)); Botao("Salvar", { z.mudar { l, _ -> zzzSalvarMotor(l, w.id, tem, lv, ref, qtd) }; z.mv.avisar("${w.nome} salvo"); fechar() }, tipo = Tipo.PRINCIPAL) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { ZzzQuadro(w.icone, 112.dp, w.rank); Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) { T(w.nome, estilo = Letra.barra); T(z.c.especialidades[w.esp] ?: "", estilo = Letra.miudo, cor = Cor.apagado); T("ATQ ${w.atk} · ${w.sub}", estilo = Letra.miudo); if (o != null) Etiqueta(o.cat, fundo = Cor.ambar) } }
        val com = z.conta.meusAgentes.filter { z.conta.agente(it).motor == w.id }.mapNotNull { z.c.agente[it] }
        if (com.isNotEmpty() || (r?.int("obt") ?: 0) > 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { for (a in com) Box(Modifier.clickable(role = Role.Button) { fechar(); z.agente(a.id) }) { ZzzQuadro(a.icone, 48.dp, a.rank, descricao = "Equipado em ${a.nome}") }; if ((r?.int("obt") ?: 0) > 0) Etiqueta("${r!!.int("obt")}× nos sinais") }
        Column {
            Interruptor("Tenho este motor", tem, { tem = it })
            if (tem) { ZzzAjuste("Nível", lv, 1..60) { lv = it }; ZzzAjuste("Refinamento", ref, 1..5, digita = false) { ref = it }; ZzzAjuste("Quantidade", qtd, 1..20, digita = false) { qtd = it } }
        }
        if (o != null) Column { Secao("Como obter"); T(o.texto); if (o.detalhe.isNotEmpty()) T(o.detalhe, estilo = Letra.miudo, cor = Cor.apagado) }
        if (w.passiva.isNotEmpty()) Column { Secao("Passiva"); T(w.passiva, estilo = Letra.barra); T(w.passivaDesc, estilo = Letra.miudo) }
        Column { Secao("Do nível 1 ao 60", acao = if (tudo) "Ocultar" else "Mostrar") { tudo = !tudo }
            if (tudo) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for ((id, q) in zzzMateriaisMotor(w, z.c)) ZzzMaterialQuadro(z, id, q, 58.dp) } }
    }
}

/* ---------- equipe ---------- */
@Composable private fun ZzzFolhaEquipe(z: ZzzCena, t: ZzzEquipe?, fechar: () -> Unit) {
    val a0 = t?.alvos ?: ZzzAlvos(z.teto.nivelMax, 11, 6, z.teto.nivelMax)
    var nome by rememberSaveable { mutableStateOf(t?.nome ?: "") }; var g0 by rememberSaveable { mutableIntStateOf(t?.agentes?.getOrNull(0) ?: 0) }; var g1 by rememberSaveable { mutableIntStateOf(t?.agentes?.getOrNull(1) ?: 0) }; var g2 by rememberSaveable { mutableIntStateOf(t?.agentes?.getOrNull(2) ?: 0) }; var bb by rememberSaveable { mutableIntStateOf(t?.bangboo ?: 0) }
    var lv by rememberSaveable { mutableIntStateOf(a0.lv) }; var sk by rememberSaveable { mutableIntStateOf(a0.sk) }; var nu by rememberSaveable { mutableIntStateOf(a0.nucleo) }; var wlv by rememberSaveable { mutableIntStateOf(a0.motorLv) }
    var escolher by rememberSaveable { mutableIntStateOf(-1) }
    val agora = listOf(nome, g0, g1, g2, bb, lv, sk, nu, wlv); val inicial = remember { listOf(t?.nome ?: "", t?.agentes?.getOrNull(0) ?: 0, t?.agentes?.getOrNull(1) ?: 0, t?.agentes?.getOrNull(2) ?: 0, t?.bangboo ?: 0, a0.lv, a0.sk, a0.nucleo, a0.motorLv) }
    val ags = listOf(g0, g1, g2).filter { it > 0 }.distinct()
    Folha(if (t == null) "NOVA EQUIPE" else "EQUIPE", fechar, mudou = agora != inicial, botoes = {
        if (t != null) Botao(null, { z.mv.apagar("zzz", t.id, "Equipe apagada"); fechar() }, icone = Icone.trash, descricao = "Apagar equipe")
        Spacer(Modifier.weight(1f)); Botao("Salvar", { val id = t?.id ?: ("tm:" + novoId()); z.mudar { l, _ -> zzzSalvarEquipe(l, id, nome, ags, bb, ZzzAlvos(lv, sk, nu, wlv)) }; fechar() }, tipo = Tipo.PRINCIPAL, ligado = nome.isNotBlank() && ags.isNotEmpty())
    }) {
        Campo(nome, { nome = it.take(50) }, rotulo = "Nome", dica = "Time Fogo", teclado = KeyboardOptions(KeyboardCapitalization.Sentences))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((i, id) in listOf(g0, g1, g2, bb).withIndex()) { val a = z.c.agente[id]; val b = z.c.bangboo[id]
            Column(Modifier.weight(1f).clickable(role = Role.Button) { escolher = i }.semantics(true) { contentDescription = (if (i < 3) "Agente ${i + 1}: " else "Bangboo: ") + ((if (i < 3) a?.nome else b?.nome) ?: "vazio") }, Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) { BoxWithConstraints { ZzzQuadro((if (i < 3) a?.icone else b?.icone) ?: "", maxWidth, (if (i < 3) a?.rank else b?.rank) ?: "") }; T((if (i < 3) a?.nome else b?.nome) ?: if (i < 3) "Agente" else "Bangboo", Modifier.clearAndSetSemantics {}, Letra.miudo, linhas = 1) } } }
        Column { Secao("Metas"); ZzzAjuste("Nível dos agentes", lv, 1..60) { lv = it }; ZzzAjuste("Habilidades", sk, 1..12, digita = false) { sk = it }; ZzzAjuste("Núcleo", nu, 0..6, digita = false, mostrar = { ZZZ_NUCLEO[it.coerceIn(0, 6)] }) { nu = it }; ZzzAjuste("Nível dos motores", wlv, 1..60) { wlv = it } }
    }
    if (escolher in 0..2) ZzzEscolher("AGENTE ${escolher + 1}", remember { zzzOpcoesAgente(z) }, listOf(g0, g1, g2)[escolher], { escolher = -1 }, "Vazio") { when (escolher) { 0 -> g0 = it; 1 -> g1 = it; else -> g2 = it } }
    else if (escolher == 3) ZzzEscolher("BANGBOO", remember { z.c.bangboos.sortedWith(compareBy({ !z.conta.temBangboo(it.id) }, { norm(it.nome) })).map { b -> ZzzOpcao(b.id, b.nome, b.icone, b.rank, z.conta.temBangboo(b.id), z.conta.bangboo(b.id)?.let { "Nv. ${it.int("lv", 1)}" }) } }, bb, { escolher = -1 }, "Nenhum") { bb = it }
}

/* ---------- sinais ---------- */
@Composable private fun ZzzFolhaDesejo(z: ZzzCena, fechar: () -> Unit) {
    var tipo by rememberSaveable { mutableStateOf("ag") }; var item by rememberSaveable { mutableIntStateOf(0) }; var prio by rememberSaveable { mutableIntStateOf(1) }; var nota by rememberSaveable { mutableStateOf("") }; var escolher by rememberSaveable { mutableStateOf(false) }
    val a = z.c.agente[item]; val w = z.c.motor[item]
    Folha("DESEJO", fechar, mudou = item != 0 || nota.isNotEmpty(), botoes = { Spacer(Modifier.weight(1f)); Botao("Adicionar", { z.mudar { l, t -> zzzDesejar(l, tipo, item, prio, nota, t) }; fechar() }, tipo = Tipo.PRINCIPAL, ligado = item != 0) }) {
        Opcoes(listOf("ag" to "Agente", "wp" to "Motor"), tipo) { if (it != tipo) { tipo = it; item = 0 } }
        ZzzCampoArte(if (tipo == "ag") "Agente" else "Motor", a?.icone ?: w?.icone, a?.nome ?: w?.nome ?: "Escolher", a?.rank ?: w?.rank ?: "") { escolher = true }
        Column { T("Prioridade", estilo = Letra.miudo, cor = Cor.apagado); Opcoes(listOf(1 to "Alta", 2 to "Média", 3 to "Baixa"), prio) { prio = it } }
        Campo(nota, { nota = it.take(60) }, rotulo = "Observação", dica = "M0 e assinatura")
    }
    if (escolher) ZzzEscolher(if (tipo == "ag") "AGENTE" else "MOTOR", remember(tipo) { if (tipo == "ag") zzzOpcoesAgente(z) else zzzOpcoesMotor(z, 0) }, item, { escolher = false }) { item = it }
}
@Composable private fun ZzzFolhaSinais(z: ZzzCena, fechar: () -> Unit) {
    val t = ZzzTiros(z.conta.gacha)
    var poly by rememberSaveable { mutableIntStateOf(t.poly) }; var fitas by rememberSaveable { mutableIntStateOf(t.fitas) }; var pity by rememberSaveable { mutableIntStateOf(t.pity) }; var guar by rememberSaveable { mutableStateOf(t.garantido) }; var membro by rememberSaveable { mutableStateOf(t.membro) }
    Folha("MOEDAS E PITY", fechar, mudou = listOf<Any>(poly, fitas, pity, guar, membro) != listOf<Any>(t.poly, t.fitas, t.pity, t.garantido, t.membro), botoes = { Spacer(Modifier.weight(1f)); Botao("Salvar", { z.mudar { l, a -> zzzMudarGacha(l, a) { it.com("poly" to poly, "tapes" to fitas, "pity" to pity, "guar" to guar, "interKnotPass" to membro) } }; fechar() }, tipo = Tipo.PRINCIPAL) }) { Column {
        ZzzAjuste("Polychromes", poly, 0..999_999) { poly = it }; ZzzAjuste("Master Tapes", fitas, 0..9999) { fitas = it }; ZzzAjuste("Pity", pity, 0..89) { pity = it }
        Interruptor("Próximo S garantido", guar, { guar = it }); Interruptor("Inter-Knot Membership", membro, { membro = it })
    } }
}
@Composable private fun ZzzFolhaAlvo(z: ZzzCena, fechar: () -> Unit) { val alvo = z.conta.gacha.txt("alvo"); val agora = remember { System.currentTimeMillis() }
    fun por(id: String) { z.mudar { l, t -> zzzMudarGacha(l, t) { it.com("alvo" to id) } }; fechar() }
    Folha("OBJETIVO", fechar) { Column {
        Linha(onClick = { por("") }) { Box(Modifier.size(48.dp), Alignment.Center) { Pixel(Icone.cal, 20.dp, Cor.azul) }; T("O que estiver em andamento", Modifier.weight(1f)); if (alvo.isEmpty()) Pixel(Icone.check, 18.dp, Cor.azul) }
        for (b in z.conta.banners(z.c).filter { zzzFase(it, agora) != ZzzFase.FIM || it.id == alvo }) { val a = b.agentesS.firstNotNullOfOrNull { z.c.agente[it] }; Linha(onClick = { por(b.id) }) { ZzzQuadro(a?.icone ?: "", 48.dp, "S"); Column(Modifier.weight(1f).padding(vertical = 8.dp)) { T(b.titulo, linhas = 1); T(b.fase, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) }; if (alvo == b.id) Pixel(Icone.check, 18.dp, Cor.azul) } }
    } }
}
@Composable private fun ZzzFolhaImportar(z: ZzzCena, fechar: () -> Unit) { var link by rememberSaveable { mutableStateOf("") }
    Folha("IMPORTAR SINAIS", fechar, mudou = link.isNotEmpty() && !ZzzHoyo.sinais, botoes = { Spacer(Modifier.weight(1f)); Botao(if (ZzzHoyo.sinais) "Importando" else "Importar", { ZzzHoyo.importar(z.mv, link.trim(), fechar) }, tipo = Tipo.PRINCIPAL, ligado = link.isNotBlank() && !ZzzHoyo.sinais) }) {
        Campo(link, { link = it }, rotulo = "Link do histórico no jogo", dica = "https://…authkey=…", linhas = 4, teclado = KeyboardOptions(keyboardType = KeyboardType.Uri))
    }
}

/* ---------- inventário ---------- */
@Composable private fun ZzzFolhaInventario(z: ZzzCena, t: ZzzEquipe?, fechar: () -> Unit) {
    var novos by rememberSaveable { mutableStateOf(HashMap<Int, Long>()) }; var q by rememberSaveable { mutableStateOf("") }; var descartar by remember { mutableStateOf(false) }
    val precisa = remember(z, t) { val m = HashMap<Int, Double>(); for (e in if (t != null) listOf(t) else z.equipes) for ((k, v) in zzzFaltaParaEquipe(e, z.conta, z.c)) m[k] = (m[k] ?: 0.0) + v; m }
    val ordem = remember(q) { val n = norm(q.trim()); z.c.materiais.values.filter { it.id != 501 && (n.isEmpty() || n in norm(it.nome)) }.sortedWith(compareBy({ it.id !in precisa }, { (z.conta.inventario[it.id] ?: 0.0) <= 0 }, { it.id })) }
    val sair = { if (novos.isNotEmpty()) descartar = true else fechar() }
    ZzzFolhaAlta("INVENTÁRIO", sair) {
        Campo(q, { q = it }, Modifier.padding(12.dp), dica = "Buscar material")
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) { items(ordem, key = { it.id }) { m -> val v = novos[m.id] ?: z.conta.inventario[m.id]?.toLong() ?: 0
            Linha { ZzzArte(m.icone, Modifier.size(40.dp)); Column(Modifier.weight(1f).padding(vertical = 8.dp)) { T(m.nome, linhas = 2); precisa[m.id]?.let { T("pede ${zzzNumero(it)}", estilo = Letra.miudo, cor = Cor.apagado, linhas = 1) } }
                Campo(if (v == 0L) "" else "$v", { s -> novos = HashMap(novos).apply { put(m.id, s.filter(Char::isDigit).take(8).toLongOrNull() ?: 0) } }, Modifier.width(112.dp).semantics { contentDescription = "Quantidade de ${m.nome}" }, dica = "0", teclado = KeyboardOptions(keyboardType = KeyboardType.Number)) } } }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Botao("Zerar", { val antes = z.conta.cfg["inv"]; z.mudar { l, a -> zzzMudarCfg(l, a) { it.com("inv" to objeto()) } }; z.mv.avisar("Inventário zerado", "Desfazer") { z.mudar { l, a -> zzzMudarCfg(l, a) { it.com("inv" to antes) } } }; fechar() }, ligado = z.conta.inventario.values.any { it > 0 })
            Spacer(Modifier.weight(1f)); Botao("Salvar", { val n = novos; z.mudar { l, a -> zzzSalvarInventario(l, n, a) }; fechar() }, tipo = Tipo.PRINCIPAL, ligado = novos.isNotEmpty())
        }
    }
    if (descartar) Confirmar("Descartar o que você mudou?", "O inventário tem mudanças que não foram salvas.", "Descartar", { descartar = false; fechar() }, { descartar = false })
}

/* ---------- PDF ---------- */
/** Relatório da conta em A4, com a arte de cada agente, motor e disco. */
fun zzzPdf(z: ZzzCena, arte: (String) -> Bitmap?): ByteArray {
    val doc = PdfDocument(); val l = zzzRelatorio(z.conta, z.c); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); val porFolha = 14; val alto = 50f
    fun img(c: android.graphics.Canvas, a: String?, x: Float, y: Float) { if (!a.isNullOrEmpty()) runCatching { arte(a) }.getOrNull()?.let { c.drawBitmap(it, null, RectF(x, y, x + 42, y + 42), p) } }
    l.chunked(porFolha).forEachIndexed { n, parte ->
        val f = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, n + 1).create()); val c = f.canvas
        fun texto(s: String, x: Float, y: Float, t: Float = 9f, forte: Boolean = false) { p.textSize = t; p.isFakeBoldText = forte; p.color = android.graphics.Color.BLACK; c.drawText(s, x, y, p) }
        texto("Zenless Zone Zero · Inter-Knot ${z.conta.interKnot} · ${longa(z.mv.hoje.value)} de ${z.mv.hoje.value.year}", 36f, 46f, 13f, true)
        parte.forEachIndexed { i, x -> val y = 64f + i * alto
            img(c, x.a.icone, 36f, y); texto(x.a.nome, 86f, y + 17, 11f, true); texto("Rank ${x.a.rank} · ${z.c.elementos[x.a.el]} · ${z.c.especialidades[x.a.esp]}", 86f, y + 32)
            texto("Nv. ${x.r.lv} · M${x.r.mind} · Núcleo ${ZZZ_NUCLEO[x.r.nucleo.coerceIn(0, 6)]}", 236f, y + 17, 10f); texto("Habilidades ${x.r.sk.joinToString("/")}", 236f, y + 32)
            img(c, x.motor?.icone, 366f, y); x.motor?.let { texto(it.nome.take(20), 412f, y + 17, 8f); texto("Nv. ${x.r.motorLv} · R${x.r.motorRef}", 412f, y + 30, 8f) }
            img(c, x.d4?.icone ?: x.d2?.icone, 512f, y)
            p.color = 0xFFB9B5FF.toInt(); c.drawLine(36f, y + 46, 559f, y + 46, p) }
        doc.finishPage(f)
    }
    return ByteArrayOutputStream().also { doc.writeTo(it); doc.close() }.toByteArray()
}
