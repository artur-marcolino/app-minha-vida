package app.minhavida.dados

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.*
import androidx.core.content.edit
import app.minhavida.avisos.Avisos
import app.minhavida.nucleo.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** Todos os agentes, de qualquer conversa: a lista, a ficha de cada um e o que o dono faz com eles. Lê só enquanto há uma tela olhando. */
class Agentes(private val cs: Conversas) {
    private val http get() = cs.mv.http; private val prefs get() = cs.mv.prefs
    var lista by mutableStateOf<List<Agente>?>(null); private set
    /** Vazio = a última leitura deu certo. Com a lista já lida, ela continua na tela. */
    var erro by mutableStateOf(""); private set
    private val fichas = mutableStateMapOf<String, Agente>()
    /** Agentes que o servidor não tem mais. */
    val sumidos = mutableStateMapOf<String, Boolean>()
    private val _respondidos = mutableStateMapOf<String, Boolean>()
    /** Pedidos já respondidos neste aparelho, na lista ou na conversa: somem na hora dos dois lugares. */
    val respondidos: Set<String> get() = _respondidos.keys
    /** Ligado enquanto uma resposta segue e um instante depois: o segundo toque de um toque duplo cairia no pedido do agente de baixo. */
    var respondendo by mutableStateOf(false); private set
    private val ocupados = mutableStateMapOf<String, String>()
    private val recados = mutableStateMapOf<String, Recado>()
    private val rascunhos = mutableStateMapOf<String, String>()
    /** A coluna do computador não volta ao topo quando se abre um agente. */
    val rolagem = ScrollState(0)
    private var listaEm = -60_000L
    private var mudancas = 0 // uma leitura pedida antes de uma ação chega velha: é descartada
    private var agindo = 0 // e a que chega no meio de uma ação do quadro ainda não sabe dela
    /** As ideias do Quadro, a mais nova em cima. As escritas sem rede estão junto e vão sozinhas (Ideia.aqui). */
    var ideias by mutableStateOf(guardadasAqui()); private set
    /** Quantos podem trabalhar juntos; 0 = o servidor ainda não disse. */
    var limite by mutableIntStateOf(0); private set
    private val daIdeia = mutableStateMapOf<String, String>()

    fun agente(id: String): Agente? = fichas[id] ?: lista?.find { it.id == id }
    fun recado(id: String) = recados[id]
    fun esquecerRecado(id: String) { recados.remove(id) }
    fun ocupado(id: String) = id in ocupados
    fun parando(id: String) = ocupados[id] == PARAR
    fun rascunho(id: String) = rascunhos[id] ?: prefs.getString("rascunho.agente.$id", "").orEmpty()
    fun escrever(id: String, t: String) { rascunhos[id] = t; prefs.edit { if (t.isEmpty()) remove("rascunho.agente.$id") else putString("rascunho.agente.$id", t) } }
    internal fun limpar() { lista = null; erro = ""; ideias = emptyList(); guardarAqui(); daIdeia.clear(); fichas.clear(); sumidos.clear(); _respondidos.clear(); ocupados.clear(); recados.clear(); rascunhos.clear() }

    /* ---------- ler ---------- */
    private suspend fun ler() {
        val vez = mudancas
        val o = http.api("GET", "/api/hermes/agentes"); val l = o["agentes"].lista().orEmpty().mapNotNull { it.obj() }.map { agenteDe(it) }
        if (vez != mudancas || agindo > 0) return
        val la = o["ideias"].lista().orEmpty().mapNotNull { it.obj() }.map(::ideiaDe); val tem = la.map { it.id }.toSet() + l.map { chave(it.id) }
        lista = l; ideias = ideias.filter { it.aqui && it.id !in tem } + la; limite = o.longo("limite").toInt(); erro = ""
        if (ideias.any { it.aqui }) mandarIdeias()
    }
    private suspend fun lerFicha(id: String) {
        val vez = mudancas
        try {
            val a = http.api("GET", "/api/hermes/agentes/$id")["agente"].obj()?.let { agenteDe(it, true) } ?: return
            if (vez != mudancas) return
            fichas[id] = a; sumidos.remove(id); erro = ""
        } catch (e: ErroServidor) { if (e.status == 404) { sumidos[id] = true; fichas.remove(id) } else throw e }
    }
    /** Chame com a tela à vista (repeatOnLifecycle). Depois de uma falha espera cada vez mais. */
    suspend fun vigiar() = repetir({ if (lista.orEmpty().any { it.vivo }) 3000 else 7000 }) { val agora = System.nanoTime() / 1_000_000; if (agora - listaEm >= 2000) { listaEm = agora; ler() } } // o menu e o Quadro olham juntos: uma leitura só
    suspend fun vigiar(id: String) = repetir({ if (agente(id)?.vivo == true) 2500 else 7000 }) { lerFicha(id) }
    private suspend fun repetir(espera: () -> Long, f: suspend () -> Unit) {
        var falhas = 0
        while (true) {
            try { f(); falhas = 0 } catch (e: CancellationException) { throw e } catch (e: Exception) { falhas++; erro = e.message ?: "Não consegui ver os agentes." }
            Ritmo.pausa(if (falhas == 0) espera() else esperaDe(falhas))
        }
    }

