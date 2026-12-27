package app.minhavida.novo.financas

import app.minhavida.dados.ErroServidor
import app.minhavida.dados.Mv
import app.minhavida.novo.base.Casca
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/* Tudo o que a área grava, sempre com volta. Cada mudança lê a lista do momento da gravação, não a que a tela tinha: outro aparelho pode ter mexido. */

private fun Mv.lista(mod: String) = sincronia.docs.value[mod].objetos("items")
private fun Financas.ajusta(vararg c: Pair<String, Any?>) = mv.mudarItens("ajustes") { ajustar(it, "financas", *c) }
internal fun Financas.gravarTeto(v: Double) { teto = v; ajusta("teto" to v) }
internal fun Financas.gravarMeta(v: Double) { meta = v; ajusta("meta" to v) }
internal fun Financas.gravarPrazo(v: Int) { anos = v; ajusta("prazo" to v) }
internal fun Financas.gravarRenda(v: Double?) = ajusta("renda" to v)
/** LIVRE guarda o valor; as outras cenas são contas e guardam só que não há valor escolhido. */
internal fun Financas.escolherCena(c: Cena, livre: Double = aporte) { if (c == Cena.LIVRE) guardarPorMes(livre); cena = c; val quer = if (c == Cena.LIVRE) livre else null; if (ajustesFinancas(mv.lista("ajustes")).aporte != quer) ajusta("aporte" to quer) } // contra o que está gravado: a conta nova pode ainda estar a caminho
internal fun Financas.guardarPlano(p: Map<String, Double>?) { plano = p; cena = if (p != null) Cena.PLANO else Cena.HOJE; ajusta("plano" to p?.mapValues { cent(it.value) }, "aporte" to null) }

/** Diz o efeito no custo de vida, se houve: "Custo de vida foi de 3.834 para 3.744". */
private fun Financas.dizer(c: Casca, antes: Double, e: Escrita, senao: String, volta: () -> Unit) { mv.escopo.launch { val d = emDia().custo.total; c.aviso(if (Math.abs(d - antes) >= .5) "Custo de vida foi de ${e.r(antes)} para ${e.r(d)}" else senao, desfazer = volta) } }
private val Financas.custoAgora get() = quadro?.custo?.total ?: 0.0

/* ---------- lançamentos ---------- */
internal fun Financas.anotar(c: Casca, e: Escrita, item: JsonObject) { val id = item.id; mv.mudarItens("tx") { listOf(item) + it }
    c.aviso("${item.txt("desc")}, ${e.r2(item.valor)}, ${if (item.txt("type") == "in") "anotada" else "anotado"}", desfazer = { mv.mudarItens("tx") { l -> l.filter { it.id != id } } }) }
/** O que ele escreveu à mão muda por inteiro; o que veio do banco muda só como conta. */
internal fun Financas.editarAnotado(c: Casca, e: Escrita, id: String, campos: Map<String, Any?>) { val antes = mv.lista("tx").find { it.id == id } ?: return; val a = custoAgora
    mv.editar("tx", id) { it.com(*campos.map { x -> x.key to x.value }.toTypedArray(), "ex" to null) }; dizer(c, a, e, "Guardado") { mv.editar("tx", id) { antes } } }
