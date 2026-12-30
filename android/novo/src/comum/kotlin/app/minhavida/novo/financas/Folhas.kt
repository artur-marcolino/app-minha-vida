package app.minhavida.novo.financas

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs
import kotlin.math.ceil

/* As folhas de Finanças. No celular sobem de baixo; no computador, janela no meio. */

internal val CATS_GASTO = listOf("Moradia", "Contas", "Assinaturas", "Saúde", "Transporte", "Mercado", "Restaurantes", "Lazer", "Compras", "Educação", "Outros")
internal val CATS_ENTRADA = listOf("Salário", "Freelance", "Bônus e 13º", TRANSF, "Outros")
@Composable private fun Titulo(t: String, apoio: String = "", fim: (@Composable () -> Unit)? = null) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(t, Modifier.semantics { heading() }, Letra.t1); if (apoio.isNotEmpty()) S(apoio, Modifier.padding(top = 2.dp)) }; fim?.invoke() }
@Composable private fun Nome(t: String, alto: Int = 20) = S(t, Modifier.padding(top = alto.dp, bottom = 8.dp).semantics { heading() }, estilo = Letra.sForte)
@Composable private fun Principal(t: String, ligado: Boolean = true, aoTocar: () -> Unit) = Botao(t, aoTocar, Modifier.fillMaxWidth().padding(top = 20.dp), Tom.PRINCIPAL, ligado = ligado)
/** Categorias, com "Outra…" para escrever a dele. */
@Composable private fun EscolherCategoria(l: List<String>, cat: String, outra: TextFieldState, aoEscolher: (String) -> Unit) { var livre by remember { mutableStateOf(cat.isNotEmpty() && cat !in l) }
    Fichas(l.map { it to it } + ("+" to "Outra…"), if (livre) "+" else cat) { k -> livre = k == "+"; aoEscolher(if (livre) outra.text.toString().trim() else k) }
    if (livre) { Campo(outra, "Nome da categoria", Modifier.padding(top = 10.dp)); LaunchedEffect(Unit) { snapshotFlow { outra.text.toString().trim() }.collect(aoEscolher) } } }

/* ================= um número: teto, meta, salário ================= */

private fun Casca.folhaNumero(nome: String, valor: Double, fichas: List<Pair<Double, String>>, texto: String, limpar: Pair<String, () -> Unit>? = null, usa: (Double) -> Unit) { folha(nome, larguraPc = 420.dp) { f -> val v = vibrador(); val campo = rememberTextFieldState(if (valor > 0) br(valor, if (valor % 1 > .001) 2 else 0) else ""); var erro by remember { mutableStateOf("") }
    fun ok() { val n = lerValor(campo.text.toString()).valor; if (n == null) { erro = "Informe um valor maior que zero, como 3.000."; v(Vibra.ERRO) } else { f.fechar(); usa(n) } }
    Titulo(nome); Spacer(Modifier.height(14.dp)); CampoValor(campo, nome, dica = "0") { ok() }; Erro(erro)
    if (fichas.isNotEmpty()) FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { for ((n, t) in fichas) Ficha(t, false) { v(Vibra.LEVE); f.fechar(); usa(n) } }
    S(texto, Modifier.padding(top = 14.dp)); Principal("Usar este valor", aoTocar = ::ok); limpar?.let { (t, g) -> Botao(t, { f.fechar(); g() }, Modifier.fillMaxWidth().padding(top = 4.dp), Tom.TEXTO) } } }
internal fun Casca.folhaTeto(f: Financas) { val c = f.quadro?.custo ?: return; val melhor = c.hist.minByOrNull { it.total }
    folhaNumero("Teto por mês", f.teto, listOfNotNull(TETO_PADRAO to br(TETO_PADRAO), melhor?.let { Math.round(it.total / 10) * 10.0 to "como ${nomeDoMes(it.mes!!)}" }, ceil(c.total / 50).times(50).takeIf { it > 0 }?.let { it to "onde está" }), "Conta tudo o que se repete e sai do salário: aluguel, contas, assinaturas, transporte e a comida que passar do VR. O VR é outro pote: não entra aqui.") { f.gravarTeto(maxOf(100.0, it)) } }
internal fun Casca.folhaMeta(f: Financas) = folhaNumero("Meta", f.meta, listOf(5e4 to "50 mil", 1e5 to "100 mil", 2.5e5 to "250 mil", 5e5 to "500 mil"), "Em dinheiro de hoje: o que esse valor compra agora.") { f.gravarMeta(it) }
internal fun Casca.folhaRenda(f: Financas) { val q = f.quadro ?: return; val achado = rendaDe(q.tx.filter { !it.sim("ex") }, q.dia); folhaNumero("Quanto você recebe por mês", q.mesa.renda, emptyList(), if (achado > 0) "Pelo banco, o seu salário costuma ser ${if (mv(f).oculto.value) ESCONDIDO else br(achado, 2)}. O que você escrever aqui vale no lugar." else "O que cai na conta, já com os descontos. Quando o banco trouxer o salário, dá para usar o dele.",
    limpar = if (q.ajustes.renda != null) (if (achado > 0) "Voltar a usar o do banco" else "Tirar este valor") to { f.gravarRenda(null) } else null) { f.gravarRenda(it) } }
