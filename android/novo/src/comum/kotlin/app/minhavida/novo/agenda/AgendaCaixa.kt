package app.minhavida.novo.agenda

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.minhavida.novo.base.*
import app.minhavida.nucleo.*
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** O que ele corrigiu nos botões da caixa, por cima do que o texto diz. null = vale o texto. */
internal data class Correcoes(val dia: String? = null, val hora: String? = null, val inteiro: Boolean? = null, val lembrete: Boolean? = null, val agenda: String? = null, val semRepetir: Boolean = false)
/** O texto da caixa, entendido e corrigido. Sem hora e sem "dia inteiro", é lembrete. */
internal data class Entendido(val titulo: String, val dia: String, val hora: String, val fim: String, val lembrete: Boolean, val inteiro: Boolean, val agenda: String, val repete: Repeticao?, val local: String, val aviso: Int?, val entendeu: Boolean) {
    val nova get() = LinhaNova(titulo, hora, lembrete)
    fun campos(): JsonObject = JsonObject(objeto("titulo" to titulo.ifEmpty { "Compromisso" }, "nota" to "", "local" to local, "dia" to dia, "hora" to hora, "fim" to (if (hora.isEmpty()) "" else fim), "diaFim" to dia, "repete" to repete?.json()) + ("avisos" to if (aviso != null) avisosJson(aviso) else if (agenda == AGENDA_APP) avisosJson(if (hora.isEmpty()) null else 30) else JsonNull))
}
internal fun entender(texto: String, base: String, m: Mesa, c: Correcoes): Entendido {
    val r = lerCompromisso(texto, base, m.hoje); val hora = c.hora ?: r.hora; val inteiro = hora.isEmpty() && (c.inteiro ?: r.diaInteiro); val lem = c.lembrete ?: (r.lembrete || hora.isEmpty() && !inteiro)
    val fim = if (hora.isEmpty() || lem) "" else if (c.hora != null && r.fim.isNotEmpty() && r.hora.isNotEmpty()) fimJunto(r.hora, r.fim, hora) else if (c.hora == null && r.fim.isNotEmpty()) r.fim else AgendaRegras.umaHoraDepois(hora)
    return Entendido(r.titulo, c.dia ?: r.dia, hora, fim, lem, inteiro, c.agenda?.takeIf { a -> m.criaveis.any { it.id == a } } ?: m.padrao, if (c.semRepetir || lem) null else r.repete, if (lem) "" else r.local, if (lem) null else r.aviso, r.entendeu)
}

/** O que a Agenda entendeu, dentro da caixa, em botões que se corrigem. */
@OptIn(ExperimentalLayoutApi::class) @Composable internal fun Previa(m: Mesa, e: Entendido, c: Correcoes, corrige: (Correcoes) -> Unit) {
    val junto = if (e.hora.isNotEmpty() && !e.lembrete) m.dia(e.dia).filter { !it.noAlto }.find { minDe(it.hora) < minDe(e.fim) && it.fimMinutos > minDe(e.hora) } else null; val pc = LocalCasca.current.noPc
    val dia = rememberMenuzinho(); val hora = rememberMenuzinho(); val tipo = rememberMenuzinho(); val ag = rememberMenuzinho(); val rep = rememberMenuzinho()
    Column(Modifier.fillMaxWidth().then(if (pc) Modifier.padding(vertical = 4.dp) else Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 2.dp))) {
        T(e.titulo.ifEmpty { "Sem título" }, estilo = if (pc) Letra.al.copy(fontSize = 24.sp, lineHeight = 32.sp) else Letra.al, cor = if (e.titulo.isEmpty()) Cor.t2 else Cor.tx, linhas = 1)
        FlowRow(Modifier.padding(top = 10.dp, bottom = 6.dp).offset(x = (-4).dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
            Pilula(relDe(e.dia, m.hoje), Modifier.prende(dia), nome = "Dia: ${relDe(e.dia, m.hoje)}") { dia.abre() }
            Pilula(if (e.hora.isNotEmpty()) (if (e.lembrete) e.hora else "${e.hora} às ${e.fim}") else if (e.inteiro) "dia inteiro" else "sem hora", Modifier.prende(hora), fraco = e.hora.isEmpty() && !e.inteiro) { hora.abre() }
            if (e.lembrete) Pilula("Lembrete", Modifier.prende(tipo), Icone.checkCircle) { tipo.abre() } else Pilula(m.nome(e.agenda), Modifier.prende(ag), ponto = m.cor(e.agenda), nome = "Agenda: ${m.nome(e.agenda)}") { ag.abre() }
            if (e.repete != null) Pilula(e.repete.texto(e.dia).replaceFirstChar { it.lowercase() }, Modifier.prende(rep)) { rep.abre() }
            if (e.local.isNotEmpty()) Pilula(e.local, icone = Icone.mapPin, aoTocar = null); if (e.aviso != null) Pilula(textoDoAviso(e.aviso), icone = Icone.bell, aoTocar = null)
        }
        if (junto != null) S("No mesmo horário: ${junto.titulo}", Modifier.padding(bottom = 4.dp), linhas = 1)
    }
    dia.Caixinha("Dia", cima = true, largura = 318.dp) { MesPequeno(e.dia, m.hoje) { dia.fecha(); corrige(c.copy(dia = it)) } }
    hora.Caixinha("Hora", cima = true, largura = 260.dp) { var h by remember { mutableStateOf(e.hora.ifEmpty { "09:00" }) }; RodaDeHoras(h) { h = it }; Row(Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 4.dp), Arrangement.spacedBy(6.dp)) {
        Botao("Sem hora", { hora.fecha(); corrige(c.copy(hora = "", lembrete = c.lembrete ?: if (e.inteiro) null else true)) }, Modifier.weight(1f)); Botao("Pronto", { hora.fecha(); corrige(c.copy(hora = h, inteiro = false, lembrete = c.lembrete ?: if (e.lembrete && e.hora.isEmpty()) false else e.lembrete)) }, Modifier.weight(1f), Tom.TINTA) } }
    tipo.Itens(listOf(Op(Icone.checkCircle, "Lembrete", true) { }, Op(Icone.calendarBlank, if (e.hora.isEmpty()) "Compromisso, dia inteiro" else "Compromisso") { corrige(c.copy(lembrete = false, inteiro = e.hora.isEmpty())) }), "Tipo", cima = true)
    ag.Itens(m.criaveis.map { a -> Op(null, m.nome(a.id), a.id == e.agenda, m.cor(a.id)) { corrige(c.copy(agenda = a.id)) } } + null + Op(Icone.checkCircle, "Trocar para lembrete") { corrige(c.copy(lembrete = true)) }, "Agenda", cima = true)
    if (e.repete != null) rep.Itens(listOf(Op(Icone.repeat, e.repete.texto(e.dia), true) { }, Op(Icone.x, "Não repetir") { corrige(c.copy(semRepetir = true)) }), "Repetição", cima = true)
}
