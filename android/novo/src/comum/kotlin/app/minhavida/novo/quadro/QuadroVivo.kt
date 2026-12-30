package app.minhavida.novo.quadro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.minhavida.dados.*
import app.minhavida.novo.base.LocalMv
import app.minhavida.novo.base.*
import app.minhavida.novo.controle.EstadoDoControle
import app.minhavida.novo.pc.ItemDeMenu
import app.minhavida.novo.pc.mesa
import app.minhavida.nucleo.*

/** Quem está num cartão: uma ideia ou um agente. chave: a do cartão, que continua a mesma quando a ideia vira agente. */
@Immutable internal class Um(val chave: String, val titulo: String, val coluna: ColunaDoQuadro, val estado: String, val oficio: String, val ideia: Ideia? = null, val agente: Agente? = null)

/** Uma linha do "…": o mesmo que arrastar, em palavras. */
internal class Feito(val icone: Ph, val texto: String, val acao: () -> Unit)

/** O que o Quadro sabe fazer, igual no celular e no computador. avisa: a faixa de baixo da casca; ver: leva até uma coluna. */
@Stable internal class QuadroVivo(val ag: Agentes, val c: Casca, val vibra: (Vibra) -> Unit) {
    /** Tempo de desfazer um começo. O servidor segura por 8 s (ESPERA_DESFAZER, em src/quadro.js): sobra para a rede. */
    private val ms = 6000L
    var ver: (ColunaDoQuadro) -> Unit = {}
    /** Ajudante tocado em cada agente: a tarefa dele aparece embaixo. */
    val aberto = mutableStateMapOf<String, String>()
    /** Quem ele acabou de mandar começar: quando começar de verdade, a tela conta. */
    val esperados = mutableStateMapOf<String, String>()
    private fun falhou(t: String) { vibra(Vibra.ERRO); c.aviso(t) }
    private fun curto(t: String) = if (t.length > 30) t.take(28).trim() + "…" else t

    private fun comecou(chave: String, titulo: String, frase: String) { vibra(Vibra.MEDIO); esperados[chave] = titulo; c.aviso(frase, ms = ms, desfazer = { esperados.remove(chave); vibra(Vibra.LEVE); ag.desfazer(chave, ::falhou) }) }
    fun comecar(i: Ideia) { ag.comecar(i) { esperados.remove(i.id); falhou(it) }; comecou(i.id, i.titulo, "“${curto(i.titulo)}” vai começar") }
    fun pedir(t: String) { val chave = ag.pedir(t) { x -> falhou(x) }; comecou(chave, tituloDaIdeia(t), "“${curto(tituloDaIdeia(t))}” vai começar") }
    fun retomar(a: Agente) { ag.retomar(a) { esperados.remove(ag.chave(a.id)); falhou(it) }; comecou(ag.chave(a.id), a.titulo, "“${curto(a.titulo)}” ${if (a.estado == "pronto") "vai fazer de novo" else if (a.estado == "falhou") "vai tentar de novo" else "vai continuar"}") }
    fun cutucar(a: Agente) { vibra(Vibra.MEDIO); ag.cutucar(a, ::falhou); c.aviso("Pedi para ele continuar") }
    fun guardar(a: Agente) { esperados.remove(ag.chave(a.id)); vibra(Vibra.LEVE); ag.guardar(a, ::falhou); c.aviso("Guardei nas Ideias", ms = ms, desfazer = { ag.desfazer(a.id, ::falhou) }) }
    fun parar(a: Agente) { vibra(Vibra.MEDIO); ag.pararNoQuadro(a, ::falhou); c.aviso("Agente parado", ms = ms, desfazer = { ag.retomar(a.copy(estado = "parado"), true, ::falhou) }) }
    fun tirar(a: Agente) { ag.tirar(a, falhou = ::falhou); c.aviso("Tirei do quadro. A conversa continua.", ms = ms, desfazer = { ag.tirar(a, true, ::falhou) }) }
    fun descartar(i: Ideia) { ag.descartar(i, falhou = ::falhou); c.aviso("Ideia descartada", ms = ms, desfazer = { ag.descartar(i, true, ::falhou) }) }
    fun anotar(t: String) { vibra(Vibra.LEVE); ag.anotar(t) }
    fun ordenar(l: List<String>) = ag.ordenar(l, ::falhou)
    fun lugar(id: String, fila: List<String>, pos: Int) { reordenar(fila, id, pos)?.let { vibra(Vibra.LEVE); ag.ordenar(it, ::falhou) } }