private fun mv(f: Financas) = f.mv

/* ================= um lançamento ================= */

/** Do banco: como conta e a categoria. Escrito à mão: tudo. */
internal fun Casca.folhaLancamento(fi: Financas, id: String) { val q = fi.quadro ?: return; val x = q.tx(id) ?: return; val g = q.gasto(id); val casca = this
    folha("Lançamento") { f -> val v = vibrador(); val esc = escrita(); val entrada = x.txt("type") == "in"; val banco = x.sim("imp"); val nat0 = g?.nat ?: Natureza.VARIA; var nat by remember { mutableStateOf(nat0) }; var cat by remember { mutableStateOf(x.txt("cat").ifEmpty { "Outros" }) }; val outra = rememberTextFieldState(cat.takeIf { it !in CATS_GASTO && it !in CATS_ENTRADA }.orEmpty()); val n = remember { quantosParecidos(q.tx, x) }; var quis by remember { mutableStateOf<Boolean?>(null) }; val todos = quis ?: (n > 0 && nat != Natureza.EVENTUAL) // "foi uma vez" é só deste, a não ser que ele diga
        val valor = rememberTextFieldState(br(x.valor, 2)); val desc = rememberTextFieldState(x.txt("desc")); val dia = rememberTextFieldState(diaEscrito(x.txt("date"))); var erro by remember { mutableStateOf("") }; val conta = g?.conta?.takeIf { it.isNotEmpty() }?.let(q::conta)
        Titulo(nomeBonito(x.txt("desc")), "${diaPerto(x.txt("date"), q.dia)}, ${x.txt("bank").ifEmpty { if (banco) "do banco" else "anotado à mão" }}" + if (g?.por?.isNotEmpty() == true) ". ${g.por.maiuscula()}" else "") { T((if (entrada && !esc.oculto) "+" else "") + esc.r2(x.valor), estilo = Letra.t1.coluna(), linhas = 1) }
        if (!banco) { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { CampoComNome("Valor", valor, "0,00", Modifier.weight(1f), KeyboardType.Decimal); CampoComNome("Dia e mês", dia, "08/01", Modifier.width(130.dp), KeyboardType.Text) }; CampoComNome("O quê", desc, "Padaria") }
        if (!entrada) { Nome("Como conta", 22); Fichas(listOf("v" to "Se repete", "e" to "Foi uma vez", "x" to "Não é gasto"), when (nat) { Natureza.VARIA, Natureza.FIXO -> "v"; Natureza.EVENTUAL -> "e"; Natureza.FORA -> "x"; else -> null }) { k -> nat = if (k == "e") Natureza.EVENTUAL else if (k == "x") Natureza.FORA else if (nat0 == Natureza.FIXO) Natureza.FIXO else Natureza.VARIA }
            S(when (nat) { Natureza.FIXO -> "É o pagamento de ${conta?.txt("name") ?: "uma conta"}: conta como fixo."; Natureza.VARIA -> "Entra no custo de vida e no valor típico da categoria."; Natureza.EVENTUAL -> "Aparece à parte, em Eventuais. Não muda o valor típico."; Natureza.FORA -> "Transferência, fatura, aplicação ou empréstimo. Sai de todas as contas."; else -> "Ainda fora da conta. Escolha onde ele entra." }, Modifier.padding(top = 10.dp)) }
        if (nat != Natureza.FORA || entrada) { Nome("Categoria", 22); EscolherCategoria(if (entrada) CATS_ENTRADA else CATS_GASTO, if (nat == Natureza.SEM_LUGAR && cat == "Outros") "" else cat, outra) { k -> if (k.isNotEmpty()) { cat = k; if (nat == Natureza.SEM_LUGAR) nat = Natureza.VARIA } } }
        if (n > 0) LinhaChave("Mudar também ${if (n == 1) "o parecido" else "os $n parecidos"}", todos, Modifier.padding(top = 10.dp)) { quis = it }
        Erro(erro)
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.spacedBy(8.dp)) { Botao("Guardar", {
            val vv = if (banco) x.valor else lerValor(valor.text.toString()).valor; val dd = if (banco) x.txt("date") else lerDia(dia.text.toString(), q.dia); erro = if (vv == null) "Informe um valor maior que zero, como 45,90." else if (dd == null) "Dia que não existe ou ainda não chegou." else ""
            if (erro.isNotEmpty()) v(Vibra.ERRO) else { f.fechar(); val campos = buildMap<String, Any?> { val t = desc.text.toString().trim(); if (!banco) { if (vv != x.valor) put("amount", vv); if (dd != x.txt("date")) put("date", dd); if (t.isNotEmpty() && t != x.txt("desc")) put("desc", t) } }
                val mudou = cat != x.txt("cat") || nat != nat0; if (campos.isNotEmpty() && !mudou) fi.editarAnotado(casca, esc, id, campos) else { if (campos.isNotEmpty()) fi.mv.editar("tx", id) { it.com(*campos.map { c -> c.key to c.value }.toTypedArray(), "ex" to null) }; if (mudou) fi.corrigir(casca, esc, id, cat, nat.takeIf { it != nat0 && it != Natureza.FIXO && it != Natureza.SEM_LUGAR }, todos) } }
        }, Modifier.weight(1f), Tom.PRINCIPAL); Lixo("Apagar o lançamento") { f.fechar(); fi.apagarLancamento(casca, id) } }
    } }
