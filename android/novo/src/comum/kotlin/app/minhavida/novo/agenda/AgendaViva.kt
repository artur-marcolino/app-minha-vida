package app.minhavida.novo.agenda

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import app.minhavida.App
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.drop
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.util.WeakHashMap

/** O que uma mudança devolve: quais compromissos nasceram e como voltar atrás. */
internal class Feito(val novos: Set<String> = emptySet(), val volta: () -> Unit)

/**
 * A Agenda inteira por trás das telas: o Google (com a fila do que ele mudou sem rede), o que é só do app e os lembretes. Uma por app.
 * Todo gesto grava na hora, aparece na hora e devolve a volta.
 */
@Stable internal class AgendaViva private constructor(private val mv: Mv, private val ctx: Context) {
    val contexto: Context get() = ctx
    private val armazem = ArmazemArquivos(File(ctx.filesDir, "agenda")); private val sinc = AgendaSincronia(mv.http, armazem, { mv.hoje.value.iso })
    val estado get() = sinc.estado
    /** Atualizando a pedido dele: o botão gira. */
    var buscando by mutableStateOf(false); private set
    /** Quando a última busca deu certo, para dizer "Atualizado agora". */
    var atualizadaEm by mutableLongStateOf(0L); private set
    /** Até onde ele já passeou, fora do que o Google mandou. */
    var de by mutableStateOf(""); private set
    var ate by mutableStateOf(""); private set
    /** Lembretes marcados nesta visita: ficam no lugar, com o visto, em vez de sumirem do dedo dele. */
    val marcados = mutableStateSetOf<String>()

    init {
        mv.escopo.launch { mv.logado.drop(1).collect { if (it) buscar(true) else if (!mv.prefs.contains("eu")) sinc.limpar() } } // saiu da conta; sessão vencida guarda o que faltava mandar (o mesmo sinal das conversas)
        aoVoltarARede(ctx) { mv.escopo.launch { empurrar(); buscar() } }
        aoEntrarESair(ctx.applicationContext as App, { mv.escopo.launch { empurrar(); buscar() } }) { mandarTudoDepois(ctx, estado.value.naFila) }
        // no computador nada avisa que o app veio para a frente: sem isto, a primeira busca e a fila de ontem esperavam dois minutos
        mv.escopo.launch { empurrar(); buscar() }; aoFecharOPrograma { if (estado.value.naFila > 0) runBlocking { withTimeoutOrNull(5000) { mandarTudo() } } }
        mv.escopo.launch { while (true) { delay(120_000); buscar() } }
    }

    /* ---------- rede ---------- */
    private var indo: Job? = null
    /** Manda a fila agora, volta depois dos 8 segundos do Desfazer e, quando nada mais falta, confere com o Google. */
    fun empurrar() { indo?.cancel(); indo = mv.escopo.launch { withContext(NonCancellable) { manda() }; delay(8300); if (!withContext(NonCancellable) { manda() }) { delay(15_000); withContext(NonCancellable) { manda() } }; delay(1500); buscar(true) } }
    private suspend fun manda(tudo: Boolean = false): Boolean = withContext(Dispatchers.IO) { try { sinc.enviar(tudo) } catch (e: SemSessao) { estado.value.naFila == 0 } }
    /** Chamado quando o app sai da frente: nem o que espera o Desfazer fica para trás. */
    suspend fun mandarTudo(): Boolean = manda(true)
    suspend fun buscar(forcar: Boolean = false, incluir: String? = null) { if (mv.logadoAgora) withContext(Dispatchers.IO) { try { sinc.atualizar(forcar, incluir); if (sinc.estado.value.conexao == ConexaoAgenda.OK && !semRede) atualizadaEm = System.currentTimeMillis() } catch (_: SemSessao) { } } }
    /** Pedido dele: gira o botão pelo menos meio segundo, para ele ver que aconteceu. Devolve false se não deu. */
    suspend fun atualizarAgora(): Boolean { if (buscando) return true; buscando = true; val antes = atualizadaEm; try { coroutineScope { launch { delay(500) }; launch(Dispatchers.IO) { mv.rodarSincronia() }.join(); buscar(true) } } finally { buscando = false }; return atualizadaEm > antes }
    val semRede: Boolean get() = mv.sincronia.situacao.value == Situacao.SEM_REDE