    /** Soltou aqui, ou tocou no controle que faz o mesmo. */
    fun mover(u: Um, m: Mover) { val a = u.agente; when (m) { Mover.COMECAR -> u.ideia?.let(::comecar); Mover.GUARDAR -> a?.let(::guardar); Mover.PARAR -> a?.let(::parar); else -> a?.let(::retomar) } }
    fun opcoes(u: Um, fila: List<String>): List<Feito> { val a = u.agente; val i = u.ideia; val pos = fila.indexOf(a?.id); return buildList { when (u.coluna) {
        ColunaDoQuadro.IDEIAS -> if (i != null) { add(Feito(Icone.play, "Começar") { comecar(i) }); add(Feito(Icone.trash, "Descartar") { descartar(i) }) }
        ColunaDoQuadro.FILA -> if (a != null) {
            if (pos > 0) { add(Feito(Icone.arrowLineUp, "Passar para o primeiro lugar") { lugar(a.id, fila, 0) }); add(Feito(Icone.arrowUp, "Subir um lugar") { lugar(a.id, fila, pos - 1) }) }
            if (pos >= 0 && pos < fila.lastIndex) add(Feito(Icone.arrowDown, "Descer um lugar") { lugar(a.id, fila, pos + 1) }); add(Feito(Icone.lightbulb, "Guardar nas Ideias") { guardar(a) }) }
        ColunaDoQuadro.FAZENDO -> if (a != null) add(Feito(Icone.stop, "Parar") { parar(a) })
        ColunaDoQuadro.VOCE -> if (a != null) { if (u.estado == "pede") add(Feito(Icone.stop, "Parar") { parar(a) }) else { add(if (u.estado == "falhou") Feito(Icone.arrowsClockwise, "Tentar de novo") { retomar(a) } else Feito(Icone.play, "Continuar") { retomar(a) }); add(Feito(Icone.archive, "Tirar do quadro") { tirar(a) }) } }
        ColunaDoQuadro.PRONTO -> if (a != null) { add(Feito(Icone.arrowsClockwise, "Pedir de novo") { retomar(a) }); add(Feito(Icone.archive, "Tirar do quadro") { tirar(a) }) }
    } } }
    /** O "…": folha no celular, menu no computador. */
    fun menu(u: Um, fila: List<String>, de: Origem? = null) { val l = opcoes(u, fila); val m = c.mesa
        if (m != null) { val em = de?.agora(); val itens = l.map { f -> ItemDeMenu(f.icone, f.texto) { f.acao() } }; if (em != null) m.abreMenu(itens, em) else m.abreMenu(itens); return }
        c.folha("Mover") { f -> Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(14.dp), Alignment.Bottom) { ComRobos(false) { UmRobo(u, 64.dp) }; T(u.titulo, Modifier.weight(1f).padding(bottom = 4.dp), Letra.t1) }
            for (x in l) LinhaLista(x.texto, comeco = { Ic(x.icone, 22.dp) }) { f.fechar(); x.acao() } }
    }
}
@Composable internal fun rememberQuadro(t: TelaViva): QuadroVivo { val cs = Conversas.de(LocalContext.current); val v = vibrador(); return remember(cs, t.casca) { QuadroVivo(cs.agentes, t.casca, v) } }

/** O robô em cada coluna, só com desenhos do elenco: ideia é silhueta sem cor; na fila, desbotado; fazendo, vivo. */
@Composable internal fun UmRobo(u: Um, largura: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) = if (u.agente != null) RoboDoAgente(u.agente, u.estado, largura, modifier) else RoboDaIdeia(u.oficio, largura, modifier)

internal fun QuadroDosAgentes.um(c: ColunaDoQuadro, ag: Agentes, agora: Long): List<Um> = if (c == ColunaDoQuadro.IDEIAS) ideias.map { Um(it.id, it.titulo, c, "ideia", it.oficio, ideia = it) }
    else agentes(c).map { a -> Um(ag.chave(a.id), a.titulo, c, estadoDoRobo(a, ag.respondidos, agora), a.oficio, agente = a) }