@Composable private fun Lixo(nome: String, aoTocar: () -> Unit) = Redondo(Icone.trash, nome, 48.dp, aoTocar = aoTocar)
internal fun diaEscrito(d: String) = if (d.length == 10) "${d.substring(8)}/${d.substring(5, 7)}/${d.substring(2, 4)}" else ""

/* ================= os que ainda não têm lugar: um grupo por vez, dois toques ================= */

internal fun Casca.folhaSemLugar(fi: Financas) { val antes = fi.quadro?.custo?.total ?: return; val tocados = LinkedHashMap<String, JsonObject>(); val casca = this
    folha("Sem lugar") { f -> val v = vibrador(); val esc = escrita(); val q = fi.quadro ?: return@folha; val l = q.custo.semLugar; val g = remember(q) { l.firstOrNull()?.let { a -> val k = chaveDescricao(a.desc); if (k.isEmpty()) listOf(a) else l.filter { chaveDescricao(it.desc) == k } }.orEmpty() }; var feitos by remember { mutableStateOf(emptySet<String>()) }
        LaunchedEffect(g.isEmpty()) { if (g.isEmpty()) { f.fechar(); val d = fi.quadro!!.custo.total; if (tocados.isNotEmpty()) casca.aviso(if (abs(d - antes) >= .5) "Custo de vida foi de ${esc.r(antes)} para ${esc.r(d)}" else "Tudo no lugar", desfazer = { fi.voltarLugar(tocados.values.toList()) }) } }
        val x = g.firstOrNull() ?: return@folha
        Titulo(nomeBonito(x.desc), if (g.size == 1) diaPerto(x.dia, q.dia) + if (x.doBanco) ", do banco" else "" else "${g.size} vezes"); Spacer(Modifier.height(10.dp))
        for (y in g.take(6)) Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) { T(diaPerto(y.dia, q.dia), Modifier.weight(1f), cor = Cor.t2); Valor(esc.r2(y.valor)) }; if (g.size > 6) S("e mais ${g.size - 6}")
        T("Ainda não entra em conta nenhuma. O que é?", Modifier.padding(top = 10.dp, bottom = 14.dp))
        Fichas(listOf("Lazer" to "Lazer", "Restaurantes" to "Comida", "Assinaturas" to "Assinatura", "Transporte" to "Transporte", "Saúde" to "Saúde", "Contas" to "Conta", "e" to "Foi uma vez", "x" to "Não é gasto"), null) { k -> val ids = g.map { it.id }; if (ids.any { it in feitos }) return@Fichas; feitos = feitos + ids; v(Vibra.MEDIO); for (y in g) q.tx(y.id)?.let { tocados.putIfAbsent(y.id, it) }
            if (k == "e") fi.darLugar(ids, Natureza.EVENTUAL, null) else if (k == "x") fi.darLugar(ids, Natureza.FORA, null) else fi.darLugar(ids, Natureza.VARIA, k) }
        val grupos = l.map { chaveDescricao(it.desc).ifEmpty { it.id } }.distinct().size; if (grupos > 1) S("Depois deste, ${plural(grupos - 1, "falta", "faltam")} ${grupos - 1}.", Modifier.padding(top = 14.dp))
    } }

/* ================= o que se repete ================= */

