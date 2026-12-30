package app.minhavida.novo.agenda

import androidx.compose.animation.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** O que está no formulário, novo ou de antes. Vive fora da tela: sair sem salvar guarda isto, e um toque traz de volta. */
@Stable internal class FormAgenda private constructor(val evento: Evento?, val lembreteAntes: JsonObject?, titulo: String, local: String, nota: String, lembrete: Boolean, dia: String, diaFim: String, hora: String, fim: String, agenda: String, aviso: Int?, repete: Repeticao?, private val m: Mesa) {
    val titulo = TextFieldState(titulo); val local = TextFieldState(local); val nota = TextFieldState(nota)
    var lembrete by mutableStateOf(lembrete); var dia by mutableStateOf(dia); var diaFim by mutableStateOf(diaFim); var hora by mutableStateOf(hora); var fim by mutableStateOf(fim); var agenda by mutableStateOf(agenda); var repete by mutableStateOf(repete)
    var aviso by mutableStateOf(aviso); var avisoMexido by mutableStateOf(false); var avisar by mutableStateOf(true); var erro by mutableStateOf("")
    /** Os horários de antes de virar dia inteiro, para voltar iguais. */
    private var horaAntes = hora.ifEmpty { horaBoa(m, dia) }; private var fimAntes = fim.ifEmpty { AgendaRegras.umaHoraDepois(horaAntes) }
    var salvo = false; val novo get() = evento == null && lembreteAntes == null; private var inicio = foto()
    private fun foto() = listOf(titulo.text.toString().trim(), local.text.toString().trim(), nota.text.toString().trim(), lembrete, dia, diaFim, hora, fim, agenda, aviso, repete)
    fun mudou() = foto() != inicio && (titulo.text.isNotBlank() || nota.text.isNotBlank())
    fun mudaDia(d: String) { diaFim = somaDias(d, diasEntre(dia, diaFim)); dia = d; erro = "" }
    fun mudaHora(h: String) { if (fim.isNotEmpty() && hora.isNotEmpty() && diaFim == dia) fim = fimJunto(hora, fim, h); hora = h; erro = "" }
    fun inteiro(sim: Boolean) { if (sim) { horaAntes = hora.ifEmpty { horaAntes }; fimAntes = fim.ifEmpty { fimAntes }; hora = ""; fim = ""; if (!avisoMexido && evento == null) aviso = null } else { hora = horaAntes; fim = fimAntes; if (!avisoMexido) aviso = aviso ?: padraoDoAviso() }; erro = "" }
    fun viraLembrete(sim: Boolean) { if (sim == lembrete) return; lembrete = sim; if (sim) { horaAntes = hora.ifEmpty { horaAntes }; fimAntes = fim.ifEmpty { fimAntes }; hora = "" } else if (hora.isEmpty()) { hora = horaAntes; fim = fimAntes }; erro = "" }
    fun poeHora() { hora = horaAntes }
    fun mudaAgenda(a: String) { agenda = a; if (!avisoMexido && evento == null) aviso = padraoDoAviso() }
    private fun padraoDoAviso(): Int? = if (hora.isEmpty()) null else if (agenda == AGENDA_APP) 30 else m.agenda(agenda).avisos.minOrNull()
    /** Grava e devolve a volta. pergunta é a casca, para "quais dias" e "avisar os convidados". */
    fun salvar(c: Casca, m: Mesa, sair: () -> Unit, vai: (String, Set<String>) -> Unit, vibra: (Vibra) -> Unit): Boolean {
        val t = titulo.text.toString().trim(); if (t.isEmpty()) return false; val v = m.viva
        if (!lembrete && (diaFim < dia || (hora.isNotEmpty() && diaFim == dia && fim <= hora))) { vibra(Vibra.ERRO); erro = "O fim precisa ser depois do começo."; return false }
        if (lembrete) { sair(); vibra(Vibra.MEDIO); val f = if (lembreteAntes != null) v.mudarLembrete(lembreteAntes.id, t, dia, hora) else v.lembrar(t, dia, hora); vai(dia, f.novos); c.aviso(if (lembreteAntes != null) "Lembrete salvo" else "Lembrete guardado", desfazer = f.volta); return true }
        val quando = objeto("dia" to dia, "hora" to hora, "fim" to (if (hora.isEmpty()) "" else fim), "diaFim" to diaFim); val av = if (avisoMexido || evento == null && aviso != padraoDaAgenda(m)) avisosJson(aviso) else JsonNull
        if (evento == null) { val f = v.criar(agenda, JsonObject(quando + objeto("titulo" to t, "nota" to nota.text.toString().trim(), "local" to local.text.toString().trim(), "repete" to repete?.json()) + ("avisos" to if (agenda == AGENDA_APP) avisosJson(aviso) else av)))
            sair(); vibra(Vibra.MEDIO); vai(dia, f.novos); c.aviso("Marcado ${emQue(dia)}", desfazer = f.volta); return true }
        val e = evento; val campos = LinkedHashMap<String, kotlinx.serialization.json.JsonElement>(); if (t != e.titulo) campos["titulo"] = json(t); if (nota.text.toString().trim() != e.nota.trim()) campos["nota"] = json(nota.text.toString().trim()); if (local.text.toString().trim() != e.local.trim()) campos["local"] = json(local.text.toString().trim())
        if (dia != e.diaInicio || diaFim != e.diaFim || hora != e.hora || (hora.isNotEmpty() && fim != e.fimOu)) campos += quando; if (repete != e.repete) campos["repete"] = repete?.json() ?: JsonNull
        if (avisoMexido && aviso != m.avisoDe(e)) campos["avisos"] = avisosJson(aviso) else if (e.hora.isEmpty() && hora.isNotEmpty() && e.avisos?.isEmpty() == true) campos["avisos"] = JsonNull // dia inteiro que ganhou hora volta ao padrão da agenda
        val para = agenda.takeIf { it != e.agenda }; if (campos.isEmpty() && para == null) { sair(); return true }
        sair(); c.quaisDias(m, e, "mudar", "dia" in campos, "repete" in campos, desistiu = { c.guardaSolto(v, this.also { salvo = false }) }) { al -> val f = v.mudar(e, JsonObject(campos), al, para, if (e.convidados > 0) avisar else null); vibra(Vibra.MEDIO); if ("dia" in campos) vai(dia, emptySet()); c.aviso("Compromisso salvo", desfazer = f.volta) }; return true
    }
    private fun padraoDaAgenda(m: Mesa) = m.agenda(agenda).avisos.minOrNull()

