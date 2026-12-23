package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Valor com teclado numérico. Item que já existe e olho fechado: o valor só aparece se pedir. */
@Composable private fun CampoValor(texto: String, mudar: (String) -> Unit, erro: String?, esconder: Boolean, mostrar: () -> Unit, modifier: Modifier = Modifier) {
    if (esconder) return Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Column { T("Valor", estilo = Letra.miudo, cor = Cor.apagado); Valor(null) }; Botao("Mostrar valor", mostrar, icone = Icone.eye) }
    Column(modifier) {
        Campo(texto, { s -> mudar(s.filter { it.isDigit() || it in ".,-" }.take(16)) }, rotulo = "Valor (R$)", dica = "0,00", teclado = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next), estilo = Letra.titulo, erro = erro)
        // "1.234" pode ser mil ou um: diz como foi entendido antes de salvar
        if ('.' in texto) lerValor(texto).valor?.let { T(dinheiro(it), Modifier.padding(top = 4.dp), Letra.miudo, Cor.apagado) }
    }
}
@Composable private fun CampoCategoria(sugeridas: List<String>, valor: String, mudar: (String) -> Unit) {
    var todas by rememberSaveable { mutableStateOf(false) }
    val l = if (todas) CATEGORIAS else sugeridas
    Column { T("Categoria", estilo = Letra.miudo, cor = Cor.apagado); Opcoes((l + valor).filter { it.isNotEmpty() }.distinct().map { it to it } + if (todas) emptyList() else listOf("" to "Outra…"), valor.ifEmpty { "-" }) { if (it.isEmpty()) todas = true else mudar(it) } }
}

/** t null = novo. aoFechar recebe o mês em que um lançamento novo foi salvo. */
@Composable internal fun FolhaLancamento(t: JsonObject?, tx: List<JsonObject>, aoFechar: (String?) -> Unit) {
    val mv = LocalMv.current; val h = hojeAgora(); val ini = remember { t }; val doBanco = ini?.doBanco == true
    val valorIni = ini?.let { valorParaEditar(it.valor) }.orEmpty(); val dataIni = ini?.txt("date") ?: h.iso
    var valor by rememberSaveable { mutableStateOf(valorIni) }
    var tipo by rememberSaveable { mutableStateOf(ini?.txt("type") ?: "out") }
    var desc by rememberSaveable { mutableStateOf(ini?.txt("desc").orEmpty()) }
    var cat by rememberSaveable { mutableStateOf(ini?.txt("cat") ?: "Outros") }
    var catEscolhida by rememberSaveable { mutableStateOf(ini != null) }
    var dia by rememberSaveable { mutableStateOf(dataIni) }
    var tentou by rememberSaveable { mutableStateOf(false) }
    var mostrar by rememberSaveable { mutableStateOf(false) }
    val esconder = LocalOculto.current && ini != null && !mostrar
    val campos = buildMap<String, Any?> { if (tipo != ini?.txt("type")) put("type", tipo); if (desc.trim() != ini?.txt("desc")) put("desc", desc.trim()); if (cat != ini?.txt("cat")) put("cat", cat); if (dia != ini?.txt("date")) put("date", dia) }
    val mudou = if (ini == null) valor.isNotEmpty() || desc.isNotEmpty() || catEscolhida else campos.isNotEmpty() || valor != valorIni
    fun sugerir() { if (!catEscolhida) cat = categoriaDe(desc, tipo) }
    fun salvar() {
        val lido = lerValor(valor); val mexeuValor = valor != valorIni
        if (!doBanco && ((mexeuValor || ini == null) && lido.valor == null || desc.isBlank())) { tentou = true; return }
        if (ini == null) mv.criar("tx", objeto("type" to tipo, "desc" to desc.trim(), "amount" to lido.valor, "cat" to cat, "date" to dia, "id" to novoId()))
        else {
            // do banco, só a categoria é do dono; o resto é do extrato
            val c = if (doBanco) campos.filterKeys { it == "cat" } else if (mexeuValor) campos + ("amount" to lido.valor) else campos
            var sim = emptyMap<String, String>()
            mv.mudarItens("tx") { l -> salvarLancamento(l, ini.id, c).also { sim = it.parecidos }.lista }
            if (sim.isNotEmpty()) mv.avisar("Mudei também ${sim.size} ${plural(sim.size, "parecido")} para $cat. Os próximos virão assim.", "Desfazer") { mv.mudarItens("tx") { voltarParecidos(it, sim) } }
        }
        aoFechar(if (ini == null) dia.take(7) else null)
    }
    val foco = remember { FocusRequester() }
    if (ini == null) LaunchedEffect(Unit) { delay(250); runCatching { foco.requestFocus() } }
    Folha(if (ini == null) "NOVO LANÇAMENTO" else "LANÇAMENTO", { aoFechar(null) }, mudou, botoes = {
        if (ini != null) Botao(null, { apagarLancamento(mv, ini.id); aoFechar(null) }, icone = Icone.trash, descricao = "Apagar lançamento")
        Spacer(Modifier.weight(1f)); Botao("Salvar", ::salvar, tipo = Tipo.PRINCIPAL)
    }) {
        if (doBanco) {
            T(ini!!.txt("desc"), estilo = Letra.barra)
            LinhaValor(listOfNotNull(data(dia)?.let { comAno(it, h) }, ini.txt("bank").ifEmpty { null }).joinToString(" · "), ini.valor, ultima = true, sinal = if (ini.txt("cat") == TRANSF) Sinal.TRANSFERENCIA else if (tipo == "in") Sinal.ENTRA else Sinal.SAI)
        } else {
            CampoValor(valor, { valor = it }, if (tentou && valor != valorIni || tentou && ini == null) lerValor(valor).erro else null, esconder, { mostrar = true }, Modifier.focusRequester(foco))
            Opcoes(listOf("out" to "Gasto", "in" to "Receita"), tipo) { tipo = it; sugerir() }
            Campo(desc, { desc = it; sugerir() }, rotulo = "Descrição", teclado = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), erro = if (tentou && desc.isBlank()) "Informe uma descrição." else null)
        }
        CampoCategoria(remember(tx, tipo) { categoriasFrequentes(tx, tipo, h) }, cat) { cat = it; catEscolhida = true }
        if (!doBanco) CampoData("Data", data(dia), { if (it != null) dia = it.iso }, podeSemData = false, atalhos = false)
    }
}