/* ---------- quantos trabalham juntos ---------- */
/** Uma vaga por quadradinho, na cor de quem está nela. */
@Composable private fun Vagas(vivos: List<Agente>, limite: Int) { val vg = Cor.vaga; val n = maxOf(limite, vivos.size); val cores = vivos.map { corDoRobo(it.cor) }
    Spacer(Modifier.size((n * 10 - 3).coerceAtLeast(7).dp, 14.dp).drawBehind { val w = 7.dp.toPx(); for (i in 0 until n) { val x = i * 10.dp.toPx(); val c = cores.getOrNull(i); if (c != null) drawRect(c, Offset(x, 0f), Size(w, size.height)) else { val e = 1.75.dp.toPx(); drawRect(vg, Offset(x + e / 2, e / 2), Size(w - e, size.height - e), style = Stroke(e)) } } }) }
@Composable internal fun Juntos(ag: Agentes, q: QuadroDosAgentes, modifier: Modifier = Modifier, curto: Boolean = false) { if (ag.limite < 1) return; val c = LocalCasca.current; val o = rememberOrigem(22.dp); val vivos = (q.fazendo + q.voce).filter { it.rodando }; val mv = LocalMv.current; val ctx = LocalContext.current
    Row(modifier.origem(o).toque("Trabalham juntos: até ${ag.limite}. Mudar") { folhaDoLimite(c, o, EstadoDoControle.de(mv, ctx.filesDir), ag) }.height(44.dp).background(Cor.bu, CircleShape).padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { if (!curto) Vagas(vivos, ag.limite); T("Até ${ag.limite}${if (curto) "" else " juntos"}", estilo = Letra.sForte, linhas = 1) } }
private fun folhaDoLimite(c: Casca, de: Origem, k: EstadoDoControle, ag: Agentes) { c.folha("Quantos trabalham juntos", NoPc.BALAO, de, larguraPc = 440.dp) { f ->
    LaunchedEffect(k) { if (k.aj(LIMITE) == null) runCatching { k.ler() } }; val a = k.aj(LIMITE); val n = a?.numero?.toInt() ?: ag.limite; val v = vibrador()
    val vivos = ag.lista.orEmpty().filter { it.rodando }; val bu = Cor.bu; val ln = Cor.ln
    T("Trabalham juntos", estilo = Letra.t1)
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Muda(Icone.minus, "Menos um", a != null && n > a.min.toInt()) { v(Vibra.LEVE); k.somar(c, LIMITE, -1) }; T("$n", estilo = Letra.numero.copy(fontSize = 64.sp, lineHeight = 72.sp)); Muda(Icone.plus, "Mais um", a != null && n < a.max.toInt()) { v(Vibra.LEVE); k.somar(c, LIMITE, 1) }
    }
    ComRobos(false) { Row(Modifier.fillMaxWidth().padding(top = 6.dp).semantics { contentDescription = "${vivos.size} trabalhando" }, Arrangement.spacedBy(5.dp)) { for (i in 0 until 8) { val x = vivos.getOrNull(i); val fundo = if (x != null) Cor.mistura(corDoRobo(x.cor), if (Cor.escuro) androidx.compose.ui.graphics.Color(0xFF232020) else Cor.sf, .16f) else bu
        Box(Modifier.weight(1f).height(44.dp).then(if (x != null || i < n) Modifier.background(fundo, RoundedCornerShape(10.dp)) else Modifier.drawBehind { val e = 1.5.dp.toPx(); drawRoundRect(ln, Offset(e / 2, e / 2), Size(size.width - e, size.height - e), CornerRadius(10.dp.toPx()), Stroke(e)) }).padding(bottom = 7.dp), Alignment.BottomCenter) { if (x != null) Pequeno(x, "trabalhando", 28.dp) } } } }
    S("Trabalho pesado continua um por vez, e ninguém começa com pouca memória livre.", Modifier.padding(top = 20.dp, bottom = 12.dp))
    if (c.existe("controle/agentes")) LinhaLista("Modelo e limites dos agentes", fim = { Ic(Icone.caretRight, 16.dp, Cor.t2) }) { f.fechar(); c.ir("controle/agentes") }
} }
@Composable private fun Muda(i: Ph, nome: String, ligado: Boolean, acao: () -> Unit) = Box(Modifier.toque(nome, .93f, ligado, aoTocar = acao).size(48.dp).background(Cor.bu, CircleShape), Alignment.Center) { Ic(i, 22.dp, if (ligado) Cor.tx else Cor.tr) }
private const val LIMITE = "app.max_agentes"
