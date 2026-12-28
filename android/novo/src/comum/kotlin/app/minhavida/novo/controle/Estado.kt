package app.minhavida.novo.controle

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import java.io.File

/**
 * Os dados do Controle, um por processo. Cada ajuste tem o próprio estado: mudar um redesenha a linha dele e mais nada.
 * Mudar aparece na hora e volta atrás se o servidor recusar. Sem rede, as telas mostram a última leitura, guardada no aparelho, e nada muda:
 * um ajuste guardado para depois passaria a valer numa hora que ele não escolheu.
 */
@Stable class EstadoDoControle internal constructor(private val mv: Mv, private val arquivo: File) {
    private val e = mv.escopo
    /** id -> ajuste. O mapa só troca quando entra ou sai um ajuste. */
    private var mapa by mutableStateOf<Map<String, MutableState<Ajuste>>>(emptyMap())
    var hist by mutableStateOf<List<Mudanca>>(emptyList()); private set
    var histTem by mutableStateOf(false); private set
    var pedidos by mutableStateOf<List<JsonObject>>(emptyList()); private set
    /** Desde quando está pausado; 0 = andando. */
    var pausa by mutableLongStateOf(0); private set
    var reinicio by mutableStateOf(JsonObject(emptyMap())); private set
    private val partes = HashMap<String, MutableState<JsonObject?>>()
    var lidoEm by mutableLongStateOf(0); private set
    /** Por que a última leitura falhou. Vazio = a tela está em dia. */
    var erro by mutableStateOf(""); private set
    /** O Hermes não respondeu, mas o servidor do app sim. */
    var hermesFora by mutableStateOf(""); private set
    /** Ajustes com o caminho da mudança aberto na tela: ali já há Desfazer, e o aviso não repete. */
    internal val abertos = mutableStateListOf<String>()
    internal var acesa by mutableStateOf(""); private set
    /** O ajuste aberto na coluna da direita do computador: a linha dele fica marcada. */
    internal var aoLado by mutableStateOf("")
    /** Ele fechou a coluna da direita: ela não se abre mais sozinha até ele abrir de novo. */
    internal var fechouOLado = false
    private var apaga: Job? = null
    /** A linha que nasceu acende por 1,1 s, uma vez. */
    private fun acende(ch: String) { acesa = ch; apaga?.cancel(); apaga = e.launch { delay(1100); acesa = "" } }
    private var nLocal = 0L
    private val apelidos = HashMap<Long, String>()

    val temAjustes get() = mapa.isNotEmpty()
    fun aj(id: String): Ajuste? = mapa[id]?.value
    fun todos(): List<Ajuste> = mapa.values.map { it.value }
    fun ids(area: String): List<String> = Snapshot.withoutReadObservation { mapa.values.map { it.value } }.filter { it.area == area }.map { it.id }
    private fun parteViva(q: String) = partes.getOrPut(q) { mutableStateOf(null) }
    /** Uma leitura do servidor (skills, memoria, saude...), como veio. */
    fun parte(q: String): JsonObject? = parteViva(q).value

    private var guarda: Job? = null; private var geral: JsonObject? = null; private var histCru: List<JsonElement> = emptyList()
    private fun guardar() { guarda?.cancel(); guarda = e.launch { delay(600); val g = geral; val p = partes.filter { it.key != "avancado" }.mapNotNull { (k, v) -> v.value?.let { k to it } }.toMap(); val h = histCru; val em = lidoEm; if (g != null) withContext(Dispatchers.IO) { runCatching { arquivo.parentFile?.mkdirs(); val t = File(arquivo.path + ".novo"); t.writeText(objeto("em" to em, "geral" to g, "partes" to p, "hist" to h).toString()); t.renameTo(arquivo) } } } }

