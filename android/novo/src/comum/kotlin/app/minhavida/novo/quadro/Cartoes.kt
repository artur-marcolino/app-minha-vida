package app.minhavida.novo.quadro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import app.minhavida.dados.Agentes
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.CartaoDePedido
import app.minhavida.novo.chat.TextoQueTroca
import app.minhavida.novo.pc.mesa
import app.minhavida.nucleo.*

/** As medidas de um cartão (FOLHA-DE-PASSAGEM.md). pi: margem de dentro; vivo e quieto: o robô de quem trabalha e o dos outros; mini: o ajudante; cel: a célula dele. */
@Immutable internal class Medida(val pi: Dp, val vivo: Dp, val mini: Dp, val quieto: Dp, val cel: Dp, val entre: Dp, val cima: Dp, val texto: PaddingValues, val titulo: TextStyle, val apoio: TextStyle, val mover: Dp, val pc: Boolean, val espaco: Dp, /** coluna apertada: o texto em cima, na largura toda, e o robô embaixo, ainda pisando na linha */ val pilha: Boolean = false)
private val B17 = Letra.s.copy(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold); private val B18 = B17.copy(fontSize = 18.sp, lineHeight = 25.sp); private val B20 = B17.copy(fontSize = 20.sp, lineHeight = 27.sp)
private val S17 = Letra.s.copy(fontSize = 17.sp, lineHeight = 24.sp)
/** Celular: com mais de quatro numa coluna, tudo encolhe um passo. */
internal fun medidaCel(n: Int) = if (n > 4) Medida(14.dp, 96.dp, 42.dp, 96.dp, 64.dp, 8.dp, 8.dp, PaddingValues(bottom = 7.dp), B17, Letra.s, 4.dp, false, 10.dp) else Medida(16.dp, 128.dp, 49.dp, 96.dp, 64.dp, 10.dp, 10.dp, PaddingValues(top = 4.dp, bottom = 14.dp), B17, Letra.s, 4.dp, false, 14.dp)
/** Computador: pela largura de cada uma das cinco colunas. Com um agente aberto ao lado num monitor de 1920, cada uma fica com menos de 200: ao lado do robô não caberia nem uma palavra. */
internal fun medidaPc(coluna: Dp) = when { coluna < 230.dp -> Medida(14.dp, 96.dp, 42.dp, 96.dp, 52.dp, 10.dp, 10.dp, PaddingValues(top = 4.dp, bottom = 6.dp), B17, Letra.s, 4.dp, true, 14.dp, pilha = true)
    coluna >= 500.dp -> Medida(28.dp, 192.dp, 63.dp, 160.dp, 92.dp, 14.dp, 16.dp, PaddingValues(top = 4.dp, bottom = 18.dp), B20, S17, 10.dp, true, 18.dp)
    coluna >= 380.dp -> Medida(22.dp, 160.dp, 56.dp, 128.dp, 76.dp, 14.dp, 16.dp, PaddingValues(top = 4.dp, bottom = 18.dp), B18, Letra.s, 10.dp, true, 18.dp); else -> Medida(14.dp, 96.dp, 42.dp, 96.dp, 52.dp, 10.dp, 10.dp, PaddingValues(bottom = 12.dp), B17, Letra.s, 10.dp, true, 18.dp) }

/** Computador, também na coluna da direita: lá a tela usa a composição do celular (noPc é falso), mas o robô e a sombra são os do computador. */
private val Casca.doPc get() = noPc || mesa != null
private val RAIO = RoundedCornerShape(26.dp)
/** No computador a sombra do Compose vem de uma luz no meio da janela: no ultrawide ela escapa para o lado nas colunas das pontas. Aqui ela cai reta, com os números da maquete. */
@Composable private fun Modifier.solto(): Modifier { if (!LocalCasca.current.doPc) return solta(RAIO); val c = LocalCores.current
    return dropShadow(RAIO, Shadow(18.dp, c.sombra.copy(alpha = if (c.escuro) .2f else .09f), offset = DpOffset(0.dp, 6.dp))).dropShadow(RAIO, Shadow(1.dp, c.sombra.copy(alpha = if (c.escuro) .16f else .05f), offset = DpOffset(0.dp, 1.dp))).background(Cor.sf, RAIO) }
