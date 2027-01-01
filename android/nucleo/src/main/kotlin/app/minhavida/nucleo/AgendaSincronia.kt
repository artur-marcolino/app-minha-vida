package app.minhavida.nucleo

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * A Agenda do Google no aparelho: a última resposta guardada (abre sem internet) e a fila do que ele mudou, que aparece na hora e sai quando a
 * rede deixa. O servidor é src/agenda.js. Nada aqui conhece tela nem relógio: agora vem de fora.
 */
/** avisos = o padrão da agenda, em minutos. cor = a do Google (use tomMaisProximo). */
data class AgendaInfo(val id: String, val nome: String, val conta: String = "", val cor: String = "", val principal: Boolean = false, val escreve: Boolean = true, val avisos: List<Int> = emptyList(), val feriados: Boolean = false)
val SO_NO_APP = AgendaInfo(AGENDA_APP, "Só no app", "fica fora do Google")
enum class ConexaoAgenda { CARREGANDO, OK, CONECTAR, FALHOU }
/** O Google disse não: a mudança já voltou na tela. tentar = AgendaSincronia.tentarDeNovo(recusa). */
class Recusa(val op: JsonObject, val motivo: String)
/**
 * compromissos: já com a fila por cima, na forma de Compromissos.kt. naFila: mudanças que ainda não chegaram ao Google.
 * faltaPermissao: a conta só mostra a agenda principal até ele entrar de novo e marcar a permissão nova.
 */
class SituacaoAgenda(val conexao: ConexaoAgenda, val agendas: List<AgendaInfo>, val faltaPermissao: Boolean, val compromissos: List<JsonObject>, val de: String, val ate: String, val naFila: Int, val recusa: Recusa?)

private const val SEGURA = 8000L // tempo do "Desfazer": o que não tem volta no Google espera por ele
private const val VALE = 240_000L
private const val CACHE = "agenda-google"; private const val FILA = "agenda-fila"

class AgendaSincronia(private val rede: Rede, private val armazem: Armazem, private val hoje: () -> String, private val agora: () -> Long = System::currentTimeMillis) {
    private val trava = Mutex(); private val ler = { k: String -> runCatching { armazem.ler(k)?.let { lerJson(it).obj() } }.getOrNull() }
    private var cache = ler(CACHE) ?: JsonObject(emptyMap()); /** A fila está no disco e o aparelho não a abriu: não é o mesmo que estar vazia. */
    private var filaPorLer = false; private var fila: List<JsonObject> = lerFila()
    private fun lerFila(): List<JsonObject> { val t = try { armazem.ler(FILA) } catch (e: Exception) { filaPorLer = true; return emptyList() }; filaPorLer = false; return runCatching { t?.let { lerJson(it).obj() } }.getOrNull()?.get("ops").lista().orEmpty().mapNotNull { it.obj() } }
    /** Tenta outra vez, e o que estava lá vem antes do que ele fez depois. Devolve true quando não falta ler nada. */
    @Synchronized private fun leuAFila(): Boolean { if (filaPorLer) { val l = lerFila(); if (!filaPorLer) { fila = l + fila; mostra() } }; return !filaPorLer }
    private var conexao = if (cache.isEmpty()) ConexaoAgenda.CARREGANDO else ConexaoAgenda.OK; private var recusa: Recusa? = null; private var indo = ""
    private val _estado = MutableStateFlow(monta()); val estado = _estado.asStateFlow()

