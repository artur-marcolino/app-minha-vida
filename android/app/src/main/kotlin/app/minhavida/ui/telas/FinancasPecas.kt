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
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import app.minhavida.dados.ErroServidor
import app.minhavida.dados.Mv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive

/* ---------- valores ocultos ---------- */
/** Olho fechado: nenhum valor na tela nem para o leitor de tela. */
internal val LocalOculto = compositionLocalOf { false }

@Composable internal fun lerOculto(): Boolean {
    val p = LocalMv.current.prefs
    var v by remember { mutableStateOf(p.getBoolean("ocultar", false)) }
    DisposableEffect(p) {
        val o = SharedPreferences.OnSharedPreferenceChangeListener { s, k -> if (k == null || k == "ocultar") v = s.getBoolean("ocultar", false) }
        p.registerOnSharedPreferenceChangeListener(o); onDispose { p.unregisterOnSharedPreferenceChangeListener(o) }
    }
    return v
}

@Composable internal fun Olho() {
    val mv = LocalMv.current; val nav = LocalNav.current; val oculto = LocalOculto.current; val cor = LocalCor.current; val fundo = Cor.azul
    Box {
        BotaoIcone(Icone.eye, if (oculto) "Mostrar valores" else "Ocultar valores", {
            mv.prefs.edit().putBoolean("ocultar", !oculto).apply()
            // A fala da Rami no pé da tela lê a preferência sem acompanhar as mudanças: mexer na pilha (que volta igual) faz ela reler
            // já, senão o saldo continuaria à mostra.
            nav.pilha.add(nav.atual); nav.pilha.removeAt(nav.pilha.lastIndex)
        }, tamanho = 20.dp)
        if (oculto) Canvas(Modifier.size(48.dp)) {
            val a = androidx.compose.ui.geometry.Offset(size.width * .32f, size.height * .68f); val b = androidx.compose.ui.geometry.Offset(size.width * .68f, size.height * .32f)
            drawLine(fundo, a, b, 6.dp.toPx()); drawLine(cor, a, b, 2.dp.toPx())
        }
    }
}

internal enum class Sinal(val texto: String, val fala: String) { NENHUM("", ""), ENTRA("+ ", "entrada de "), SAI("− ", "saída de "), TRANSFERENCIA("↔ ", "transferência de "), GANHO("+ ", "ganho de "), PERDA("− ", "perda de ") }
/** Um valor em reais, sempre inteiro (quebra a linha em vez de cortar). null = o banco não informou. */
@Composable internal fun Valor(v: Double?, modifier: Modifier = Modifier, estilo: TextStyle = Letra.corpo, cor: Color = LocalCor.current, sinal: Sinal = Sinal.NENHUM, alinhar: TextAlign? = null) {
    if (LocalOculto.current) return T("R$ •••••", modifier.clearAndSetSemantics { contentDescription = "valor oculto" }, estilo, Cor.apagado, alinhar = alinhar)
    val s = v?.let(::dinheiro) ?: "—"
    T(if (v == null) s else sinal.texto + s, if (sinal == Sinal.NENHUM || v == null) modifier else modifier.semantics { contentDescription = sinal.fala + s }, estilo, cor, alinhar = alinhar)
}

/* ---------- molduras ---------- */
/** Janela com um ícone pequeno na barra: cada seção de Finanças tem o seu (preferência do dono só para esta área). */
@Composable internal fun JanelaFin(titulo: String, icone: Icone, conteudo: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().padding(end = 5.dp, bottom = 5.dp).sombraDura().background(Cor.janela).relevo().padding(2.dp)) {
        Row(Modifier.fillMaxWidth().background(Cor.azul).heightIn(min = 34.dp).padding(horizontal = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Pixel(icone, 16.dp, Color.White); T(titulo, Modifier.weight(1f).semantics { heading() }, Letra.barra, Color.White, 1)
        }
        CompositionLocalProvider(LocalCor provides Cor.texto) { Column(Modifier.fillMaxWidth().padding(14.dp), Arrangement.spacedBy(10.dp), content = conteudo) }
    }

@Composable internal fun AbasFinancas(carteira: Boolean) {
    val nav = LocalNav.current
    Opcoes(listOf(false to "Mês", true to "Investimentos"), carteira) { v ->
        if (v == carteira) return@Opcoes
        if (v) nav.ir(Area.FINANCAS, "inv")
        else if (nav.pilha.getOrNull(nav.pilha.size - 2)?.let { it.area == Area.FINANCAS && !it.arg.startsWith("inv") } == true) nav.voltar() else nav.trocar(Area.FINANCAS, "")
    }
}
@Composable internal fun AvisosBanco(l: List<String>) = Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp)) { for (a in l) T(a, Modifier.fillMaxWidth().background(Cor.ambar).relevo(escuro = Color.Black).padding(horizontal = 12.dp, vertical = 10.dp), cor = Cor.fundo) }