    /* ---------- agir ---------- */
    /** Aprova uma vez ou nega. aoFalhar recebe a frase do erro; o pedido volta para a tela. */
    fun responder(agente: String, run: String, pedido: String, sim: Boolean, aoFalhar: (String) -> Unit) {
        if (respondendo || pedido in respondidos) return
        respondendo = true; _respondidos[pedido] = sim; mudancas++; recados.remove(agente)
        cs.mv.escopo.launch {
            try { http.api("POST", "/api/hermes/execucoes/$run/aprovacao", objeto("request_id" to pedido, "escolha" to if (sim) "once" else "deny")); Avisos.limparPedido(cs.app, pedido) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { if ((e as? ErroServidor)?.codigo != "approval_not_pending") _respondidos.remove(pedido); aoFalhar(e.message ?: "Não consegui enviar sua resposta.") }
            finally { mudancas++; runCatching { ler() }; if (agente in fichas) runCatching { lerFicha(agente) }; delay(400); respondendo = false }
        }
    }
    fun responder(a: Agente, p: PedidoDeOk, sim: Boolean) = responder(a.id, a.run, p.id, sim) { recados[a.id] = Recado(it) }

    fun parar(id: String) = agir(id, PARAR, "Não consegui parar o agente.") {
        http.api("POST", "/api/hermes/agentes/$id/parar", objeto())
        val fim = System.currentTimeMillis(); fun para(a: Agente) = a.copy(estado = "parado", fim = fim, pedidos = emptyList())
        fichas[id]?.let { fichas[id] = para(it) }; lista = lista?.map { if (it.id == id) para(it) else it }
        Recado("Parado. O que ele já fez está guardado.", false)
    }
    /** Rodando: chega no meio do trabalho. Na fila: junta ao pedido. Terminou, falhou ou parou: ele continua de onde estava. */
    fun corrigir(id: String) {
        val bruto = rascunho(id); val texto = bruto.trim(); if (texto.isEmpty()) return
        agir(id, CORRIGIR, "Não consegui enviar a correção.") {
            val r = http.api("POST", "/api/hermes/agentes/$id/corrigir", objeto("texto" to texto))
            if (rascunho(id) == bruto) escrever(id, "") // o que ele escreveu depois de enviar fica
            Recado("Recado entregue" + r.txt("como").let { if (it.isEmpty()) "." else ": $it." }, false)
        }
    }
    private fun agir(id: String, o: String, falha: String, f: suspend () -> Recado) {
        if (id in ocupados) return
        ocupados[id] = o; recados.remove(id); mudancas++
        cs.mv.escopo.launch {
            try { recados[id] = f() } catch (e: CancellationException) { throw e } catch (e: Exception) { recados[id] = Recado(e.message ?: falha) }
            finally { ocupados.remove(id); mudancas++ }
            runCatching { lerFicha(id) }; runCatching { ler() }
        }
    }
    /* ---------- o quadro: a tela muda na hora e volta ao que era se o servidor não aceitar ---------- */
    /** O cartão de um agente que nasceu de uma ideia é o mesmo cartão dela. */
    fun chave(id: String) = daIdeia[id] ?: id
    /** Começos pedidos que o servidor ainda não respondeu: ideia → id do agente. */
    private val nascendo = HashMap<String, CompletableDeferred<String?>>()
    private fun diz(e: Exception, nada: String) = if (e is SemRede) "Sem conexão. $nada" else e.message ?: "Não deu certo. $nada"
    /** repete: pedir duas vezes dá no mesmo, então uma rede que piscou não vira erro (nem "nada começou" com o agente já trabalhando). */
    private fun noQuadro(nada: String, falhou: (String) -> Unit, aqui: () -> Unit, repete: Boolean = false, f: suspend () -> Unit) {
        val eraL = lista; val eraI = ideias; mudancas++; agindo++; aqui()
        cs.mv.escopo.launch {
            try { try { f() } catch (e: SemRede) { if (!repete) throw e; delay(800); f() } } catch (e: CancellationException) { throw e } catch (e: Exception) { lista = eraL; ideias = eraI; guardarAqui(); falhou(diz(e, nada)) } finally { agindo--; mudancas++ }
            runCatching { ler() }
        }
    }
    private fun muda(id: String, f: (Agente) -> Agente) { lista = lista?.map { if (it.id == id) f(it) else it }; fichas[id]?.let { fichas[id] = f(it) } }
    private suspend fun acao(id: String, o: String, corpo: JsonObject = objeto()) = http.api("POST", "/api/hermes/agentes/$id/$o", corpo)

    private fun guardadasAqui() = runCatching { lerJson(prefs.getString(AQUI, "[]").orEmpty()).lista().orEmpty().mapNotNull { it.obj() }.map { ideiaDe(it).copy(aqui = true) } }.getOrDefault(emptyList())
    private fun guardarAqui() = prefs.edit { val l = ideias.filter { it.aqui }; if (l.isEmpty()) remove(AQUI) else putString(AQUI, json(l.map { objeto("id" to it.id, "titulo" to it.titulo, "texto" to it.texto, "criada" to it.criada) }).toString()) }
    private fun nova(texto: String) = Ideia("i_" + java.util.UUID.randomUUID(), tituloDaIdeia(texto), texto.trim(), criada = System.currentTimeMillis(), aqui = true)
    /** Guarda na hora, com ou sem rede. */
    fun anotar(texto: String) { if (texto.isBlank()) return; ideias = listOf(nova(texto)) + ideias; guardarAqui(); mudancas++; mandarIdeias() }
    private var mandando = false
    private fun mandarIdeias() {
        if (mandando) return; mandando = true
        cs.mv.escopo.launch { try { while (true) { val i = ideias.firstOrNull { it.aqui } ?: break
            http.api("POST", "/api/hermes/ideias", objeto("id" to i.id, "texto" to i.texto)); mudancas++ // o mesmo id duas vezes é a mesma ideia
            ideias = ideias.map { if (it.id == i.id) it.copy(aqui = false) else it }; guardarAqui() }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { /* fica aqui; a próxima leitura que der certo tenta de novo */ } finally { mandando = false } }
    }
    fun descartar(i: Ideia, volta: Boolean = false, falhou: (String) -> Unit) {
        if (i.aqui) { ideias = if (volta) listOf(i) + ideias else ideias.filter { it.id != i.id }; guardarAqui(); if (volta) mandarIdeias(); return }
        noQuadro("Nada mudou.", falhou, { ideias = if (volta) (ideias + i).sortedByDescending { it.criada } else ideias.filter { it.id != i.id } }, true) { http.api("POST", "/api/hermes/ideias/${i.id}/descartar", objeto("volta" to volta)) }
    }
    /** Pedir direto. O texto fica guardado como ideia até o servidor aceitar: sem rede, ou com o app fechado no meio, ele não se perde. Devolve a chave do cartão, para o desfazer. */
    fun pedir(texto: String, falhou: (String) -> Unit): String = nova(texto).let { ideias = listOf(it) + ideias; guardarAqui(); comecar(it, falhou); it.id }
    /** A ideia entra na fila, segura por alguns segundos no servidor: é o tempo de desfazer. Sem rede nada começa, e ela volta para as Ideias. */
    fun comecar(i: Ideia, falhou: (String) -> Unit) {
        if (nascendo[i.id]?.isCompleted == false) return // dois toques
        val veio = CompletableDeferred<String?>(); nascendo[i.id] = veio
        val cor = Robo.ORDEM.find { c -> lista.orEmpty().none { it.vivo && it.cor == c } } ?: Robo.corDoId(i.id); val agora = System.currentTimeMillis()
        val eu = agenteDe(objeto("id" to i.id, "titulo" to i.titulo, "estado" to "fila", "criado" to agora, "ultima" to agora, "pedido" to i.texto, "cor" to cor, "oficio" to i.oficio, "motivo" to "Começa em instantes", "segura" to true))
        noQuadro("Nada começou.", { veio.complete(null); falhou(it) }, { ideias = ideias.filter { it.id != i.id }; lista = lista.orEmpty() + eu }, true) {
            val a = http.api("POST", "/api/hermes/ideias", objeto("id" to i.id, "texto" to i.texto, "comecar" to true))["agente"].obj()?.let { agenteDe(it) } ?: throw ErroServidor(502, "vazio", "O servidor não respondeu direito.")
            daIdeia[a.id] = i.id; lista = lista.orEmpty().map { if (it.id == i.id) a else it }; comecadas[a.id] = i.copy(aqui = false); guardarAqui(); veio.complete(a.id)
        }
    }
    private val comecadas = HashMap<String, Ideia>(); private val antesDe = HashMap<String, Agente>()
    /** Parou, falhou ou terminou: volta para a fila com o pedido de continuar, também com tempo de desfazer. ja = sem espera (é o próprio desfazer de um parar). */
    fun retomar(a: Agente, ja: Boolean = false, falhou: (String) -> Unit) { antesDe[a.id] = a
        noQuadro("Nada começou.", falhou, { lista = lista.orEmpty().filter { it.id != a.id } + a.copy(estado = "fila", fim = 0, fora = 0, segura = !ja, motivo = "Começa em instantes") }) { acao(a.id, "corrigir", objeto("texto" to pedidoDeRetomar(a.estado), "segura" to !ja)) }
    }
    /** Da fila para as Ideias. */
    fun guardar(a: Agente, falhou: (String) -> Unit) { antesDe[a.id] = a; val i = comecadas[a.id] ?: Ideia(daIdeia[a.id] ?: "i_${a.id}", a.titulo, a.pedido.ifEmpty { a.titulo }, criada = System.currentTimeMillis(), oficio = a.oficio)
        noQuadro("Ele continua na fila.", falhou, { lista = lista?.filter { it.id != a.id }; ideias = listOf(i) + ideias.filter { it.id != i.id } }) { acao(a.id, "guardar") }
    }
    /** Desfaz o último começo, retomada ou volta para as Ideias. id: o do agente ou, se ele ainda está nascendo, o da ideia. */
    fun desfazer(id: String, falhou: (String) -> Unit) {
        val espera = nascendo[id]; val real = daIdeia.entries.find { it.value == id }?.key ?: id; val i = comecadas[real]; val era = antesDe[real]
        noQuadro("Ele vai começar.", falhou, {
            if (era != null) { val l = lista.orEmpty(); val pos = l.indexOfFirst { it.id == real }; lista = if (pos >= 0) l.map { if (it.id == real) era else it } else l + era; ideias = ideias.filter { it.id != "i_$real" && it.id != daIdeia[real] } }
            else { lista = lista?.filter { it.id != real && it.id != id }; if (i != null) ideias = (ideias.filter { it.id != i.id } + i).sortedByDescending { it.criada } }
        }) { val a = if (espera != null) espera.await() ?: return@noQuadro else real; acao(a, "voltar"); antesDe.remove(a); nascendo.remove(id) }
    }
    /** Parar pelo quadro: some da coluna na hora. O que ele já fez fica guardado, e retomar(ja = true) desfaz. */
    fun pararNoQuadro(a: Agente, falhou: (String) -> Unit) = noQuadro("Ele continua trabalhando.", falhou, { muda(a.id) { it.copy(estado = "parado", fim = System.currentTimeMillis(), fora = 0, pedidos = emptyList()) } }, true) { acao(a.id, "parar") }
    /** Sai do quadro; a conversa e o resultado continuam. */
    fun tirar(a: Agente, volta: Boolean = false, falhou: (String) -> Unit) = noQuadro("Nada mudou.", falhou, { muda(a.id) { it.copy(fora = if (volta) 0 else System.currentTimeMillis()) } }, true) { acao(a.id, "tirar", objeto("volta" to volta)) }
    /** Trabalha, mas não dá sinal há muito tempo: um recado no meio, sem tirá-lo do lugar. */
    fun cutucar(a: Agente, falhou: (String) -> Unit) = noQuadro("O recado não chegou.", falhou, { muda(a.id) { it.copy(ultima = System.currentTimeMillis()) } }) { acao(a.id, "corrigir", objeto("texto" to pedidoDeRetomar("parado"))) }
    /** A ordem da fila é a prioridade. */
    fun ordenar(ids: List<String>, falhou: (String) -> Unit) = noQuadro("A ordem não mudou.", falhou, { val l = lista.orEmpty(); val f = ids.mapNotNull { id -> l.find { it.id == id } }.iterator(); lista = l.map { if (it.estado == "fila" && it.id in ids) f.next() else it } }, true) { http.api("PUT", "/api/hermes/agentes/ordem", objeto("ids" to ids)) }

    private companion object { const val PARAR = "parar"; const val CORRIGIR = "corrigir"; const val AQUI = "quadro.ideias" }
}
