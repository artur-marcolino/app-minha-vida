package app.minhavida.novo.notas

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.core.content.edit
import app.minhavida.dados.*
import app.minhavida.novo.agenda.Feito
import app.minhavida.novo.agenda.aoFecharOPrograma
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.WeakHashMap

/* As Notas por trás das telas, uma por app: a lista, os grupos, as imagens e o pedido à Rami. Tudo o que muda aparece na hora, fica no aparelho e devolve a volta. */

internal const val SEM_GRUPO = "-"
@Stable internal class NotasViva private constructor(val mv: Mv, val ctx: Context) {
    /** Grupo aberto: vazio = todas. Fica lembrado. */
    var filtro by mutableStateOf(mv.prefs.getString("novo.notas.grupo", "").orEmpty()); private set
    fun filtra(g: String) { filtro = g; mv.prefs.edit { putString("novo.notas.grupo", g) } }
    /** De onde saiu a nota que está abrindo. */
    var saiuDe: SaiuDe? = null
    /** O que a tela faz ao chegar (abrir, focar) só vale uma vez, mesmo que ela se refaça. */
    private val feitas = HashSet<String>(); fun umaVez(t: TelaViva) = feitas.add(t.chave + t.p)
    val procuradas = mutableStateListOf<String>()
    fun procurou(q: String) { if (q.isBlank()) return; procuradas.remove(q); procuradas.add(0, q); while (procuradas.size > 4) procuradas.removeAt(4) }
    val semRede get() = mv.sincronia.situacao.value == Situacao.SEM_REDE

    // a última frase é guardada quando a tela sai, depois de o programa já ter mandado o que faltava: sem isto ela só subia na próxima abertura
    init { aoFecharOPrograma { if (mv.sincronia.pendentes.value > 0) runBlocking { withTimeoutOrNull(5000) { mv.rodarSincronia() } } } }

