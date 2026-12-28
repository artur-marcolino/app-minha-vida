package app.minhavida.novo.chat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/* Quem responde, quanto pensa, quando pede OK e quanto do plano já foi. Um círculo só na caixa abre tudo isto. */

private fun lista(o: JsonObject?, k: String) = o?.get(k).lista().orEmpty().mapNotNull { it.obj() }
/** Um lado da preferência: "rami" (quem conversa) ou "claude" (os agentes). */
internal class Escolhas(cs: Conversas, val quem: String) {
    private val op = cs.opcoes?.get(quem).obj(); private val pref = cs.pref?.get(quem).obj(); val modelos = lista(op, "modelos"); val modelo = pref?.txt("modelo").orEmpty().ifEmpty { "padrao" }; private val atual = modelos.find { it.id == modelo }
    fun nome(o: JsonObject) = (if (o.id == "padrao") o.txt("atual").ifEmpty { o.txt("nome") } else o.txt("nome")).removePrefix("Claude ")
    val nomeDoModelo get() = atual?.let(::nome) ?: if (modelo == "padrao") "" else modelo
    /** O raciocínio que este modelo aceita, do mais rápido ao mais lento. */
    val niveis = lista(atual, "raciocinio").ifEmpty { lista(op, "esforcos").filter { x -> x.txt("so").isEmpty() || modelo == "padrao" || x.txt("so") == atual?.txt("prov") } }
    val nivel = pref?.txt("esforco").orEmpty().ifEmpty { if (niveis.any { it.id == "padrao" }) "padrao" else "none" }
    /** Dois à vista: o de agora e o primeiro dos outros principais, sempre na ordem da lista. */
    val doisModelos: List<JsonObject> get() { val p = modelos.filter { it.sim("principal") || it["principal"] == null }.ifEmpty { modelos }.distinctBy(::nome); val dois = p.take(2); return if (atual == null || dois.any { it.id == atual.id || nome(it) == nome(atual) }) dois else listOf(dois.first(), atual) }
}
internal fun planoDaCaixa(cs: Conversas, cv: ConversaAberta, abrir: () -> Unit): PlanoCaixa { val m = mostradorDoPlano(cs.status?.get("uso").obj(), System.currentTimeMillis()).marcas; return PlanoCaixa(m.firstOrNull()?.pct, listOf(Escolhas(cs, "rami").nomeDoModelo, cv.permissao.nome).filter { it.isNotEmpty() }.joinToString(", "), abrir) }