    /** Ele foi longe: carrega em volta deste dia também. */
    fun passou(d: String) {
        val e = estado.value; val a = de.ifEmpty { e.de }; val b = ate.ifEmpty { e.ate }; if (d < somaDias(a, 12)) de = somaDias(d, -45); if (d > somaDias(b, -12)) ate = somaDias(d, 60)
        if (e.conexao == ConexaoAgenda.OK && (d < somaDias(e.de, 10) || d > somaDias(e.ate, -10))) mv.escopo.launch { buscar(incluir = d) }
    }

    /* ---------- mudar ---------- */
    /** Muda uma lista e devolve a volta, que só toca no que esta mudança tocou. */
    private fun mexe(mod: String, f: (List<JsonObject>) -> List<JsonObject>): Feito {
        var antes = emptyList<JsonObject>(); var depois = emptyList<JsonObject>(); mv.mudarItens(mod) { l -> antes = l; f(l).also { depois = it } }
        val a = antes.associateBy { it.id }; val d = depois.associateBy { it.id }; val mexidos = (a.keys + d.keys).filter { a[it] != d[it] }.toSet()
        return Feito(d.keys - a.keys) { mv.mudarItens(mod) { l -> val r = l.filter { it.id !in mexidos || it.id in a }.map { if (it.id in mexidos) a.getValue(it.id) else it }.toMutableList()
            for (id in mexidos) { val x = a[id] ?: continue; if (r.none { it.id == id }) r.add(antes.indexOf(x).coerceIn(0, r.size), x) }; r } }
    }
    private fun google(f: () -> String): Feito { val antes = estado.value.compromissos.map { it.id }.toSet(); val op = f(); val novos = estado.value.compromissos.map { it.id }.toSet() - antes; empurrar(); return Feito(novos) { if (sinc.desfazer(op)) empurrar() } }

    fun criar(agenda: String, campos: JsonObject): Feito = if (agenda == AGENDA_APP) mexe("events") { criarNoApp(it, novoId(), campos) } else google { sinc.criar(agenda, campos) }
    /** para = outra agenda. Do app para o Google (e o contrário): nasce num lado e sai do outro. */
    fun mudar(e: Evento, campos: JsonObject, alcance: Alcance = Alcance.ESTE, para: String? = null, avisar: Boolean? = null): Feito {
        val destino = para?.takeIf { it != e.agenda }; val app = e.agenda == AGENDA_APP
        if (destino != null && (app || destino == AGENDA_APP)) {
            val rep = e.repete?.takeIf { it.f != "outra" && alcance != Alcance.ESTE }; val tudo = JsonObject(camposDe(e) + (if (rep != null) mapOf("repete" to rep.json()) else emptyMap()) + campos); val a = criar(destino, tudo); val b = apagar(e, alcance, avisar); return Feito(a.novos) { b.volta(); a.volta() }
        }
        return if (app) mexe("events") { mudarNoApp(it, e, campos, alcance, novoId()) } else google { sinc.mudar(e, campos, alcance, destino, avisar) }
    }
    fun apagar(e: Evento, alcance: Alcance = Alcance.ESTE, avisar: Boolean? = null): Feito = if (e.agenda == AGENDA_APP) mexe("events") { apagarNoApp(it, e, alcance) } else google { sinc.apagar(e, alcance, avisar) }

    fun lembrar(titulo: String, dia: String, hora: String): Feito { val id = novoId(); val f = mexe("lembretes") { it + novoLembrete(id, titulo, dia, hora, System.currentTimeMillis()) }; return Feito(setOf("l:$id"), f.volta) }
    fun mudarLembrete(id: String, titulo: String, dia: String, hora: String): Feito = mexe("lembretes") { l -> l.map { if (it.id == id) it.com("title" to titulo, "date" to dia, "time" to hora.ifEmpty { null }) else it } }
    fun apagarLembrete(id: String): Feito = mexe("lembretes") { l -> l.filter { it.id != id } }
    fun marcar(l: JsonObject, feito: Boolean) { if (feito) marcados += l.id else marcados -= l.id; mv.editar("lembretes", l.id) { marcarLembrete(it, feito, System.currentTimeMillis()) } }