/** Categoria e natureza de um lançamento. todos = vale também para os de mesma descrição; senão, só para este. */
internal fun Financas.corrigir(c: Casca, e: Escrita, id: String, cat: String, nat: Natureza?, todos: Boolean) {
    val x = mv.lista("tx").find { it.id == id } ?: return; val a = custoAgora; val k = chaveDescricao(x.txt("desc")); val antes = HashMap<String, JsonObject>()
    mv.mudarItens("tx") { l -> l.map { y -> val eu = y.id == id; val igual = todos && k.isNotEmpty() && y.txt("type") == x.txt("type") && chaveDescricao(y.txt("desc")) == k
        if (!eu && !(igual && y.txt("cat") != cat)) y else { antes[y.id] = y; var n = if (y.txt("cat") == cat) y else y.com("cat" to cat, "man" to if (y.sim("imp")) 1 else y["man"]); if (eu && nat != null) n = ensinarNatureza(n, nat, todos, System.currentTimeMillis()); n } } }
    dizer(c, a, e, if (antes.size > 1) "${antes.size} lançamentos mudados" else "Guardado") { voltarLugar(antes.values.toList()) }
}
/** Os que estavam sem lugar, de uma vez. */
internal fun Financas.darLugar(ids: List<String>, nat: Natureza, cat: String?) { val t = System.currentTimeMillis(); mv.mudarItens("tx") { l -> l.map { x -> if (x.id !in ids) x else ensinarNatureza(if (cat == null) x else x.com("cat" to cat, "man" to if (x.sim("imp")) 1 else null), nat, true, t) } } }
internal fun Financas.voltarLugar(antes: List<JsonObject>) { val m = antes.associateBy { it.id }; mv.mudarItens("tx") { l -> l.map { x -> m[x.id]?.let { a -> voltarNatureza(x, a).com("cat" to a["cat"], "man" to a["man"]) } ?: x } } }
/** O que veio do banco entra antes na lista de pulados, senão voltaria na próxima busca. */
internal fun Financas.apagarLancamento(c: Casca, id: String) {
    val imp = mv.lista("tx").find { it.id == id }?.txt("imp").orEmpty(); val banco = imp.startsWith("p:"); if (banco) mv.mudarDoc("bank") { pularNoBanco(it, listOf(imp), true) }
    var antes: JsonObject? = null; var onde = 0; mv.mudarItens("tx") { l -> onde = l.indexOfFirst { it.id == id }; antes = l.getOrNull(onde); l.filter { it.id != id } }; val item = antes ?: return
    c.aviso("Lançamento apagado", desfazer = { mv.mudarItens("tx") { l -> if (l.any { it.id == id }) l else l.toMutableList().apply { add(onde.coerceIn(0, size), item) } }; if (banco) mv.mudarDoc("bank") { pularNoBanco(it, listOf(imp), false) } })
}
internal fun Financas.importar(c: Casca, novas: List<LinhaExtrato>) { val ids = novas.map { novoId() }; var antes = emptySet<String>(); mv.mudarItens("tx") { l -> antes = l.map { it.id }.toSet(); importarExtrato(l, novas, ids) }
    val feitos = mv.lista("tx").map { it.id }.filter { it !in antes }.toSet(); if (feitos.isNotEmpty()) c.aviso("${feitos.size} ${plural(feitos.size, "lançamento importado", "lançamentos importados")}", desfazer = { mv.mudarItens("tx") { l -> l.filter { it.id !in feitos } } }) }

/* ---------- contas: as mensais moram em bills; anual, parcelada e cancelada, em fixos ---------- */
private fun Financas.porConta(conta: JsonObject) { val r = gravarConta(mv.lista("bills"), mv.lista("fixos"), conta)
    if (r.bills != mv.lista("bills")) mv.mudarItens("bills") { gravarConta(it, emptyList(), conta).bills }; if (r.fixos != mv.lista("fixos")) mv.mudarItens("fixos") { gravarConta(emptyList(), it, conta).fixos } }
