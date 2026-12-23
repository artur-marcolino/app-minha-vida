package app.minhavida.ui.telas

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.minhavida.dados.ErroServidor
import app.minhavida.dados.EstadoGoogle
import app.minhavida.dados.Mv
import app.minhavida.nucleo.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Abre o login do Google no navegador do sistema; na volta a agenda é buscada de novo. */
@Composable internal fun agendaConectar(): () -> Unit {
    val c = LocalContext.current; val mv = LocalMv.current
    return { try { CustomTabsIntent.Builder().setShareState(CustomTabsIntent.SHARE_STATE_OFF).build().launchUrl(c, Uri.parse(mv.enderecoLogin())) } catch (e: ActivityNotFoundException) { mv.avisar("Este aparelho não tem navegador para conectar.") } }
}

/** O que dizer quando o Google não respondeu bem. Sem confirmação, o dono confere antes de repetir. */
private fun erroGoogle(e: Exception, verbo: String): String = when {
    e is ErroServidor && e.codigo == "tool_error" -> "O Google recusou: ${e.message}"
    e is ErroServidor && e.codigo == "needs_reauth" -> "Conecte o Google Agenda de novo para $verbo."
    e is SemRede && (e.cause is java.net.ConnectException || e.cause is java.net.UnknownHostException) -> "Sem conexão agora. Tente de novo quando voltar."
    e is SemSessao -> e.message!!
    else -> "Não deu para confirmar. Confira a agenda antes de tentar de novo."
}

