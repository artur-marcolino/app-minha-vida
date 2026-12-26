package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject

/**
 * A conversa virada itens da lista. A chave é a posição (turno e parte), não o id: a resposta ao vivo e a mesma resposta lida do
 * histórico ficam no mesmo lugar, e a rolagem não pula quando uma troca pela outra.
 */
internal sealed class ItemDaVez(val chave: String) {
    class Dono(k: String, val t: Turno) : ItemDaVez(k)
    /** com = quem fala, quando este é o primeiro item da resposta. */
    class Texto(k: String, val texto: String, val hermes: Boolean, val nome: Boolean) : ItemDaVez(k)
    class SoNome(k: String, val hermes: Boolean, val cursor: Boolean) : ItemDaVez(k)
    class Arquivo(k: String, val id: String) : ItemDaVez(k)
    class Grupo(k: String, val g: ParteConversa.Grupo, val vivo: Boolean) : ItemDaVez(k)
    class Peca(k: String, val b: BlocoConversa) : ItemDaVez(k)
    class Pe(k: String, val t: Turno, val ultima: Boolean) : ItemDaVez(k)
}
internal fun itensDoTurno(t: Turno, i: Int, ultima: Boolean): List<ItemDaVez> {
    if (t.dono) return listOf(ItemDaVez.Dono("$i:0", t))
    val out = mutableListOf<ItemDaVez>(); val hermes = t.com == HERMES; fun k() = "$i:${out.size}"
    val partes = agrupar(t.blocos.ifEmpty { if (t.texto.isEmpty()) emptyList() else listOf(BlocoConversa.Texto(t.texto)) })
    val prim = (partes.firstOrNull() as? ParteConversa.Um)?.b as? BlocoConversa.Texto; val comeca = prim != null && trechos(prim.texto, t.viva).firstOrNull() is TrechoConversa.Texto
    if (!comeca) out += ItemDaVez.SoNome(k(), hermes, t.viva && partes.isEmpty())
    partes.forEachIndexed { n, p ->
        when (p) {
            is ParteConversa.Grupo -> out += ItemDaVez.Grupo(k(), p, t.viva && n == partes.lastIndex)
            is ParteConversa.Um -> when (val b = p.b) {
                is BlocoConversa.Texto -> for (x in trechos(b.texto, t.viva)) out += when (x) { is TrechoConversa.Texto -> ItemDaVez.Texto(k(), x.t, hermes, out.isEmpty()); is TrechoConversa.ArquivoConversa -> ItemDaVez.Arquivo(k(), x.id) }
                else -> out += ItemDaVez.Peca(k(), b)
            }
        }
    }
    if (!t.viva) out += ItemDaVez.Pe(k(), t, ultima)
    return out
}

/** Uma Rami só: quem não é ela nem o dono é um agente. */
internal val LocalUna = staticCompositionLocalOf { false }
/** "RAMI>", "HERMES>" ou "C:\HUB>", com a largura que recua o texto. */
@Composable internal fun Nome(quem: String, modifier: Modifier = Modifier) {
    val (s, cor) = when (quem) { RAMI -> "RAMI>" to Cor.rosa; HERMES -> (if (LocalUna.current) "AGENTE>" else "HERMES>") to CorHermesNome; else -> "C:\\HUB>" to Cor.ciano }
    T(s, modifier.width(recuo(quem)), Vt.copy(shadow = brilho(cor)), cor, 1)
}
@Composable internal fun recuo(quem: String) = with(LocalDensity.current) { ((if (quem == RAMI) 6 else 8) * 7.8f).sp.toDp() }

@Composable internal fun ItemDaLinha(it: ItemDaVez, a: Acoes) {
    when (it) {
        is ItemDaVez.Dono -> FalaDoDono(it.t.texto, a, Modifier.padding(top = 10.dp, bottom = 4.dp))
        is ItemDaVez.SoNome -> Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) { Nome(if (it.hermes) HERMES else RAMI); if (it.cursor) Cursor(if (it.hermes) CorHermesNome else Cor.rosa) }
        is ItemDaVez.Texto -> Row(Modifier.fillMaxWidth().padding(top = if (it.nome) 6.dp else 4.dp, bottom = 4.dp)) {
            val q = if (it.hermes) HERMES else RAMI
            if (it.nome) Nome(q) else Spacer(Modifier.width(recuo(q)))
            (if (it.hermes) CorHermes else Cor.rosa).let { cor -> Markdown(it.texto, Modifier.weight(1f), cor, Vt.copy(shadow = brilho(cor))) }
        }
        is ItemDaVez.Arquivo -> Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { CartaoArquivo(it.id, a) }
        is ItemDaVez.Grupo -> GrupoDeEtapas(it.g, it.vivo, a.c)
        is ItemDaVez.Peca -> Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { PecaDaResposta(it.b, a) }
        is ItemDaVez.Pe -> PeDaResposta(it.t, it.ultima, a)
    }
}