private fun Financas.tirarConta(id: String) { if (mv.lista("bills").any { it.id == id }) mv.mudarItens("bills") { l -> l.filter { it.id != id } }; if (mv.lista("fixos").any { it.id == id }) mv.mudarItens("fixos") { l -> l.filter { it.id != id } } }
private fun Financas.contaAgora(id: String) = contasFixas(mv.lista("bills"), mv.lista("fixos")).find { it.id == id }
internal fun Financas.guardarConta(c: Casca, e: Escrita, conta: JsonObject) { val antes = contaAgora(conta.id); val a = custoAgora; porConta(conta); dizer(c, a, e, "Guardado") { if (antes == null) tirarConta(conta.id) else porConta(antes) } }
internal fun Financas.cancelar(c: Casca, e: Escrita, id: String) { val x = contaAgora(id) ?: return; val hoje = mv.hoje.value.iso; porConta(cancelarConta(x, hoje)); c.aviso("${x.txt("name")} saiu da conta: menos ${e.r(fixoDe(x).porMes)} por mês", desfazer = { porConta(x) }) }
internal fun Financas.reativar(c: Casca, e: Escrita, id: String) { val x = contaAgora(id) ?: return; porConta(reativarConta(x)); c.aviso("${x.txt("name")} voltou: mais ${e.r(fixoDe(x).porMes)} por mês", desfazer = { porConta(x) }) }
/** Leva junto os lançamentos que ela criou; Desfazer devolve tudo. */
internal fun Financas.apagarConta(c: Casca, id: String) { val x = contaAgora(id) ?: return; var dela = emptyList<JsonObject>(); tirarConta(id); if (mv.lista("tx").any { daConta(it, id) }) mv.mudarItens("tx") { l -> dela = l.filter { daConta(it, id) }; l.filter { !daConta(it, id) } }
    c.aviso(if (dela.isEmpty()) "Conta apagada" else "Conta apagada, com os pagamentos dela", desfazer = { porConta(x); if (dela.isNotEmpty()) mv.mudarItens("tx") { l -> val tem = l.map { it.id }.toSet(); l + dela.filter { it.id !in tem } } }) }
/** Pagar cria o lançamento da conta; desmarcar tira. Marcar duas vezes não cria dois. */
internal fun Financas.pagar(c: Casca, id: String, m: String, paga: Boolean) {
    val x = contaAgora(id)?.takeIf { contaPaga(it, m) != paga } ?: return; val mod = if (mv.lista("fixos").any { it.id == id }) "fixos" else "bills"
    mv.mudarItens(mod) { marcarConta(it, id, m, paga) }; mv.mudarItens("tx") { lancarConta(it, x, m, paga, mv.hoje.value, novoId()) }
    if (paga) c.aviso("${x.txt("name")}, paga", desfazer = { pagar(c, id, m, false) })
}
internal fun Financas.confirmarRepetido(c: Casca, e: Escrita, s: Sugestao) = guardarConta(c, e, contaDaSugestao(s, novoId(), System.currentTimeMillis(), nome = nomeBonito(s.nome)))
internal fun Financas.dispensarRepetido(c: Casca, s: Sugestao) { mv.mudarItens("ajustes") { dispensar(it, s.chave, true, System.currentTimeMillis()) }; c.aviso("Não pergunto mais por ${nomeBonito(s.nome)}", desfazer = { mv.mudarItens("ajustes") { dispensar(it, s.chave, false) } }) }