    private fun monta(): SituacaoAgenda {
        val de = cache.txt("de").ifEmpty { somaDias(hoje(), -45) }; val ate = cache.txt("ate").ifEmpty { somaDias(hoje(), 75) }; val fora = conexao == ConexaoAgenda.CONECTAR
        return SituacaoAgenda(conexao, if (fora) emptyList() else agendas(), cache.sim("faltaPermissao"), if (fora) emptyList() else aplicarFila(cache["eventos"].lista().orEmpty().mapNotNull { it.obj() }, fila, de, ate), de, ate, fila.count { !it.sim("feita") }, recusa)
    }
    private fun agendas(): List<AgendaInfo> = cache["agendas"].lista().orEmpty().mapNotNull { it.obj() }.map { a -> AgendaInfo(a.id, a.txt("nome"), a.txt("conta"), a.txt("cor"), a.sim("principal"), a.sim("escreve"), a["avisos"].lista().orEmpty().mapNotNull { it.txtOuVazio().toIntOrNull() }, a.sim("feriados")) }
    private fun mostra() { _estado.value = monta() }
    @Synchronized private fun guardaFila(f: (List<JsonObject>) -> List<JsonObject>) { val leu = leuAFila(); val nova = f(fila); if (!leu && nova == fila) return; fila = nova; armazem.gravar(FILA, objeto("ops" to JsonArray(fila)).toString()); mostra() }
    /** O contrário de cada mudança. Fica fora da fila porque ela esvazia quando o Google devolve tudo, e o Desfazer ainda pode estar na tela. */
    private val voltas = LinkedHashMap<String, JsonObject>()
    @Synchronized private fun guardaVolta(op: String, v: JsonObject) { voltas[op] = v; if (voltas.size > 30) voltas.remove(voltas.keys.first()) }
    @Synchronized private fun tiraVolta(op: String): JsonObject? = voltas.remove(op)
    private fun poe(acao: String, corpo: JsonObject, volta: JsonObject? = null, segura: Boolean = false): String {
        val op = "a" + novoId(); recusa = null; if (volta != null) guardaVolta(op, volta)
        guardaFila { it + objeto("op" to op, "acao" to acao, "corpo" to corpo.com("op" to op), "volta" to volta, "solta" to if (segura) agora() + SEGURA else null) }; return op
    }

    /** Põe na fila e já mostra. Devolve o número da mudança, para desfazer(). Depois chame enviar(). */
    fun criar(agenda: String, campos: JsonObject): String { val id = idGoogle(); return poe("criar", JsonObject(campos + objeto("id" to id, "agenda" to agenda)), objeto("acao" to "apagar", "corpo" to objeto("agenda" to agenda, "id" to id))) }
    /** para = outra agenda do Google. avisar: null quando não há convidados. */
    fun mudar(e: Evento, campos: JsonObject, alcance: Alcance = Alcance.ESTE, para: String? = null, avisar: Boolean? = null): String {
        val viraDia = e.hora.isNotEmpty() && "hora" in campos && campos.txt("hora").isEmpty() // o Google não guarda o "aviso padrão" num dia inteiro: o desfazer tem de devolver
        val a = if (e.serie.isEmpty()) Alcance.ESTE else alcance; val cru = _estado.value.compromissos.find { it.id == e.id }?.txt("nota"); val antes = camposDe(e).let { if (cru == null) it else it.com("nota" to cru) }.filterKeys { it in campos || (it == "avisos" && viraDia) } // a nota volta com a formatação que tinha
        return poe("mudar", alvo(e, a).com("campos" to campos, "para" to para, "avisar" to avisar, "novo" to if (a == Alcance.SEGUINTES) idGoogle() else null),
            if (a != Alcance.ESTE) null else objeto("acao" to "mudar", "corpo" to alvo(e, a).com("campos" to JsonObject(antes), "agenda" to (para ?: e.agenda), "para" to para?.let { e.agenda })), a != Alcance.ESTE)
    }
    fun apagar(e: Evento, alcance: Alcance = Alcance.ESTE, avisar: Boolean? = null): String = poe("apagar", alvo(e, if (e.serie.isEmpty()) Alcance.ESTE else alcance).com("avisar" to avisar), segura = true)
    private fun alvo(e: Evento, a: Alcance) = objeto("agenda" to e.agenda, "id" to e.id, "serie" to e.serie.ifEmpty { null }, "original" to e.original.ifEmpty { null }, "alcance" to if (e.serie.isEmpty()) null else a.cod)