    fun mostrar(agenda: String, sim: Boolean) = mv.mudarItens("ajustes") { mostrarAgenda(it, agenda, sim) }
    fun padrao(agenda: String) = mv.mudarItens("ajustes") { ajustar(it, "agenda", "padrao" to agenda) }
    fun tentarDeNovo(r: Recusa) { sinc.tentarDeNovo(r); empurrar() }
    fun recusaVista() = sinc.recusaVista()

    companion object {
        private val vivas = WeakHashMap<Mv, AgendaViva>()
        @Synchronized fun de(mv: Mv, ctx: Context): AgendaViva = vivas.getOrPut(mv) { AgendaViva(mv, ctx.applicationContext) }
    }
}

/** Os cinco tons calmos: a principal é a ameixa; "só no app", o cinza rosado; as outras, o mais perto da cor que têm no Google. */
private val TONS = listOf("#6E4C60", "#2F5F94", "#6B4BB0", "#A8442F", "#7A6672"); private val CLAROS = TONS.map(::cor); private val ESCUROS = listOf("#D3BDC6", "#8FB8E8", "#BBA4F0", "#F0A08C", "#BDB3B4").map(::cor)
private fun cor(h: String) = Color(0xFF000000 or h.drop(1).toLong(16))

/** Tudo o que as telas mostram, já por dia. Só se refaz quando algo muda. */
@Immutable internal class Mesa(val viva: AgendaViva, val s: SituacaoAgenda, val porDia: Map<String, List<Evento>>, val lembretes: List<JsonObject>, private val contas: List<JsonObject>, val ajustes: AjustesAgenda, val hoje: String, val agora: String, val semRede: Boolean, private val temConta: Boolean, private val tons: Map<String, Int>, private val escuro: Boolean) {
    fun dia(d: String): List<Evento> = porDia[d].orEmpty()
    fun lembretesDe(d: String) = lembretesDoDia(lembretes, d, hoje)
    fun contasDe(d: String): List<Pair<JsonObject, Boolean>> { val m = d.take(7); return contas.filter { venceNoMes(it, m) && diaNoMes(m, it.int("day", 1)) == d }.map { it to contaPaga(it, m) } }
    fun itens(d: String, nova: LinhaNova? = null, soHoras: Boolean = false) = listaDoDia(d, hoje, agora, dia(d), lembretesDe(d), contasDe(d), nova, viva.marcados, soHoras)
    fun cor(agenda: String): Color = (if (escuro) ESCUROS else CLAROS)[tons[agenda] ?: 0]
    /** Para desenhar fundo de bloco: a cor da agenda por cima do fundo. */
    val forca = if (escuro) .22f else .14f
    val criaveis = ondeCriar(s); val padrao = agendaPadrao(s, ajustes)
    fun agenda(id: String): AgendaInfo = if (id == AGENDA_APP) SO_NO_APP else s.agendas.find { it.id == id } ?: AgendaInfo(id, "Google Agenda")
    fun nome(id: String) = agenda(id).let { if (it.principal) "Pessoal" else it.nome }
    fun achar(id: String): Evento? = porDia.values.firstNotNullOfOrNull { l -> l.find { it.id == id } }
    fun achar(id: String, dia: String): Evento? = dia(dia).find { it.id == id } ?: achar(id)
    val carregando get() = s.conexao == ConexaoAgenda.CARREGANDO && !semRede
    /** O Google nunca foi ligado nesta conta. */
    val nunca get() = s.conexao == ConexaoAgenda.CONECTAR && !temConta
    val livre: (String) -> Boolean = { d -> dia(d).isEmpty() }
}

