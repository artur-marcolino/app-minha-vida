package app.minhavida

import app.minhavida.nucleo.*
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.*
import java.net.InetSocketAddress
import java.util.concurrent.*

/**
 * O pedaço do servidor que a tela de conversas usa, com tudo à mão do teste: quem trabalha, o que cada conversa recebeu e a resposta que chega aos poucos.
 * Tem de existir antes de o app ler o endereço (uma vez por processo; cada classe de teste roda no seu).
 */
object ServidorDeConversas {
    class Conv(val id: String, @Volatile var titulo: String, @Volatile var em: Long) {
        val mensagens = CopyOnWriteArrayList<JsonObject>(); val recebidas = CopyOnWriteArrayList<String>(); val arquivos = CopyOnWriteArrayList<JsonObject>(); val orientacoes = CopyOnWriteArrayList<String>(); @Volatile var interno = false
        /** Conversa por voz: os começos de fala que chegaram, os que ele desfez continuando a frase, o que espera confirmação. agiu = ela já mexeu em algo; esqueceu = o servidor largou o rascunho antes. */
        val rascunhos = CopyOnWriteArrayList<String>(); val largados = CopyOnWriteArrayList<String>(); @Volatile var aberto: JsonObject? = null; @Volatile var runAberto = ""; @Volatile var agiu = false; @Volatile var esqueceu = false; @Volatile var paradas = 0; @Volatile var lentoParaLargar = 0L; /** a resposta à confirmação demora a voltar */ @Volatile var lentoParaFirmar = 0L
        /** Boca rápida: o que o servidor chama de aceno com o Opus trabalhando, o que o Sonnet diz então, e as falas que ele respondeu assim. */
        @Volatile var acena: (String) -> Boolean = { false }; @Volatile var ainda = "Ainda estou olhando."; val acenos = CopyOnWriteArrayList<String>(); val perguntas = CopyOnWriteArrayList<String>()
        /** Execução da Rami aberta: os eventos que ainda não saíram. */
        @Volatile var run: String? = null; val eventos = LinkedBlockingDeque<String>(); /** A última ligação aberta para ouvir esta conversa. */ @Volatile var ouvinte: Any? = null; @Volatile var modo = "smart"
    }
    class Ag(val id: String, val pai: String, val titulo: String, @Volatile var estado: String, @Volatile var pede: Boolean = false)
    val convs = ConcurrentHashMap<String, Conv>(); val agentes = CopyOnWriteArrayList<Ag>(); val pedidos = CopyOnWriteArrayList<String>(); private var n = 0
    /** Leitura dos planos, preferências e opções de modelo: vazias, a não ser que o teste as ponha. */
    @Volatile var uso: JsonObject? = null; @Volatile var pref: JsonObject = objeto(); @Volatile var opcoes: JsonObject = objeto()
    @Volatile var controle: app.minhavida.novo.controle.CenaDoControle? = null
    @Volatile var filaDeVerdade = false
    /** Responde antes de todos (o Quadro). Nulo: não é com ele. */
    @Volatile var quadro: ((String, String, JsonObject?) -> Pair<Int, JsonObject>?)? = null
    /** O conteúdo de um arquivo, para a tela que o mostra. */
    val conteudos = ConcurrentHashMap<String, ByteArray>()
    private var ultimoAceno: JsonObject? = null
    /** O corpo de cada mensagem enviada. */
    val corpos = CopyOnWriteArrayList<JsonObject>()
    /** Servidor fora do ar: toda conexão cai. perderResposta = os próximos N envios chegam, mas a resposta não volta. */
    @Volatile var fora = false; @Volatile var perderResposta = 0; /** idem, a confirmação do rascunho da voz */ @Volatile var perderFirmar = 0
    /** A conexão trava: o servidor aceita e não responde. ANTES = nem leu o pedido; DEPOIS = fez tudo, e a resposta não volta. */
    enum class Trava { ANTES, DEPOIS }
    /** A leitura das mensagens é feita na hora e demora isto para voltar: chega contando como a conversa era. */ @Volatile var leituraLenta = 0L
    @Volatile var trava: Trava? = null; val presos = java.util.concurrent.atomic.AtomicInteger()
    /** O servidor de antes de a mensagem ter nome: ignora o id e não conhece /envios. */
    @Volatile var semNome = false
    /** O que já chegou com nome: a mesma mensagem de novo devolve a mesma resposta (src/envios.js). */
    val nomes = ConcurrentHashMap<String, JsonObject>(); val nascidas = ConcurrentHashMap<String, String>(); val desistidas: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Synchronized private fun umaVez(corpo: JsonObject?, f: () -> JsonObject): JsonObject { val id = corpo?.txt("id").orEmpty(); if (id.isEmpty() || semNome) return f(); return nomes[id]?.com("repetida" to true) ?: f().also { nomes[id] = it } }
    /** O app não pediu nada fora do que está aqui. */
    val desconhecidos = CopyOnWriteArrayList<String>()