private const val MES = "mes"; private const val ANO = "ano"; private const val VEZES = "vezes"
/** Criar, mudar o valor, cancelar, trazer de volta e apagar. A mensal, a anual e a parcelada usam a mesma folha. */
internal fun Casca.folhaConta(fi: Financas, id: String?, categoria: String = "Contas") { val q = fi.quadro ?: return; val x = id?.let { q.conta(it) ?: return }; val fx = x?.let(::fixoDe); val casca = this
    folha(fx?.nome ?: "O que se repete") { f -> val v = vibrador(); val esc = escrita(); val saiu = fx != null && fx.ate.isNotEmpty() && fx.parcelas == 0; val nome = rememberTextFieldState(fx?.nome.orEmpty()); val valor = rememberTextFieldState(fx?.let { br(it.valor, 2) }.orEmpty()); val dia = rememberTextFieldState(fx?.dia?.toString().orEmpty()); val total = rememberTextFieldState(fx?.parcelas?.takeIf { it > 0 }?.toString().orEmpty()); val atual = rememberTextFieldState(fx?.parcela(q.mes)?.takeIf { it > 0 }?.toString() ?: "1")
        var vem by remember { mutableStateOf(if (fx?.anual == true) ANO else if ((fx?.parcelas ?: 0) > 0) VEZES else MES) }; var mes by remember { mutableIntStateOf(fx?.quando?.takeIf { it in 1..12 } ?: q.hoje.monthValue) }; var cat by remember { mutableStateOf(fx?.cat ?: categoria) }; val outra = rememberTextFieldState(cat.takeIf { it !in CATS_GASTO }.orEmpty()); var erro by remember { mutableStateOf("") }
        Titulo(fx?.nome ?: "O que se repete", if (saiu) "fora da conta desde ${nomeDoMes(somaMes(fx!!.ate, 1))}" else "")
        CampoComNome("Nome", nome, "Aluguel"); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { CampoComNome(if (vem == VEZES) "Valor da parcela" else "Valor", valor, "0,00", Modifier.weight(1f), KeyboardType.Decimal); CampoComNome("Dia", dia, "10", Modifier.width(112.dp), KeyboardType.Number) }
        Nome("Vem"); Fichas(listOf(MES to "Todo mês", ANO to "Uma vez por ano", VEZES to "Parcelado"), vem) { vem = it }
        if (vem == ANO) { Nome("Em que mês"); Fichas(MESES.mapIndexed { i, m -> "${i + 1}" to m.take(3) }, "$mes") { mes = it.toInt() } }
        if (vem == VEZES) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { CampoComNome("Parcela deste mês", atual, "1", Modifier.weight(1f), KeyboardType.Number); CampoComNome("De quantas", total, "12", Modifier.weight(1f), KeyboardType.Number) }
        Nome("Categoria"); EscolherCategoria(CATS_GASTO, cat, outra) { if (it.isNotEmpty()) cat = it }; Erro(erro)
        fun guarda() { val n = nome.text.toString().trim(); val vv = lerValor(valor.text.toString()).valor; val d = dia.text.toString().trim().toIntOrNull(); val t = total.text.toString().trim().toIntOrNull() ?: 0; val a = atual.text.toString().trim().toIntOrNull() ?: 0
            erro = when { n.isEmpty() -> "Falta o nome."; vv == null -> "Informe um valor maior que zero, como 89,90."; d == null || d !in 1..31 -> "O dia vai de 1 a 31."; vem == VEZES && (t !in 2..420 || a !in 1..t) -> "Diga em que parcela está e quantas são, como 3 de 12."; else -> "" }; if (erro.isNotEmpty()) { v(Vibra.ERRO); return }
            var o = x ?: objeto("id" to novoId(), "paid" to JsonObject(emptyMap())); if (x != null) o = mudarPreco(o, vv!!, q.dia, q.mesa.inicio.take(7)); o = o.com("name" to n, "amount" to vv, "day" to d, "cat" to cat, "ex" to null, "cada" to if (vem == ANO) "ano" else null, "quando" to if (vem == ANO) mes else null)
            if (vem == VEZES) o = parcelar(o, somaMes(q.mes, 1 - a), t) else if ((fx?.parcelas ?: 0) > 0) o = o.com("parcelas" to null, "desde" to null, "ate" to null); f.fechar(); fi.guardarConta(casca, esc, o) }
        Row(Modifier.fillMaxWidth().padding(top = 22.dp), Arrangement.spacedBy(8.dp)) { Botao("Guardar", ::guarda, Modifier.weight(1f), Tom.PRINCIPAL)
            if (fx != null) { if (saiu) Botao("Voltou", { f.fechar(); fi.reativar(casca, esc, fx.id) }) else Botao(if (fx.cat == "Assinaturas") "Cancelei" else "Não pago mais", { f.fechar(); fi.cancelar(casca, esc, fx.id) }); Lixo("Apagar ${fx.nome}") { f.fechar(); fi.apagarConta(casca, fx.id) } } }
        if (fx != null && !saiu) S("${if (fx.cat == "Assinaturas") "Cancelei" else "Não pago mais"} tira da conta de hoje e guarda os meses em que foi pago. Apagar tira de todos.", Modifier.padding(top = 12.dp))
    } }

/* ================= anotar com formulário ================= */

internal fun Casca.folhaNovo(fi: Financas) { val q = fi.quadro ?: return; val casca = this
    folha("Anotar") { f -> val v = vibrador(); val esc = escrita(); val valor = rememberTextFieldState(); val desc = rememberTextFieldState(); val outroDia = rememberTextFieldState(); val outra = rememberTextFieldState(); var tipo by remember { mutableStateOf("out") }; var dia by remember { mutableStateOf("0") }; var nat by remember { mutableStateOf<String?>(null) }; var catDele by remember { mutableStateOf<String?>(null) }; var erro by remember { mutableStateOf("") }
        val entrada = tipo == "in"; val sugere by remember { derivedStateOf { val t = desc.text.toString(); if (t.isBlank()) "Outros" else categoriaEscrita(t) } }; val cat = catDele ?: if (entrada) categoriaDe(desc.text.toString(), "in") else sugere; val natVista = nat ?: if (cat == "Compras") "e" else "v"
        fun ok() { val n = lerValor(valor.text.toString()).valor; val d = if (dia == "x") lerDia(outroDia.text.toString(), q.dia) else somaDias(q.dia, dia.toInt()); erro = if (n == null) "Informe um valor maior que zero, como 45,90." else if (d == null) "Dia que não existe ou ainda não chegou." else ""; if (erro.isNotEmpty()) { v(Vibra.ERRO); return }
            var x = objeto("id" to novoId(), "type" to tipo, "desc" to desc.text.toString().trim().ifEmpty { if (entrada) "Entrada" else "Gasto" }, "amount" to n, "cat" to cat, "date" to d); if (!entrada && nat != null) x = ensinarNatureza(x, if (nat == "e") Natureza.EVENTUAL else Natureza.VARIA, false, System.currentTimeMillis()); v(Vibra.MEDIO); f.fechar(); fi.anotar(casca, esc, x) }
        CampoValor(valor, "Valor") { ok() }; CampoComNome("O quê", desc, if (entrada) "Reembolso" else "Padaria"); Erro(erro); Spacer(Modifier.height(14.dp))
        Fichas(listOf("out" to "Gasto", "in" to "Entrada"), tipo) { tipo = it; catDele = null }; Spacer(Modifier.height(12.dp)); Fichas(listOf("0" to "Hoje", "-1" to "Ontem", "x" to "Outro dia"), dia) { dia = it }
        if (dia == "x") CampoComNome("Dia e mês", outroDia, "08/01", Modifier.width(140.dp)); if (!entrada) { Spacer(Modifier.height(12.dp)); Fichas(listOf("v" to "Se repete", "e" to "Foi uma vez"), natVista) { nat = it } }
        Nome("Categoria"); EscolherCategoria(if (entrada) CATS_ENTRADA else CATS_GASTO, cat, outra) { if (it.isNotEmpty()) catDele = it }; Principal("Anotar", aoTocar = ::ok)
    } }