/** Título que deixa livre, só na primeira linha, o canto dos botões, com as linhas equilibradas. */
@Composable private fun TituloComRecuo(t: String, estilo: TextStyle, recuo: Dp, linhas: Int = 4) { val m = rememberTextMeasurer(); val dens = LocalDensity.current
    BoxWithConstraints(Modifier.clearAndSetSemantics { text = AnnotatedString(t); heading() }) { val w = constraints.maxWidth; val r = with(dens) { recuo.roundToPx() }
        val partes = remember(t, estilo, w, r, dens) { val p = Regex("\\S+").findAll(t).toList(); val x = m.measure(t, estilo, softWrap = false, maxLines = 1, density = dens)
            equilibra(FloatArray(p.size) { x.getHorizontalPosition(p[it].range.first, true) }, FloatArray(p.size) { x.getHorizontalPosition(p[it].range.last + 1, true) }, (w - r).toFloat() - 1, w.toFloat() - 1)?.let { l -> List(minOf(l.size, linhas)) { i -> t.substring(p[l[i]].range.first, if (i == linhas - 1) t.length else p[(l.getOrNull(i + 1) ?: p.size) - 1].range.last + 1) } } }
        if (partes == null) T(t, Modifier.padding(end = recuo), estilo, linhas = linhas) else Column { for ((i, x) in partes.withIndex()) T(x, if (i == 0) Modifier.padding(end = recuo) else Modifier, estilo, linhas = 1) } }
}

@Composable private fun BoxScope.Cantos(u: Um, q: QuadroVivo, fila: List<String>, m: Medida) { val o = rememberOrigem(22.dp); val pos = if (u.coluna == ColunaDoQuadro.FILA) fila.indexOf(u.agente?.id) else -1; val arr = LocalArrasto.current
    Row(Modifier.align(Alignment.TopEnd).padding(end = m.mover, top = m.mover), Arrangement.spacedBy(if (m.pc) (-2).dp else (-4).dp)) {
        if (pos > 0) BotaoDoCanto(Icone.arrowUp, "Passar ${u.titulo} um lugar à frente", 20.dp, Modifier.naoPega(arr, u.chave + "^")) { q.lugar(u.agente!!.id, fila, pos - 1) }
        BotaoDoCanto(Icone.dotsThree, "Mover ${u.titulo}", 22.dp, Modifier.naoPega(arr, u.chave + "…").origem(o)) { q.menu(u, fila, o) }
    } }
@Composable private fun BotaoDoCanto(i: Ph, nome: String, tam: Dp, modifier: Modifier, acao: () -> Unit) = Box(modifier.toque(nome, .92f, aoTocar = acao).size(44.dp), Alignment.Center) { Ic(i, tam, Cor.t2) }

/** O retângulo. Levado pelo dedo, o cartão fica esperando no lugar: contorno e texto claro, sem o robô. */
@Composable private fun Retangulo(u: Um, modifier: Modifier, marcado: Boolean, conteudo: @Composable ColumnScope.() -> Unit) { val arr = LocalArrasto.current; val saiu = arr.item?.chave == u.chave; val tr = Cor.tr; val rc = u.agente?.let { corDoRobo(it.cor) } ?: Cor.pl
    Column(modifier.fillMaxWidth().then(if (saiu) Modifier.drawBehind { val e = 1.75.dp.toPx(); drawRoundRect(tr, Offset(e / 2, e / 2), Size(size.width - e, size.height - e), CornerRadius(26.dp.toPx()), Stroke(e)) } else Modifier.solto())
        .then(if (marcado) Modifier.drawWithContent { drawContent(); val e = 2.5.dp.toPx(); drawRoundRect(rc, Offset(e / 2, e / 2), Size(size.width - e, size.height - e), CornerRadius(26.dp.toPx()), Stroke(e)) } else Modifier)
        .then(if (saiu) Modifier.graphicsLayer { alpha = .35f } else Modifier), content = conteudo) }