@Composable internal fun FolhaConta(b: JsonObject?, fechar: () -> Unit) {
    val mv = LocalMv.current; val ini = remember { b }; val valorIni = ini?.let { valorParaEditar(it.valor) }.orEmpty(); val diaIni = ini?.int("day")?.toString() ?: "10"
    var nome by rememberSaveable { mutableStateOf(ini?.txt("name").orEmpty()) }
    var valor by rememberSaveable { mutableStateOf(valorIni) }
    var dia by rememberSaveable { mutableStateOf(diaIni) }
    var cat by rememberSaveable { mutableStateOf(ini?.txt("cat") ?: "Contas") }
    var tentou by rememberSaveable { mutableStateOf(false) }
    var mostrar by rememberSaveable { mutableStateOf(false) }
    val nDia = dia.toIntOrNull()?.takeIf { it in 1..31 }
    val mudou = nome != ini?.txt("name").orEmpty() || valor != valorIni || dia != diaIni || cat != (ini?.txt("cat") ?: "Contas")
    fun salvar() {
        val lido = lerValor(valor, false); val mexeuValor = valor != valorIni || ini == null
        if (nome.isBlank() || nDia == null || mexeuValor && lido.valor == null) { tentou = true; return }
        if (ini == null) mv.criar("bills", objeto("name" to nome.trim(), "amount" to lido.valor, "day" to nDia, "cat" to cat, "paid" to JsonObject(emptyMap()), "id" to novoId()))
        else mv.editar("bills", ini.id) { x ->
            var r = x.com("ex" to null)
            if (nome.trim() != ini.txt("name")) r = r.com("name" to nome.trim()); if (mexeuValor) r = r.com("amount" to lido.valor); if (dia != diaIni) r = r.com("day" to nDia); if (cat != ini.txt("cat")) r = r.com("cat" to cat)
            r
        }
        fechar()
    }
    Folha(if (ini == null) "NOVA CONTA FIXA" else "CONTA FIXA", fechar, mudou, botoes = {
        if (ini != null) Botao(null, { apagarConta(mv, ini.id); fechar() }, icone = Icone.trash, descricao = "Apagar conta fixa")
        Spacer(Modifier.weight(1f)); Botao("Salvar", ::salvar, tipo = Tipo.PRINCIPAL)
    }) {
        Campo(nome, { nome = it }, rotulo = "Nome da conta", teclado = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), erro = if (tentou && nome.isBlank()) "Informe um nome." else null)
        CampoValor(valor, { valor = it }, if (tentou && (valor != valorIni || ini == null)) lerValor(valor, false).erro else null, LocalOculto.current && ini != null && !mostrar, { mostrar = true })
        Campo(dia, { s -> dia = s.filter { it in '0'..'9' }.take(2) }, rotulo = "Vence todo dia", teclado = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), erro = if (tentou && nDia == null) "Informe um dia entre 1 e 31." else null)
        CampoCategoria(listOf("Contas", "Moradia", "Assinaturas", "Educação"), cat) { cat = it }
    }
}