private val ENDERECO = Regex("https?://[^\\s<>\"']*[^\\s<>\"'.,;:!?)]")
@Composable private fun FalaDoDono(texto: String, a: Acoes, modifier: Modifier = Modifier) {
    val limpo = semMarcadores(texto); val arquivos = arquivosDo(texto)
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        Row {
            Nome("dono")
            if (limpo.isNotEmpty()) SelectionContainer(Modifier.weight(1f)) {
                BasicText(remember(limpo) {
                    buildAnnotatedString {
                        var de = 0
                        for (m in ENDERECO.findAll(limpo)) { append(limpo.substring(de, m.range.first)); withLink(LinkAnnotation.Url(m.value, TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)))) { append(m.value) }; de = m.range.last + 1 }
                        append(limpo.substring(de))
                    }
                }, style = Vt.copy(color = Cor.ciano, shadow = brilho(Cor.ciano)))
            }
        }
        for (id in arquivos) CartaoArquivo(id, a)
    }
}
@Composable internal fun Cursor(cor: Color) {
    var on by remember { mutableStateOf(true) }; val anda = comMovimento()
    LaunchedEffect(anda) { while (anda) { delay(500); on = !on } }
    Box(Modifier.size(9.dp, 18.dp).background(if (on) cor else Color.Transparent))
}
/** Etiqueta ciano que se toca; o alvo tem 48 dp. */
@Composable internal fun Etiquetinha(texto: String, descricao: String = texto, onClick: () -> Unit) =
    Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).semantics { if (descricao != texto) contentDescription = descricao }, Alignment.Center) { T(texto.uppercase(), Modifier.border(1.dp, Cor.ciano).padding(horizontal = 6.dp, vertical = 3.dp), Letra.rotulo.copy(fontSize = 12.sp, lineHeight = 14.sp), Cor.ciano, 1) }

/* ---------- etapas ---------- */
private const val A_VISTA = 8 // etapas à vista enquanto trabalha; as anteriores ficam atrás de um toque

@Composable private fun GrupoDeEtapas(g: ParteConversa.Grupo, vivo: Boolean, c: ConversaAberta) {
    if (g.itens.size == 1) { Passo(g.itens[0], c); return }
    val k = "g:" + g.id; val aberto = c.abertos[k] ?: vivo
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button) { c.abertos[k] = !aberto }.semantics { stateDescription = if (aberto) "Aberto" else "Fechado" }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            T(if (aberto) "[-]" else "[+]", Modifier.clearAndSetSemantics {}, Vt); T(resumoGrupo(g.itens), estilo = Vt, cor = Cor.lilas)
        }
        if (aberto) {
            val sobra = if (vivo && c.abertos["t:" + g.id] != true) g.itens.size - A_VISTA else 0
            Column(Modifier.fillMaxWidth().drawBehind { val e = 2.dp.toPx(); drawLine(Cor.apagado, Offset(e / 2, 0f), Offset(e / 2, size.height), e, pathEffect = PathEffect.dashPathEffect(floatArrayOf(e * 2, e * 2))) }.padding(start = 10.dp)) {
                if (sobra > 0) Etiquetinha("ver mais $sobra") { c.abertos["t:" + g.id] = true }
                for (b in if (sobra > 0) g.itens.drop(sobra) else g.itens) Passo(b, c)
            }
        }
    }
}
/** Uma ação ou um raciocínio: uma linha que abre ao tocar. */
@Composable private fun Passo(b: BlocoConversa, c: ConversaAberta) {
    val e = b as? BlocoConversa.Etapa; val k = if (e != null) "e:" + e.id else "p:" + (b as BlocoConversa.Pensou).id; val aberto = c.abertos[k] == true
    Column(Modifier.fillMaxWidth()) {
        val (nome, detalhe) = if (e != null) nomeDaEtapa(e) else "Raciocínio" to ""
        val cor = if (e?.erro == true) Cor.ambar else Cor.lilas
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button) { c.abertos[k] = !aberto }.semantics { stateDescription = if (aberto) "Aberto" else "Fechado" }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            val sinal = when { e == null -> "[?]"; e.erro -> "[ERRO]"; e.fim != 0L -> "[OK]"; else -> "[..]" }
            T(sinal, Modifier.widthIn(min = 38.dp), Vt, if (sinal == "[OK]") Cor.ciano else cor)
            BasicText(buildAnnotatedString { append(nome); if (detalhe.isNotEmpty()) { append(" "); pushStyle(SpanStyle(if (e?.erro == true) Cor.ambar else Cor.janela)); append(detalhe) } }, Modifier.weight(1f), Vt.copy(color = cor), maxLines = if (aberto) 6 else 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (e != null && e.fim != 0L && e.ini != 0L) duracaoCurta(e.fim - e.ini).let { if (it.isNotEmpty()) T(it, estilo = Vt, cor = Cor.lilas) }
        }
        if (aberto) SelectionContainer(Modifier.padding(bottom = 8.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (e == null) Trecho13((b as BlocoConversa.Pensou).texto)
                else {
                    e.comando.ifEmpty { e.previa }.let { if (it.isNotEmpty()) Trecho13("> $it", Cor.ciano) }
                    if (e.saida.isNotEmpty()) Trecho13(e.saida) else T(if (e.fim != 0L) "Sem texto de resultado." else "Ainda em andamento.", estilo = Letra.miudo, cor = Cor.lilas)
                }
            }
        }
    }
}
@Composable private fun Trecho13(s: String, cor: Color = Cor.janela) =
    Box(Modifier.fillMaxWidth().background(Cor.pontilhado).heightIn(max = 260.dp).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp)) { T(s, estilo = Letra.miudo.copy(fontSize = 13.sp, lineHeight = 19.sp), cor = cor) }

