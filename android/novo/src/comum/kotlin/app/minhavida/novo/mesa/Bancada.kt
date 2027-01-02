package app.minhavida.novo.mesa

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.*
import app.minhavida.novo.quadro.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*
import androidx.compose.foundation.lazy.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.minhavida.novo.pc.*
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.font.FontWeight
import kotlinx.serialization.json.JsonObject

/** A conversa aberta na mesa, como peça. */
internal fun ehConversaAberta(id: String) = id.startsWith("cv_")
internal const val NA_MESA = 3 // quantas ele aponta de uma vez

/**
 * O que a Mesa do computador tem de só dela: que listas estão à vista, o que está aberto, qual destaque está grande e o que cada gesto faz.
 * Peça "de visita" é a que ele abriu pela lista e não deixou na mesa: ao recolher, volta para a linha. Regras em docs/nativo/MESA.md, "A Mesa do computador". Nada aqui chama o Claude.
 */
@Stable internal class Bancada(val est: EstadoDaMesa) {
    val lei get() = est.leitura; private val rede get() = est.rede; private val cs get() = est.cs
    var modo by mutableStateOf<ModoDaMesa?>(null); private set
    var listas by mutableStateOf<List<Consulta>>(emptyList()); private set
    var expandidas by mutableStateOf<Set<String>>(emptySet()); private set
    val procura = TextFieldState(); val busca get() = procura.text.toString().trim()
    var visita by mutableStateOf<String?>(null); private set
    private var abriu by mutableStateOf<List<String>>(emptyList()); private var volta: List<Consulta>? = null; private var ultima = ""
    var pedido by mutableStateOf<String?>(null); var todos by mutableStateOf(false)
    /** Só na janela estreita: a mesa por cima da conversa. */ var gaveta by mutableStateOf(false)
    /** As respostas já lidas que ele abriu no centro. */ var inteiras by mutableStateOf<List<String>>(emptyList()); private set
    /** A resposta aonde o centro deve ir. */ var irPara by mutableStateOf<String?>(null)
    var semIsso by mutableStateOf(false)
    var foca: () -> Unit = {}; var manda: (String) -> Boolean = { false }

    /* ---------- as partes ---------- */
    val pequena get() = modo == ModoDaMesa.PEQUENA || modo == ModoDaMesa.GAVETA
    fun mede(m: ModoDaMesa) { if (m == modo) return; val era = modo; modo = m; if (era != null && pequena && (era == ModoDaMesa.PEQUENA || era == ModoDaMesa.GAVETA)) return
        listas = when (m) { ModoDaMesa.LARGA -> listOf(Consulta.RESPOSTAS, Consulta.AGENTES); ModoDaMesa.MEDIA -> listOf(Consulta.RESPOSTAS); else -> emptyList() }; volta = null }
    fun mostra(c: Consulta) { procura.clearText(); volta = null
        listas = when (modo) { ModoDaMesa.LARGA -> if (c in listas) listas - c else (listas + c).takeLast(2); ModoDaMesa.MEDIA -> if (c in listas && c != Consulta.RESPOSTAS) listOf(Consulta.RESPOSTAS) else listOf(c)
            else -> { visita = null; if (c in listas && (gaveta || modo != ModoDaMesa.GAVETA)) emptyList() else listOf(c) } }
        if (modo == ModoDaMesa.GAVETA) gaveta = true }
    fun expande(k: String) { expandidas = if (k in expandidas) expandidas - k else expandidas + k }

    /* ---------- a mesa ---------- */
    val naMesa: List<String> get() = est.visiveis.map { it.id }
    val abertas: List<String> get() = abriu.filter { est.naMesa(it) }
    val mexendo get() = visita != null || abertas.isNotEmpty() || est.editando != null
    fun aberta(id: String) = id == visita || id in abriu || id == destaque?.id && (modo == ModoDaMesa.LARGA || visita == null && abertas.isEmpty())
    /** De cima para baixo: a de visita, o destaque e o que ele pôs. */
    fun ordem(mesa: List<String> = naMesa): List<String> = listOfNotNull(visita?.takeIf { it !in mesa }, destaque?.id) + mesa
    fun existe(id: String) = ehConversaAberta(id) || ehGrupo(id) || if (ehFala(id)) rede.falas.any { it.peca == id } else id in rede.pecas