    /* ---------- imagens ---------- */
    private val pasta = File(ctx.filesDir, "notas-imagens").apply { mkdirs() }; val rascunho = File(ctx.cacheDir, "notas")
    val imagens = ImagensNotas(object : RedeImagens {
        override suspend fun mandar(id: String, bytes: ByteArray) = mv.http.mandar("PUT", "/api/notas/imagens/$id", bytes.toRequestBody("image/jpeg".toMediaType())).status
        override suspend fun buscar(id: String): ByteArray? = withContext(Dispatchers.IO) { try { mv.http.cliente.newCall(Request.Builder().url(mv.http.url("/api/notas/imagens/$id")).build()).esperar().use { r -> if (r.isSuccessful) r.body.bytes() else if (r.code == 404) null else throw SemRede() } } catch (e: IOException) { throw SemRede(e) } }
    }, object : ArquivosImagem {
        private fun f(id: String) = File(pasta, "$id.jpg"); override fun ler(id: String) = f(id).takeIf { it.exists() }?.readBytes(); override fun apagar(id: String) { f(id).delete() }; override fun todos() = pasta.list().orEmpty().filter { it.endsWith(".jpg") }.map { it.removeSuffix(".jpg") }
        override fun gravar(id: String, bytes: ByteArray) { val t = File(pasta, "$id.parte"); t.writeBytes(bytes); trocarArquivo(t, f(id)) }
    }, ArmazemArquivos(File(ctx.filesDir, "notas-fila")))
    /** Sobe a cada foto nova e quando a rede volta. */
    var chegaram by mutableIntStateOf(0); private set
    suspend fun mandarImagens(): Boolean { if (!mv.logadoAgora) return imagens.esperando.isEmpty(); val r = try { withContext(Dispatchers.IO) { imagens.enviar() } } catch (_: SemSessao) { return imagens.esperando.isEmpty() }; if (r.isNotEmpty()) mv.avisar(if (r.size == 1) "O servidor não aceitou uma foto. Ela ficou só neste aparelho." else "O servidor não aceitou ${r.size} fotos. Elas ficaram só neste aparelho."); chegaram++; return imagens.esperando.isEmpty() }
    /** Guarda a foto e devolve a linha dela para o texto. Nulo: não é uma imagem que se leia. */
    suspend fun guardarFoto(b: ByteArray): String? { val i = withContext(Dispatchers.IO) { prepararImagem(b, rascunho)?.let { (x, m) -> novaImagem(m.width, m.height).also { imagens.guardar(it, x) } } } ?: return null; mv.escopo.launch { if (!mandarImagens()) fotosSobemDepois(ctx) }; return i.linha() }
    suspend fun lerUri(u: Uri): ByteArray? = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } }.getOrNull() }

    init { ESTE_APARELHO = if (NO_COMPUTADOR) "computador" else "celular"; mv.escopo.launch { var antes = Situacao.PARADA; mv.sincronia.situacao.collect { s -> if (s == Situacao.PARADA && antes != s && imagens.esperando.isNotEmpty()) launch { mandarImagens() }; antes = s } } }
    private fun lista() = mv.sincronia.docs.value["notes"]?.get("items").lista().orEmpty().filterIsInstance<JsonObject>()
    fun nota(id: String): JsonObject? = lista().find { it.id == id }
    /** De vez em quando, tira do aparelho as fotos que nota nenhuma usa. */
    fun arrumar() = mv.escopo.launch(Dispatchers.IO) { val d = mv.sincronia.docs.value; if (d["notes"] != null) runCatching { imagens.arrumar(lista(), d["propostas"]?.get("items").lista().orEmpty().filterIsInstance<JsonObject>()) } }

    /* ---------- mudar ---------- */
    /** Muda a lista de notas e devolve a volta, que só toca no que esta mudança tocou. */
    private fun mexe(f: (List<JsonObject>) -> List<JsonObject>): Feito { var antes = emptyList<JsonObject>(); var depois = emptyList<JsonObject>(); mv.mudarItens("notes") { l -> antes = l; f(l).also { depois = it } }
        val a = antes.associateBy { it.id }; val d = depois.associateBy { it.id }; val m = (a.keys + d.keys).filter { a[it] != d[it] }.toSet()
        return Feito(d.keys - a.keys) { mv.mudarItens("notes") { l -> val r = l.filter { it.id !in m || it.id in a }.map { x -> if (x.id !in m) x else a.getValue(x.id).let { era -> val foi = d[x.id]; if (foi == null || x == foi) era else JsonObject(x + era.filterKeys { k -> era[k] != foi[k] } - (foi.keys - era.keys)) } }.toMutableList()
            for (id in m) { val x = a[id] ?: continue; if (r.none { it.id == id }) r.add(antes.indexOf(x).coerceIn(0, r.size), x) }; r } } }
    fun nova(titulo: String, corpo: String, grupo: String): Pair<String, Feito> { val id = novoId(); return id to mexe { listOf(objeto("id" to id, "title" to titulo, "body" to corpo, "pinned" to false, "grp" to grupo.ifEmpty { null }, "updated" to System.currentTimeMillis())) + it } }
    fun fixa(n: JsonObject): Feito = mexe { l -> l.map { if (it.id == n.id) it.com("pinned" to !n.sim("pinned")) else it } }
    fun poeNoGrupo(id: String, g: String): Feito = mexe { l -> l.map { if (it.id == id) it.com("grp" to g.ifEmpty { null }) else it } }
    fun apaga(id: String): Feito = mexe { l -> l.filter { it.id != id } }
    fun duplica(n: JsonObject): Pair<String, Feito> { val id = novoId(); return id to mexe { l -> val i = l.indexOfFirst { it.id == n.id }; l.toMutableList().apply { add(i.coerceAtLeast(0), n.com("id" to id, "title" to (n.txt("title").ifBlank { "Sem título" } + " (cópia)"), "pinned" to false, "conf" to null, "updated" to System.currentTimeMillis())) } } }
    fun resolve(id: String, c: ConflitoNota, q: Escolha): Feito = mexe { l -> l.map { n -> if (n.id != id) n else conflitosDaNota(n).find { it.a == c.a && it.b == c.b }?.let { resolverConflito(n, it, q, System.currentTimeMillis()) } ?: n } }

    fun criaGrupo(nome: String): String { val id = novoId(); mv.mudarDoc("notes") { d -> d.com("groups" to JsonArray(d["groups"].lista().orEmpty() + objeto("id" to id, "name" to nome, "color" to "cyan", "ord" to gruposEmOrdem(d).size))) }; return id }
    private fun mudaGrupo(id: String, f: (JsonObject) -> JsonObject) = mv.mudarDoc("notes") { d -> d.com("groups" to JsonArray(d["groups"].lista().orEmpty().map { g -> g.obj()?.takeIf { it.id == id }?.let(f) ?: g })) }
    fun renomeia(g: JsonObject, nome: String): () -> Unit { mudaGrupo(g.id) { it.com("name" to nome) }; return { mudaGrupo(g.id) { it.com("name" to g.txt("name")) } } }
    /** As notas ficam, sem grupo. */
    fun apagaGrupo(g: JsonObject): () -> Unit { var eram = emptySet<String>(); val era = filtro; mv.mudarDoc("notes") { d -> eram = d["items"].lista().orEmpty().mapNotNull { it.obj() }.filter { it.txt("grp") == g.id }.map { it.id }.toSet(); apagarGrupo(d, g.id) }; if (filtro == g.id) filtra(""); return { mv.mudarDoc("notes") { devolverGrupo(it, g, eram) }; filtra(era) } }
    fun arruma(ids: List<String>) = mv.mudarDoc("notes") { arrumarGrupos(it, ids) }

    /* ---------- pedir à Rami ---------- */
    class Resposta(val diz: String, val proposta: Boolean, val falhou: Boolean = false)
    /** Manda o pedido e espera. Cancelar a corrotina desiste no servidor. Lança SemRede. */
    suspend fun pede(nota: String, titulo: String, corpo: String, pedido: String): Resposta { val id = novoId(); var acabou = false
        try { mv.http.api("POST", "/api/notas/pedir", objeto("id" to id, "nota" to nota, "titulo" to titulo, "corpo" to corpo, "pedido" to pedido)); var falhas = 0
            while (true) { delay(1000); val r = try { mv.http.api("GET", "/api/notas/pedir/$id").also { falhas = 0 } } catch (e: SemRede) { if (++falhas > 8) throw e; continue }
                when (r.txt("estado")) { "pronta" -> { acabou = true; val p = r["proposta"]?.toString() != "false"; if (p) withContext(Dispatchers.IO) { mv.rodarSincronia() }; return Resposta(r.txt("diz"), p) }; "falhou" -> { acabou = true; return Resposta(r.txt("motivo").ifEmpty { "Não consegui desta vez." }, false, true) } } }
        } catch (e: ErroServidor) { acabou = true; return Resposta(e.message ?: "Não consegui desta vez.", false, true) } finally { if (!acabou) mv.escopo.launch { runCatching { mv.http.api("DELETE", "/api/notas/pedir/$id") } } } }
    /** Um pedido em andamento, por nota: sair da nota não o cancela, e a proposta espera por ele. resposta nula: sem conexão. */
    class Respondeu(val pedido: String, val resposta: Resposta?)
    val pedidos = mutableStateMapOf<String, Job>(); val respostas = mutableStateMapOf<String, Respondeu>()
    fun pedir(nota: String, titulo: String, corpo: String, x: String) { if (pedidos[nota] != null) return
        pedidos[nota] = mv.escopo.launch { val r = try { Respondeu(x, pede(nota, titulo, corpo, x)) } catch (_: SemRede) { Respondeu(x, null) } catch (_: SemSessao) { Respondeu(x, Resposta("Entre na sua conta para pedir.", false, true)) }; pedidos.remove(nota); respostas[nota] = r } }
    fun desiste(nota: String) { pedidos.remove(nota)?.cancel() }
    fun proposta(nota: String) = propostaDaNota(mv.sincronia.docs.value["propostas"]?.get("items").lista().orEmpty().mapNotNull { it.obj() }, nota)
    /** Aceita: devolve como desfazer. */
    fun aceita(p: Proposta): () -> Unit { val era = nota(p.nota); val item = mv.sincronia.docs.value["propostas"]?.get("items").lista().orEmpty().mapNotNull { it.obj() }.find { it.id == p.id }; val f = mexe { aceitarProposta(it, p, System.currentTimeMillis()) }; recusa(p); return { if (era != null) f.volta(); if (item != null) mv.mudarItens("propostas") { l -> if (l.any { it.id == item.id }) l else l + item } } }
    fun recusaComVolta(p: Proposta): () -> Unit { val item = mv.sincronia.docs.value["propostas"]?.get("items").lista().orEmpty().mapNotNull { it.obj() }.find { it.id == p.id }; recusa(p); return { if (item != null) mv.mudarItens("propostas") { l -> if (l.any { it.id == item.id }) l else l + item } } }
    fun recusa(p: Proposta) = mv.mudarItens("propostas") { l -> l.filter { it.id != p.id } }

    companion object { private val vivas = WeakHashMap<Mv, NotasViva>(); @Synchronized fun de(mv: Mv, ctx: Context): NotasViva = vivas.getOrPut(mv) { NotasViva(mv, ctx.applicationContext) } }
}

