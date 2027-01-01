package app.minhavida.nucleo

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*

/** Módulos de dados, os mesmos de src/shared/mods.ts. A ordem é a do envio: fixos sobe antes de bills, para a conta que muda de lugar nunca faltar nos dois. */
val MODULOS = listOf("notes", "events", "tasks", "tx", "fixos", "bills", "habits", "decks", "cards", "revlog", "hist", "zzz", "bank", "prefs", "vr", "lembretes", "propostas", "ajustes")

class Resposta(val status: Int, val corpo: JsonObject?)
class SemRede(causa: Throwable? = null) : Exception("Sem conexão com o servidor.", causa)
class SemSessao : Exception("Entre de novo na sua conta.")

/** O que a sincronização precisa da rede. Lança SemRede quando o pedido não chega. */
interface Rede { suspend fun pedir(metodo: String, caminho: String, corpo: String? = null, cabecalhos: Map<String, String> = emptyMap()): Resposta }

/** Onde cada módulo fica guardado no aparelho. gravar só volta depois de estar no disco. */
interface Armazem {
    fun ler(mod: String): String?
    fun gravar(mod: String, texto: String)
    fun limpar()
}

/**
 * Um módulo neste aparelho.
 * base = como estava no servidor na versão rev; atual = como está aqui;
 * enviados = o que foi mandado e ficou sem resposta (a rede caiu): pode ter chegado ou não.
 */
data class Guardado(
    val rev: Long? = null, val base: JsonObject? = null, val atual: JsonObject? = null,
    val pendente: Boolean = false, val enviados: List<JsonObject> = emptyList(), val recusa: String? = null,
) {
    fun texto(): String = buildJsonObject {
        rev?.let { put("rev", it) }
        base?.let { put("base", it) }
        // igual à base (o caso comum): não guarda duas vezes
        if (atual != null && atual !== base) put("atual", atual)
        if (pendente) put("pendente", true)
        if (enviados.isNotEmpty()) put("enviados", JsonArray(enviados))
        recusa?.let { put("recusa", it) }
    }.toString()

    companion object {
        fun de(s: String): Guardado {
            val o = lerJson(s).jsonObject
            val base = o["base"].obj()
            return Guardado(o.num("rev")?.toLong(), base, o["atual"].obj() ?: base, o.sim("pendente"), o["enviados"].lista().orEmpty().filterIsInstance<JsonObject>(), o.txt("recusa").ifEmpty { null })
        }
    }
}

enum class Situacao { PARADA, ENVIANDO, SEM_REDE, SEM_SESSAO, ERRO }

class Sincronia(private val rede: Rede, private val armazem: Armazem, private val agora: () -> Long = System::currentTimeMillis) {
    private val trava = Any()                 // protege o estado; nunca segura durante a rede
    private val umaPorVez = Mutex()           // só uma conversa com o servidor por vez
    private val mods = HashMap<String, Guardado>()
    private val _docs = MutableStateFlow<Map<String, JsonObject>>(emptyMap())
    private val _situacao = MutableStateFlow(Situacao.PARADA)
    private val _pendentes = MutableStateFlow(0)

    /** Os documentos como estão neste aparelho. */
    val docs: StateFlow<Map<String, JsonObject>> = _docs.asStateFlow()
    val situacao: StateFlow<Situacao> = _situacao.asStateFlow()
    val pendentes: StateFlow<Int> = _pendentes.asStateFlow()
    /** Itens que mudaram aqui e o servidor ainda não tem. */
    fun porSubir(mod: String): Set<String> = synchronized(trava) {
        val g = mods[mod]?.takeIf { it.pendente } ?: return emptySet()
        val porId = { d: JsonObject? -> d?.get("items").lista().orEmpty().mapNotNull { it.obj() }.associateBy { it.id } }
        val b = porId(g.base); porId(g.atual).filter { (k, v) -> b[k] != v }.keys
    }
    fun recusas(): Map<String, String> = synchronized(trava) { mods.mapNotNull { (k, v) -> v.recusa?.let { k to it } }.toMap() }

    /** Os que estão no disco e o aparelho não abriu. Não é o mesmo que não ter nada: até abrirem, o do servidor não entra por cima. */
    private val porLer = HashSet<String>()
    /** Lê tudo do disco. Arquivo estragado não derruba o app: o módulo volta do servidor. */
    fun carregar() = synchronized(trava) { for (m in MODULOS) ler(m); publicar() }
    private fun ler(m: String) {
        val t = try { armazem.ler(m) } catch (e: Exception) { porLer += m; return }
        porLer -= m; if (t != null) runCatching { mods[m] = Guardado.de(t) }
    }
    /** Tenta outra vez os que não abriram. Devolve true quando não falta nenhum. */
    private fun lerOQueFaltou(): Boolean = synchronized(trava) { if (porLer.isNotEmpty()) { porLer.toList().forEach(::ler); publicar() }; porLer.isEmpty() }

    private fun publicar() {
        _docs.value = mods.mapNotNull { (k, v) -> v.atual?.let { k to it } }.toMap()
        _pendentes.value = mods.values.count { it.pendente }
    }
    private fun por(mod: String, g: Guardado) { armazem.gravar(mod, g.texto()); mods[mod] = g; publicar() }

    /** Muda um documento neste aparelho. Já está no disco quando volta; o envio vem depois, com enviar(). */
    fun mudar(mod: String, f: (JsonObject) -> JsonObject): JsonObject = synchronized(trava) {
        require(mod in MODULOS) { mod }
        if (mod in porLer) ler(mod)
        val g = mods[mod] ?: Guardado()
        val antes = g.atual ?: buildJsonObject { putJsonArray("items") {} }
        val depois = f(antes)
        if (igual(antes, depois) && g.atual != null) return antes
        val novo = depois.com("at" to agora())
        por(mod, g.copy(atual = novo, pendente = true, recusa = null))
        novo
    }