    fun abre(id: String) { ultima = id; semIsso = false; if (!ehConversaAberta(id)) lei.viu(id); if (est.naMesa(id)) { if (id !in abriu) abriu = abriu + id } else { visita = id; if (pequena && listas.isNotEmpty() && ehConversaAberta(id)) { volta = listas; listas = emptyList(); procura.clearText() } }; if (modo == ModoDaMesa.GAVETA) gaveta = true }
    fun fecha(id: String) { if (id == destaque?.id) return recolheDestaque(); if (id == visita) { visita = null; volta?.let { listas = it; volta = null } }; abriu = abriu - id }
    fun alterna(id: String) = if (aberta(id)) fecha(id) else if (id == destaque?.id) { visita = null; abriu = emptyList() } else abre(id)
    fun abreConversa(id: String) { val c = "cv_$id"; if (visita == c) return fecha(c); lei.leu(lei.novas.filter { it.conversa.id == id }.map { it.peca }); abre(c) }
    val conversa: String? get() = visita?.takeIf(::ehConversaAberta)?.removePrefix("cv_")
    fun titulo(id: String): String = if (ehConversaAberta(id)) lei.falas.lastOrNull { it.conversa.id == id.drop(3) }?.let { lei.frente(it.frente)?.nome ?: it.conversa.titulo } ?: "Conversa" else rede.destaques.find { it.id == id }?.nome ?: if (ehFala(id)) rede.falas.find { it.peca == id }?.let(::assunto) ?: "Resposta" else est.nome(id)
    fun assunto(f: FalaDaMesa) = f.assunto.ifEmpty { f.conversa.titulo.ifEmpty { lei.frente(f.frente)?.nome ?: "Resposta" } }
    fun frente(id: String): Frente? = if (ehConversaAberta(id)) lei.falas.lastOrNull { it.conversa.id == id.drop(3) }?.frente?.let(lei::frente) else rede.destaques.find { it.id == id }?.let { lei.frente(it.frente) } ?: lei.frenteDeId(id)

    /* ---------- o destaque: um por vez. O que chega com a mesa em uso espera, à vista ---------- */
    private var mostrado by mutableStateOf<String?>(null)
    val destaque: Destaque? get() = lei.destaques.find { it.id == mostrado }
    val naFila: List<Destaque> get() = lei.destaques.filter { it.id != mostrado }
    fun confereDestaque() { if (destaque == null && !mexendo) mostrado = lei.grande?.id }
    fun mostraDestaque(id: String) { lei.mostraGrande(id); mostrado = id; pedido = null; if (modo != ModoDaMesa.LARGA) { visita = null; abriu = emptyList() }; if (pequena) listas = emptyList(); if (modo == ModoDaMesa.GAVETA) gaveta = true }
    fun recolheDestaque() { val d = destaque ?: return; mostrado = null; lei.recolheDestaque(d, "Destaque recolhido") { mostrado = d.id }; confereDestaque() }
    fun jaFalei() { val d = destaque ?: return; mostrado = null; lei.jaFalei(d) { mostrado = d.id }; confereDestaque() }

    /* ---------- o que espera por ele ---------- */
    /** Primeiro o que trava um trabalho. O que já está grande, ou na fila, não aparece duas vezes. */
    val pedidos: List<EsperaEle> get() = lei.pedeNaFolha.filter { p -> p.tipo != "destaque" || p.id != mostrado && naFila.none { it.id == p.id } }