/** Tudo o que as telas mostram. Só se refaz quando algo muda. */
@Immutable internal class Caderno(val viva: NotasViva, val notas: List<JsonObject>, val grupos: List<JsonObject>, private val propostas: List<JsonObject>, val hoje: LocalDate, val semRede: Boolean, val soAqui: Set<String>, val carregando: Boolean) {
    fun nota(id: String) = notas.find { it.id == id }; fun grupo(id: String) = grupos.find { it.id == id }; fun nomeDoGrupo(n: JsonObject) = grupo(n.txt("grp"))?.txt("name").orEmpty()
    fun proposta(nota: String) = propostaDaNota(propostas, nota)
    val filtro = viva.filtro.let { f -> if (f.isEmpty() || f == SEM_GRUPO || grupo(f) != null) f else "" }
    /** Fixadas primeiro, depois da mais nova para a mais velha. */
    val vistas: List<JsonObject> by lazy(LazyThreadSafetyMode.NONE) { ordenarNotas(notas.filter { n -> filtro.isEmpty() || if (filtro == SEM_GRUPO) grupo(n.txt("grp")) == null else n.txt("grp") == filtro }) }
    val temSolta = grupos.isNotEmpty() && notas.any { grupo(it.txt("grp")) == null }
    /** O grupo em que uma nota nova entra. */
    val grupoNovo get() = if (filtro == SEM_GRUPO) "" else filtro
}
@Composable internal fun oCaderno(): Caderno { val mv = LocalMv.current; val viva = NotasViva.de(mv, androidx.compose.ui.platform.LocalContext.current); val d = doc("notes"); val ps = itens("propostas"); val hoje = hojeAgora(); val s by mv.sincronia.situacao.collectAsState(); val f = viva.filtro; val pend by mv.sincronia.pendentes.collectAsState(); val rede = s == Situacao.SEM_REDE
    return remember(d, ps, hoje, rede, f, pend) { Caderno(viva, d?.get("items").lista().orEmpty().filterIsInstance<JsonObject>().filter { it.id.isNotEmpty() }, gruposEmOrdem(d), ps, hoje, rede, if (pend > 0) mv.sincronia.porSubir("notes") else emptySet(), d == null && mv.logadoAgora && !rede) } }