    /* ---------- falar com o servidor ---------- */
    class Perigo(val titulo: String, val texto: String, val botao: String) : Exception(titulo)
    /** Tudo em /api/controle. Mudar é uma vez só: um pedido que talvez tenha chegado não se repete sozinho. */
    suspend fun chamar(m: String, caminho: String, corpo: JsonObject? = null): JsonObject {
        val r = mv.http.pedir(m, "/api/controle$caminho", corpo?.toString() ?: if (m == "GET") null else "{}"); if (r.status == 401) throw SemSessao()
        if (r.status !in 200..299) { val x = r.corpo?.get("error").obj(); x?.get("perigo").obj()?.let { throw Perigo(it.txt("titulo"), it.txt("texto"), it.txt("botao")) }; throw ErroServidor(r.status, x?.txt("code").orEmpty(), x?.txt("message")?.ifEmpty { null } ?: "O servidor respondeu com erro ${r.status}.") }
        return r.corpo ?: JsonObject(emptyMap())
    }
    internal fun diz(x: Throwable): String = when (x) { is SemRede -> "Sem conexão. Nada mudou."; is ErroServidor -> x.message ?: "Não deu certo."; else -> "Não deu certo. Nada mudou." }

    private fun por(o: JsonObject?) { if (o == null) return; val l = o["ajustes"].lista().orEmpty().mapNotNull { it.obj() }.map(::lerAjuste); porAjustes(l, true); geral = o; hermesFora = o["hermes"].obj()?.takeIf { !it.sim("ok") }?.txt("motivo").orEmpty(); pausa = o["pausa"].obj()?.longo("em") ?: 0; reinicio = o["reinicio"].obj() ?: JsonObject(emptyMap()); pedidos = o["pedidos"].lista().orEmpty().mapNotNull { it.obj() } }
    /** Troca só o que mudou. O que ele está mexendo agora não é pisado por uma leitura que saiu antes. */
    private fun porAjustes(l: List<Ajuste>, inteiro: Boolean) { val antes = mapa; for (a in l) if (a.id !in indo) antes[a.id]?.let { if (it.value != a) it.value = a }; if (inteiro && l.isNotEmpty() && (l.size != antes.size || l.any { it.id !in antes })) mapa = l.associate { it.id to (antes[it.id] ?: mutableStateOf(it)) } }
    private fun porHist(l: List<JsonElement>, mais: Boolean) { histCru = l; val chegou = l.mapNotNull { it.obj() }.map { lerMudanca(it, apelidos[it.longo("n")] ?: "n${it.longo("n")}") }
        val aqui = indo.values.map { it.chave }; hist = hist.filter { it.n == 0L && it.chave in aqui } + chegou; histTem = mais } // a mudança que ainda está indo continua no topo