/* ================= explicações ================= */

@Composable private fun Trecho(t: String, s: String) = Column(Modifier.padding(top = 18.dp)) { T(t, estilo = Letra.forte); T(s, Modifier.padding(top = 2.dp), cor = Cor.t2) }
internal fun Casca.folhaComo(fi: Financas) { val casca = this
    folha("Como a conta é feita") { f -> val q = fi.quadro ?: return@folha; val esc = escrita(); val c = q.custo; val n = c.hist.size; Titulo("Como a conta é feita")
        LinhaLista("Salário", Modifier.padding(top = 10.dp), if (q.ajustes.renda != null) "o valor que você escreveu" else if (q.mesa.renda > 0) "o que costuma cair no banco" else "ainda não sei quanto é", Icone.wallet, fim = { Valor(if (q.mesa.renda > 0) esc.r(q.mesa.renda) else "dizer"); Ic(Icone.caretRight, 18.dp, Cor.t2) }) { casca.folhaRenda(fi) }
        Trecho("Fixo", "O preço de hoje de tudo o que tem valor certo. O que vem uma vez por ano entra dividido por 12."); Trecho("Varia", "O mês do meio (mediana) de cada categoria. Um dezembro caro não puxa o valor típico, mas alarga a faixa.")
        Trecho("Passou do VR", "A comida que o banco traz: mercado, restaurante e entrega juntos. O que você registra no VR nunca soma aqui."); Trecho("Eventuais", "O que foi uma vez só fica à parte. Aqui vale a média, para guardar o suficiente.")
        if (n < 12) Trecho("A história é curta", "Começa em ${q.mesa.inicio.takeLast(2).toInt()} de ${nomeDoMes(q.mesa.inicio)}: $n ${plural(n, "mês inteiro", "meses inteiros")}. " + if (n < 6) "Com 6 a faixa passa a cortar os extremos; com 12 dá para ver o que é da época do ano." else "Com 12 dá para ver o que é da época do ano.")
        if (c.fora.isNotEmpty()) { Nome("Ficou de fora"); for (x in c.fora.take(8)) LinhaDoGasto(x, q.dia, esc, sub = "${diaPerto(x.dia, q.dia)}, ${x.por}") { casca.folhaLancamento(fi, x.id) } }
    } }
internal fun Casca.folhaHipoteses(fi: Financas) { folha("Hipóteses") { val t = fi.taxas; val n = fi.quadro?.custo?.hist?.size ?: 0; Titulo("O que a previsão supõe")
    if (t != null) { Trecho("Juro", "CDI de ${br(t.cdi, 2)}% hoje" + (if (t.selicFocus.isNotEmpty()) ", seguindo o que o mercado espera para a Selic: ${t.selicFocus.take(3).joinToString(", ") { "${br(it.second, 1)}% em ${it.first}" }}. Depois, parado." else ", parado: a previsão do mercado não veio.") + " A régua sobe ou desce o caminho inteiro.")
        Trecho("Inflação", if (t.ipcaFocus.isNotEmpty()) "${br(t.ipcaFocus.first().second, 1)}% em ${t.ipcaFocus.first().first}, até ${br(t.ipcaFocus.last().second, 1)}% em ${t.ipcaFocus.last().first} e daí em diante." else "${br(t.ipca, 1)}% por ano, a dos últimos 12 meses.") }
    Trecho("Imposto", "A tabela do IR, lote por lote: de 22,5% até 6 meses a 15% depois de 2 anos, só sobre o rendimento, no dia do resgate. IOF nos primeiros 30 dias.")
    Trecho("O que você guarda", "O valor por mês sobe com a inflação. " + if (n >= 2) "Ele oscila como a sua sobra oscilou nos $n meses inteiros." else "Ele oscila uns 250 por mês, até haver história para medir."); Trecho("A faixa", "200 caminhos de juro, inflação e sobra. A parte escura junta 5 em cada 10; a clara, 8 em cada 10. Dois em cada dez terminam fora dela.")
    Trecho("O que já está investido", "Rende pela taxa de cada um até vencer. Depois segue no CDI, pagando o imposto do vencimento. Sem a taxa informada, a conta supõe 100% do CDI."); S("Previsão, não garantia." + if (t?.cdiEm != null) " Taxas do Banco Central de ${curta(t.cdiEm!!)}." else "", Modifier.padding(top = 18.dp)) } }