    /** Ainda na fila: some dela. Já no Google: manda o contrário. false = já não dá para desfazer (só depois dos 8 segundos, em repetição ou apagado). */
    fun desfazer(op: String): Boolean {
        val x = fila.find { it.txt("op") == op }; val v = tiraVolta(op)
        if (x != null && !x.sim("feita") && indo != op) { guardaFila { l -> l.filter { it.txt("op") != op } }; return true }
        if (v == null) return false; poe(v.txt("acao"), v["corpo"].obj()!!); return true
    }
    fun tentarDeNovo(r: Recusa) { recusa = null; r.op["volta"].obj()?.let { guardaVolta(r.op.txt("op"), it) }; guardaFila { it + r.op.com("solta" to null) } }
    fun recusaVista() { recusa = null; mostra() }

    /** Manda a fila, em ordem. tudo = sem esperar o tempo do desfazer (o app foi para trás). Devolve true quando não ficou nada por mandar. Lança SemSessao. */
    suspend fun enviar(tudo: Boolean = false): Boolean = trava.withLock { envia(tudo) }
    private suspend fun envia(tudo: Boolean): Boolean {
        val leu = leuAFila()
        while (true) {
            val x = fila.firstOrNull { !it.sim("feita") } ?: return leu; if (!tudo && x.longo("solta") > agora()) return false
            indo = x.txt("op"); val r = try { rede.pedir("POST", "/api/agenda/" + x.txt("acao"), x["corpo"].toString()) } catch (e: SemRede) { return false } finally { indo = "" }
            val erro = r.corpo?.get("error").obj()
            when {
                r.status in 200..299 -> guardaFila { l -> l.map { if (it.txt("op") == x.txt("op")) it.com("feita" to agora(), "corpo" to x["corpo"].obj()!!) else it } }
                r.status == 401 -> throw SemSessao()
                erro?.txt("code") == "needs_reauth" -> { conexao = ConexaoAgenda.CONECTAR; mostra(); return false } // a fila espera ele entrar de novo
                r.status >= 500 || r.status == 429 -> return false
                else -> { tiraVolta(x.txt("op")); recusa = Recusa(x, erro?.txt("message").orEmpty().ifEmpty { "O Google recusou a mudança." }); guardaFila { l -> l.filter { it.txt("op") != x.txt("op") } } }
            }
        }
    }

    /** Manda a fila e busca de novo. incluir = um dia que precisa estar carregado (ele foi longe na agenda). */
    suspend fun atualizar(forcar: Boolean = false, incluir: String? = null): Unit = trava.withLock {
        val de0 = cache.txt("de").ifEmpty { somaDias(hoje(), -45) }; val ate0 = cache.txt("ate").ifEmpty { somaDias(hoje(), 75) }
        val de = if (incluir != null && incluir < somaDias(de0, 10)) somaDias(incluir, -45) else de0; val ate = if (incluir != null && incluir > somaDias(ate0, -10)) somaDias(incluir, 75) else ate0
        try {
            envia(false)
            if (!forcar && conexao == ConexaoAgenda.OK && de == cache.txt("de") && ate == cache.txt("ate") && agora() - cache.longo("em") < VALE) return@withLock
            val inicio = agora(); val a = rede.pedir("GET", "/api/agenda/agendas"); if (falhou(a)) return@withLock
            val ids = a.corpo!!["agendas"].lista().orEmpty().mapNotNull { it.obj()?.id }; val r = rede.pedir("POST", "/api/agenda/eventos", objeto("de" to de, "ate" to ate, "agendas" to JsonArray(ids.map(::JsonPrimitive))).toString()); if (falhou(r)) return@withLock
            // a agenda que falhou desta vez fica como estava
            val falhas = r.corpo!!["falhas"].lista().orEmpty().mapNotNull { it.obj()?.txt("agenda") }.toSet(); val velhos = cache["eventos"].lista().orEmpty().filter { it.obj()?.txt("agenda") in falhas }
            cache = objeto("de" to de, "ate" to ate, "em" to inicio, "agendas" to a.corpo["agendas"], "faltaPermissao" to a.corpo.sim("falta_permissao"), "eventos" to JsonArray(r.corpo["eventos"].lista().orEmpty() + velhos)); armazem.gravar(CACHE, cache.toString())
            conexao = ConexaoAgenda.OK; guardaFila { l -> l.filter { !it.sim("feita") || it.longo("feita") > inicio } } // o que o Google já devolveu sai da fila
        } catch (e: CancellationException) { throw e } catch (e: SemRede) { if (cache.isEmpty()) conexao = ConexaoAgenda.FALHOU; mostra() }
    }
    private fun falhou(r: Resposta): Boolean {
        if (r.status == 401) throw SemSessao(); if (r.status in 200..299 && r.corpo != null) return false
        conexao = if (r.corpo?.get("error").obj()?.txt("code") == "needs_reauth") ConexaoAgenda.CONECTAR else ConexaoAgenda.FALHOU; mostra(); return true
    }
    internal fun pendentes(): List<JsonObject> = fila.filter { !it.sim("feita") }
    /** Saiu da conta. */
    fun limpar() { cache = JsonObject(emptyMap()); fila = emptyList(); filaPorLer = false; synchronized(this) { voltas.clear() }; recusa = null; conexao = ConexaoAgenda.CARREGANDO; armazem.gravar(CACHE, "{}"); armazem.gravar(FILA, "{}"); mostra() }
}
/** Id que o Google aceita de quem cria: letras de a até v e números. Com ele, o mesmo pedido duas vezes não cria dois. */
fun idGoogle(): String = "mv" + (1..22).map { "0123456789abcdefghijklmnopqrstuv".random() }.joinToString("")