/* ---------- VR ---------- */
internal fun Financas.registrarVr(c: Casca, e: Escrita, valor: Double, dia: String, desc: String) {
    val q = quadro; val item = registroVr(novoId(), valor, dia, desc); val dup = q?.let { jaNoBanco(it.mesa.gastos, item.num("valor")!!, dia, item.txt("desc")) }; val tira = { mv.mudarItens("vr") { l -> l.filter { it.id != item.id } } }; mv.criar("vr", item)
    if (dup != null) { c.aviso("O banco já trouxe ${dup.desc}, ${e.r2(dup.valor)}, no mesmo dia", "Tirar do VR", 7000, acao = tira); return }
    mv.escopo.launch { val v = emDia().vale; c.aviso("${item.txt("desc")}, ${e.r2(item.num("valor")!!)}" + if (v == null || v.pedirSaldo) " no VR" else if (v.saldo >= 0) ". Restam ${e.r(v.saldo)}" else ". Passou ${e.r(-v.saldo)} do VR", desfazer = tira) }
}
internal fun Financas.mudarVr(c: Casca, id: String, valor: Double, dia: String, desc: String) { val antes = mv.lista("vr").find { it.id == id } ?: return; mv.editar("vr", id) { it.com("valor" to cent(valor), "dia" to dia, "desc" to desc) }; c.aviso("Gasto mudado", desfazer = { mv.editar("vr", id) { antes } }) }
internal fun Financas.apagarVr(c: Casca, id: String) { var antes: JsonObject? = null; var onde = 0; mv.mudarItens("vr") { l -> onde = l.indexOfFirst { it.id == id }; antes = l.getOrNull(onde); l.filter { it.id != id } }; val x = antes ?: return; c.aviso("Gasto apagado", desfazer = { mv.mudarItens("vr") { l -> if (l.any { it.id == id }) l else l.toMutableList().apply { add(onde.coerceIn(0, size), x) } } }) }
/** O saldo do aplicativo manda: a diferença entra na lista. */
internal fun Financas.acertarSaldo(c: Casca, e: Escrita, saldo: Double) { val v = quadro?.vale ?: return; val id = novoId(); val h = mv.hoje.value.iso; val antes = mv.lista("vr").find { it.id == "ajustes" }; val bate = acertoVr(id, v, saldo, h) == null
    mv.mudarItens("vr") { acertarVr(it, id, v, saldo, h) }; c.aviso(if (bate && !v.pedirSaldo) "O saldo já batia" else "Saldo certo: restam ${e.r(saldo)}", desfazer = if (bate && !v.pedirSaldo) null else ({ mv.mudarItens("vr") { l -> l.filter { it.id != id }.map { if (it.id == "ajustes" && antes != null) it.com("saldoEm" to antes["saldoEm"]) else it } } })) }
/** f devolve a lista nova, ou null se não deu. */
internal fun Financas.regraVr(c: Casca, texto: String, f: (List<JsonObject>) -> List<JsonObject>?): Boolean { val antes = mv.lista("vr"); val n = f(antes) ?: return false; val velho = antes.find { it.id == "ajustes" }; val novo = n.find { it.id == "ajustes" } ?: return false
    mv.mudarItens("vr") { l -> if (l.any { it.id == "ajustes" }) l.map { if (it.id == "ajustes") novo else it } else l + novo }; if (texto.isNotEmpty()) c.aviso(texto, desfazer = { mv.mudarItens("vr") { l -> if (velho == null) l.filter { it.id != "ajustes" } else l.map { if (it.id == "ajustes") velho else it } } }); return true }

/* ---------- banco ---------- */
/** O pedido de busca continua mesmo se a tela fechar. */
internal object PedidoAoBanco {
    class Estado(val rodando: Boolean = false, val falha: String? = null)
    val estado = MutableStateFlow(Estado())
    fun pedir(mv: Mv, c: Casca) { if (estado.value.rodando) return; estado.value = Estado(true)
        mv.escopo.launch { var falha: String? = null
            try { val r = mv.http.api("POST", "/api/bank/sync"); withContext(Dispatchers.IO) { mv.rodarSincronia() }; val novos = r["added"].lista().orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }.toSet()
                if (r.sim("busy")) c.aviso("O servidor já está buscando. Já já aparece.") else if (novos.isEmpty()) c.aviso(if (r.sim("skipped")) "Banco em dia: buscado agora há pouco" else "Banco em dia: nada novo")
                else c.aviso("${novos.size} ${plural(novos.size, "lançamento novo", "lançamentos novos")} do banco", desfazer = { mv.mudarDoc("bank") { pularNoBanco(it, novos.toList(), true) }; mv.mudarItens("tx") { l -> l.filter { it.txt("imp") !in novos } } })
            } catch (x: CancellationException) { throw x } catch (_: SemRede) { falha = "Sem conexão agora. Tente de novo quando voltar." } catch (_: SemSessao) { mv.sincronizarLogo(0) } catch (x: ErroServidor) { falha = x.message?.take(180) ?: "Não consegui falar com o banco agora."; mv.sincronizarLogo(0) }
            finally { estado.value = Estado(false, falha) } } }
}