/** Um cartão, em qualquer coluna. abrir: tocar nele. */
@Composable internal fun CartaoDoQuadro(u: Um, q: QuadroVivo, fila: List<String>, m: Medida, agora: Long, modifier: Modifier = Modifier, marcado: Boolean = false, abrir: (Origem) -> Unit) { val vivo = u.coluna == ColunaDoQuadro.FAZENDO || u.coluna == ColunaDoQuadro.VOCE; val o = rememberOrigem(26.dp); val arr = LocalArrasto.current
    Retangulo(u, modifier.origem(o).cartaoNoAr(arr, u), marcado) {
        Box { val robo = Modifier.roboNoAr(arr, u)
            val base = Modifier.fillMaxWidth().then(if (u.ideia == null) Modifier.toqueLinha("Abrir ${u.titulo}", (-6).dp, 20.dp) { abrir(o) } else Modifier)
            val texto: @Composable () -> Unit = {
                TituloComRecuo(u.titulo, m.titulo, if (u.coluna == ColunaDoQuadro.FILA && fila.indexOf(u.agente?.id) > 0) (if (m.pc && m.pi > 14.dp) 80.dp else 72.dp) else if (m.pc) 40.dp else 32.dp)
                if (u.ideia != null) S(dizIdeia(u.ideia, agora), Modifier.padding(bottom = 6.dp), linhas = 4, estilo = m.apoio.copy(lineHeight = 26.sp)) else if (vivo) Agora(u, q, m, agora) else TextoQueTroca(passoDoRobo(u.agente!!, u.estado, agora), estilo = if (u.coluna == ColunaDoQuadro.FILA) m.apoio.copy(lineHeight = 26.sp) else m.apoio, linhas = 2)
            }
            if (m.pilha) Column(base.padding(start = m.pi + 2.dp, end = m.pi, top = m.cima)) { Column(Modifier.fillMaxWidth().padding(m.texto)) { texto() }; UmRobo(u, if (vivo) m.vivo else m.quieto, robo.offset(x = (-6).dp)) }
            else Row(base.padding(start = m.pi - 4.dp, end = m.pi, top = m.cima), Arrangement.spacedBy(m.entre), Alignment.Bottom) {
                UmRobo(u, if (vivo) m.vivo else m.quieto, robo)
                Column(Modifier.weight(1f).align(if (u.ideia != null) Alignment.Top else Alignment.CenterVertically).padding(if (u.ideia != null && !m.pc) PaddingValues(top = 4.dp) else m.texto)) { texto() }
            }
            Cantos(u, q, fila, m)
        }
        if (u.ideia != null) PeDaIdeia(u.ideia, q, m)
        if (vivo) { Pedido(u, q.ag, m); Ajudantes(u, q, m) }
    }
}
internal fun dizIdeia(i: Ideia, agora: Long) = when { i.aqui -> "Guardada neste aparelho. Vai quando a rede voltar."; i.porque.isNotEmpty() -> i.porque; tituloDaIdeia(i.texto) != i.titulo -> i.texto.replace(Regex("\\s+"), " "); agora - i.criada < 60_000 -> "Você acabou de anotar."; else -> "Anotada ${haQuanto(agora - i.criada)}." }
@Composable private fun PeDaIdeia(i: Ideia, q: QuadroVivo, m: Medida) { val ln = Cor.ln
    Row(Modifier.fillMaxWidth().drawBehind { drawRect(ln, size = Size(size.width, 1.5.dp.toPx())) }.padding(start = if (!m.pc) 18.dp else if (m.pi > 22.dp) 28.dp else 22.dp, end = if (m.pc) 14.dp else 10.dp, top = if (m.pc) 11.5.dp else 9.5.dp, bottom = if (m.pc) 12.dp else 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        S(if (i.daRami) (if (m.pilha) "Rami" else "ideia da Rami") else if (m.pilha) "sua" else "ideia sua", Modifier.weight(1f), linhas = 1); Botao("Começar", { q.comecar(i) }, Modifier.semantics { contentDescription = "Começar ${i.titulo}" }, altura = 44.dp, lado = 18.dp) } }

/** A frase usa a largura toda. O tempo vai no fim da última linha, ou embaixo se ali não couber; o botão fica ao lado, ou embaixo se a frase ficaria com menos de 88. */
@Composable private fun FraseEFim(frase: String, estilo: TextStyle, botao: Boolean, fim: @Composable () -> Unit) { val medidor = rememberTextMeasurer()
    Layout({ TextoQueTroca(frase, estilo = estilo, linhas = 3); fim() }) { ms, k -> val f = ms[1].measure(Constraints()); val g = 8.dp.roundToPx(); val w = k.maxWidth; val livre = k.copy(minWidth = 0, minHeight = 0)
        if (botao) { val lado = w - g - f.width; val cabe = lado >= 88.sp.roundToPx(); val t = ms[0].measure(livre.copy(maxWidth = if (cabe) lado else w)); val alto = if (cabe) maxOf(t.height, f.height) else t.height + g + f.height
            layout(w, alto - 2.dp.roundToPx()) { t.place(0, if (cabe) (alto - t.height) / 2 else 0); if (cabe) f.place(w - f.width, (alto - f.height) / 2) else f.place(0, alto - f.height) } }
        else { val r = medidor.measure(frase, estilo, maxLines = 3, constraints = Constraints(maxWidth = w), density = this, layoutDirection = layoutDirection); val t = ms[0].measure(livre); val cabe = r.getLineRight(r.lineCount - 1) + g + f.width <= w; val alto = if (cabe) maxOf(t.height, f.height) else t.height + f.height
            layout(w, alto) { t.place(0, 0); f.place(w - f.width, alto - f.height) } } }
}
/** O que ele faz agora, há quanto tempo e, se parou, o botão de continuar. */
@Composable private fun Agora(u: Um, q: QuadroVivo, m: Medida, agora: Long) { val a = u.agente!!; val botao = when (u.estado) { "falhou" -> "Tentar"; "parado", "quieto" -> "Continuar"; else -> "" }
    FraseEFim(passoDoRobo(a, u.estado, agora), m.apoio, botao.isNotEmpty()) {
        if (botao.isNotEmpty()) Botao(botao, { if (a.rodando) q.cutucar(a) else q.retomar(a) }, Modifier.semantics { contentDescription = "$botao ${u.titulo}" }, ligado = !q.ag.ocupado(a.id), altura = 44.dp, lado = 16.dp) else S(tempoCorrido(agora - (if (a.inicio > 0) a.inicio else a.criado)), linhas = 1, estilo = m.apoio.copy(fontFeatureSettings = "tnum"))
    } }
/** O pedido de OK, com o cartão que já existe, dentro do retângulo dele. */
@Composable private fun Pedido(u: Um, ag: Agentes, m: Medida) { val a = u.agente!!; val c = LocalCasca.current; val p = a.pedidoAberto(ag.respondidos) ?: return; val ln = Cor.ln
    Box(Modifier.fillMaxWidth().drawBehind { drawRect(ln, size = Size(size.width, 1.5.dp.toPx())) }.padding(horizontal = m.pi + 4.dp)) { CartaoDePedido(BlocoConversa.PENDENTE, p.motivo, p.comando, Modifier.padding(top = if (m.pc && m.pi > 14.dp) 18.dp else 14.dp, bottom = if (m.pc && m.pi > 14.dp) 20.dp else 16.dp), ocupado = ag.respondendo, solto = false) { sim -> ag.responder(a.id, a.run, p.id, sim) { c.aviso(it) } } } }

/** O andar de baixo, na cor do agente: os ajudantes, e a tarefa de quem foi tocado ou parou por erro. */
@Composable private fun Ajudantes(u: Um, q: QuadroVivo, m: Medida) { val a = u.agente!!; if (a.ajudantes.isEmpty() || !a.rodando) return; val v = vibrador(); val on = q.aberto[a.id]; val largo = m.pc && m.pi > 14.dp
    Column(Modifier.fillMaxWidth().background(andarDe(corDoRobo(a.cor)), RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp)).padding(start = m.pi - if (largo) 8.dp else 6.dp, end = m.pi - if (largo) 8.dp else 6.dp, top = if (largo) 10.dp else 6.dp, bottom = if (largo) 12.dp else 8.dp)) {
        for (l in a.ajudantes.chunked(5)) Row(Modifier.fillMaxWidth()) { for (h in l) { val sel = on == h.id
            Box(Modifier.weight(1f, false).widthIn(max = m.cel).fillMaxWidth().toque("Ajudante: ${h.meta}. Ver a tarefa", .96f) { v(Vibra.LEVE); if (sel) q.aberto.remove(a.id) else q.aberto[a.id] = h.id }.then(if (sel) Modifier.background(Cor.sf, RoundedCornerShape(14.dp)) else Modifier).heightIn(min = 52.dp).padding(top = 6.dp, bottom = 5.dp), Alignment.BottomCenter) { RoboAjudante(h, a, m.mini) } }
            repeat(5 - l.size) { Spacer(Modifier.weight(1f, false).widthIn(max = m.cel).fillMaxWidth()) } }
        val h = a.ajudantes.find { it.id == on }
        if (h != null) Row(Modifier.fillMaxWidth().surge(200).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp), Arrangement.spacedBy(12.dp)) { Column(Modifier.weight(1f)) { T(h.meta, estilo = Letra.sForte); S(falaDoAjudante(h), linhas = 4) }; if (a.modelo.isNotEmpty()) S(a.modelo.removePrefix("Claude ").substringBefore(' '), linhas = 1) }
        else for (x in a.ajudantes.filter { it.estado == "falhou" }) Row(Modifier.fillMaxWidth().toqueLinha("Ver o que houve com ${x.meta}", 0.dp, 14.dp) { q.aberto[a.id] = x.id }.heightIn(min = if (m.pc) 44.dp else 36.dp).padding(start = 8.dp, end = 8.dp, top = 7.dp, bottom = 6.dp), Arrangement.spacedBy(9.dp)) { Selo(true, 2.dp, Modifier.padding(top = 2.dp)); S("${x.meta} parou por erro", cor = Cor.tx, linhas = 2) }
    } }