/** Um pedido ao Google feito por uma folha: segue mesmo se ela fechar e, nesse caso, o erro aparece na faixa de aviso. */
private class Pedido(private val mv: Mv) {
    var andando by mutableStateOf(false); private set
    var erro by mutableStateOf(""); var viva = true
    fun fazer(verbo: String, ok: String, acao: suspend () -> Unit, depois: () -> Unit) {
        if (andando) return
        andando = true; erro = ""
        mv.escopo.launch {
            try { acao(); mv.avisar(ok); if (viva) depois() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { val t = erroGoogle(e, verbo); if (viva) erro = t else mv.avisar(t); if (e is ErroServidor && e.codigo == "needs_reauth") mv.google.atualizar(true) }
            finally { andando = false }
        }
    }
}
@Composable private fun pedido(): Pedido { val mv = LocalMv.current; val p = remember { Pedido(mv) }; DisposableEffect(p) { onDispose { p.viva = false } }; return p }

@Composable private fun Erro(s: String) { if (s.isNotEmpty()) T(s, Modifier.fillMaxWidth().background(Cor.ambar).padding(horizontal = 8.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Assertive }, Letra.miudo) }
private val FRASE = KeyboardOptions(KeyboardCapitalization.Sentences)
private const val FIM_ANTES = "O fim precisa ser depois do início."

@Composable internal fun AgendaFolhaNovo(r: AgendaRegras.Rascunho, diaInicial: LocalDate, estado: EstadoGoogle, irPara: (LocalDate) -> Unit, fechar: () -> Unit) {
    val mv = LocalMv.current; val p = pedido()
    var titulo by rememberSaveable { mutableStateOf(r.titulo) }
    var dia by rememberSaveable { mutableStateOf(diaInicial.iso) }
    var hora by rememberSaveable { mutableStateOf(r.hora) }
    var fim by rememberSaveable { mutableStateOf("") }
    var nota by rememberSaveable { mutableStateOf("") }
    // até o dono mexer, acompanha a conexão com o Google
    var escolha by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val google = estado != EstadoGoogle.CONECTAR && (escolha ?: (estado == EstadoGoogle.OK))
    val d = data(dia) ?: diaInicial
    fun salvar() {
        val s = titulo.trim(); if (s.isEmpty()) return
        if (google) {
            if (hora.isNotEmpty() && fim.isNotEmpty() && fim <= hora) { p.erro = FIM_ANTES; return }
            p.fazer("salvar", "Salvo no Google Agenda", { mv.google.criar(s, d, hora, fim, nota.trim()) }) { irPara(d); fechar() }
        } else { mv.criar("events", objeto("id" to novoId(), "title" to s, "date" to d.iso, "time" to hora, "note" to nota.trim())); irPara(d); fechar() }
    }
    Folha("NOVO COMPROMISSO", fechar, titulo != r.titulo || nota.isNotEmpty(), botoes = {
        Spacer(Modifier.weight(1f)); Botao(if (p.andando) "Salvando" else "Salvar", ::salvar, tipo = Tipo.PRINCIPAL, ligado = titulo.isNotBlank() && !p.andando)
    }) {
        Campo(titulo, { titulo = it }, rotulo = "Título", linhas = 3, teclado = FRASE)
        CampoData("Data", d, { if (it != null) dia = it.iso }, podeSemData = false)
        CampoHora("Início", hora, { fim = AgendaRegras.fimAoMudar(hora, fim, it); hora = it; p.erro = "" })
        // compromisso só do app não tem hora de fim nos dados
        if (google && hora.isNotEmpty()) CampoHora("Fim", fim, { fim = it; p.erro = "" }, vazio = "1 hora")
        Campo(nota, { nota = it }, rotulo = "Observação", linhas = 8, minLinhas = 2, teclado = FRASE)
        if (estado != EstadoGoogle.CONECTAR) Interruptor("Salvar no Google Agenda", google, { escolha = it; p.erro = "" })
        Erro(p.erro + if (p.erro.isNotEmpty() && p.erro != FIM_ANTES) " Ou desligue a opção para salvar só no app." else "")
    }
}

@Composable internal fun AgendaFolhaLocal(e: Evento, irPara: (LocalDate) -> Unit, fechar: () -> Unit) {
    val mv = LocalMv.current
    var titulo by rememberSaveable(e.id) { mutableStateOf(e.titulo) }
    var dia by rememberSaveable(e.id) { mutableStateOf(e.dia) }
    var hora by rememberSaveable(e.id) { mutableStateOf(e.hora) }
    var nota by rememberSaveable(e.id) { mutableStateOf(e.nota) }
    fun salvar() {
        val s = titulo.trim(); if (s.isEmpty()) return
        // só o que foi mudado aqui: o resto pode ter mudado em outro aparelho com a folha aberta
        val c = listOfNotNull(("title" to s).takeIf { s != e.titulo }, ("date" to dia).takeIf { dia != e.dia }, ("time" to hora).takeIf { hora != e.hora }, ("note" to nota.trim()).takeIf { nota.trim() != e.nota.trim() })
        if (c.isNotEmpty()) mv.editar("events", e.id) { it.com(*c.toTypedArray(), "ex" to null) }
        if (dia != e.dia) data(dia)?.let(irPara)
        fechar()
    }
    Folha("COMPROMISSO", fechar, titulo != e.titulo || dia != e.dia || hora != e.hora || nota != e.nota, botoes = {
        Botao(null, { fechar(); mv.apagar("events", e.id, "Compromisso apagado") }, icone = Icone.trash, descricao = "Apagar compromisso")
        Spacer(Modifier.weight(1f)); Botao("Salvar", ::salvar, tipo = Tipo.PRINCIPAL, ligado = titulo.isNotBlank())
    }) {
        Campo(titulo, { titulo = it }, rotulo = "Título", linhas = 3, teclado = FRASE)
        CampoData("Data", data(dia), { if (it != null) dia = it.iso }, podeSemData = false)
        CampoHora("Hora", hora, { hora = it })
        Campo(nota, { nota = it }, rotulo = "Observação", linhas = 8, minLinhas = 2, teclado = FRASE)
    }
}

/** Primeiro o detalhe, com os links; Editar troca a mesma folha pelo formulário. Evento de outra pessoa só mostra. */
@Composable internal fun AgendaFolhaGoogle(e: Evento, h: LocalDate, irPara: (LocalDate) -> Unit, fechar: () -> Unit) {
    val mv = LocalMv.current; val c = LocalContext.current; val p = pedido()
    var editando by rememberSaveable(e.id) { mutableStateOf(false) }
    var apagando by rememberSaveable(e.id) { mutableStateOf(false) }
    var titulo by rememberSaveable(e.id) { mutableStateOf(e.titulo) }
    var dia by rememberSaveable(e.id) { mutableStateOf(e.diaInicio) }
    var hora by rememberSaveable(e.id) { mutableStateOf(e.hora) }
    var fim by rememberSaveable(e.id) { mutableStateOf(e.fim) }
    var local by rememberSaveable(e.id) { mutableStateOf(e.local) }
    var nota by rememberSaveable(e.id) { mutableStateOf(e.nota) }
    var avisar by rememberSaveable(e.id) { mutableStateOf(true) }
    val mudou = editando && (titulo != e.titulo || dia != e.diaInicio || hora != e.hora || fim != e.fim || local != e.local || nota != e.nota)
    fun abrir(url: String) { try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (x: ActivityNotFoundException) { mv.avisar("Nenhum app deste aparelho abre esse link.") } }
    fun salvar() {
        val d = data(dia) ?: return
        val corpo = AgendaRegras.paraGoogle(e, AgendaRegras.Mudanca(titulo, d, hora, fim, local, nota), avisar)
        if (corpo == null) { p.erro = FIM_ANTES; return }
        if (corpo.size == 1) return fechar()
        p.fazer("salvar", "Alterado no Google Agenda", { mv.http.api("POST", "/api/tool/gcal/update_event", corpo); mv.google.atualizar(true) }) { if (dia != e.diaInicio) irPara(d); fechar() }
    }
    Folha(if (editando) "EDITAR EVENTO" else "GOOGLE AGENDA", fechar, mudou, botoes = if (!e.podeEditar) null else { {
        Botao(null, { apagando = true }, icone = Icone.trash, descricao = "Apagar do Google Agenda", ligado = !p.andando)
        Spacer(Modifier.weight(1f))
        if (editando) Botao(if (p.andando) "Salvando" else "Salvar", ::salvar, tipo = Tipo.PRINCIPAL, ligado = titulo.isNotBlank() && !p.andando)
        else Botao("Editar", { editando = true }, tipo = Tipo.PRINCIPAL)
    } }) {
        if (editando) {
            Campo(titulo, { titulo = it }, rotulo = "Título", linhas = 3, teclado = FRASE)
            CampoData(if (e.diaFim > e.diaInicio) "Primeiro dia" else "Data", data(dia), { if (it != null) dia = it.iso }, podeSemData = false)
            CampoHora("Início", hora, { fim = AgendaRegras.fimAoMudar(hora, fim, it); hora = it; p.erro = "" })
            if (hora.isNotEmpty()) CampoHora("Fim", fim, { fim = it; p.erro = "" }, vazio = "1 hora")
            Campo(local, { local = it }, rotulo = "Local", linhas = 2, teclado = FRASE)
            Campo(nota, { nota = it }, rotulo = "Descrição", linhas = 8, minLinhas = 2, teclado = FRASE)
            if (e.convidados > 0) Interruptor("Avisar ${e.convidados} ${plural(e.convidados, "convidado")} por e-mail", avisar, { avisar = it })
            if (e.repetido) T("Este evento se repete: a mudança vale só para este dia.", estilo = Letra.miudo, cor = Cor.apagado)
        } else {
            T(e.titulo, estilo = Letra.barra.copy(fontSize = 19.sp, lineHeight = 26.sp))
            Column {
                Dado(Icone.cal, AgendaRegras.quando(e, h) + if (e.repetido) " · repete" else "")
                if (e.local.isNotEmpty()) Dado(Icone.pin, e.local)
                if (e.convidados > 0) Dado(Icone.dots, "${e.convidados} ${plural(e.convidados, "convidado")}" + if (e.podeEditar) "" else ". Só quem organizou pode alterar.")
                else if (!e.podeEditar) Dado(Icone.lock, "Só quem organizou pode alterar.")
            }
            if (e.nota.isNotEmpty()) T(e.nota)
            if (e.video.isNotEmpty() || e.link.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (e.video.isNotEmpty()) Botao("Entrar na chamada", { abrir(e.video) }, tipo = Tipo.PRINCIPAL)
                if (e.link.isNotEmpty()) Botao("Ver no Google", { abrir(e.link) })
            }
        }
        Erro(p.erro)
    }
    if (apagando) Dialog({ apagando = false }, DialogProperties()) {
        Janela("AVISO.SYS", faixa = Faixa.AVISO) {
            T("Apagar do Google Agenda?", estilo = Letra.barra)
            T(when { e.repetido -> "Sai só este dia. As outras repetições ficam."; e.diaFim > e.diaInicio && e.diaTodo -> "O evento sai de todos os dias dele. Não dá para desfazer."; else -> "“${e.titulo}” sai da agenda. Não dá para desfazer." })
            if (e.convidados > 0) Interruptor("Avisar ${e.convidados} ${plural(e.convidados, "convidado")} por e-mail", avisar, { avisar = it })
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) {
                Botao("Cancelar", { apagando = false })
                Botao("Apagar", {
                    apagando = false
                    p.fazer("apagar", "Apagado do Google Agenda", {
                        mv.http.api("POST", "/api/tool/gcal/delete_event", objeto("eventId" to e.gid, "notificationLevel" to if (e.convidados == 0) null else if (avisar) "ALL" else "NONE")); mv.google.atualizar(true)
                    }, fechar)
                }, tipo = Tipo.PRINCIPAL)
            }
        }
    }
}

@Composable private fun Dado(icone: Icone, texto: String) = Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Pixel(icone, 16.dp, Cor.azul); T(texto, Modifier.weight(1f)) }