/* ---------- peças: lista de tarefas, subagentes, trabalhos, aprovação ---------- */
@Composable internal fun tempoDesde(desde: Long): String {
    var t by remember(desde) { mutableStateOf(relogio(System.currentTimeMillis() - desde)) }
    LaunchedEffect(desde) { while (true) { delay(1000 - (System.currentTimeMillis() - desde).mod(1000L)); t = relogio(System.currentTimeMillis() - desde) } }
    return t
}
/** "[x] Ler o projeto" */
@Composable internal fun ItemDeTarefa(t: ItemDaConversa) =
    Row(Modifier.semantics(mergeDescendants = true) { stateDescription = when (t.estado) { "completed" -> "feita"; "in_progress" -> "fazendo agora"; "cancelled" -> "cancelada"; else -> "a fazer" } }, Arrangement.spacedBy(8.dp)) {
        val (m, cm, ct) = when (t.estado) { "completed" -> Triple("[x]", Cor.ciano, Cor.lilas); "in_progress" -> Triple("[>]", Cor.ambar, Color.White); "cancelled" -> Triple("[-]", Cor.lilas, Cor.lilas); else -> Triple("[ ]", Cor.janela, Cor.janela) }
        T(m, Modifier.clearAndSetSemantics {}, Vt, cm); T(t.texto, estilo = Vt, cor = ct, riscado = t.estado == "cancelled")
    }
