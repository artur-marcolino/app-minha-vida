package app.minhavida.novo.financas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/* A caixa de Finanças: anota um gasto ou responde a uma pergunta. As contas são do app, na hora e sem internet; o resto vai para a conversa. */

private fun comeca(p: Pergunta, q: Quadro, e: Escrita) = when (p) { is Pergunta.Meta -> "Quando você chega a ${e.k(p.valor)}"; is Pergunta.Mudou -> "O que mudou" + (p.mes ?: q.custo.hist.lastOrNull()?.mes)?.let { " em ${nomeDoMes(it)}" }.orEmpty(); Pergunta.Cabe -> "O que faz caber no teto"; is Pergunta.ESe -> "Guardar ${e.r(p.valor)} a mais por mês"; is Pergunta.PorAno -> "${nomes(p.cats)} por ano"; is Pergunta.Soma -> "Soma de ${nomes(p.cats)} ${p.quando}"; Pergunta.CustoDeVida -> "Seu custo de vida hoje"; Pergunta.Vr -> "Até quando dura o VR" }
private fun nomes(l: List<String>) = l.joinToString(" e ")

/** O que o app entendeu, a cada letra. A caixa do computador já tem margem própria; a do celular, não. */
@Composable internal fun PreviaDaCaixa(f: Financas, texto: String, noVr: Boolean) { val q = f.quadro ?: return; val beira = if (LocalCasca.current.noPc) Modifier else Modifier.padding(start = 20.dp, end = 14.dp, top = 14.dp); val esc = escrita(); val v = vibrador(); val g = remember(texto, noVr, f.destino, q.dia) { lerGasto(texto, q.dia, noVr, f.destino) }
    if (g != null) { val vale = q.vale; val cabe = vale != null && !vale.pedirSaldo; val r = (vale?.saldo ?: 0.0) - g.valor
        Column(Modifier.fillMaxWidth().then(beira).padding(bottom = 6.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { T(br(g.valor, 2), Modifier.weight(1f), Letra.numero.copy(fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-.02).em).coluna(), linhas = 1); BotaoPequeno(if (g.vr) "no VR" else "do salário", icone = Icone.arrowsDownUp) { v(Vibra.LEVE); f.destino = !g.vr } }
            S("${g.desc}, ${diaPerto(g.dia, q.dia)}. " + if (g.vr) (if (!cabe) "Vai para a lista do VR" else if (r >= 0) "Restam ${esc.r(r)} no VR" else "Passa ${esc.r(-r)} do VR") else if (g.nat == Natureza.EVENTUAL) "Conta como eventual" else "Entra em ${nomeDaCat(grupoDeCusto(g.cat))}", linhas = 2) } }
    else if (ehPergunta(texto) && texto.length > 9) { val p = remember(texto, q) { entenderPergunta(texto, q.mesa, q.custo) }; S(if (p != null) comeca(p, q, esc) else "Pergunta para a Rami, na conversa", beira.padding(bottom = 6.dp)) } }

/** Devolve false para manter o texto na caixa. */
internal fun Casca.enviarDaCaixa(f: Financas, texto: String, noVr: Boolean, e: Escrita, ir: Destinos): Boolean { val q = f.quadro ?: return false; val g = lerGasto(texto, q.dia, noVr, f.destino); f.destino = null
    if (g != null) { if (g.vr) f.registrarVr(this, e, g.valor, g.dia, g.desc) else f.anotar(this, e, g.lancamento(novoId())); return true }
    when (val p = entenderPergunta(texto, q.mesa, q.custo)) { Pergunta.Cabe -> { ir.simular(f) }; Pergunta.Vr -> ir.vr(); else -> folhaResposta(f, texto, p, ir) }; return true }
internal fun Destinos.simular(f: Financas) { f.aba = Aba.CUSTO; f.simular() }