/** Rótulo à esquerda e valor à direita. */
@Composable internal fun LinhaValor(rotulo: String, v: Double?, ultima: Boolean = false, detalhe: String? = null, sinal: Sinal = Sinal.NENHUM, onClick: (() -> Unit)? = null) = Linha(Modifier.semantics(mergeDescendants = true) {}, onClick = onClick, ultima = ultima) {
    Column(Modifier.weight(1f).padding(vertical = 8.dp)) { T(rotulo, linhas = 4); if (detalhe != null) T(detalhe, estilo = Letra.miudo, cor = Cor.apagado) }
    Valor(v, sinal = sinal)
}

/* ---------- gravações ---------- */
/** Pagar cria o lançamento da conta; desmarcar tira. Marcar duas vezes não cria dois. */
internal fun pagarConta(mv: Mv, id: String, m: String, paga: Boolean) {
    var conta: JsonObject? = null
    mv.mudarItens("bills") { l -> conta = l.find { it.id == id }?.takeIf { contaPaga(it, m) != paga }; if (conta == null) l else marcarConta(l, id, m, paga) }
    val b = conta ?: return
    mv.mudarItens("tx") { lancarConta(it, b, m, paga, mv.hoje.value, novoId()) }
    if (paga) mv.avisar("${b.txt("name")}: paga", "Desfazer") { pagarConta(mv, id, m, false) }
}
/** Apaga com Desfazer. O que veio do banco entra antes na lista de pulados, senão voltaria na próxima busca. */
internal fun apagarLancamento(mv: Mv, id: String) {
    val imp = mv.sincronia.docs.value["tx"].objetos("items").find { it.id == id }?.txt("imp").orEmpty()
    val banco = imp.startsWith("p:")
    if (banco) mv.mudarDoc("bank") { pularNoBanco(it, listOf(imp), true) }
    var antes: JsonObject? = null; var onde = 0
    mv.mudarItens("tx") { l -> onde = l.indexOfFirst { it.id == id }; antes = l.getOrNull(onde); l.filter { it.id != id } }
    val item = antes ?: return
    mv.avisar("Lançamento apagado", "Desfazer") {
        mv.mudarItens("tx") { l -> if (l.any { it.id == id }) l else l.toMutableList().apply { add(onde.coerceIn(0, size), item) } }
        if (banco) mv.mudarDoc("bank") { pularNoBanco(it, listOf(imp), false) }
    }
}
/** A conta leva junto os lançamentos que ela criou, como no app web; Desfazer devolve tudo. */
internal fun apagarConta(mv: Mv, id: String) {
    var antes: JsonObject? = null; var onde = 0; var dela = emptyList<JsonObject>()
    mv.mudarItens("bills") { l -> onde = l.indexOfFirst { it.id == id }; antes = l.getOrNull(onde); l.filter { it.id != id } }
    val conta = antes ?: return
    mv.mudarItens("tx") { l -> dela = l.filter { daConta(it, id) }; if (dela.isEmpty()) l else l.filter { !daConta(it, id) } }
    mv.avisar(if (dela.isEmpty()) "Conta fixa apagada" else "Conta fixa apagada, com os pagamentos dela", "Desfazer") {
        mv.mudarItens("bills") { l -> if (l.any { it.id == id }) l else l.toMutableList().apply { add(onde.coerceIn(0, size), conta) } }
        if (dela.isNotEmpty()) mv.mudarItens("tx") { l -> val tem = l.map { it.id }.toSet(); l + dela.filter { it.id !in tem } }
    }
}