internal fun falaDoAjudante(h: Ajudante) = h.fala.let { primeiraFrase(it) }.ifEmpty { when (h.estado) { "pronto" -> "Terminou"; "falhou" -> "Parou por erro"; "parado" -> "Parou com o agente"; else -> "Trabalhando" } }

/* ---------- estados ---------- */
private val VAZIOS = mapOf(ColunaDoQuadro.IDEIAS to ("Nenhuma ideia guardada." to "Escreva a primeira ali embaixo."), ColunaDoQuadro.FILA to ("Fila vazia." to "O que você pedir começa na hora."), ColunaDoQuadro.FAZENDO to ("Ninguém trabalhando." to "Peça um trabalho longo. Um robô novo aparece aqui."), ColunaDoQuadro.VOCE to ("Nada esperando você." to "Quem precisar de resposta aparece aqui."), ColunaDoQuadro.PRONTO to ("Nada terminado hoje." to "O resultado de cada um fica aqui por um dia."))
/** Coluna vazia, no celular: quatro silhuetas e o que faz alguém chegar aqui. */
@Composable internal fun ColunaVazia(c: ColunaDoQuadro, modifier: Modifier = Modifier) { val (t, s) = VAZIOS.getValue(c); val vg = Cor.vaga
    Column(modifier.fillMaxWidth().solto().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.Bottom) { for (o in listOf("luneta", "chave", "datilo", "lapis")) Vulto(o, 65.dp, vg) }
        T(t, Modifier.padding(top = 18.dp), Letra.t1, alinhar = androidx.compose.ui.text.style.TextAlign.Center); S(s, estilo = Letra.s.copy(lineHeight = 26.sp), alinhar = androidx.compose.ui.text.style.TextAlign.Center) } }