private fun Casca.folhaResposta(f: Financas, texto: String, p: Pergunta?, ir: Destinos) { val casca = this
    folha("Resposta") { fo -> val q = f.quadro ?: return@folha; val esc = escrita(); val c = q.custo; val grande = Letra.numero
        S(texto, Modifier.align(Alignment.End).padding(bottom = 16.dp).widthIn(max = 300.dp).background(Cor.bu, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 9.dp), Cor.tx)
        @Composable fun N(rotulo: String, n: String) { S(rotulo); T(n, estilo = grande, linhas = 1) }
        @Composable fun Diz(t: String) = T(t, Modifier.padding(top = 12.dp))
        @Composable fun Leva(t: String, tom: Tom = Tom.NEUTRO, g: () -> Unit) = Botao(t, { fo.fechar(); g() }, Modifier.fillMaxWidth().padding(top = 20.dp), tom)
        when (p) {
            is Pergunta.Soma -> { val v = remember(p) { somar(p, q.mesa, c, q.fecha) }; val cats = c.categorias.filter { it.nome in p.cats || grupoDeCusto(it.nome) in p.cats }; val fx = q.mesa.fixos.filter { it.cat in p.cats && it.ativo(q.mes) && !it.anual }.maxByOrNull { it.valor }; val comida = p.cats == listOf(CAT_COMIDA)
                N("${if (comida) "Comida fora do VR" else nomes(p.cats)} ${p.quando}", esc.r(v.sumOf { it.second })); if (v.size > 1) BarrasDaResposta(v, esc)
                Diz(if (comida) "É o que passou do VR." + (q.vale?.takeIf { !it.pedirSaldo }?.let { " Dentro dele, em ${nomeDoMes(q.mes)}, foram ${esc.r(it.vrMes)}." } ?: "") else if (cats.isNotEmpty()) "Em geral são ${esc.r(cats.sumOf { it.total })} por mês${fx?.let { ", e ${it.nome.replaceFirstChar(Char::lowercase)} é a maior parte certa: ${esc.r(it.valor)}" } ?: ""}." else if (p.cats == listOf("Compras")) "São gastos de uma vez só: ficam fora do custo de vida." else "É só o que saiu do salário. O que foi no VR fica na aba dele.")
                if (p.cats.size == 1 && cats.isNotEmpty()) Leva("Abrir ${nomeDaCat(cats[0].nome)}") { ir.categoria(cats[0].nome, null) } }
            is Pergunta.PorAno -> { val s = c.categorias.filter { it.nome in p.cats }.sumOf { it.total } * 12; N("${nomes(p.cats)}, por ano", esc.r(s)); Diz("São ${esc.r(s / 12)} por mês, no preço de hoje."); if (c.categoria(p.cats[0]) != null) Leva("Abrir ${nomeDaCat(p.cats[0])}") { ir.categoria(p.cats[0], null) } }
            Pergunta.CustoDeVida -> { N("Seu custo de vida, em geral", esc.r(c.total)); Diz("${esc.r(c.fixo)} são fixos e ${esc.r(c.vari)} variam." + c.categorias.sortedByDescending { it.total }.take(3).let { l -> if (l.isEmpty()) "" else " O que mais pesa: ${l.joinToString("; ") { "${nomeDaCat(it.nome)}, ${esc.r(it.total)}" }}." }) }
            is Pergunta.Mudou -> { val m = p.mes ?: c.hist.lastOrNull()?.mes; val a = m?.let { somaMes(it, -1) }; val l = remember(p) { if (m != null && a != null && a >= q.mesa.inicio.take(7)) oQueMudou(q.mesa, c, a, m) else emptyList() }; val d = l.sumOf { it.delta }
                if (l.isEmpty()) T("Ainda não há dois meses para comparar.", estilo = Letra.t1) else { T(if (esc.oculto) "O que mudou em ${nomeDoMes(m!!)}" else "${nomeDoMes(m!!).maiuscula()} saiu ${esc.r(abs(d))} ${if (d > 0) "mais caro" else "mais barato"} que ${nomeDoMes(a!!)}.", estilo = Letra.t1); OQueMudouLista(l, esc, Modifier.padding(top = 8.dp), 6) { k, _ -> fo.fechar(); ir.categoria(k, null) } } }
            is Pergunta.ESe -> if (f.base == null) SemConta() else { N("Guardar ${esc.r(p.valor)} a mais por mês", "+" + esc.k(f.emDezAnos(p.valor))); Diz("Em 10 anos, em dinheiro de hoje e já sem o imposto. Previsão, não garantia."); Leva("Ver no Futuro") { f.escolherCena(Cena.LIVRE, Math.round(f.sobraEm(Cena.HOJE) + p.valor).toDouble()); ir.futuro() } }
            is Pergunta.Meta -> { val pr = f.base; if (pr == null) SemConta() else { val ch = remember(p) { pr.chegada(f.aporte, p.valor) }; S("${esc.k(p.valor)}, em dinheiro de hoje, guardando ${esc.r(f.aporte)} por mês"); T(ch.meio?.let { duracao(it).maiuscula() } ?: "Não chega em 35 anos", Modifier.padding(top = 4.dp), Letra.al)
                Diz(ch.meio?.let { m -> "Por volta de ${quandoChega(m, q.dia)}. Em 8 de cada 10 simulações, entre ${quandoChega(ch.cedo ?: 0.0, q.dia).takeLast(4)} e ${ch.tarde?.let { quandoChega(it, q.dia).takeLast(4) } ?: "depois de ${q.hoje.year + 35}"}." } ?: "Com mais por mês, muda."); Leva("Ver no gráfico") { f.gravarMeta(p.valor); ch.meio?.let { m -> f.gravarPrazo(max(f.anos, ceil(m / 12).toInt() + 1).coerceAtMost(35)) }; ir.futuro() } } }
            else -> { T("Esta eu não respondo por aqui.", estilo = Letra.t1); Diz("Aqui eu sei somar, comparar meses e projetar. O resto eu respondo na conversa, com a sua pergunta já escrita."); Leva("Perguntar na conversa", Tom.PRINCIPAL) { casca.trocar("chat/inicio", "pede" to texto) } }
        } } }
@Composable private fun SemConta() { T("Sem previsão agora.", estilo = Letra.t1); T("O Banco Central não respondeu, e sem o CDI a conta seria chute.", Modifier.padding(top = 8.dp), cor = Cor.t2) }
@Composable private fun BarrasDaResposta(l: List<Pair<String, Double>>, esc: Escrita) { val mx = max(1.0, l.maxOf { it.second }); val cf = coresFin(); val calmo = LocalCalmo.current
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(6.dp), Alignment.Bottom) { l.takeLast(7).forEachIndexed { i, (m, x) -> val a = remember { Animatable(if (calmo) 1f else 0f) }; LaunchedEffect(Unit) { a.animateTo(1f, tween(380, 120 + i * 28, Curva.sai)) }; val cor = if (i == minOf(l.size, 7) - 1) cf.cheia else cf.clara
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Spacer(Modifier.widthIn(max = 52.dp).fillMaxWidth().height(64.dp).drawBehind { val h = max(2.dp.toPx(), (x / mx).toFloat() * size.height * a.value); drawRoundRect(cor, Offset(0f, size.height - h), Size(size.width, h), CornerRadius(minOf(8.dp.toPx(), h / 2))) }); S(esc.r(x), estilo = Letra.s.coluna(), linhas = 1); S(mesCurto(m), linhas = 1) } } } }