    fun conversa(id: String, titulo: String, minutosAtras: Long = 1, vararg falas: String) = Conv(id, titulo, System.currentTimeMillis() - minutosAtras * 60_000).also { c -> falas.forEachIndexed { i, t -> fala(c, if (i % 2 == 0) "dono" else "hermes", t) }; convs[id] = c }
    private fun fala(c: Conv, papel: String, t: String) { c.mensagens += objeto("id" to "${c.id}-${c.mensagens.size}", "papel" to papel, "com" to "rami", "texto" to t, "em" to System.currentTimeMillis()) }
    /** Um pedaço da resposta que está sendo escrita. */
    fun diz(id: String, t: String) { convs.getValue(id).eventos += evento("message.delta", "delta" to t) }
    fun termina(id: String, tudo: String) { val c = convs.getValue(id); fala(c, "hermes", tudo); c.eventos += evento("run.completed", "output" to tudo); c.em = System.currentTimeMillis() }
    /** O "vou olhar" do Sonnet, no fluxo da resposta do Opus. */
    fun olhar(id: String, t: String) { convs.getValue(id).eventos += evento("boca.frase", "texto" to t) }
    private fun aceno(c: Conv, o: JsonObject?): JsonObject? { if (o == null || !o.sim("boca") || !o.sim("voz") || c.run == null || !c.acena(o.txt("texto"))) return null; c.acenos += o.txt("texto"); return objeto("ok" to true, "run_id" to c.run, "status" to "started", "com" to "rami", "conversa" to c.id, "boca" to objeto("texto" to c.ainda, "quem" to "sonnet")) }
    fun falha(id: String, motivo: String) { val c = convs.getValue(id); c.eventos += evento("run.failed", "message" to motivo) }
    fun pede(id: String, pedido: String, comando: String) { convs.getValue(id).eventos += evento("approval.request", "request_id" to pedido, "command" to comando, "description" to "Apagar") }
    /** A Rami começa a contar o fim de um agente, sem ninguém ter perguntado. */
    fun noticia(id: String) { val c = convs.getValue(id); c.eventos.clear(); c.interno = true; c.run = "run_${id}_noticia" }
    private fun evento(e: String, vararg p: Pair<String, Any?>) = "event: $e\ndata: ${objeto("event" to e, *p)}\n\n"

    private fun ficha(a: Ag) = objeto("id" to a.id, "titulo" to a.titulo, "estado" to a.estado, "criado" to 1, "inicio" to System.currentTimeMillis() - 60_000, "fim" to if (a.estado == "rodando" || a.estado == "fila") null else System.currentTimeMillis(), "run" to "run_${a.id}", "conversa" to objeto("id" to a.pai, "titulo" to convs[a.pai]?.titulo),
        "pedidos" to if (a.pede) listOf(objeto("id" to "ok_${a.id}", "comando" to "servidor/instalar.sh", "motivo" to "Publicar")) else emptyList<Any>(), "resultado" to if (a.estado == "pronto") "Feito." else "")
    private fun vivos(id: String): Map<String, Any?> { val l = agentes.filter { it.pai == id && (it.estado == "rodando" || it.estado == "fila") }; return if (l.isEmpty()) emptyMap() else mapOf("agentes" to objeto("rodando" to l.count { it.estado == "rodando" }, "fila" to l.count { it.estado == "fila" })) + if (l.any { it.pede }) mapOf("precisa" to true) else emptyMap() }
    private fun objeto(m: Map<String, Any?>) = objeto(*m.toList().toTypedArray())

