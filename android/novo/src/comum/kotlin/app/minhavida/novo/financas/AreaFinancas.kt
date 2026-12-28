package app.minhavida.novo.financas

import app.minhavida.dados.Mv
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import androidx.compose.ui.unit.dp

/** Finanças: quanto custa a vida por mês e se cabe no teto, o que a sobra vira e até quando dura o VR. Prova: ferramentas/roteiros/novo_financas.py. */
val AreaFinancas = Area("financas", "Finanças", Icone.wallet, "financas/inicio", 20,
    telas = listOf(
        Tela("financas/inicio", larguraMin = 760, pc = { t -> if (t.largura in 1.dp..<760.dp) InicioDoCelular(t) else InicioDoComputador(t) }, lado = { t -> InicioDoCelular(t) }) { t -> InicioDoCelular(t) },
        Tela("financas/categoria") { t -> TelaDeDetalhe(t, cor = true) { f, m -> Categoria(f, t.txt("cat"), m) } },
        Tela("financas/lancamentos") { t -> TelaDeDetalhe(t) { f, m -> Lancamentos(f, m) } },
        Tela("financas/banco") { t -> TelaDeDetalhe(t) { f, m -> Banco(f, m) } },
        Tela("financas/repete") { t -> TelaDeDetalhe(t) { f, m -> Repete(f, m) } },
        Tela("financas/investimento") { t -> TelaDeDetalhe(t) { f, m -> Investimento1(f, t.txt("id"), m) } },
    ),
    novo = { c -> Mv.vivo?.let { mv -> val f = Financas.de(mv); if (f.quadro != null) { if (f.aba == Aba.VR && !c.noPc) c.folhaRegistrar(f, null) else c.folhaNovo(f) } } },
    busca = { texto -> achadosDeFinancas(texto) },
    destino = { c, x -> when { x == "vr" || x == "futuro" -> c.trocar("financas/inicio", "aba" to x); x == "banco" || x == "lancamentos" || x == "repete" -> { c.trocar("financas/inicio"); c.ir("financas/$x") }; else -> c.trocar("financas/inicio") } })

/** Ctrl K e a busca do app: categorias, o que se repete e lançamentos. */
private fun achadosDeFinancas(texto: String): List<Achado> { val k = norm(texto.trim()); if (k.length < 2) return emptyList(); val mv = Mv.vivo ?: return emptyList(); val f = Financas.de(mv); val q = f.quadro ?: return emptyList(); val e = Escrita(mv.oculto.value)
    return buildList {
        for (c in q.custo.categorias) if (k in norm(nomeDaCat(c.nome) + " " + c.nome)) add(Achado(iconeDe(c.nome), nomeDaCat(c.nome), "custo de vida, por mês", e.r(c.total)) { it.trocar("financas/inicio"); it.ir("financas/categoria", "cat" to c.nome) })
        for (x in q.mesa.fixos) if (x.ativo(q.mes) && k in norm(x.nome)) add(Achado(Icone.repeat, x.nome, if (x.anual) "uma vez por ano" else "todo dia ${x.dia}", e.r2(x.valor)) { it.trocar("financas/inicio"); it.folhaConta(f, x.id) })
        for (g in q.mesa.gastos) { if (size >= 6) break; if (k in norm(g.desc)) add(Achado(iconeDe(g.cat), nomeBonito(g.desc), diaPerto(g.dia, q.dia), e.r2(g.valor)) { it.trocar("financas/inicio"); it.folhaLancamento(f, g.id) }) }
    }.take(6) }