/** O que o Google mandou, com o que ele mudou e ainda não voltou de lá. */
fun aplicarFila(eventos: List<JsonObject>, fila: List<JsonObject>, de: String, ate: String): List<JsonObject> = fila.fold(eventos) { l, op ->
    val c = op["corpo"].obj() ?: return@fold l; val p = if (op.sim("feita")) null else true; val id = c.id; val serie = c.txt("serie"); val o = c.txt("original"); val alcance = c.txt("alcance")
    fun hora(dia: String, h: String) = if (h.isEmpty()) dia else "${dia}T$h"
    /** Uma série nova na tela, enquanto o Google não a devolve. */
    fun abre(e: JsonObject, sid: String, r: Repeticao): List<JsonObject> { val ini = e.txt("dia"); val dura = diasEntre(ini, e.txt("diaFim").ifEmpty { ini }); var n = 0
        return buildList { var d = ini; while (d <= ate && (r.vezes == 0 || n < r.vezes)) { if (r.cai(d, ini)) { n++; if (d >= de) hora(d, e.txt("hora")).let { x -> add(e.com("id" to "$sid@$x", "serie" to sid, "original" to x, "dia" to d, "diaFim" to somaDias(d, dura), "repete" to r.json(), "pendente" to p)) } }; d = somaDias(d, 1) } } }
    fun pega(e: JsonObject) = if (serie.isEmpty()) e.id == id || e.txt("serie") == id else e.txt("serie") == serie && when (alcance) { "todos" -> true; "seguintes" -> e.txt("original") >= o; else -> e.id == id || e.txt("original") == o }
    /** Os dias que ficam na série velha, quando os próximos saem dela. */
    fun corta(l: List<JsonObject>) = if (serie.isEmpty() || alcance != "seguintes") l else l.map { e -> if (e.txt("serie") != serie) e else e.com("repete" to Repeticao.de(e["repete"].obj())?.let { if (it.f == "outra") it else it.copy(ate = somaDias(o.take(10), -1), vezes = 0) }?.json()) }
    when (op.txt("acao")) {
        "criar" -> if (l.any { it.id == id || it.txt("serie") == id }) l else { val h = c.txt("hora")
            val e = c.com("op" to null, "avisar" to null, "hora" to h, "fim" to if (h.isEmpty()) "" else c.txt("fim").ifEmpty { AgendaRegras.umaHoraDepois(h) }, "diaFim" to c.txt("diaFim").ifEmpty { c.txt("dia") }, "organizo" to true, "pendente" to p)
            val r = Repeticao.de(c["repete"].obj()); l + if (r == null) listOf(e) else abre(e, id, r) }
        "apagar" -> corta(l.filterNot(::pega))
        "mudar" -> { val m = c["campos"].obj() ?: JsonObject(emptyMap()); val para = c.txt("para").ifEmpty { null }; val largo = serie.isNotEmpty() && alcance != "este"; val sid = c.txt("novo").ifEmpty { serie }; val dia = m.txt("dia")
            val alvo = l.filter(::pega); val outros = corta(l.filterNot(::pega)); val eu = alvo.find { it.txt("original") == o || it.id == id } ?: alvo.firstOrNull() ?: return@fold l
            if (alcance == "seguintes" && l.any { it.txt("serie") == sid && sid != serie }) return@fold l // a série nova já veio do Google
            val base = m.filterKeys { it != "repete" }
            fun novo(e: JsonObject, mais: JsonObject) = JsonObject(e + mais).com("agenda" to (para ?: e.txt("agenda")), "pendente" to p)
            if ("repete" in m) { // regra nova: refaz a partir dela
                val r = Repeticao.de(m["repete"].obj()); val e = novo(eu, JsonObject(base)).com("serie" to null, "original" to null, "repete" to null)
                return@fold outros + if (r == null) listOf(e.com("id" to if (serie.isEmpty()) id else sid)) else abre(e, sid.ifEmpty { id }, r) }
            if (!largo) return@fold l.map { if (pega(it)) novo(it, JsonObject(base)) else it }
            val r = Repeticao.de(eu["repete"].obj()) ?: Repeticao("outra"); val od = o.take(10); val lev = if (dia.isEmpty()) null else levar(od, dia, r, od); val dura = if (dia.isEmpty()) 0 else diasEntre(dia, m.txt("diaFim").ifEmpty { dia })
            outros + alvo.map { e -> val d = e.txt("original").take(10).let { lev?.dia?.invoke(it) }; val x = if (d == null) JsonObject(base) else JsonObject(base + objeto("dia" to d, "diaFim" to somaDias(d, dura)))
                val n = novo(e, x).com("repete" to (lev?.repete ?: r).json(), "serie" to sid)
                // o Google dá outro id à ocorrência que muda de série ou de hora: até ele responder, vale serie@original, que o servidor sabe achar
                if (d == null && sid == serie) n else (if (d == null) e.txt("original") else hora(d, m.txt("hora"))).let { y -> n.com("original" to y, "id" to "$sid@$y") } }.distinctBy { it.id } }
        else -> l
    }
}

