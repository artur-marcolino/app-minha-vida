package app.minhavida.novo.chat

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.coroutines.*

internal fun opcoesDaResposta(a: Acoes, turno: String, ctx: Context) { val t = a.turno(turno) ?: return; a.casca.folha("Opções da resposta", NoPc.BALAO) { f ->
    val ultima = a.cv.turnos.lastOrNull { !it.dono }?.id == turno; val pergunta = a.cv.turnos.let { l -> l.take(l.indexOfFirst { it.id == turno }.coerceAtLeast(0)).lastOrNull { it.dono } }; val vibra = vibrador()
    S(listOf(t.em?.let(::horaDe).orEmpty(), if (t.passos || (t.duracao ?: 0) > 0) resumoPassos(t).replaceFirstChar { it.lowercase(PT) }.replace(" · ", ", ") else "").filter { it.isNotEmpty() }.joinToString(", "), Modifier.padding(bottom = 4.dp))
    LinhaIc("Copiar", icone = Icone.copy) { copiar(ctx, semMarcadores(t.texto)); vibra(Vibra.LEVE); f.fechar(); a.casca.aviso("Copiado", ms = 1800) }
    LinhaIc(if (a.cs.leitor.lendo == turno) "Parar de ouvir" else "Ouvir", icone = Icone.speakerHigh) { f.fechar(); a.ouvir(turno) }
    if (pergunta != null && !t.noticia) { LinhaIc("Editar a pergunta", icone = Icone.pencilSimple) { f.fechar(); a.editar(semMarcadores(pergunta.texto)) }; if (ultima) LinhaIc("Refazer a resposta", icone = Icone.arrowsClockwise) { f.fechar(); a.deNovo() } }
    val u = t.custo; if (u != null) { var on by remember { mutableStateOf(false) }; LinhaIc("Quanto custaria", icone = Icone.coins, fim = { T(custo(u.num("usd")).removePrefix("≈ "), estilo = Letra.texto.coluna(), cor = Cor.t2) }) { on = !on }
        AbreEFecha(on) { S("Entrada ${tokens((u.num("entrada") ?: 0.0) + (u.num("cacheLido") ?: 0.0) + (u.num("cacheGravado") ?: 0.0))}, saída ${tokens(u.num("saida"))} tokens. É só o preço pela API: você usa o plano e não paga isso.", Modifier.padding(start = 38.dp, bottom = 10.dp)) } }
} }

/** Renomear, arquivos e apagar. depois: o que a tela faz quando a conversa sai. */
internal fun opcoesDaConversa(c: Casca, id: String, titulo: String) { c.folha("Opções da conversa") { f ->
    var pagina by remember { mutableStateOf("") }; val cs = Conversas.de(LocalContext.current); val e = cs.mv.escopo
    Paginas(pagina, { if (it.isEmpty()) 0 else 1 }) { p -> Column(Modifier.fillMaxWidth()) { when (p) {
        "nome" -> { val campo = rememberTextFieldState(cs.lista?.find { it.id == id }?.titulo ?: titulo); val foco = remember { FocusRequester() }
            fun salvar() { val v = campo.text.toString().trim().take(120); if (v.isEmpty()) return; f.fechar(); e.launch { try { cs.renomear(id, v) } catch (x: CancellationException) { throw x } catch (x: Exception) { c.aviso(x.message ?: "Não consegui mudar o nome.") } } }
            S("Nome da conversa", Modifier.padding(bottom = 8.dp)); Campo(campo, "Nome da conversa", acao = ImeAction.Done, foco = foco, aoTerminar = ::salvar); Botao("Salvar", ::salvar, Modifier.fillMaxWidth().padding(top = 16.dp), Tom.PRINCIPAL); LaunchedEffect(Unit) { delay(180); runCatching { foco.requestFocus() }; campo.edit { selectAll() } } }
        "arquivos" -> { val cv = remember { cs.aberta(id) }; var lidos by remember { mutableStateOf(cv.carregada) }; LaunchedEffect(Unit) { cs.lerArquivos(cv); lidos = true }
            Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) { BotaoIcone(Icone.caretLeft, "Voltar", tamanho = 22.dp) { pagina = "" }; T("Arquivos", estilo = Letra.t1) }
            val l = cv.arquivos.values.sortedByDescending { it.criado }; if (l.isEmpty()) { if (lidos) T("Nenhum arquivo nesta conversa.", Modifier.padding(top = 8.dp, bottom = 16.dp), cor = Cor.t2) else Esqueleto(2) } else for (q in l) Box(Modifier.padding(top = 12.dp)) { UmArquivo(cs, q, cv) } }
        else -> { T(cs.lista?.find { it.id == id }?.titulo ?: titulo, Modifier.padding(bottom = 6.dp), Letra.t1, linhas = 2); LinhaIc("Renomear", icone = Icone.pencilSimple) { pagina = "nome" }; LinhaIc("Arquivos", icone = Icone.folder) { pagina = "arquivos" }; LinhaIc("Apagar", icone = Icone.trash) { f.fechar(); apagarConversa(c, cs, id) } }
    } } }
} }

/** Some já da lista; só vai ao servidor quando o prazo do Desfazer passa, porque lá não tem volta. */
internal fun apagarConversa(c: Casca, cs: Conversas, id: String) {
    val fim = System.currentTimeMillis() + 5200; cs.esconder(id); if (c.topo.id == "chat/conversa" && c.topo.txt("id") == id) c.trocar("chat/inicio")
    val vai = cs.mv.escopo.launch { delay(fim - System.currentTimeMillis()); try { cs.apagar(id) } catch (x: CancellationException) { throw x } catch (x: Exception) { cs.mostrarDeNovo(id); c.aviso(x.message ?: "Não consegui apagar a conversa.") } }
    c.aviso("Conversa apagada", desfazer = { vai.cancel(); cs.mostrarDeNovo(id) })
}

internal fun folhaDoPedido(c: Casca, cs: Conversas, a: Agente, p: PedidoDeOk) { c.folha(a.titulo) { f -> val v = remember { Verbos(p.motivo, p.comando) }; val vibra = vibrador()
    S(a.titulo, Modifier.padding(bottom = 2.dp), linhas = 1); T(v.titulo, estilo = Letra.t1); if (v.apoio.isNotEmpty()) T(v.apoio, Modifier.padding(top = 12.dp), cor = Cor.t2); if (p.comando.isNotBlank()) CaixaDeTexto(p.comando, Modifier.padding(top = 12.dp))
    fun d(sim: Boolean) { vibra(if (sim) Vibra.MEDIO else Vibra.LEVE); f.fechar(); cs.agentes.responder(a.id, a.run, p.id, sim) { c.aviso(it) }; if (sim) c.espia(Humor.FELIZ, "pode deixar!") }
    Row(Modifier.fillMaxWidth().padding(top = 22.dp), Arrangement.spacedBy(8.dp)) { Botao(v.sim, { d(true) }, Modifier.weight(1f), Tom.PRINCIPAL); Botao(v.nao, { d(false) }, Modifier.weight(1f)) }
} }