    private var lendo: Job? = null
    /** Lê o centro. Várias telas podem pedir ao mesmo tempo: vale uma leitura só. */
    suspend fun ler() { lendo?.takeIf { it.isActive }?.let { it.join(); return }; val j = e.launch { try { por(chamar("GET", "/")); lerHist(); erro = ""; lidoEm = System.currentTimeMillis(); guardar() } catch (x: CancellationException) { throw x } catch (x: Exception) { erro = if (x is SemRede) "Sem conexão." else x.message ?: "O Controle não respondeu." } }; lendo = j; j.join() }
    private suspend fun lerHist(limite: Int = maxOf(60, hist.size)) { val o = chamar("GET", "/historico?limite=${limite.coerceAtMost(200)}"); porHist(o["mudancas"].lista().orEmpty(), o.sim("mais")) }
    suspend fun maisHist() { if (!histTem || hist.size >= 200) return; runCatching { lerHist(hist.size + 60) } }
    /** Lê uma parte e devolve se deu certo. A leitura que falha deixa na tela a última. */
    suspend fun lerParte(q: String): Boolean = try { val o = chamar("GET", "/$q"); porAjustes(o["ajustes"].lista().orEmpty().mapNotNull { it.obj() }.map(::lerAjuste), false); if (parteViva(q).value != o) parteViva(q).value = o; erro = ""; guardar(); true } catch (x: CancellationException) { throw x } catch (x: Exception) { if (x is SemRede) erro = "Sem conexão." else if (parte(q) == null) erro = x.message.orEmpty(); false }
    internal fun mexeParte(q: String, f: (JsonObject) -> JsonObject): JsonObject? { val era = parteViva(q).value; if (era != null) parteViva(q).value = f(era); return era }
    internal fun voltaParte(q: String, era: JsonObject?) { parteViva(q).value = era }
    private fun JsonObject.longo(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L

    private val lidas = HashMap<String, Long>()
    /** Lê o que ainda não leu neste minuto: a visão geral mostra um pedaço de cada assunto sem pedir tudo a cada visita. */
    suspend fun lerSeVelho(vararg qs: String) { for (q in qs) if (System.currentTimeMillis() - (lidas[q] ?: 0) > 60_000 && lerParte(q)) lidas[q] = System.currentTimeMillis() }

    /* ---------- as chaves do Avançado ---------- */
    var chaves by mutableStateOf<List<Chave>>(emptyList()); private set
    var grupos by mutableStateOf<List<Pair<String, Int>>>(emptyList()); private set
    suspend fun lerChaves(): Boolean = try { val o = chamar("GET", "/avancado"); val (l, g) = withContext(Dispatchers.Default) { val c = o["chaves"].obj(); c?.get("chaves").lista().orEmpty().mapNotNull { it.obj() }.map(::lerChave) to c?.get("grupos").lista().orEmpty().mapNotNull { it.obj() }.map { it.id to it.longo("n").toInt() } }
        if (l.isNotEmpty()) { chaves = l; grupos = g }; porAjustes(o["ajustes"].lista().orEmpty().mapNotNull { it.obj() }.map(::lerAjuste), false); l.isNotEmpty() } catch (x: CancellationException) { throw x } catch (x: Exception) { if (x is SemRede) erro = "Sem conexão."; false }
    fun mudarChave(c: Casca, nome: String, v: JsonElement, confirmado: Boolean = false) { val x = chaves.find { it.chave == nome } ?: return; if (x.valor == v) return; fun poe(y: Chave) { chaves = chaves.map { if (it.chave == nome) y else it } }; poe(x.com(v))
        e.launch { try { val n = chamar("PUT", "/ajuste/$nome", objeto("valor" to v, "de" to x.valor, "confirmado" to confirmado)).longo("n"); c.aviso("Guardado: ${emTexto(v)}.", desfazer = if (n > 0) ({ desfazer(c, n) }) else null); runCatching { lerHist() }; acende(hist.firstOrNull()?.chave.orEmpty()) }
            catch (p: Perigo) { poe(x); pergunta(c, p) { mudarChave(c, nome, v, true) } } catch (y: CancellationException) { throw y } catch (y: Exception) { poe(x); c.aviso(diz(y)) } } }

    /* ---------- mudar um ajuste ---------- */
    private class Indo(var era: Ajuste) { var chave = ""; var vez = 0; val fila = Mutex() }
    private val indo = HashMap<String, Indo>()
    // depois de tudo o que ele usa: a leitura guardada passa pelos mesmos caminhos da que vem do servidor
    init { runCatching { lerJson(arquivo.readText()).obj() }.getOrNull()?.let { o -> por(o["geral"].obj()); o["partes"].obj()?.forEach { (k, v) -> parteViva(k).value = v.obj() }; lidoEm = o.longo("em"); hist = o["hist"].lista().orEmpty().mapNotNull { it.obj() }.map { lerMudanca(it) } } }
    /** id -> 1 se o último valor subiu, -1 se desceu: diz para que lado o número rola. */
    internal val lado = HashMap<String, Int>()

    /** Muda na tela já e grava em seguida. Toques seguidos no contador viram um pedido só. */
    fun mudar(c: Casca, id: String, v: JsonElement, confirmado: Boolean = false, espera: Long = 0) {
        val est = mapa[id] ?: return; val a = est.value; if (!a.muda) { c.aviso(a.fixo.ifEmpty { "O Hermes não respondeu. Nada mudou." }); return }; if (a.valor == v && !confirmado) return
        lado[id] = if (a.tipo == "num" && ((v as? JsonPrimitive)?.doubleOrNull ?: 0.0) < a.numero) -1 else 1
        val x = indo.getOrPut(id) { Indo(a) }; val vez = ++x.vez; est.value = x.era.com(v)
        // a linha entra no histórico no mesmo instante; o número dela chega com a resposta
        if (x.chave.isEmpty()) x.chave = "l${++nLocal}"; val ch = x.chave; val nova = Mudanca(0, ch, System.currentTimeMillis(), "ajuste", id, a.nome, x.era.texto, est.value.texto, "dono", "", a.vale, a.valeTexto, 0, a.vale !in "H?", false, false, false)
        val resto = hist.filter { it.chave != ch }; if (est.value.valor != x.era.valor) { hist = listOf(nova) + resto; acende(ch) } else hist = resto
        e.launch { if (espera > 0) delay(espera); if (x.vez != vez) return@launch
            // um pedido por vez neste ajuste: quem toca enquanto o anterior grava parte do valor que ele deixou
            x.fila.withLock { if (x.vez != vez) return@withLock; if (x.era.valor == v && !confirmado) { indo.remove(id); return@withLock }
                try {
                    val r = chamar("PUT", "/ajuste/$id", objeto("valor" to v, "de" to x.era.valor, "confirmado" to confirmado)); val veio = r["ajuste"].obj()?.let(::lerAjuste); if (x.vez != vez) { if (veio != null) x.era = veio; return@withLock }
                    val n = r.longo("n"); if (n > 0) apelidos[n] = ch; indo.remove(id); if (veio != null) est.value = veio; val fica = est.value
                    hist = hist.map { if (it.chave == ch) it.copy(n = n, desfaz = n > 0) else it }; if (id !in abertos) c.aviso("${a.nome}: ${fica.texto}. ${if (fica.espera != null) fraseVale(a) else if (a.vale == "?") "Gravado" else "Já vale"}.", desfazer = if (n > 0) ({ desfazer(c, n) }) else null)
                    runCatching { lerHist() }; guardar()
                } catch (p: Perigo) { if (x.vez == vez) { desiste(id, x, ch); pergunta(c, p) { mudar(c, id, v, true) } } }
                catch (y: CancellationException) { throw y }
                catch (y: Exception) { if (x.vez == vez) { desiste(id, x, ch); c.aviso(diz(y)); if ((y as? ErroServidor)?.codigo == "mudou_antes") runCatching { ler() } } } }
        }
    }
    private fun desiste(id: String, x: Indo, ch: String) { indo.remove(id); lado[id] = -(lado[id] ?: 1); mapa[id]?.value = x.era; hist = hist.filter { it.chave != ch } }
    fun somar(c: Casca, id: String, d: Int) { val a = aj(id) ?: return; val v = (a.numero + a.passo * d).coerceIn(a.min, a.max); if (v != a.numero) mudar(c, id, if (v == Math.rint(v)) JsonPrimitive(v.toLong()) else JsonPrimitive(v), espera = 420) }
    fun padrao(c: Casca, id: String) { aj(id)?.let { mudar(c, id, it.padrao) } }
    /** O que é perigoso pergunta antes. Desistir deixa tudo como está. */
    internal fun pergunta(c: Casca, p: Perigo, sim: () -> Unit) = c.confirmaPerigo(p.titulo, p.texto, p.botao.ifEmpty { "Continuar" }, sim)

    fun desfazer(c: Casca, n: Long, confirmado: Boolean = false) { val h = hist.find { it.n == n }; val id = h?.ajuste.orEmpty()
        e.launch { try { val era = hist; hist = hist.map { if (it.n == n) it.copy(desfeita = true, desfaz = false) else it }
            try { chamar("POST", "/historico/$n/desfazer", objeto("confirmado" to confirmado)) } catch (x: Exception) { hist = era; throw x }
            if (id.isNotEmpty() && mapa[id] != null) { lado[id] = -1; chamar("GET", "/ajuste/$id")["ajuste"].obj()?.let { mapa[id]?.value = lerAjuste(it) }; if (id !in abertos) c.aviso("${aj(id)?.nome} voltou para ${minuscula(aj(id)?.texto.orEmpty())}.", ms = 2600) } else c.aviso("Voltou ao que era.", ms = 2200)
            lerHist(); acende(hist.firstOrNull()?.chave.orEmpty()); when (h?.tipo) { "agendada" -> lerParte("agendadas"); "memoria", "texto" -> lerParte("memoria"); "skill" -> lerParte("skills"); "conexao" -> lerParte("conexoes"); "chave" -> lerChaves() }; guardar()
        } catch (p: Perigo) { pergunta(c, p) { desfazer(c, n, true) } } catch (x: CancellationException) { throw x } catch (x: Exception) { c.aviso(diz(x)) } }
    }

    /* ---------- as outras ações ---------- */
    /**
     * Faz e oferece Desfazer. antes: muda a parte na tela já e volta se falhar. aviso: o que dizer quando deu certo (vazio = nada).
     */
    fun fazer(c: Casca, m: String, caminho: String, corpo: JsonObject? = null, parte: String = "", aviso: (JsonObject) -> String = { "" }, antes: ((JsonObject) -> JsonObject)? = null, falhou: () -> Unit = {}, feito: (JsonObject) -> Unit = {}) { val era = if (antes != null && parte.isNotEmpty()) mexeParte(parte, antes) else null
        e.launch { try { val r = chamar(m, caminho, corpo); val n = r.longo("n"); aviso(r).ifEmpty { null }?.let { c.aviso(it, desfazer = if (n > 0) ({ desfazer(c, n) }) else null) }; feito(r); if (n > 0) { runCatching { lerHist() }; acende(hist.firstOrNull()?.chave.orEmpty()) }; if (parte.isNotEmpty()) lerParte(parte) }
        catch (p: Perigo) { if (era != null) voltaParte(parte, era); falhou(); pergunta(c, p) { fazer(c, m, caminho, JsonObject(corpo.orEmpty() + ("confirmado" to JsonPrimitive(true))), parte, aviso, antes, falhou, feito) } }
        catch (x: CancellationException) { throw x } catch (x: Exception) { if (era != null) voltaParte(parte, era); falhou(); c.aviso(diz(x)) } }
    }
    fun responder(c: Casca, id: String, sim: Boolean) { val era = pedidos; pedidos = pedidos.filter { it.id != id }; e.launch { try { chamar("POST", "/pedidos/$id", objeto("resposta" to if (sim) "sim" else "nao")); ler(); c.aviso(if (sim) "Mudou." else "Ela não vai mudar isso.", ms = 2600) } catch (x: CancellationException) { throw x } catch (x: Exception) { pedidos = era; c.aviso(diz(x)); if (x is ErroServidor) runCatching { ler() } } } }
    fun pausar(c: Casca, sim: Boolean) { val era = pausa; pausa = if (sim) System.currentTimeMillis() else 0; e.launch { try { chamar("POST", "/pausa", objeto("ligar" to sim)); if (sim) c.aviso("Tudo pausado. Quem já trabalha termina.", desfazer = { pausar(c, false) }); runCatching { lerHist() } } catch (x: CancellationException) { throw x } catch (x: Exception) { pausa = era; c.aviso(diz(x)) } } }
    fun reiniciar(c: Casca, quando: String, confirmado: Boolean = false, aoPerigo: ((Perigo) -> Unit)? = null) { e.launch { try { reinicio = chamar("POST", "/reinicio", objeto("quando" to quando, "confirmado" to confirmado))["reinicio"].obj() ?: reinicio } catch (p: Perigo) { if (aoPerigo != null) aoPerigo(p) else pergunta(c, p) { reiniciar(c, quando, true) } } catch (x: CancellationException) { throw x } catch (x: Exception) { c.aviso(diz(x)) } } }
    fun desistirReinicio(c: Casca) { e.launch { try { reinicio = chamar("DELETE", "/reinicio")["reinicio"].obj() ?: JsonObject(emptyMap()) } catch (x: CancellationException) { throw x } catch (x: Exception) { c.aviso(diz(x)) } } }
    /** A agendada que ele mandou rodar agora, até o resultado chegar. */
    var rodando by mutableStateOf(""); private set
    fun rodarAgendada(c: Casca, id: String, nome: String, pronto: () -> Unit) { if (rodando.isNotEmpty()) return; rodando = id; val q = "agendadas/$id/vezes"; fun ultima() = parte(q)?.get("vezes").lista()?.firstOrNull().obj()
        e.launch { try { lerParte(q); val era = ultima()?.longo("em") ?: 0; chamar("POST", "/agendadas/$id/rodar"); runCatching { lerHist() }; var n = 0; while (n++ < 200 && (ultima()?.longo("em") ?: 0) <= era) { delay(3000); lerParte(q) }
        if ((ultima()?.longo("em") ?: 0) > era) { pronto(); if (c.folhaAtual == null) c.aviso("$nome: ${ultima()?.txt("contou").orEmpty().ifEmpty { "terminou" }}") } else c.aviso("$nome ainda está rodando. O resultado aparece aqui."); lerParte("agendadas") } catch (x: CancellationException) { throw x } catch (x: Exception) { c.aviso(diz(x)) } finally { rodando = "" } } }
    /** copiando, pronta, falhou ou vazio. */
    var copia by mutableStateOf(""); private set
    fun copiar(c: Casca) { if (copia == "copiando") return; copia = "copiando"; e.launch { try { chamar("POST", "/copia"); var n = 0; while (n++ < 600) { delay(2000); val f = runCatching { chamar("GET", "/copia").txt("fase") }.getOrDefault("copiando"); if (f != "copiando") { copia = f; break } }; lerParte("saude"); runCatching { lerHist() }; c.aviso(if (copia == "pronta") "Cópia feita e conferida." else "A cópia não terminou.") } catch (x: CancellationException) { throw x } catch (x: Exception) { copia = ""; c.aviso(diz(x)) } } }
    /** A volta foi vista: o cartão some. O servidor continua lembrando dela no histórico. */
    var reinicioVisto by mutableLongStateOf(0L); private set
    fun fecharReinicio() { reinicioVisto = reinicio.longo("fim").coerceAtLeast(1) }
    val fase: String get() { val f = reinicio.txt("fase"); return if (f in setOf("voltou", "falhou") && (reinicio.longo("fim") <= reinicioVisto || System.currentTimeMillis() - reinicio.longo("fim") > 10 * 60_000)) "nenhum" else f.ifEmpty { "nenhum" } }
    /** Um passo do reinício, enquanto alguém olha. O servidor some por uns segundos no meio: isso não é erro. */
    internal suspend fun andar() { val era = fase; runCatching { reinicio = chamar("GET", "/reinicio")["reinicio"].obj() ?: reinicio }; if (era != fase && fase == "voltou") { runCatching { ler() } } }

    companion object { @Volatile private var unico: EstadoDoControle? = null
        /** Para a busca do app, que não tem tela: o que já foi lido, ou nada. */
        internal fun agora() = unico
        fun de(mv: Mv, pasta: File): EstadoDoControle = unico?.takeIf { it.mv === mv } ?: synchronized(this) { unico?.takeIf { it.mv === mv } ?: EstadoDoControle(mv, File(pasta, "controle.json")).also { unico = it } } }
}
/** O Controle desta conta. A primeira tela que o usa lê do aparelho; quem abre a área pede a leitura nova. */
@Composable fun controle(): EstadoDoControle { val mv = LocalMv.current; val c = androidx.compose.ui.platform.LocalContext.current; return remember(mv) { EstadoDoControle.de(mv, c.filesDir) } }