    fun mudarItens(mod: String, f: (List<JsonObject>) -> List<JsonObject>) = mudar(mod) { d ->
        d.com("items" to JsonArray(f(d["items"].lista().orEmpty().filterIsInstance<JsonObject>())))
    }

    /** Envia o que está esperando e busca o que mudou no servidor. Devolve true se terminou tudo. */
    suspend fun sincronizar(): Boolean = umaPorVez.withLock {
        _situacao.value = Situacao.ENVIANDO
        try {
            val leuTudo = lerOQueFaltou(); enviarTudo(); buscar()
            if (synchronized(trava) { mods.values.any { it.pendente && it.recusa == null } }) enviarTudo()
            _situacao.value = if (leuTudo) Situacao.PARADA else Situacao.ERRO
            leuTudo
        } catch (e: CancellationException) { _situacao.value = Situacao.PARADA; throw e }
        catch (e: SemRede) { _situacao.value = Situacao.SEM_REDE; false }
        catch (e: SemSessao) { _situacao.value = Situacao.SEM_SESSAO; false }
        catch (e: Exception) { _situacao.value = Situacao.ERRO; false }
    }

    private suspend fun enviarTudo() {
        for (mod in MODULOS) {
            var conflitos = 0
            while (true) {
                val g = synchronized(trava) { mods[mod]?.takeIf { it.pendente && it.recusa == null && it.atual != null }?.copy() } ?: break
                val corpo = g.atual!!
                // Anota o que vai mandar: se a resposta se perder, dá para reconhecer o próprio envio depois.
                synchronized(trava) { por(mod, mods[mod]!!.let { it.copy(enviados = (it.enviados + corpo).takeLast(4)) }) }
                val r = rede.pedir("PUT", "/api/docs/$mod", corpo.toString(), mapOf("x-base-rev" to (g.rev ?: 0).toString()))
                when {
                    r.status in 200..299 -> synchronized(trava) {
                        val a = mods[mod]!!
                        val rev = r.corpo?.num("rev")?.toLong() ?: throw SemRede()
                        por(mod, a.copy(rev = rev, base = corpo, enviados = emptyList(), recusa = null, pendente = a.atual !== corpo && !igual(a.atual, corpo)))
                    }
                    r.status == 409 && r.corpo != null -> {
                        if (++conflitos > 6) throw SemRede()
                        synchronized(trava) { por(mod, juntar(mod, mods[mod]!!, r.corpo["doc"].obj(), r.corpo.num("rev")?.toLong() ?: 0)) }
                    }
                    r.status == 401 -> throw SemSessao()
                    r.status >= 500 || r.status == 429 || r.status == 408 -> throw SemRede()
                    // Recusado de vez (inválido ou grande demais): fica guardado aqui e o app avisa.
                    else -> synchronized(trava) { por(mod, mods[mod]!!.copy(enviados = emptyList(), recusa = r.corpo?.get("error").obj()?.txt("message")?.ifEmpty { null } ?: "Erro ${r.status}")) }
                }
            }
        }
    }

    /** O servidor está na versão rev com o conteúdo de lá: junta com o que mudou aqui. */
    private fun juntar(mod: String, g: Guardado, de: JsonObject?, rev: Long): Guardado {
        if (de == null) return g.copy(rev = rev, base = null, enviados = emptyList(), pendente = g.atual != null)
        if (!g.pendente || g.atual == null) return Guardado(rev, de, de)
        // O que está lá é um envio nosso, cuja resposta se perdeu: a base passa a ser ele (senão os contadores somariam em dobro).
        val base = if (g.enviados.any { igual(de, it) }) de else g.base
        val junto = (merge3(base, g.atual, de, null, Contexto(mod, semBase = base == null)).obj() ?: g.atual).let { if (mod == "notes" && base != null) juntarNotas(base, g.atual, de, it) else it }
        return if (igual(junto, de)) Guardado(rev, de, de) else Guardado(rev, de, junto, pendente = true)
    }

    private suspend fun buscar() {
        val tenho = synchronized(trava) { mods.filterValues { it.base != null && it.rev != null }.mapValues { JsonPrimitive(it.value.rev) } }
        val r = rede.pedir("GET", "/api/docs", null, mapOf("x-have" to JsonObject(tenho).toString()))
        if (r.status == 401) throw SemSessao()
        if (r.status != 200 || r.corpo == null) throw SemRede()
        val docs = r.corpo["docs"].obj() ?: return
        val revs = r.corpo["revs"].obj() ?: return
        synchronized(trava) {
            for ((mod, d) in docs) {
                if (mod !in MODULOS || mod in porLer) continue
                val de = d.obj() ?: continue
                val g = mods[mod] ?: Guardado()
                if (g.recusa != null) continue // o servidor recusou o que está aqui: não troca até salvar de novo
                por(mod, juntar(mod, g, de, revs.num(mod)?.toLong() ?: continue))
            }
        }
    }

    fun esquecerRecusa(mod: String) = synchronized(trava) { mods[mod]?.let { por(mod, it.copy(recusa = null)) } }

    /** Sair da conta: apaga tudo deste aparelho. */
    fun limpar() = synchronized(trava) { armazem.limpar(); mods.clear(); porLer.clear(); publicar(); _situacao.value = Situacao.PARADA }
}