/* ---------- importar extrato ---------- */
private const val MAIOR_ARQUIVO = 15 * 1024 * 1024
private class Lido(val texto: String?, val erro: String?)
private fun lerArquivo(c: Context, u: Uri): Lido = try {
    c.contentResolver.openInputStream(u)?.use { e ->
        val s = java.io.ByteArrayOutputStream(); val b = ByteArray(64 * 1024)
        while (true) { val n = e.read(b); if (n < 0) break; s.write(b, 0, n); if (s.size() > MAIOR_ARQUIVO) return Lido(null, "Este arquivo é grande demais para um extrato.") }
        Lido(textoDoArquivo(s.toByteArray()), null)
    } ?: Lido(null, "Não consegui abrir este arquivo.")
} catch (e: java.io.IOException) { Lido(null, "Não consegui ler este arquivo.") } catch (e: SecurityException) { Lido(null, "O Android não deixou ler este arquivo.") }

/** Escolhe o arquivo, mostra o que vai entrar e só então grava. aoFechar recebe o mês do primeiro importado. */
@Composable internal fun FolhaImportar(tx: List<JsonObject>, aoFechar: (String?) -> Unit) {
    val mv = LocalMv.current; val c = LocalContext.current; val h = hojeAgora()
    var uri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var cartao by rememberSaveable { mutableStateOf(false) }
    var lido by remember { mutableStateOf<Lido?>(null) }
    var extrato by remember { mutableStateOf<Extrato?>(null) }
    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) { lido = null; extrato = null; uri = it } }
    LaunchedEffect(uri) { uri?.let { u -> lido = withContext(Dispatchers.IO) { lerArquivo(c, u) } } }
    LaunchedEffect(lido, cartao, tx) { extrato = lido?.texto?.let { t -> withContext(Dispatchers.Default) { lerExtrato(t, cartao, tx) } } }
    val novas = extrato?.novas.orEmpty()
    fun importar() {
        val ids = novas.map { novoId() }; var antes = emptySet<String>()
        mv.mudarItens("tx") { l -> antes = l.map { it.id }.toSet(); importarExtrato(l, novas, ids) }
        val feitos = mv.sincronia.docs.value["tx"].objetos("items").map { it.id }.filter { it !in antes }.toSet()
        if (feitos.isNotEmpty()) mv.avisar("${feitos.size} ${plural(feitos.size, "lançamento importado", "lançamentos importados")}", "Desfazer") { mv.mudarItens("tx") { l -> l.filter { it.id !in feitos } } }
        aoFechar(novas.first().data.take(7))
    }
    Folha("IMPORTAR EXTRATO", { aoFechar(null) }, botoes = {
        Botao(if (uri == null) "Escolher arquivo" else "Trocar", { escolher.launch(arrayOf("*/*")) }, icone = Icone.import, tipo = if (uri == null) Tipo.PRINCIPAL else Tipo.NORMAL)
        Spacer(Modifier.weight(1f)); if (novas.isNotEmpty()) Botao("Importar ${novas.size}", ::importar, tipo = Tipo.PRINCIPAL)
    }) {
        if (uri == null) T("Extrato em OFX ou CSV, exportado do site ou do app do banco.")
        Interruptor("É fatura de cartão", cartao, { cartao = it }, detalhe = "Valores positivos são gastos")
        val x = extrato
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp)) {
            if (uri != null && lido == null) T("Lendo o arquivo…", cor = Cor.apagado)
            lido?.erro?.let { AvisosBanco(listOf(it)) }
            if (x != null) {
                if (!x.colunas) AvisosBanco(listOf("Não reconheci as colunas. O CSV precisa ter colunas de data e valor."))
                else if (x.linhas.isEmpty()) T("Nenhum lançamento encontrado nesse arquivo.")
                else if (novas.isEmpty()) T("Tudo neste arquivo já foi importado.")
                else if (x.linhas.size > novas.size) T("${x.linhas.size - novas.size} já ${plural(x.linhas.size - novas.size, "importado fica", "importados ficam")} de fora.", cor = Cor.apagado)
                if (x.estranhas > 0) AvisosBanco(listOf("${x.estranhas} ${plural(x.estranhas, "linha tem data", "linhas têm datas")} que não existe no calendário e fica de fora."))
            }
        }
        if (novas.isNotEmpty()) Column {
            LinhaValor("Entradas", novas.filter { it.tipo == "in" }.sumOf { it.valor }); LinhaValor("Saídas", novas.filter { it.tipo == "out" }.sumOf { it.valor })
            Secao("Vai entrar")
            val l = novas.take(30)
            l.forEachIndexed { i, r -> LinhaValor(r.desc, r.valor, i == l.lastIndex, "${data(r.data)?.let { comAno(it, h) }} · ${r.cat}", if (r.tipo == "in") Sinal.ENTRA else Sinal.SAI) }
            if (novas.size > l.size) T("e mais ${novas.size - l.size}", Modifier.padding(top = 8.dp), cor = Cor.apagado)
        }
    }
}