/* ================= mais ================= */

internal fun Casca.folhaMais(fi: Financas, ir: Destinos, aoImportar: () -> Unit = { folhaImportar(fi) }) { val casca = this
    folha("Mais em Finanças", larguraPc = 420.dp) { f -> val q = fi.quadro; val v = vibrador(); val oc by fi.mv.oculto.collectAsState(); fun vai(g: () -> Unit): () -> Unit = { f.fechar(); g() }
        LinhaLista("Todos os lançamentos", icone = Icone.listChecks, aoTocar = vai(ir.lancamentos)); LinhaLista("Banco e contas do mês", icone = Icone.bank, fim = { S(q?.let { haQuanto(bancoAtualizadoEm(it.banco), System.currentTimeMillis()) }.orEmpty(), linhas = 1) }, aoTocar = vai(ir.banco)); LinhaLista("O que se repete", icone = Icone.repeat, aoTocar = vai(ir.repete))
        LinhaLista("Importar extrato", icone = Icone.uploadSimple, aoTocar = { aoImportar() }); LinhaLista("Como a conta é feita", icone = Icone.question, aoTocar = { casca.folhaComo(fi) })
        LinhaLista("Esconder valores", icone = Icone.eyeSlash, fim = { Interruptor(oc, "Esconder valores", Modifier.clearAndSetSemantics { }) { fi.mv.ocultar(it) } }) { v(Vibra.LEVE); fi.mv.ocultar(!oc) }
    } }

/* ================= importar extrato ================= */

private const val MAIOR_ARQUIVO = 15 * 1024 * 1024
private class ArquivoLido(val texto: String?, val erro: String?)
private fun lerArquivo(c: Context, u: Uri): ArquivoLido = try { c.contentResolver.openInputStream(u)?.use { e -> val s = java.io.ByteArrayOutputStream(); val b = ByteArray(64 * 1024); while (true) { val n = e.read(b); if (n < 0) break; s.write(b, 0, n); if (s.size() > MAIOR_ARQUIVO) return ArquivoLido(null, "Este arquivo é grande demais para um extrato.") }; ArquivoLido(textoDoArquivo(s.toByteArray()), null) } ?: ArquivoLido(null, "Não consegui abrir este arquivo.") }
    catch (e: java.io.IOException) { ArquivoLido(null, "Não consegui ler este arquivo.") } catch (e: SecurityException) { ArquivoLido(null, "O aparelho não deixou ler este arquivo.") }
/** Mostra o que vai entrar e só então grava. solto: arquivo que ele já largou na janela. */
internal fun Casca.folhaImportar(fi: Financas, solto: Uri? = null) { val casca = this
    folha("Importar extrato") { f -> val ctx = LocalContext.current; val esc = escrita(); val q = fi.quadro; var uri by remember { mutableStateOf(solto) }; var cartao by remember { mutableStateOf(false) }; var lido by remember { mutableStateOf<ArquivoLido?>(null) }; var x by remember { mutableStateOf<Extrato?>(null) }; val abrir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) { lido = null; x = null; uri = it } }
        LaunchedEffect(uri) { uri?.let { u -> lido = withContext(Dispatchers.IO) { lerArquivo(ctx, u) } } }; LaunchedEffect(lido, cartao, q?.tx) { x = lido?.texto?.let { t -> withContext(CONTAS_FIN) { lerExtrato(t, cartao, q?.tx.orEmpty()) } } }
        val e = x; val novas = e?.novas.orEmpty(); val velhas = (e?.linhas?.size ?: 0) - novas.size
        if (uri == null) { Titulo("Importar extrato"); T("Arquivo OFX ou CSV, do site ou do app do banco. Nada entra antes de você ver.", Modifier.padding(top = 6.dp), cor = Cor.t2) }
        else if (lido == null || lido?.texto != null && e == null) Row(Modifier.fillMaxWidth().heightIn(min = 120.dp), Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { Gira(); T("Lendo o arquivo") }
        else Titulo(lido?.erro ?: if (e?.colunas == false) "Não achei as colunas" else if (e!!.linhas.isEmpty()) "Nenhum lançamento neste arquivo" else if (novas.isEmpty()) "Nada novo neste arquivo" else "${novas.size} ${plural(novas.size, "novo", "novos")} em ${e.linhas.size} ${plural(e.linhas.size, "linha")}",
            if (lido?.erro != null) "" else if (e?.colunas == false) "O CSV precisa ter uma coluna de data e uma de valor." else listOfNotNull(if (velhas > 0) "$velhas já ${plural(velhas, "estava", "estavam")} aqui." else null, e?.estranhas?.takeIf { it > 0 }?.let { "$it ${plural(it, "linha tem data", "linhas têm datas")} que não existe e fica de fora." }).joinToString(" "))
        LinhaChave("É fatura de cartão", cartao, Modifier.padding(top = 8.dp), "valores positivos são gastos") { cartao = it }
        for (l in novas.take(40)) LinhaLista(nomeBonito(l.desc), apoio = "${diaPerto(l.data, q?.dia ?: l.data)}, ${if (l.tipo == "in") "entrada" else if (l.cat == "Outros") "sem lugar" else l.cat}", fim = { Valor((if (l.tipo == "in" && !esc.oculto) "+" else "") + esc.r2(l.valor)) }, aoTocar = null); if (novas.size > 40) S("e mais ${novas.size - 40}")
        if (novas.isNotEmpty()) { Principal("Importar ${novas.size}") { f.fechar(); fi.importar(casca, novas) }; Botao("Trocar de arquivo", { abrir.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth().padding(top = 4.dp), Tom.TEXTO) } else Principal(if (uri == null) "Escolher arquivo" else "Escolher outro") { abrir.launch(arrayOf("*/*")) }
    } }