    companion object {
        /** A próxima meia hora, hoje; 9h, em outro dia. */
        fun horaBoa(m: Mesa, d: String) = if (d == m.hoje) hm(((minDe(m.agora) + 30) / 30 * 30).coerceAtMost(1410)) else "09:00"
        fun novo(m: Mesa, dia: String, hora: String = "", fim: String = "", lembrete: Boolean = false, inteiro: Boolean = false, diaFim: String = dia, titulo: String = "", local: String = "", nota: String = "", agenda: String = m.padrao, repete: Repeticao? = null, aviso: Int? = null): FormAgenda {
            val h = if (lembrete || inteiro) hora else hora.ifEmpty { horaBoa(m, dia) }; val f = if (h.isEmpty()) "" else fim.ifEmpty { AgendaRegras.umaHoraDepois(h) }
            return FormAgenda(null, null, titulo, local, nota, lembrete, dia, diaFim, h, f, agenda, null, repete, m).apply { this.aviso = aviso ?: padraoDoAviso(); avisoMexido = aviso != null; inicio = foto() }
        }
        fun de(m: Mesa, e: Evento) = FormAgenda(e, null, e.titulo, e.local, e.nota, false, e.diaInicio, e.diaFim, e.hora, e.fimOu, e.agenda, m.avisoDe(e), e.repete, m)
        fun deLembrete(m: Mesa, l: JsonObject) = FormAgenda(null, l, l.txt("title"), "", "", true, l.txt("date"), l.txt("date"), l.txt("time"), "", m.padrao, null, null, m)
    }
}
/** Quem está na frente recebe o dia para onde ir depois de salvar. A tela da Agenda preenche; fora dela, nada acontece. */
internal object IR_PARA { var vai: ((String, Set<String>) -> Unit)? = null }