/* ---------- escolhas dele: ajustes, item "agenda" ---------- */
/** ocultas = agendas que ele não quer ver; padrao = onde nasce o compromisso novo. */
class AjustesAgenda(val ocultas: Set<String>, val padrao: String)
fun ajustesAgenda(ajustes: List<JsonObject>): AjustesAgenda { val a = ajustes.find { it.id == "agenda" } ?: JsonObject(emptyMap()); return AjustesAgenda(a["ocultas"].obj()?.keys.orEmpty(), a.txt("padrao")) }
fun mostrarAgenda(ajustes: List<JsonObject>, id: String, sim: Boolean): List<JsonObject> = ajustar(ajustes, "agenda", "ocultas" to (ajustes.find { it.id == "agenda" }?.get("ocultas").obj() ?: JsonObject(emptyMap())).com(id to if (sim) null else 1))
/** Onde dá para criar agora. Sem a conta ligada, só no app. */
fun ondeCriar(s: SituacaoAgenda): List<AgendaInfo> = s.agendas.filter { it.escreve } + SO_NO_APP
fun agendaPadrao(s: SituacaoAgenda, a: AjustesAgenda): String { val l = ondeCriar(s); return (l.find { it.id == a.padrao } ?: l.find { it.principal } ?: l.first()).id }
/** Tudo o que aparece: Google e "só no app", sem as agendas escondidas. */
fun agendaVisivel(s: SituacaoAgenda, events: List<JsonObject>, a: AjustesAgenda, de: String = s.de, ate: String = s.ate): List<Evento> =
    eventos((s.compromissos + compromissosDoApp(events, de, ate)).filter { it.txt("agenda") !in a.ocultas && it.txt("dia") <= ate && maxOf(it.txt("diaFim"), it.txt("dia")) >= de }).sortedWith(compareBy({ it.dia }, { it.hora }, { it.titulo }))