/** O robô de um agente aberto, no alto da tela dele: grande, com o que faz agora e os ajudantes em lista. */
@Composable internal fun RoboAberto(a: Agente, ag: Agentes, agora: Long, passo: String, modifier: Modifier = Modifier, pedido: (@Composable () -> Unit)? = null) { val est = estadoDoRobo(a, ag.respondidos, agora); val pc = LocalCasca.current.doPc
    ComRobos { BoxWithConstraints(modifier.fillMaxWidth()) { val largo = pc && maxWidth >= 380.dp; Column(Modifier.fillMaxWidth().solto()) {
        Row(Modifier.fillMaxWidth().padding(start = if (pc) 18.dp else 12.dp, end = if (pc) 22.dp else 16.dp, top = if (pc) 16.dp else 10.dp), Arrangement.spacedBy(if (pc) 14.dp else 10.dp), Alignment.Bottom) { RoboDoAgente(a, est, if (largo) 192.dp else 128.dp)
            Column(Modifier.weight(1f).align(Alignment.CenterVertically).padding(top = 4.dp, bottom = 14.dp)) { TextoQueTroca(passo, estilo = B17, cor = Cor.tx, linhas = 4); S(listOf(if (a.rodando) tempoCorrido(agora - (if (a.inicio > 0) a.inicio else a.criado)) else "", a.modelo.removePrefix("Claude ")).filter { it.isNotEmpty() }.joinToString(", "), linhas = 2) } }
        if (pedido != null) { val ln = Cor.ln; Box(Modifier.fillMaxWidth().drawBehind { drawRect(ln, size = Size(size.width, 1.5.dp.toPx())) }.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 16.dp)) { pedido() } }
        if (a.ajudantes.isNotEmpty()) Column(Modifier.fillMaxWidth().background(andarDe(corDoRobo(a.cor)), RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp)).padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp)) {
            for (h in a.ajudantes) Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(vertical = 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { RoboAjudante(h, a, 42.dp); Column(Modifier.weight(1f)) { T(h.meta, linhas = 2); S(falaDoAjudante(h), linhas = 3) } } }
    } } }
}