/* ================= VR ================= */

private val NO_VR = listOf("Almoço", "Mercado", "Entrega", "Padaria", "Jantar")
internal fun Casca.folhaRegistrar(fi: Financas, r: RegistroVr?) { val q = fi.quadro ?: return; val casca = this; val h = q.dia
    folha(if (r == null) "Registrar no VR" else "Gasto no VR", larguraPc = 420.dp) { f -> val v = vibrador(); val esc = escrita(); val valor = rememberTextFieldState(r?.let { br(abs(it.valor), 2) }.orEmpty()); var desc by remember { mutableStateOf(r?.desc.orEmpty()) }; var dia by remember { mutableStateOf(if (r == null || r.dia == h) "0" else if (r.dia == somaDias(h, -1)) "-1" else "x") }; val outro = rememberTextFieldState(r?.dia?.let(::diaEscrito).orEmpty()); val escrito = rememberTextFieldState(r?.desc?.takeIf { it !in NO_VR }.orEmpty()); var livre by remember { mutableStateOf(false) }; var erro by remember { mutableStateOf("") }
        fun ok() { val n = lerValor(valor.text.toString()).valor; val d = if (dia == "x") lerDia(outro.text.toString(), h) else somaDias(h, dia.toInt()); erro = if (n == null) "Informe um valor maior que zero, como 38,90." else if (d == null) "Dia que não existe ou ainda não chegou." else ""; if (erro.isNotEmpty()) { v(Vibra.ERRO); return }
            v(Vibra.MEDIO); f.fechar(); val nome = (if (livre) escrito.text.toString().trim() else desc).ifEmpty { "Comida" }; if (r == null) fi.registrarVr(casca, esc, n!!, d!!, nome) else fi.mudarVr(casca, r.id, if (r.valor < 0) -n!! else n!!, d!!, if (r.acerto) r.desc else nome) }
        Titulo(if (r == null) "Quanto foi no VR" else if (r.acerto) r.desc else "Gasto no VR") { if (r != null) BotaoIcone(Icone.trash, "Apagar", tamanho = 22.dp, cor = Cor.t2) { f.fechar(); fi.apagarVr(casca, r.id) } }; Spacer(Modifier.height(14.dp)); CampoValor(valor, "Valor", focar = r == null) { ok() }; Erro(erro)
        if (r?.acerto != true) { Spacer(Modifier.height(14.dp)); Fichas((NO_VR + listOfNotNull(desc.takeIf { it.isNotEmpty() && it !in NO_VR })).map { it to it } + ("+" to "Outro"), if (livre) "+" else desc) { k -> if (k == "+") livre = true else { livre = false; desc = if (desc == k) "" else k } }; if (livre) Campo(escrito, "O que foi", Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(10.dp)); Fichas(listOf("0" to "Hoje", "-1" to "Ontem", "x" to "Outro dia"), dia) { dia = it }; if (dia == "x") CampoComNome("Dia e mês", outro, "08/01", Modifier.width(140.dp)) }
        Principal(if (r == null) "Registrar" else "Guardar", aoTocar = ::ok)
    } }
internal fun Casca.folhaAcertar(fi: Financas) { val x = fi.quadro?.vale ?: return; val casca = this
    folha("Acertar pelo saldo", larguraPc = 420.dp) { f -> val v = vibrador(); val esc = escrita(); val campo = rememberTextFieldState(); var erro by remember { mutableStateOf("") }; val n = lerSaldo(campo.text.toString()); val d = n?.let { cent(x.saldo - it) }
        fun ok() { if (n == null) { erro = "Digite o saldo como aparece lá, por exemplo 812,40."; v(Vibra.ERRO) } else { v(Vibra.MEDIO); f.fechar(); fi.acertarSaldo(casca, esc, n) } }
        Titulo("Quanto o aplicativo do VR mostra?"); Spacer(Modifier.height(14.dp)); CampoValor(campo, "Saldo do aplicativo", dica = if (esc.oculto) "0,00" else br(maxOf(0.0, x.saldo), 2)) { ok() }; Erro(erro)
        S(if (d == null) "Pela sua lista seriam ${esc.r2(x.saldo)}." else if (abs(d) < .01) "Bate com a sua lista. Nada a acertar." else if (d > 0) "${esc.r2(d)} entram como não registrado, divididos pelos dias sem registro." else "O aplicativo tem ${esc.r2(-d)} a mais do que a lista. A diferença volta para o saldo.", Modifier.padding(top = 12.dp).heightIn(min = 42.dp)); Principal("Acertar", aoTocar = ::ok)
    } }