@Composable internal fun PecaDaResposta(b: BlocoConversa, a: Acoes) {
    val c = a.c
    when (b) {
        is BlocoConversa.Voce -> FalaDoDono(b.texto, a)
        is BlocoConversa.Nota -> T(b.texto, estilo = Vt, cor = Cor.lilas)
        is BlocoConversa.Lista -> Column(Modifier.fillMaxWidth().drawBehind { val e = 2.dp.toPx(); drawRect(Cor.apagado, Offset(e / 2, e / 2), androidx.compose.ui.geometry.Size(size.width - e, size.height - e), style = androidx.compose.ui.graphics.drawscope.Stroke(e, pathEffect = PathEffect.dashPathEffect(floatArrayOf(e * 2, e * 2)))) }.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.SpaceBetween) { T("TAREFAS.LST", estilo = Letra.rotulo, cor = Cor.lilas); T("${b.itens.count { it.estado == "completed" }} de ${b.itens.size}", estilo = Letra.rotulo, cor = Cor.lilas) }
            for (t in b.itens) ItemDeTarefa(t)
        }
        is BlocoConversa.Sub -> {
            val perdido = b.fim == 0L && System.currentTimeMillis() - b.ini > 3 * 3600_000
            Janela("AGENTE-${b.n}.EXE", faixa = if (b.fim != 0L && !b.ok) Faixa.AVISO else if (b.fim != 0L || perdido) Faixa.INATIVA else Faixa.AZUL, recheio = 10.dp, espaco = 4.dp, acoes = {
                T(when { perdido -> "SEM RETORNO"; b.fim == 0L -> "TRABALHANDO " + tempoDesde(b.ini); b.ok -> "PRONTO" + duracaoCurta(b.fim - b.ini).let { if (it.isEmpty()) "" else " · $it" }; else -> "FALHOU" }, Modifier.padding(end = 6.dp), Letra.rotulo)
            }) { T(b.meta.ifEmpty { "Tarefa delegada" }); if (b.texto.isNotEmpty()) Resultado("s:" + b.id, b.texto, c) }
        }
        is BlocoConversa.Trabalho -> CartaoTrabalho(b, a)
        is BlocoConversa.Aprovar -> if (b.estado != BlocoConversa.PENDENTE) T((when (b.estado) { BlocoConversa.APROVADO -> "[APROVADO] "; BlocoConversa.NEGADO -> "[NEGADO] "; else -> "[PEDIDO ENCERRADO] " }) + b.comando.ifEmpty { b.motivo }, estilo = Vt, cor = when (b.estado) { BlocoConversa.APROVADO -> Cor.ciano; BlocoConversa.NEGADO -> Cor.ambar; else -> Cor.lilas })
        else Janela("APROVAR.DLG", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Faixa.AVISO, 12.dp) {
            T(if (a.c.pai != null) "Este agente quer rodar este comando:" else "A Rami quer rodar este comando:")
            if (b.comando.isNotEmpty()) Box(Modifier.fillMaxWidth().background(Cor.tela).heightIn(max = 160.dp).verticalScroll(rememberScrollState()).padding(10.dp)) { T(b.comando, estilo = Letra.miudo.copy(fontSize = 13.sp, lineHeight = 19.sp), cor = Cor.ciano) }
            if (b.motivo.isNotEmpty()) T("Motivo: ${b.motivo}")
            if (b.erro.isNotEmpty()) T(b.erro, Modifier.fillMaxWidth().background(Cor.ambar).padding(6.dp), Letra.miudo)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Botao("Aprovar", { a.cs.responder(c, b, true) }, Modifier.weight(1f), Tipo.PRINCIPAL, ligado = !b.ocupado); Botao("Negar", { a.cs.responder(c, b, false) }, Modifier.weight(1f), ligado = !b.ocupado) }
        }
        else -> Unit
    }
}
@Composable private fun Resultado(k: String, texto: String, c: ConversaAberta) {
    val aberto = c.abertos[k] == true
    Box(Modifier.heightIn(min = 44.dp).clickable(role = Role.Button) { c.abertos[k] = !aberto }.semantics { stateDescription = if (aberto) "Aberto" else "Fechado" }, Alignment.CenterStart) { T(if (aberto) "Esconder resultado" else "Ver resultado", estilo = Letra.rotulo.copy(textDecoration = TextDecoration.Underline), cor = Cor.azul) }
    if (aberto) Box(Modifier.fillMaxWidth().heightIn(max = 360.dp).background(Cor.campo).relevo(true).verticalScroll(rememberScrollState()).padding(10.dp)) { Markdown(texto, cor = Cor.texto) }
}
private val ESTADOS = mapOf("fila" to "NA FILA", "rodando" to "TRABALHANDO", "pronto" to "PRONTO", "falhou" to "FALHOU", "parado" to "PARADO")
@Composable private fun CartaoTrabalho(b: BlocoConversa.Trabalho, a: Acoes) {
    val t = a.c.trabalhos[b.trab] ?: objeto(); val e = t.txt("estado"); val aprovar = if (LocalUna.current) pedidoDoTrabalho(a.cs, t) != null else t.sim("aprovar"); val vivo = e == "rodando" || e == "fila"; val ini = t.longo("inicio")
    val una = LocalUna.current
    Janela(if (una) "AGENTE.EXE" else "HERMES.JOB", faixa = if (aprovar || e == "falhou") Faixa.AVISO else if (vivo || e.isEmpty()) Faixa.AZUL else Faixa.INATIVA, recheio = 10.dp, espaco = 4.dp, acoes = {
        if (una) EstadoNaBarra(e, ini, t.longo("fim"), aprovar) else {
            val fim = if (t.longo("fim") > 0 && ini > 0) duracaoCurta(t.longo("fim") - ini) else ""
            T(if (aprovar) "ESPERANDO VOCÊ" else (ESTADOS[e] ?: "") + if (e == "rodando" && ini > 0) " " + tempoDesde(ini) else if (fim.isNotEmpty()) " · $fim" else "", Modifier.padding(end = 6.dp), Letra.rotulo)
        }
    }) {
        T(b.titulo.ifEmpty { t.txt("titulo") }, estilo = Letra.corpo.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium))
        val et = if (e == "rodando") etapaDoAgente(t["etapa"].obj()) else null
        val passo = when { aprovar -> if (una) "Espera o seu OK para continuar" else "Precisa da sua aprovação para continuar."; et != null -> frase(et); e == "fila" -> "Espera uma vaga"; e == "rodando" -> "Começando"; else -> "" }
        if (passo.isNotEmpty()) T(passo, estilo = Letra.miudo, cor = Cor.apagado, linhas = 1)
        if (t.txt("resultado").isNotEmpty()) Resultado("r:" + b.trab, t.txt("resultado"), a.c)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Botao(if (una) "Abrir" else if (aprovar) "Ver pedido" else "Ver execução", { a.abrirTrabalho(b.trab) }, tipo = if (aprovar && !una) Tipo.PRINCIPAL else Tipo.NORMAL, altura = 44.dp); if (vivo) Botao("Parar", { a.cs.pararTrabalho(a.c, b.trab) }, altura = 44.dp) }
    }
}