/** O que a busca do app acha nas Notas. */
internal fun achadosDasNotas(texto: String): List<Achado> { val mv = Mv.vivo ?: return emptyList(); val d = mv.sincronia.docs.value["notes"]; val l = d?.get("items").lista().orEmpty().filterIsInstance<JsonObject>(); val gs = gruposEmOrdem(d); val hoje = mv.hoje.value
    return procurarNotas(l, texto).map { a -> Achado(Icone.note, a.nota.txt("title").ifBlank { "Sem título" }, a.trecho.ifEmpty { grupoDe(a.nota, gs)?.txt("name") ?: "Notas" }, quandoDaNota(a.nota.longo("updated"), hoje)) { c -> abrirNota(c, a.nota.id, texto) } } }
internal fun abrirNota(c: Casca, id: String, q: String = "", de: Origem? = null) { if (c.noPc) c.trocar("notas/inicio", "abre" to id, "q" to q.ifEmpty { null }) else { if (c.topo?.def?.id != "notas/inicio") c.trocar("notas/inicio"); c.ir("notas/nota", "id" to id, "q" to q.ifEmpty { null }, de = de) } }

/**
 * Uma nota aberta: o que está sendo escrito e o que já se sabe guardado (base). Grava sozinha 0,7 s depois da última tecla, ao sair e quando o app sai da frente.
 * Só o que mudou em relação à base é gravado, juntado com o que estiver no aparelho na hora: mudança de outro aparelho nunca some em silêncio.
 */
@Stable internal class NotaAberta(val viva: NotasViva, val id: String, private val nova: Boolean, private val grupo: String, corpo0: String, private val escopo: CoroutineScope) {
    private val mv = viva.mv; private var ultima: JsonObject? = viva.nota(id); private var baseT = ultima?.txt("title").orEmpty(); private var baseC = ultima?.txt("body") ?: ""
    val titulo = TextFieldState(baseT); val e = Escrita(ultima?.let(::ler) ?: lerCorpo(corpo0)); var apagada = false; private var timer: Job? = null
    /** "escrevendo", "guardada agora" ou vazio (a tela diz quando foi). */
    var estado by mutableStateOf(""); private set
    var existiu = ultima != null; private set
    private fun ler(n: JsonObject) = lerCorpo(n.txt("body"), conflitosDaNota(n).map { it.inicio until it.fim })
    val vazia get() = titulo.text.isBlank() && e.corpo.md().isBlank()
    private val pendente get() = titulo.text.toString() != baseT || e.corpo.md() != baseC