/** Valor, regra do dia e se a sobra passa de um mês para o outro. */
internal fun Casca.folhaAjustesDoVr(fi: Financas, diaFixo: Boolean = false) { val q = fi.quadro ?: return; val a = q.regraVr; val casca = this
    folha("Recarga do VR", larguraPc = 420.dp) { f -> val v = vibrador(); val valor = rememberTextFieldState(if (a.valor > 0) br(a.valor, if (a.valor % 1 > .001) 2 else 0) else ""); val dia = rememberTextFieldState(a.recarga.takeIf { it > 0 }?.toString().orEmpty()); var util by remember { mutableStateOf(if (diaFixo) false else a.util || !a.sabeRecarga) }; var ac by remember { mutableStateOf(a.acumula) }; var erro by remember { mutableStateOf("") }
        Titulo("Recarga do VR"); CampoComNome("Valor por mês", valor, "1.000", teclado = KeyboardType.Decimal); Nome("Quando cai"); Fichas(listOf("util" to "Último dia útil do mês", "fixo" to "Dia fixo"), if (util) "util" else "fixo") { util = it == "util" }
        if (util) S("O próximo é ${noDia(listOf(ultimoDiaUtil(q.mes), ultimoDiaUtil(somaMes(q.mes, 1))).first { it > q.dia })}. Fim de semana e feriado nacional não contam.", Modifier.padding(top = 10.dp)) else CampoComNome("Todo dia", dia, "5", Modifier.width(140.dp), KeyboardType.Number)
        LinhaChave("O que sobra acumula", ac, Modifier.padding(top = 12.dp), "passa para o mês seguinte") { ac = it }; Erro(erro)
        Principal("Guardar") { val n = lerValor(valor.text.toString()).valor; val d = dia.text.toString().trim().toIntOrNull(); erro = if (n == null) "Informe o valor da recarga." else if (!util && (d == null || d !in 1..31)) "O dia vai de 1 a 31." else ""; if (erro.isNotEmpty()) v(Vibra.ERRO) else { f.fechar(); fi.regraVr(casca, "Recarga ${if (util) "no último dia útil do mês" else "todo dia $d"}") { ajustarVr(it, q.dia, n, if (util) null else d, ac, util) } } }
        if (a.sabeRecarga) Botao("Só uma caiu em outro dia", { casca.folhaDaRecarga(fi) }, Modifier.fillMaxWidth().padding(top = 4.dp), Tom.TEXTO)
    } }
/** A data de uma recarga só; a regra continua. */
internal fun Casca.folhaDaRecarga(fi: Financas) { val q = fi.quadro ?: return; val x = q.vale ?: return; val a = q.regraVr; val casca = this
    folha("Quando caiu a recarga", larguraPc = 420.dp) { f -> val v = vibrador(); var qual by remember { mutableStateOf(if (diasEntre(x.de, q.dia) <= diasEntre(q.dia, x.ate)) "de" else "ate") }; val d0 = if (qual == "de") x.de else x.ate; var dia by remember(qual) { mutableStateOf(d0) }; val m = remember(qual) { mesDaRecarga(a, d0) }; val regra = m?.let { recargaDaRegra(a, it) } ?: d0
        Titulo("Só esta recarga", "A regra continua: ${a.texto()}."); Nome("Qual"); Fichas(listOf("de" to "A que passou, ${diaCurto(x.de)}", "ate" to "A próxima, ${diaCurto(x.ate)}"), qual) { qual = it }
        Nome("O dia certo"); Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { val pode = { d: String -> mesDaRecarga(a, d) == m && (qual == "ate" || d <= q.dia) } // a próxima pode ter caído hoje ou ontem, antes do dia da regra: é aí que ele vem corrigir
            Redondo(Icone.minus, "Um dia antes", 48.dp) { val n = somaDias(dia, -1); if (pode(n)) { v(Vibra.LEVE); dia = n } }; Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) { T(diaDaSemana(dia), estilo = LETRA_NUMERO2, linhas = 1); S("${nomeDoMes(dia)}${if (dia == regra) ", o dia da regra" else ""}") }; Redondo(Icone.plus, "Um dia depois", 48.dp) { val n = somaDias(dia, 1); if (pode(n)) { v(Vibra.LEVE); dia = n } } }
        Principal("Guardar", ligado = dia != d0) { f.fechar(); if (!fi.regraVr(casca, "Recarga ${noDia(dia)}") { corrigirRecarga(it, dia, q.dia) }) casca.aviso("Esse dia fica longe demais da recarga") }
        if (dia != regra) Botao("Voltar ao dia da regra, ${diaCurto(regra)}", { dia = regra }, Modifier.fillMaxWidth().padding(top = 4.dp), Tom.TEXTO)
    } }