/** O pedido aberto de um agente desta conversa, se ainda não foi respondido daqui. */
internal fun pedidoDoTrabalho(cs: Conversas, t: JsonObject): PedidoDeOk? = if (t.txt("estado") != "rodando") null else pedidosDeOk(t).firstOrNull { it.id !in cs.agentes.respondidos }
/** O que os agentes desta conversa pedem, no fim dela: o cartão do agente pode estar longe, lá em cima. */
@Composable internal fun PedidosDosAgentes(cs: Conversas, c: ConversaAberta) {
    for (t in c.trabalhos.values) pedidoDoTrabalho(cs, t)?.let { p -> key(p.id) { CartaoDoPedido(t.txt("titulo"), p, !cs.agentes.respondendo, Modifier.padding(top = 8.dp)) { cs.responderAgente(c, t.id, t.txt("run"), p.id, it) } } }
}

/* ---------- fim da resposta ---------- */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun PeDaResposta(t: Turno, ultima: Boolean, a: Acoes) {
    val ctx = LocalContext.current; val texto = remember(t.texto) { semMarcadores(t.texto) }; val cs = a.cs
    Column(Modifier.fillMaxWidth()) {
        if (t.aviso.isNotEmpty()) T(t.aviso, Modifier.padding(top = 4.dp), Vt, Cor.lilas)
        if (t.erro.isNotEmpty()) {
            T("[ERRO] ${t.erro}", Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, Vt, Cor.ambar)
            if (t.podeRepetir && ultima) Botao("Tentar de novo", { a.c.turnos.lastOrNull { it.dono }?.let { cs.enviar(a.c, it.texto) } }, icone = Icone.sync)
        }
        for (m in t.mudancas) T("[OK] $m", estilo = Vt, cor = Cor.ciano)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy((-10).dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (t.noticia && t.em != null) T("[${horaDe(t.em!!)}]", estilo = Vt, cor = Cor.lilas)
            if (t.passos || (t.duracao ?: 0) > 0) T("[${resumoPassos(t).replace(" por ", " ").uppercase(PT)}]", estilo = Vt, cor = Cor.lilas)
            if (ultima && texto.isNotEmpty()) {
                val lendo = cs.leitor.lendo == t.id
                Etiquetinha(if (lendo) "parar" else "ouvir", if (lendo) "Parar leitura" else "Ouvir resposta") { cs.leitor.ler(t.id, t.texto) }
                Etiquetinha("copiar", "Copiar resposta") { copiar(ctx, texto); a.c.recado = Recado("Copiado", false) }
                if (!t.noticia) Etiquetinha("refazer", "Carregar a pergunta para tentar de novo") { a.refazer(t) }
            }
            Etiquetinha("mais", "Mais opções da resposta") { a.menu(t) }
        }
    }
}