    private fun responder(m: String, p: String, corpo: JsonObject?, e: HttpExchange): JsonObject? {
        val c = Regex("^/api/hermes/conversas/([^/]+)").find(p)?.groupValues?.get(1)?.let { convs[it] }; val resto = p.substringAfter("/api/hermes/conversas/", "").substringAfter('/', "")
        return when {
            p == "/api/hermes/status" -> objeto(mapOf("online" to true, "rami" to true, "una" to true) + (uso?.let { mapOf("uso" to it) } ?: emptyMap()))
            p == "/api/hermes/conversas" && m == "GET" -> objeto("conversas" to convs.values.sortedByDescending { it.em }.map { objeto(mapOf("id" to it.id, "titulo" to it.titulo, "criada" to it.em, "atualizada" to it.em, "trabalhando" to (it.run != null)) + vivos(it.id)) })
            p.startsWith("/api/hermes/envios/") && !semNome -> { val id = p.split('/')[4]; val x = nomes[id]; if (x == null && p.endsWith("/desistir")) desistidas += id
                objeto("estado" to if (x != null) "recebida" else if (id in desistidas) "desistiu" else "nao", "conversa" to (x?.txt("conversa")?.ifEmpty { null } ?: nascidas[id]), "run_id" to x?.txt("run_id")) }
            p == "/api/hermes/conversas" && !semNome && nascidas.containsKey(corpo?.txt("envio").orEmpty()) -> convs.getValue(nascidas.getValue(corpo!!.txt("envio"))).let { objeto("id" to it.id, "titulo" to it.titulo) }
            p == "/api/hermes/conversas" -> { val nova = conversa("nova${++n}", "Nova conversa", 0); corpo?.txt("envio")?.takeIf { it.isNotEmpty() }?.let { nascidas[it] = nova.id }; objeto("id" to nova.id, "titulo" to nova.titulo) }
            p == "/api/hermes/alteracoes" -> objeto("mudancas" to emptyList<Any>())
            p == "/api/hermes/preferencias" -> { corpo?.takeIf { m != "GET" }?.let { c -> pref = JsonObject(pref + c.filterValues { it is JsonObject }.mapValues { (k, v) -> JsonObject(pref[k].obj().orEmpty() + v.jsonObject) }) }; objeto("preferencias" to pref, "opcoes" to opcoes) }
            p == "/api/hermes/avisos" -> objeto("mensagens" to emptyList<Any>(), "pedidos" to emptyList<Any>(), "agora" to System.currentTimeMillis())
            p == "/api/hermes/agentes" -> objeto("agentes" to agentes.map(::ficha))
            p.startsWith("/api/hermes/agentes/") -> { val a = agentes.find { it.id == p.split('/')[4] } ?: return null; if (p.endsWith("/parar")) { a.estado = "parado"; a.pede = false }; objeto("agente" to ficha(a), "ok" to true) }
            p.startsWith("/api/hermes/trabalhos/") -> { agentes.find { it.id == p.split('/')[4] }?.apply { estado = "parado"; pede = false }; objeto("ok" to true) }
            p.endsWith("/aprovacao") -> { agentes.find { p.contains("run_${it.id}/") }?.pede = false; objeto("ok" to true) }
            p.startsWith("/api/hermes/arquivos/") -> objeto("ok" to true)
            c == null -> null
            resto == "mensagens" -> objeto("conversa" to objeto("id" to c.id, "titulo" to c.titulo, "com" to "rami", "modo" to c.modo, "novidade" to c.mensagens.size), "mensagens" to c.mensagens.toList(), "arquivos" to c.arquivos.toList(), "trabalhos" to agentes.filter { it.pai == c.id }.map(::ficha)).also { Thread.sleep(leituraLenta) }
            resto == "execucoes" -> objeto(mapOf("execucoes" to listOfNotNull(c.run?.takeIf { c.aberto == null /* rascunho não aparece */ }?.let { objeto("run_id" to it, "conversa" to c.id, "criado" to System.currentTimeMillis(), "texto" to c.recebidas.lastOrNull().orEmpty(), "status" to "running", "modo" to "smart", "interno" to c.interno, "noticia" to c.interno) }), "novidade" to c.mensagens.size) + vivos(c.id))
            resto == "trabalhos" -> objeto("trabalhos" to agentes.filter { it.pai == c.id }.map(::ficha))
            resto == "acena" -> if (semNome) null else { c.perguntas += corpo!!.txt("texto"); objeto("acena" to c.acena(corpo.txt("texto"))) }
            resto == "enviar" && aceno(c, corpo)?.let { resposta -> ultimoAceno = resposta } != null -> ultimoAceno
            // já responde: entra na fila, como no servidor de verdade
            resto == "enviar" && c.run != null && filaDeVerdade -> umaVez(corpo) { corpos += corpo!!; c.recebidas += corpo.txt("texto"); objeto("run_id" to "fila_${c.id}_${c.recebidas.size}", "status" to "queued", "com" to "rami", "conversa" to c.id) }
            // conversa por voz: fica guardado, e só vira mensagem recebida quando ele confirma (src/rascunho.js)
            resto == "rascunho" && semNome -> null // o servidor de antes
            resto == "rascunho" -> { val r = "run_${c.id}_r${++n}"; c.rascunhos += corpo!!.txt("texto"); c.aberto = corpo; c.runAberto = r; c.eventos.clear(); c.run = r; objeto("run_id" to r, "status" to "started", "com" to "rami") }
            resto == "enviar" -> umaVez(corpo) { corpos += corpo!!; c.aberto?.let { a -> c.largados += a.txt("texto"); c.aberto = null }; c.interno = false; val t = corpo.txt("texto") + corpo["anexos"].lista().orEmpty().joinToString("") { "[[arquivo:${it.jsonPrimitive.content}]]" }; c.recebidas += t; fala(c, "dono", t); c.em = System.currentTimeMillis(); val r = "run_${c.id}_${c.recebidas.size}"; c.eventos.clear(); c.run = r; objeto("run_id" to r, "status" to "started", "com" to "rami", "conversa" to c.id) }
            resto == "arquivos" && m == "POST" -> objeto("id" to "arq_" + "x".repeat(18) + "%02d".format(++n), "nome" to java.net.URLDecoder.decode(e.requestHeaders.getFirst("x-nome"), "UTF-8"), "tipo" to "text/plain", "tamanho" to 3, "origem" to "dono", "criado" to 1).also { c.arquivos += it }
            resto == "arquivos" -> objeto("arquivos" to c.arquivos.toList())
            resto == "subagentes" -> objeto("abertas" to emptyList<Any>())
            resto == "modo" -> { c.modo = corpo!!.txt("modo"); objeto("ok" to true) }
            resto.isEmpty() && m == "DELETE" -> { convs.remove(c.id); objeto("ok" to true) }
            resto.isEmpty() -> { c.titulo = corpo!!.txt("titulo"); objeto("ok" to true) }
            else -> null
        }
    }
    private fun aoVivo(e: HttpExchange, run: String) {
        val c = convs.values.firstOrNull { it.run == run }; e.responseHeaders.add("content-type", "text/event-stream"); e.sendResponseHeaders(200, 0)
        val eu = Any(); c?.ouvinte = eu // o app religou: a ligação antiga não pode engolir o que é da nova
        runCatching { e.responseBody.use { s -> while (c != null) { val y = c.eventos.poll(200, TimeUnit.MILLISECONDS); if (c.ouvinte !== eu) { y?.let(c.eventos::addFirst); break }; val x = y ?: ": oi\n\n"; val acabou = "run.completed" in x || "run.failed" in x || "run.cancelled" in x; if (acabou) c.run = null; s.write(x.toByteArray()); s.flush(); if (acabou) break } } }
    }
    val servidor: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        createContext("/") { e ->
            val p = e.requestURI.path; val m = e.requestMethod; pedidos += "$m $p"; val b = e.requestBody.readBytes(); if (fora) return@createContext e.close()
            val preso = trava?.takeIf { p.startsWith("/api/hermes/envios/") || m != "GET" && (p.endsWith("/enviar") || p.endsWith("/orientar") || p == "/api/hermes/porta" || p == "/api/hermes/conversas") }; if (preso != null) { presos.incrementAndGet(); if (preso == Trava.ANTES) return@createContext }
            if (p.endsWith("/orientar")) { val o = lerJson(b.decodeToString()).obj()!!; val c = convs.values.first { it.run == p.split('/')[4] }; val d = aceno(c, o); if (d != null) { val t = d.toString().toByteArray(); e.responseHeaders.add("content-type", "application/json"); e.sendResponseHeaders(200, t.size.toLong()); return@createContext e.responseBody.use { it.write(t) } }; corpos += o; umaVez(o) { c.orientacoes += o.txt("texto"); objeto("ok" to true, "conversa" to c.id, "run_id" to c.run) } }
            Regex("^/api/hermes/execucoes/([^/]+)/eventos$").find(p)?.let { return@createContext aoVivo(e, it.groupValues[1]) }
            if (m == "GET") conteudos[p.substringAfter("/api/hermes/arquivos/", "")]?.let { t -> e.responseHeaders.add("content-type", "image/png"); e.sendResponseHeaders(200, t.size.toLong()); return@createContext e.responseBody.use { it.write(t) } }
            controle?.takeIf { p.startsWith("/api/controle") }?.let { c -> val (s, o) = c.responder(m, p + (e.requestURI.rawQuery?.let { q -> "?$q" } ?: ""), runCatching { lerJson(b.decodeToString()).obj() }.getOrNull()); val t = o.toString().toByteArray(); e.responseHeaders.add("content-type", "application/json"); e.sendResponseHeaders(s, t.size.toLong()); return@createContext e.responseBody.use { it.write(t) } }
            quadro?.invoke(m, p, runCatching { lerJson(b.decodeToString()).obj() }.getOrNull())?.let { (s, o) -> if (preso != null) return@createContext; val t = o.toString().toByteArray(); e.responseHeaders.add("content-type", "application/json"); e.sendResponseHeaders(s, t.size.toLong()); return@createContext e.responseBody.use { it.write(t) } }
            if (p.startsWith("/api/hermes/execucoes/") && p.substringAfterLast('/') in listOf("firmar", "largar", "parar")) {
                val id = p.split('/')[4]; val c = convs.values.firstOrNull { it.run == id || it.runAberto == id }; var s = 200
                when (p.substringAfterLast('/')) {
                    "firmar" -> { val a = c?.aberto; val nome = runCatching { lerJson(b.decodeToString()).obj()?.txt("id") }.getOrNull().orEmpty(); if (nome.isNotEmpty() && nomes.containsKey(nome)) Unit /* a mesma confirmação de novo */ else if (a == null || c.esqueceu) { s = 410; c?.run = null; c?.aberto = null } else { c.aberto = null; nome.takeIf { it.isNotEmpty() }?.let { nomes[it] = objeto("run_id" to id, "status" to "started", "com" to "rami", "conversa" to c.id) }; corpos += a; c.recebidas += a.txt("texto"); fala(c, "dono", a.txt("texto")); Thread.sleep(c.lentoParaFirmar) } }
                    "largar" -> if (c != null) { Thread.sleep(c.lentoParaLargar); if (c.aberto != null) { c.largados += c.aberto!!.txt("texto"); c.aberto = null; c.run = null } else if (c.agiu) s = 409 else { c.largados += c.recebidas.removeAt(c.recebidas.lastIndex); while (c.mensagens.isNotEmpty()) { if (c.mensagens.removeAt(c.mensagens.lastIndex).txt("papel") == "dono") break }; c.run = null } }
                    else -> if (c != null) { c.paradas++; if (c.run != null && c.id.startsWith("voz")) c.eventos.add(evento("run.cancelled")) }
                }
                if (p.endsWith("/firmar") && perderFirmar > 0) { perderFirmar--; return@createContext e.close() }
                val t = (if (s == 200) objeto("ok" to true) else objeto("error" to objeto("code" to (if (s == 409) "ja_agiu" else "rascunho_largado"), "message" to "não"))).toString().toByteArray(); e.responseHeaders.add("content-type", "application/json"); e.sendResponseHeaders(s, t.size.toLong()); return@createContext e.responseBody.use { it.write(t) }
            }
            val r = if (p.startsWith("/api/hermes/execucoes/") && !p.endsWith("/aprovacao") && !p.endsWith("/ja")) { val run = p.split('/')[4]; val viva = convs.values.any { it.run == run }; objeto("status" to if (viva) "running" else "completed", "mensagens" to emptyList<Any>()) }
                else runCatching { responder(m, p, runCatching { lerJson(b.decodeToString()).obj() }.getOrNull(), e) }.onFailure { it.printStackTrace() }.getOrNull()
            if (r == null && p.startsWith("/api/hermes/") && !p.startsWith("/api/hermes/mesa") && !p.startsWith("/api/hermes/envios/") && !p.endsWith("/ja") && !p.endsWith("/rascunho")) desconhecidos += "$m $p"
            if (preso != null) return@createContext
            if (p.endsWith("/enviar") && perderResposta > 0) { perderResposta--; return@createContext e.close() }
            val t = (r ?: objeto("error" to objeto("code" to "x", "message" to "sem isso no teste"))).toString().toByteArray(); e.responseHeaders.add("content-type", "application/json")
            e.sendResponseHeaders(if (r == null) (if (p.startsWith("/api/hermes/mesa") || p.startsWith("/api/hermes/envios/") || p.endsWith("/ja") || p.endsWith("/rascunho")) 404 /* o servidor de antes */ else 503) else 200, t.size.toLong()); e.responseBody.use { it.write(t) }
        }
        start(); System.setProperty("mv.teste", "http://127.0.0.1:${address.port}")
    }
}
