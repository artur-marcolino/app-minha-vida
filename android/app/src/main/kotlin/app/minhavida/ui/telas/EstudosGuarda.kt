package app.minhavida.ui.telas

import android.content.Context
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import app.minhavida.dados.Mv
import app.minhavida.nucleo.*
import app.minhavida.ui.hojeAgora
import app.minhavida.ui.kobo.LocalMv
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

/** Os quatro módulos de Estudos como estão neste aparelho. */
internal class DadosEstudo(docs: Map<String, JsonObject>) {
    private fun Map<String, JsonObject>.de(m: String) = this[m]?.get("items").lista().orEmpty().filterIsInstance<JsonObject>()
    val decks = docs.de("decks"); val cards = docs.de("cards"); val revlog = docs.de("revlog"); val hist = docs.de("hist")
}

/**
 * Grava as mudanças de Estudos fora da thread da tela, uma de cada vez e em ordem. Uma resposta mexe em quatro arquivos: antes de tudo ela
 * vai para um diário pequeno; se o Android matar o app no meio, a próxima abertura completa o que faltou. O diário some logo depois.
 */
internal class GuardaEstudos private constructor(private val mv: Mv, ctx: Context) {
    val fila = Dispatchers.Default.limitedParallelism(1)
    private val arquivo = File(ctx.filesDir, "estudos-diario.json")
    private val diario = ArrayDeque<Operacao>()
    private val gravando = AtomicInteger()
    private var limpeza: Job? = null
    /** De 0 a 1 enquanto o FSRS se ajusta; null parado. */
    val ajuste = MutableStateFlow<Float?>(null)
    /** O último resumo da página inicial, para ela abrir já preenchida. */
    var resumo: ResumoEstudos? = null

    /** Sobe a cada gravação terminada. */
    val gravou = MutableStateFlow(0)
    /** Para o próximo card novo abrir no mesmo baralho e tipo. */
    var ultimoBaralho = ""; var ultimoTipo = "b"

    /** Nada esperando para gravar: o que está nos documentos é o mais novo. */
    val emDia get() = gravando.get() == 0
    fun dados() = DadosEstudo(mv.sincronia.docs.value)

    init { if (arquivo.exists()) mv.escopo.launch(fila) { completar() } }

    private fun completar() {
        runCatching {
            val ops = lerJson(arquivo.readText()).lista().orEmpty().map { op -> op.lista().orEmpty().mapNotNull { m -> m.obj()?.let(Mudanca::de) } }
            val docs = mv.sincronia.docs.value
            val op = faltando(ops) { m ->
                val item = docs[m.mod]?.get("items").lista()?.firstNotNullOfOrNull { x -> x.obj()?.takeIf { it.id == m.id } }
                val o = m.o; if (o == null) item else item?.card(o)
            }
            for (mod in op.map { it.mod }.distinct()) mv.mudarItens(mod) { aplicar(op, mod, it) }
        }.onFailure { Log.w("Estudos", "diário ilegível", it) }
        arquivo.delete()
    }

    fun gravar(op: Operacao) {
        if (op.isEmpty()) return
        if (op.size <= 40) {
            diario += op; if (diario.size > 10) diario.removeFirst()
            runCatching { val t = File(arquivo.path + ".novo"); t.writeText(json(diario.map { o -> o.map { it.texto() } }).toString()); trocarArquivo(t, arquivo) }
        }
        gravando.incrementAndGet()
        mv.escopo.launch(fila) { try { for (mod in op.map { it.mod }.distinct()) mv.mudarItens(mod) { aplicar(op, mod, it) } } finally { gravando.decrementAndGet(); gravou.value++ } }
        limpeza?.cancel()
        limpeza = mv.escopo.launch { delay(5000); while (!emDia) delay(200); diario.clear(); arquivo.delete() }
    }
    fun gravarComVolta(op: Operacao, texto: String, aoVoltar: () -> Unit = {}) { gravar(op); mv.avisar(texto, "Desfazer") { gravar(op.inversa()); aoVoltar() } }

    fun podar() { mv.escopo.launch(fila) { val d = dados(); if (podarHistorico(d.hist, d.cards).size < d.hist.size) mv.mudarItens("hist") { podarHistorico(it, d.cards) } } }

    /** Ajusta os pesos do FSRS às suas respostas. Continua mesmo que você saia da tela. */
    fun ajustar() {
        if (ajuste.value != null) return
        ajuste.value = 0f
        mv.escopo.launch {
            val r = runCatching {
                withContext(Dispatchers.Default) {
                    val p = juntarHistorico(dados().hist, 15_000)
                    if (p.m < MINIMO_AJUSTE) null to MINIMO_AJUSTE - p.m else ajustarHistorico(p) { ajuste.value = it } to 0
                }
            }
            ajuste.value = null
            val (a, faltam) = r.getOrElse { Log.e("Estudos", "ajuste", it); mv.avisar("Não consegui fazer o ajuste agora"); return@launch }
            if (faltam > 0) { mv.avisar("Ainda faltam $faltam revisões para o ajuste"); return@launch }
            if (a == null) { mv.avisar("Os pesos padrão já preveem bem a sua memória. Nada mudou."); return@launch }
            fun c4(v: Double) = Math.round(v * 1e4) / 1e4
            trocarPesos(objeto("id" to "_w", "w" to a.w.toList(), "at" to System.currentTimeMillis(), "n" to a.n, "e0" to c4(a.antes), "e1" to c4(a.depois)), "Pronto: o erro de previsão caiu de ${virgula(a.antes * 100)}% para ${virgula(a.depois * 100)}%")
        }
    }
    fun pesosPadrao() { mv.escopo.launch { trocarPesos(null, "De volta aos pesos padrão") } }
    private suspend fun trocarPesos(novo: JsonObject?, texto: String) {
        val op = withContext(fila) {
            val d = dados(); val w = novo?.let { pesosDe(listOf(it)) } ?: FSRS_PADRAO
            listOf(Mudanca("hist", "_w", null, d.hist.find { it.id == "_w" }, novo, 0)) + recalcular(d.cards, d.hist, w)
        }
        gravarComVolta(op, texto)
    }

    companion object {
        private var unica: GuardaEstudos? = null
        fun de(mv: Mv, ctx: Context) = unica ?: GuardaEstudos(mv, ctx.applicationContext).also { unica = it }
    }
}

@Composable internal fun guardaEstudos(): GuardaEstudos { val mv = LocalMv.current; val c = LocalContext.current; return remember { GuardaEstudos.de(mv, c) } }

/** O dia de estudo, que vira às 4h. */
@Composable internal fun diaDeEstudo(): LocalDate {
    val h = hojeAgora(); var d by remember { mutableStateOf(diaEstudo(System.currentTimeMillis())) }
    LaunchedEffect(h) { while (true) { d = diaEstudo(System.currentTimeMillis()); delay(20_000) } }
    return d
}