    init { e.aoMudar = ::mudou }
    /** Uma letra a mais no título. */
    fun tituloMudou() { if (titulo.text.toString() != baseT) mudou() }
    /** Apagada em outro aparelho: volta, como estava aqui. */
    fun mantem() { val n = ultima ?: return; mv.mudarItens("notes") { l -> if (l.any { it.id == id }) l else listOf(n.com("title" to titulo.text.toString().trim(), "body" to e.corpo.md(), "updated" to System.currentTimeMillis())) + l } }
    fun mudou() { if (apagada) return; estado = "escrevendo"; timer?.cancel(); timer = escopo.launch { delay(700); confere(); guarda() } }
    private var visto = 0L
    /** Antes de gravar, vê se a conta já tem outra versão: vista antes, a mudança é juntada linha por linha. Sem rede não espera mais que 1,5 s. */
    private suspend fun confere() { if (viva.semRede || System.currentTimeMillis() - visto < 3000) return; val j = mv.escopo.launch(Dispatchers.IO) { mv.rodarSincronia() }; if (withTimeoutOrNull(1500) { j.join() } != null) visto = System.currentTimeMillis() }
    /** Põe no aparelho agora. Devolve false se não havia o que guardar. */
    fun guarda(): Boolean { timer?.cancel(); if (apagada || !pendente) { if (estado == "escrevendo") estado = ""; return false }; val t = titulo.text.toString().trim(); val c = e.corpo.md()
        // apagada em outro aparelho enquanto era escrita: volta, com o que foi escrito
        val seNova = ultima ?: if (nova) objeto("pinned" to false, "grp" to grupo.ifEmpty { null }) else return false
        var g: Gravada? = null; val agora = System.currentTimeMillis(); mv.mudarItens("notes") { l -> gravarNota(l, id, baseT, baseC, t, c, agora, seNova).also { g = it }.itens }
        val r = g!!; val n = r.itens.find { it.id == id } ?: return false; ultima = n; existiu = true; baseT = titulo.text.toString().let { if (it.trim() == r.titulo) it else r.titulo }; baseC = r.corpo
        if (baseT != titulo.text.toString()) poeTitulo(r.titulo); if (r.corpo != c) e.adota(ler(n)); if (r.conflito) mv.avisar("Esta nota mudou em outro aparelho. Escolha qual versão fica.")
        estado = "guardada agora"; timer = escopo.launch { delay(2600); if (estado == "guardada agora") estado = "" }; return true }
    private fun poeTitulo(t: String) { if (titulo.text.toString() != t) titulo.setTextAndPlaceCursorAtEnd(t) }
    /** A nota como está guardada agora: mudou por fora, ou por um botão desta tela (aceitar, resolver, desfazer). */
    fun chegou(n: JsonObject?, comVolta: Boolean = false) { if (n == null) return; existiu = true; val t = n.txt("title"); val c = n.txt("body"); val era = ultima; ultima = n; if (t == baseT.trim() && c == baseC && era?.get("conf") == n["conf"]) return
        if (pendente) { guarda(); return }; baseT = t; baseC = c; poeTitulo(t); val novo = ler(n); if (novo.md() != e.corpo.md() || novo.linhas.count { it.tipo == Tipo.OBJ } != e.corpo.linhas.count { it.tipo == Tipo.OBJ }) e.adota(novo, comVolta) }
    /** Ao sair: grava na hora; a nota que nasceu aqui e ficou vazia é descartada. */
    fun sai() { if (apagada) return; guarda(); timer?.cancel(); if (nova && ultima != null && vazia) mv.mudarItens("notes") { l -> l.filterNot { it.id == id && it.txt("title").isBlank() && it.txt("body").isBlank() } } }
    fun apaga(): Feito { guarda(); apagada = true; timer?.cancel(); return viva.apaga(id) }
    fun conflitos(): List<ConflitoNota> = ultima?.let(::conflitosDaNota).orEmpty()
}