    /* ---------- o que se faz com uma coisa ---------- */
    private fun curto(id: String) = titulo(id).let { if (it.length > 38) it.take(38).substringBeforeLast(' ') + "…" else it }
    fun poe(id: String, k: Int = naMesa.size) { val deVisita = visita == id; lei.poe("Na mesa: ${curto(id)}", naMesa.filter { it != id }.toMutableList().also { it.add(k.coerceIn(0, it.size), id) }); if (deVisita) { visita = null; abriu = abriu + id } }
    fun reordena(l: List<String>) { if (l != naMesa) lei.poe("Peça movida", l) }
    fun move(id: String, d: Int) { val l = naMesa.toMutableList(); val i = l.indexOf(id); if (i < 0 || i + d !in l.indices) return; l.removeAt(i); l.add(i + d, id); reordena(l) }
    fun guarda(l: List<String>) { if (l.isEmpty()) return; for (i in l) { if (visita == i) fecha(i); lei.viu(i) }; abriu = abriu - l.toSet(); if (l.any { it in naMesa }) lei.poe("Guardada: ${curto(l[0])}", naMesa - l.toSet()) else lei.avisa("Está na lista.") }
    fun junta(a: String, b: String) { val antes = naMesa.toSet(); if (visita == a || visita == b) visita = null; lei.junta(a, b); abriu = abriu - setOf(a, b); naMesa.firstOrNull { it !in antes && ehGrupo(it) }?.let { abriu = abriu + it; ultima = it } }
    fun aponta(id: String) { if (id in est.sel) est.solta(id) else { est.aponta(id, true); while (est.sel.size > NA_MESA) est.solta(est.sel.first()) } }
    fun fala(id: String) { if (id !in est.sel) aponta(id); foca() }
    fun refaz(id: String) { est.soltaTudo(); est.aponta(id, false); manda("Refaz isso") }
    fun copia(ctx: android.content.Context, id: String) { copiar(ctx, semMarcadores(rede.falas.find { it.peca == id }?.resposta.orEmpty())); lei.avisa("Texto copiado.") }
    /** Clicar numa resposta da lista: o centro vai até ela, aberta. A ordem da lista não muda. */
    fun abreNoCentro(id: String) { if (pequena) { listas = emptyList(); gaveta = false }; inteira(id, true); irPara = id }
    fun inteira(id: String, sim: Boolean) { inteiras = if (sim) (inteiras - id) + id else inteiras - id }

    /** "isso", com uma peça aberta e nada apontado: é a última que ele abriu, e a caixa diz antes de ele enviar. */
    fun isso(texto: String): String? { if (est.sel.isNotEmpty() || lei.alvo != null || conversa != null || semIsso) return null; val u = visita ?: ultima.takeIf { it in abertas } ?: abertas.lastOrNull(); return u?.takeIf { falaDisso(texto) } }
    /** Uma ordem para a mesa, resolvida aqui. */
    fun obedece(t: String, s: List<String> = est.sel): Boolean { val o = ordemDaMesa(t, s.size, rede.pecas.values.map { it.id to it.diz }) ?: return false
        when (o.o) { Mando.DESFAZ -> lei.desfaz(); Mando.GUARDA, Mando.SOLTA -> guarda(s); Mando.FIXA -> s.filter { it !in naMesa }.forEach { poe(it) }; Mando.JUNTA -> junta(s[1], s[0]); Mando.SEPARA -> s.forEach(lei::separa); Mando.PARA -> if (!est.paraEla()) lei.avisa("Não estou respondendo nada agora.")
            Mando.LIMPA -> if (naMesa.isEmpty() && visita == null) lei.avisa("A mesa já está livre.") else { visita = null; abriu = emptyList(); lei.poe("Mesa limpa. Está tudo nos ícones", emptyList()) }
            Mando.ESPERA -> if (pedidos.isEmpty() && destaque == null) lei.avisa("Nada espera você.") else { todos = true; if (pequena) listas = emptyList(); if (modo == ModoDaMesa.GAVETA) gaveta = true }
            Mando.TRAZ -> abre(o.id); Mando.MAIOR, Mando.MENOR -> return false }
        est.soltaTudo(); return true }

    /** Esc: uma coisa por vez, da mais de cima para a mais de baixo. Falso: não havia nada. */
    fun escapa(): Boolean { when {
        est.sel.isNotEmpty() || lei.alvo != null -> { est.soltaTudo(); lei.tira() }
        busca.isNotEmpty() -> { procura.clearText(); foca() }
        pedido != null -> pedido = null
        visita != null -> fecha(visita!!)
        abertas.isNotEmpty() -> fecha(abertas.last())
        pequena && listas.isNotEmpty() -> listas = emptyList()
        gaveta -> gaveta = false
        inteiras.isNotEmpty() -> inteiras = inteiras.dropLast(1)
        est.respondendo -> return est.paraEla()
        destaque != null -> recolheDestaque()
        else -> return false }
        return true }
}