private fun nota(p: Permissao) = when (p) { Permissao.INTELIGENTE -> "Só para apagar, publicar ou mexer em lançamento."; Permissao.PERGUNTAR -> "Antes de qualquer coisa que mude algo."; Permissao.YOLO -> "A Rami e os agentes desta conversa apagam, publicam e mudam sem perguntar, mesmo com o app fechado. Vale até você desligar." }
internal fun folhaDoPlano(c: Casca, cs: Conversas, cv: ConversaAberta) { c.folha("Modelo, permissão e plano") { f ->
    var pagina by remember { mutableStateOf("") }; val e = rememberCoroutineScope(); LaunchedEffect(Unit) { launch { cs.lerStatus() }; cs.lerPref() }
    fun escolhe(quem: String, campo: String, v: String) { e.launch { cs.escolher(quem, campo to v)?.let { c.aviso(it) } } }
    Paginas(pagina, { if (it.isEmpty()) 0 else 1 }) { p -> Column(Modifier.fillMaxWidth()) {
        val x = Escolhas(cs, if (p == "claude") "claude" else "rami")
        if (p.isNotEmpty()) {
            Row(Modifier.offset(x = (-12).dp).padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { BotaoIcone(Icone.caretLeft, "Voltar", tamanho = 22.dp) { pagina = "" }; T(if (p == "claude") "Modelo dos agentes" else "Quem responde", estilo = Letra.t1) }
            if (x.modelos.isEmpty()) Esqueleto(4)
            for (m in x.modelos) Row(Modifier.fillMaxWidth().escolha(m.id == x.modelo) { escolhe(p, "modelo", m.id); if (p == "rami") pagina = "" }.heightIn(min = 64.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(m.txt("nome").removePrefix("Claude ")); m.txt("nota").let { if (it.isNotEmpty()) S(it) } }; Marca(m.id == x.modelo) }
            if (p == "claude" && x.niveis.isNotEmpty()) { T("Raciocínio dos agentes", Modifier.padding(top = 18.dp, bottom = 10.dp), Letra.forte); Niveis(x) { escolhe(p, "esforco", it) } }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) { T("Quem responde", Modifier.weight(1f), Letra.forte); Row(Modifier.toque { pagina = "rami" }.heightIn(min = 48.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { S("Mais modelos", cor = Cor.tx); Ic(Icone.caretRight, 16.dp) } }
            val dois = x.doisModelos; if (dois.isEmpty()) Esqueleto(1) else Abas(dois.map(x::nome), dois.indexOfFirst { it.id == x.modelo || x.nome(it) == x.nomeDoModelo }.coerceAtLeast(0)) { escolhe("rami", "modelo", dois[it].id) }
            if (x.niveis.isNotEmpty()) { T("Raciocínio", Modifier.padding(top = 24.dp, bottom = 10.dp), Letra.forte); Niveis(x) { escolhe("rami", "esforco", it) }; x.niveis.find { it.id == x.nivel }?.txt("nota")?.let { if (it.isNotEmpty()) S(it, Modifier.padding(top = 10.dp)) } }
            T("Quando pedir seu OK", Modifier.padding(top = 24.dp, bottom = 10.dp), Letra.forte); var quer by remember { mutableStateOf<Permissao?>(null) }; val mostra = quer ?: cv.permissao; val vibra = vibrador()
            Abas(Permissao.entries.map { it.nome }, Permissao.entries.indexOf(mostra)) { val n = Permissao.entries[it]; if (n == Permissao.YOLO && cv.permissao != n) quer = n else { quer = null; cs.mudarPermissao(cv, n) } }
            S(nota(mostra), Modifier.padding(top = 10.dp))
            AbreEFecha(quer == Permissao.YOLO) { Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { Botao("Ligar YOLO", { vibra(Vibra.MEDIO); quer = null; cs.mudarPermissao(cv, Permissao.YOLO) }, Modifier.weight(1f), Tom.TINTA); Botao("Deixar como estava", { quer = null }, Modifier.weight(1.25f)) } }
            val m = mostradorDoPlano(cs.status?.get("uso").obj(), System.currentTimeMillis()); val j = m.marcas.firstOrNull()
            Column(Modifier.padding(top = 20.dp).fillMaxWidth().toqueLinha { f.fechar(); c.ir("chat/planos") }.heightIn(min = 48.dp).padding(vertical = 6.dp)) {
                Row { T("Plano Claude", Modifier.weight(1f), Letra.forte); T(j?.pct?.let { "$it%" } ?: "sem leitura", estilo = if (j?.pct != null) Letra.forte.coluna() else Letra.s) }
                Progresso((j?.pct ?: 0) / 100f, Modifier.padding(top = 10.dp, bottom = 8.dp), 8.dp); Row(verticalAlignment = Alignment.CenterVertically) { S(listOf(j?.renova.orEmpty(), m.idade.let { if (it.isEmpty()) "" else "lido $it" }).filter { it.isNotEmpty() }.joinToString(", "), Modifier.weight(1f)); S("Todos os planos", cor = Cor.tx); Ic(Icone.caretRight, 16.dp) }
            }
            LinhaLista("Modelo dos agentes", fim = { S(Escolhas(cs, "claude").nomeDoModelo, estilo = Letra.texto, linhas = 1); Ic(Icone.caretRight, 16.dp, Cor.t2) }) { pagina = "claude" }
        }
    } }
} }
/** Até três cabem lado a lado; mais que isso, rolam. */
@Composable internal fun Niveis(x: Escolhas, aoMudar: (String) -> Unit) {
    if (x.niveis.size <= 3) Abas(x.niveis.map { it.txt("nome") }, x.niveis.indexOfFirst { it.id == x.nivel }.coerceAtLeast(0)) { aoMudar(x.niveis[it].id) }
    else { val v = vibrador(); Row(Modifier.fillMaxWidth().naoPuxaMenu().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) { for (n in x.niveis) Ficha(n.txt("nome"), n.id == x.nivel) { v(Vibra.LEVE); aoMudar(n.id) } } }
}