/* ---------- banco ---------- */
/** O pedido de busca no banco continua mesmo se a tela fechar. */
internal object PedidoBanco {
    class Estado(val rodando: Boolean = false, val falha: String? = null)
    val estado = MutableStateFlow(Estado())
    fun pedir(mv: Mv) {
        if (estado.value.rodando) return
        estado.value = Estado(true)
        mv.escopo.launch {
            var falha: String? = null
            try {
                val r = mv.http.api("POST", "/api/bank/sync")
                // espera chegar aqui antes de oferecer Desfazer
                withContext(Dispatchers.IO) { mv.rodarSincronia() }
                val novos = r["added"].lista().orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }.toSet()
                if (r.sim("busy")) mv.avisar("O servidor já está buscando seu banco. Já já aparece.")
                else if (novos.isEmpty()) mv.avisar(if (r.sim("skipped")) "Banco em dia: buscado agora há pouco" else "Banco em dia: nada novo")
                else mv.avisar("${novos.size} ${plural(novos.size, "lançamento novo", "lançamentos novos")} do banco", "Desfazer") {
                    mv.mudarDoc("bank") { pularNoBanco(it, novos.toList(), true) }; mv.mudarItens("tx") { l -> l.filter { it.txt("imp") !in novos } }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: SemRede) { falha = "Sem internet agora. Tente de novo quando voltar." }
            catch (e: SemSessao) { mv.sincronizarLogo(0) }
            catch (e: ErroServidor) { falha = e.message?.take(180) ?: "Não consegui falar com o banco agora."; mv.sincronizarLogo(0) }
            finally { estado.value = Estado(false, falha) }
        }
    }
}

@Composable internal fun JanelaBanco(banco: JsonObject?, temBanco: Boolean, h: LocalDate, faturas: () -> Unit) = JanelaFin("BANCO.DAT", Icone.disk) {
    val mv = LocalMv.current; val nav = LocalNav.current; val pedido by PedidoBanco.estado.collectAsState(); minutoAgora()
    val contas = banco.objetos("items"); val inv = banco.objetos("inv"); val p = remember(banco) { patrimonio(banco) }; val em = bancoAtualizadoEm(banco)
    if (contas.isNotEmpty() || inv.isNotEmpty()) {
        Column(Modifier.semantics(mergeDescendants = true) {}) { T("Patrimônio", estilo = Letra.miudo, cor = Cor.apagado); Valor(p.total, estilo = Letra.numero) }
        Column {
            for (a in contas.filter { it.txt("tipo") != "cartao" }) LinhaValor(nomeConta(a), a.num("saldo"))
            for (a in contas.filter { it.txt("tipo") == "cartao" }) LinhaValor("Fatura · ${nomeConta(a)}", a.num("saldo"), sinal = if ((a.num("saldo") ?: 0.0) > 0) Sinal.SAI else Sinal.NENHUM, detalhe = proximoVencimento(a.txt("vencimento"), h)?.let { "vence ${relativa(it, h)}" }, onClick = faturas)
            if (inv.isNotEmpty()) LinhaValor("Investimentos", p.investido) { nav.ir(Area.FINANCAS, "inv") }
        }
    }
    if (temBanco || em > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (temBanco) Botao(if (pedido.rodando) "Buscando" else "Sincronizar", { PedidoBanco.pedir(mv) }, tipo = Tipo.PRINCIPAL, icone = Icone.sync, ligado = !pedido.rodando)
        if (em > 0) T("Atualizado ${haQuanto(em, System.currentTimeMillis())}", Modifier.weight(1f), Letra.miudo, Cor.apagado)
    }
}
internal fun nomeConta(a: JsonObject) = a.txt("nome") + a.txt("final").let { if (it.isEmpty()) "" else " · $it" }

@Composable internal fun FolhaFaturas(banco: JsonObject?, h: LocalDate, fechar: () -> Unit) = Folha("FATURAS.DAT", fechar) {
    val cartoes = banco.objetos("items").filter { it.txt("tipo") == "cartao" }; val todas = banco.objetos("bills")
    if (cartoes.isEmpty()) T("Nenhum cartão conectado.", cor = Cor.apagado)
    for (c in cartoes) Column {
        Secao(nomeConta(c))
        val quando = listOfNotNull(proximoVencimento(c.txt("fechamento"), h)?.let { "fecha ${relativa(it, h)}" }, proximoVencimento(c.txt("vencimento"), h)?.let { "vence ${relativa(it, h)}" }).joinToString(" · ")
        if (c.num("saldo") != null) LinhaValor("Fatura aberta", c.num("saldo"), detalhe = quando.ifEmpty { null })
        if (c.num("disponivel") != null) LinhaValor("Limite disponível", c.num("disponivel"))
        for (f in todas.filter { it.txt("contaId") == c.id }.take(12)) {
            val v = data(f.txt("venc")) ?: continue; val paga = faturaPaga(f); val min = f.num("minimo")?.takeIf { it > 0 && !paga && !LocalOculto.current }
            LinhaValor(MESES[v.monthValue - 1].replaceFirstChar { it.uppercase() } + if (v.year != h.year) " ${v.year}" else "", f.num("total"),
                detalhe = listOfNotNull((if (v >= h) "vence " else "venceu ") + relativa(v, h), min?.let { "mínimo ${dinheiro(it)}" }, if (paga) "paga" else null).joinToString(" · "))
        }
    }
}