@Composable internal fun Formulario(m: Mesa, f: FormAgenda, modifier: Modifier = Modifier, sair: () -> Unit) {
    val c = LocalCasca.current; val pc = c.noPc; val v = vibrador(); val foco = LocalFocusManager.current; val primeiro = remember { FocusRequester() }; var aberto by remember { mutableStateOf("") }; val dHoje = m.hoje
    fun salva() { f.salvar(c, m, sair, { d, n -> IR_PARA.vai?.invoke(d, n) }, v) }
    LaunchedEffect(Unit) { if (f.novo && f.titulo.text.isEmpty()) { delay(if (pc) 60 else 340); runCatching { primeiro.requestFocus() } } }
    fun abre(k: String) { foco.clearFocus(); if (k == "h" && f.hora.isEmpty()) f.poeHora(); aberto = if (aberto == k) "" else k }
    Column(modifier.fillMaxWidth()) {
        val tx = Cor.tx; val dica = if (f.novo) "O que é?" else "Título"
        BasicTextField(f.titulo, Modifier.fillMaxWidth().focusRequester(primeiro).semantics { contentDescription = "Título" }.then(if (pc) Modifier.onPreviewKeyEvent { e -> if (e.key == Key.Enter && e.type == KeyEventType.KeyDown) { salva(); true } else false } else Modifier), textStyle = Letra.al.copy(color = tx), cursorBrush = SolidColor(Cor.ac), inputTransformation = UmaLinha,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), onKeyboardAction = { foco.clearFocus() }, lineLimits = TextFieldLineLimits.MultiLine(1, 3), decorator = { dentro -> Box(Modifier.padding(top = 4.dp, bottom = 6.dp)) { if (f.titulo.text.isEmpty()) T(dica, estilo = Letra.al, cor = Cor.t2, linhas = 1); dentro() } })
        if (f.novo) Abas(listOf("Compromisso", "Lembrete"), if (f.lembrete) 1 else 0, Modifier.padding(top = 8.dp, bottom = 6.dp)) { aberto = ""; f.viraLembrete(it == 1) }
        AnimatedContent(f.lembrete, Modifier.fillMaxWidth(), { fadeIn(some(200)) togetherWith fadeOut(some(90)) using SizeTransform(false) { _, _ -> muda(260) } }, label = "tipo") { lem -> Column(Modifier.fillMaxWidth()) {
            if (lem) {
                LinhaForm("Dia") { Pilula(relDe(f.dia, dHoje), marcada = aberto == "d", nome = "Dia: ${relDe(f.dia, dHoje)}") { abre("d") } }; Abre(aberto == "d") { MesPequeno(f.dia, dHoje) { f.mudaDia(it) } }
                LinhaForm("Hora") { if (f.hora.isNotEmpty()) BotaoIcone(Icone.x, "Tirar a hora", tamanho = 18.dp, cor = Cor.t2) { f.hora = ""; aberto = "" }; PilulaDeHora(f.hora.ifEmpty { "sem hora" }, aberto == "h", "Hora", f.hora, null, { f.hora = it }) { abre("h") } }; Abre(aberto == "h" && f.hora.isNotEmpty() && !pc) { RodaDeHoras(f.hora) { f.hora = it } }
            } else {
                LinhaForm("Dia inteiro", Modifier.clickableChave { aberto = ""; f.inteiro(f.hora.isNotEmpty()) }) { Interruptor(f.hora.isEmpty(), "Dia inteiro") { aberto = ""; f.inteiro(it) } }
                LinhaForm("Começa") { Pilula(relDe(f.dia, dHoje), marcada = aberto == "d", nome = "Começa: ${relDe(f.dia, dHoje)}") { abre("d") }; if (f.hora.isNotEmpty()) PilulaDeHora(f.hora, aberto == "h", "Começa", f.hora, null, { f.mudaHora(it) }) { abre("h") } }
                Abre(aberto == "d") { MesPequeno(f.dia, dHoje) { f.mudaDia(it) } }; Abre(aberto == "h" && f.hora.isNotEmpty() && !pc) { RodaDeHoras(f.hora.ifEmpty { "09:00" }) { f.mudaHora(it) } }
                LinhaForm("Termina") { Pilula(relDe(f.diaFim, dHoje), marcada = aberto == "df", nome = "Termina: ${relDe(f.diaFim, dHoje)}") { abre("df") }; if (f.hora.isNotEmpty()) PilulaDeHora(f.fim, aberto == "f", "Termina", f.fim, f.hora.takeIf { f.dia == f.diaFim }, { f.fim = it; f.erro = "" }) { abre("f") } }
                Abre(aberto == "df") { MesPequeno(f.diaFim, dHoje) { f.diaFim = it; f.erro = "" } }; Abre(aberto == "f" && f.hora.isNotEmpty() && !pc) { RodaDeHoras(f.fim.ifEmpty { "10:00" }) { f.fim = it; f.erro = "" } }
                val dd = dow(f.dia); val ops = listOf(null to "Não repete", Repeticao("dia") to "Todo dia", Repeticao("semana", listOf(1, 2, 3, 4, 5)) to "De segunda a sexta", Repeticao("semana", listOf(dd)) to (if (dd == 0 || dd == 6) "Todo " else "Toda ") + SEMANA[dd], Repeticao("semana", listOf(dd), 2) to "A cada 2 semanas", Repeticao("mes") to "Todo dia ${diaDe(f.dia)}", Repeticao("ano") to "Todo ano")
                val r = f.repete; val nome = ops.find { it.first == r }?.second ?: repeteFalado(r, f.dia)
                Escolhe("Repete", if (r == null) "não" else nome.replaceFirstChar { it.lowercase() }, itens = (if (ops.none { it.first == r }) listOf(r to nome) else emptyList<Pair<Repeticao?, String>>()).plus(ops).map { (x, t) -> Op(null, t, x == r) { f.repete = x } }, largura = 250.dp, ligado = f.evento?.repete?.f != "outra")
                Escolhe("Agenda", m.nome(f.agenda), m.cor(f.agenda), m.criaveis.map { a -> Op(null, m.nome(a.id), a.id == f.agenda, m.cor(a.id)) { f.mudaAgenda(a.id) } })
                AnimatedVisibility(f.hora.isNotEmpty() || f.aviso != null || f.evento != null, enter = expandVertically(muda()) + fadeIn(some()), exit = shrinkVertically(muda()) + fadeOut(some())) { Escolhe("Aviso", textoDoAviso(f.aviso).replaceFirstChar { it.lowercase() }, itens = opcoesDeAviso(f.aviso, f.hora.isEmpty()).map { n -> Op(if (n == null) Icone.bellSlash else Icone.bell, textoDoAviso(n), n == f.aviso) { f.aviso = n; f.avisoMexido = true } }) }
                CampoDaFolha(f.local, "Local", 2); CampoDaFolha(f.nota, "Observação", 6, 2)
                if ((f.evento?.convidados ?: 0) > 0 && f.agenda != AGENDA_APP) LinhaForm(if (f.evento!!.convidados > 1) "Avisar os convidados por e-mail" else "Avisar quem foi convidado por e-mail", Modifier.padding(top = 6.dp)) { Interruptor(f.avisar, "Avisar por e-mail") { f.avisar = it } }
            }
        } }
        AnimatedVisibility(f.erro.isNotEmpty(), enter = expandVertically(muda()) + fadeIn(some()), exit = shrinkVertically(muda()) + fadeOut(some())) { var e by remember { mutableStateOf("") }; if (f.erro.isNotEmpty()) e = f.erro; val bu = Cor.bu; val r = remember { BringIntoViewRequester() }; LaunchedEffect(f.erro) { if (f.erro.isNotEmpty()) { delay(240); r.bringIntoView() } }
            Box(Modifier.fillMaxWidth().padding(top = 10.dp).bringIntoViewRequester(r).semantics { liveRegion = LiveRegionMode.Assertive }.fundo(bu, 16).padding(horizontal = 16.dp, vertical = 11.dp)) { T(e, estilo = Letra.forte) } }
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Botao(if (f.novo) "Marcar" else "Salvar", ::salva, Modifier.weight(1f), Tom.PRINCIPAL, ligado = f.titulo.text.isNotBlank(), altura = if (pc) 48.dp else 52.dp)
            if (!f.novo) RedondoNeutro(Icone.trash, "Apagar") { val e = f.evento; if (e != null) c.pedeApagar(m, e, sair) else { sair(); val x = m.viva.apagarLembrete(f.lembreteAntes!!.id); v(Vibra.MEDIO); c.aviso("Lembrete apagado", desfazer = x.volta) } }
        }
    }
}
private object UmaLinha : InputTransformation { override fun TextFieldBuffer.transformInput() { val s = asCharSequence(); if (s.contains('\n')) { val t = s.toString().replace('\n', ' '); replace(0, length, t); placeCursorAtEnd() } ; if (length > 200) revertAllChanges() } }
/** A linha inteira liga a chave. Só o toque: quem usa leitor de tela tem a própria chave, e esconder a linha esconderia a chave junto. */
@Composable private fun Modifier.clickableChave(f: () -> Unit): Modifier { val g = rememberUpdatedState(f); return pointerInput(Unit) { detectTapGestures { g.value() } } }
@Composable private fun LinhaForm(nome: String, modifier: Modifier = Modifier, fim: @Composable RowScope.() -> Unit) = Row(modifier.fillMaxWidth().heightIn(min = if (LocalCasca.current.noPc) 48.dp else 56.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(nome, Modifier.weight(1f)); fim() }
@Composable private fun Abre(sim: Boolean, dentro: @Composable () -> Unit) { val r = remember { BringIntoViewRequester() }; LaunchedEffect(sim) { if (sim) { delay(240); r.bringIntoView() } }; AnimatedVisibility(sim, enter = expandVertically(muda()) + fadeIn(some()), exit = shrinkVertically(muda()) + fadeOut(some())) { Box(Modifier.bringIntoViewRequester(r)) { dentro() } } }
/** No celular, a pílula abre a roda; no computador, uma lista de 15 em 15 minutos com a duração ao lado. */
@Composable private fun PilulaDeHora(texto: String, marcada: Boolean, nome: String, hora: String, desde: String?, por: (String) -> Unit, abrir: () -> Unit) {
    if (!LocalCasca.current.noPc) return Pilula(texto, marcada = marcada, nome = "$nome às $texto", aoTocar = abrir)
    val mz = rememberMenuzinho(); val de = if (desde != null) minDe(desde) + 15 else 0
    Pilula(texto, Modifier.prende(mz), marcada = mz.aberto, nome = "$nome às $texto") { mz.abre() }; mz.Itens((0 until (1440 - de + 14) / 15).map { i -> val x = de + i * 15; Op(null, hm(x), hm(x) == hora, direita = if (desde != null) dura(x - minDe(desde)) else "") { por(hm(x)) } }, "Hora", largura = 180.dp)
}
@Composable private fun Escolhe(nome: String, valor: String, ponto: Color? = null, itens: List<Op?>, largura: androidx.compose.ui.unit.Dp = 220.dp, ligado: Boolean = true) { val mz = rememberMenuzinho(); val foco = LocalFocusManager.current
    Box(Modifier.prende(mz)) { Row(Modifier.fillMaxWidth().then(if (ligado) Modifier.toqueLinha { foco.clearFocus(); mz.abre() } else Modifier).heightIn(min = if (LocalCasca.current.noPc) 48.dp else 56.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(nome, Modifier.weight(1f)); if (ponto != null) PontoDeCor(ponto); T(valor, cor = Cor.t2, linhas = 1); if (ligado) Ic(Icone.caretRight, 18.dp, Cor.t2) } }; mz.Itens(itens, nome, largura = largura) }
@Composable private fun CampoDaFolha(e: TextFieldState, dica: String, linhas: Int, minimo: Int = 1) { val tx = Cor.tx; val fundo = if (Cor.escuro) Cor.bu else Cor.bg
    BasicTextField(e, Modifier.fillMaxWidth().padding(top = 8.dp).semantics { contentDescription = dica }, textStyle = Letra.texto.copy(color = tx), cursorBrush = SolidColor(Cor.ac), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), lineLimits = TextFieldLineLimits.MultiLine(minimo, linhas), decorator = { dentro -> Box(Modifier.fundo(fundo, 18).padding(horizontal = 16.dp, vertical = 13.dp)) { if (e.text.isEmpty()) T(dica, cor = Cor.t2, linhas = 1); dentro() } }) }
internal fun Modifier.fundo(cor: Color, canto: Int): Modifier = background(cor, androidx.compose.foundation.shape.RoundedCornerShape(canto.dp))