private fun porDia(s: SituacaoAgenda, eventos: List<JsonObject>, ajustes: AjustesAgenda, de: String, ate: String): Map<String, List<Evento>> = agendaVisivel(s, eventos, ajustes, de, ate).groupBy { it.dia }.mapValues { (_, l) -> l.sortedWith(compareBy<Evento> { !it.noAlto }.thenBy { it.hora }.thenByDescending { it.fim }.thenBy { it.titulo }) }
/** O que a busca do app acha na Agenda. Sem tela: lê o que está no aparelho. */
internal fun achadosDaAgenda(texto: String): List<Achado> { val mv = Mv.vivo ?: return emptyList(); val viva = AgendaViva.de(mv, mv.contexto); val docs = mv.sincronia.docs.value; val itens = { mod: String -> docs[mod]?.get("items").lista().orEmpty().filterIsInstance<JsonObject>() }; val hoje = mv.hoje.value.iso; val s = viva.estado.value
    val (ev, lem) = buscarNaAgenda(texto, porDia(s, itens("events"), ajustesAgenda(itens("ajustes")), s.de, s.ate), itens("lembretes"), hoje)
    return ev.map { e -> Achado(Icone.calendarBlank, e.titulo, e.local.ifEmpty { "Agenda" }, relDe(e.dia, hoje) + if (e.hora.isEmpty()) "" else ", ${e.hora}") { c -> c.trocar("agenda/inicio", "d" to e.dia, "abre" to e.id) } } + lem.map { l -> Achado(Icone.checkCircle, l.txt("title"), if (l["done"] == null) "Lembrete" else "Lembrete feito", relDe(l.txt("date"), hoje)) { c -> c.trocar("agenda/inicio", "d" to l.txt("date")) } } }

/** Só as fotos de comparação com o protótipo mexem aqui: "11:20". */
internal var HORA_DE_FOTO: String? = null
@Composable internal fun aMesa(): Mesa {
    val mv = LocalMv.current; val ctx = LocalContext.current; val viva = remember(mv) { AgendaViva.de(mv, ctx) }; val s by viva.estado.collectAsState(); val eventos = itens("events"); val lembretes = itens("lembretes"); val bills = itens("bills"); val fixos = itens("fixos"); val aj = itens("ajustes")
    val hoje = hojeAgora().iso; val agora = HORA_DE_FOTO ?: minutoAgora(); val sit by mv.sincronia.situacao.collectAsState(); val eu by mv.eu.collectAsState(); val escuro = Cor.escuro; val ajustes = remember(aj) { ajustesAgenda(aj) }
    val de = minOf(s.de, viva.de.ifEmpty { s.de }); val ate = maxOf(s.ate, viva.ate)
    val porDia = remember(s, eventos, ajustes, de, ate) { porDia(s, eventos, ajustes, de, ate) }
    val contas = remember(bills, fixos) { contasFixas(bills, fixos) }
    val tons = remember(s.agendas) { s.agendas.associate { it.id to if (it.principal) 0 else tomMaisProximo(it.cor, TONS) } + (AGENDA_APP to 4) }
    return remember(viva, s, porDia, lembretes, contas, ajustes, hoje, agora, sit == Situacao.SEM_REDE, eu, escuro) { Mesa(viva, s, porDia, lembretes, contas, ajustes, hoje, agora, sit == Situacao.SEM_REDE, eu?.sim("calendar") == true, tons, escuro) }
}

/** Vigia da recusa: a mudança já voltou na tela; aqui sai o aviso, com Tentar. Uma vez por tela da Agenda. */
@Composable internal fun AvisaRecusa(m: Mesa) { val c = LocalCasca.current; val v = vibrador(); val r = m.s.recusa
    LaunchedEffect(r) { if (r != null) { v(Vibra.ERRO); c.aviso(if (r.motivo.startsWith("Este compromisso")) r.motivo else "O Google recusou a mudança", "Tentar", 8000, aoSair = { m.viva.recusaVista() }) { m.viva.tentarDeNovo(r) } } } }

internal fun avisosJson(m: Int?) = if (m == null) JsonArray(emptyList()) else JsonArray(listOf(JsonPrimitive(m)))
/** O aviso de um compromisso, em minutos antes: o que vem dele ou o padrão da agenda. null = sem aviso. */
internal fun Mesa.avisoDe(e: Evento): Int? = (e.avisos ?: if (e.hora.isEmpty()) emptyList() else agenda(e.agenda).avisos).minOrNull()
