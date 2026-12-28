package app.minhavida.novo.controle

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import app.minhavida.novo.base.*
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.norm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

/* Avançado: todas as chaves que o Hermes aceita, com o nome técnico. O que já tem nome simples aparece com ele. */

/** Uma linha da lista: um ajuste com nome simples (aj) ou uma chave crua (ch). */
@Immutable internal class Tecnica(val aj: String, val ch: Chave?, val busca: String) { val id get() = aj.ifEmpty { ch!!.chave } }
internal enum class Quais(val nome: String) { MUDADAS("Mudadas"), TODAS("Todas"), SEM("Sem tela própria"), REINICIO("Pedem reinício") }
internal fun tecnicas(aj: List<Ajuste>, ch: List<Chave>, f: Quais, grupo: String, q: String): List<Tecnica> { val n = norm(q.trim())
    val nomes = aj.filter { !it.id.startsWith("fer.") }; fun de(a: Ajuste) = Tecnica(a.id, null, "${norm(a.nome)} ${norm(a.tecnico)}");
         fun de(c: Chave) = Tecnica("", c, c.busca);
         val cruas = ch.filter { it.ajuste.isEmpty() }
    if (n.length > 1) return nomes.map(::de).filter { n in it.busca } + cruas.filter { n in it.busca }.map(::de)
    if (grupo.isNotEmpty()) { val doGrupo = ch.filter { it.grupo == grupo }; val ids = doGrupo.mapNotNullTo(HashSet()) { it.ajuste.ifEmpty { null } }; return nomes.filter { it.id in ids }.map(::de) + doGrupo.filter { it.ajuste.isEmpty() }.map(::de) }
    return when (f) { Quais.MUDADAS -> nomes.filter { !it.noPadrao && !it.semValor }.map(::de) + cruas.filter { it.mudada }.map(::de); Quais.TODAS -> nomes.map(::de) + cruas.map(::de); Quais.SEM -> cruas.map(::de); Quais.REINICIO -> nomes.filter { it.vale == "R" }.map(::de) + cruas.filter { it.vale == "R" }.map(::de) } }
/** A lista pronta, montada fora da tela: são quase mil chaves. */
@Composable internal fun listaTecnica(k: EstadoDoControle, f: Quais, grupo: String, q: String): List<Tecnica>? { val ch = k.chaves; val aj by remember { derivedStateOf { k.todos() } }; val chave = "$f|$grupo|${q.trim()}"; return produceState<List<Tecnica>?>(null, ch, aj, chave) { value = withContext(Dispatchers.Default) { tecnicas(aj, ch, f, grupo, q) } }.value }
/** Os grupos do Hermes em português; o que não está aqui aparece com o nome dele. */
internal val GRUPOS = mapOf("agent" to "Agente", "security" to "Segurança", "auxiliary" to "Tarefas de apoio", "bedrock" to "Nuvem da Amazon", "browser" to "Navegador", "general" to "Geral", "compression" to "Resumo de conversa", "curator" to "Faxina de skills", "dashboard" to "Painel do Hermes", "display" to "Aparência", "database" to "Banco de dados", "delegation" to "Ajudantes", "desktop" to "Programa do Hermes", "gateway" to "Ligação com o app", "hooks" to "Ganchos",
    "kanban" to "Quadro de tarefas", "local_runtime" to "Modelos daqui", "logging" to "Registros", "loops" to "Repetição", "memory" to "Memória", "moa" to "Vários modelos juntos", "model" to "Modelo", "model_catalog" to "Lista de modelos", "attachments" to "Anexos", "terminal" to "Terminal", "tts" to "Voz: falar", "stt" to "Voz: ouvir", "voice" to "Voz", "web" to "Internet", "skills" to "Skills", "sessions" to "Conversas", "tools" to "Ferramentas", "privacy" to "Privacidade", "updates" to "Atualização", "vision" to "Imagem", "cron" to "Agendadas", "approvals" to "Permissões", "human_delay" to "Ritmo de resposta")
internal fun nomeDoGrupo(g: String) = GRUPOS[g] ?: bonito(g)

internal fun abrirTecnica(k: EstadoDoControle, c: Casca, x: Tecnica) { if (x.aj.isNotEmpty()) c.abrirAjuste(k, x.aj) else abrirChave(k, c, x.ch!!.chave) }
internal fun abrirChave(k: EstadoDoControle, c: Casca, nome: String) { if (c.noPc) k.aoLado = nome; c.janela(if (c.noPc) "Chave" else nome, lado = true, aoFechar = { if (k.aoLado == nome) k.aoLado = "" }) { val x = k.chaves.find { it.chave == nome } ?: return@janela; val v = vibrador(); val ctx = androidx.compose.ui.platform.LocalContext.current
    T(quebravel(nome), Modifier.padding(end = if (LocalNoLado.current) 0.dp else 40.dp), Letra.forte); T("${nomeDoGrupo(x.grupo)}. Sem nome simples ainda.", Modifier.padding(top = 4.dp, bottom = 14.dp), cor = Cor.t2)
    if (x.senha) { Fato("Estado", (x.valor as? JsonPrimitive)?.contentOrNull ?: "faltando"); S("É uma senha. Aqui só aparece se está configurada ou não. Para trocar, abra Conexões.") }
    else if (!x.muda) { Fato("Agora", emTexto(x.valor)); S("Esta só se muda no computador: o app não tem como conferir o que ela aceita.", Modifier.padding(top = 4.dp)) }
    else { val booleana = (x.valor as? JsonPrimitive)?.booleanOrNull ?: (x.padrao as? JsonPrimitive)?.booleanOrNull; val numero = x.tipo in setOf("number", "integer", "float") || (x.padrao as? JsonPrimitive)?.let { !it.isString && it.doubleOrNull != null } == true
        if (x.opcoes.isNotEmpty()) Column { for (o in x.opcoes) LinhaDeOpcao(emTexto(o), "", o == x.valor) { v(Vibra.LEVE); k.mudarChave(c, nome, o) } }
        else if (booleana != null) Faixa(if (booleana) "Ligado" else "Desligado", booleana, nome = nome) { k.mudarChave(c, nome, JsonPrimitive(it)) }
        else { val lista = x.valor is JsonArray || x.padrao is JsonArray; fun escrito(e: JsonElement) = when (e) { is JsonNull -> ""; is JsonArray -> e.joinToString(", ") { (it as? JsonPrimitive)?.content ?: it.toString() }; is JsonPrimitive -> e.content; else -> e.toString() }
            val campo = rememberTextFieldState(escrito(x.valor)); LaunchedEffect(x.valor) { if (escrito(x.valor) != campo.text.toString()) campo.setTextAndPlaceCursorAtEnd(escrito(x.valor)) }
            fun grava() { val t = campo.text.toString().trim(); val y: JsonElement = if (lista) JsonArray(t.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map(::JsonPrimitive)) else if (!numero) JsonPrimitive(t) else t.replace(',', '.').toDoubleOrNull()?.let { if (it == Math.rint(it) && '.' !in t && ',' !in t) JsonPrimitive(it.toLong()) else JsonPrimitive(it) } ?: run { v(Vibra.ERRO); c.aviso("Essa chave só aceita número."); return }; k.mudarChave(c, nome, y) }
            Campo(campo, "automático", teclado = if (numero) KeyboardType.Decimal else KeyboardType.Text, acao = androidx.compose.ui.text.input.ImeAction.Done, fim = { BotaoIcone(Icone.check, "Guardar", tamanho = 20.dp) { grava() } }) { grava() }; if (lista) S("Separe os itens com vírgula.", Modifier.padding(top = 6.dp)) }
        Column(Modifier.padding(top = 14.dp)) { Fato("Padrão", emTexto(x.padrao)) { if (x.mudada && x.padrao !is JsonNull) Botao("Voltar ao padrão", { k.mudarChave(c, nome, x.padrao) }, tom = Tom.TEXTO, altura = 44.dp) }; Fato("Vale", if (x.vale == "?") "não confirmei quando" else x.valeTexto) }
        S("O Hermes confere antes de gravar. Valor errado não entra.", Modifier.padding(top = 8.dp)) }
    Acao("Copiar o nome", Tom.TEXTO) { copiarTecnico(c, ctx, nome) } } }
/** Uma linha no celular. */
@Composable internal fun LinhaTecnica(k: EstadoDoControle, x: Tecnica, modifier: Modifier = Modifier) { val c = LocalCasca.current; val a = if (x.aj.isEmpty()) null else k.aj(x.aj); val ch = x.ch; if (a == null && ch == null) return
    Row(modifier.fillMaxWidth().linha { abrirTecnica(k, c, x) }.heightIn(min = 68.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { if (a != null) { T(a.nome, linhas = 1); S(a.tecnico, linhas = 1) } else { S(quebravel(ch!!.chave), cor = Cor.tx); S(nomeDoGrupo(ch.grupo)) } }
        T(a?.naLinha ?: emTexto(ch!!.valor), Modifier.widthIn(max = 130.dp), if (a?.noPadrao == false || ch?.mudada == true) Letra.forte else Letra.texto, if (a?.noPadrao == false || ch?.mudada == true) Cor.tx else Cor.t2, 1) } }
/** Uma linha da tabela do computador: nome, agora, padrão e quando vale. */
@Composable internal fun LinhaDaTabela(k: EstadoDoControle, x: Tecnica, quatro: Boolean, modifier: Modifier = Modifier) { val c = LocalCasca.current; val a = if (x.aj.isEmpty()) null else k.aj(x.aj); val ch = x.ch; if (a == null && ch == null) return; val on by remember(x.id) { derivedStateOf { k.aoLado == x.id } }; val ctx = androidx.compose.ui.platform.LocalContext.current; val mudada = a?.noPadrao == false || ch?.mudada == true
    Row(modifier.fillMaxWidth().aoBotaoDireito { c.mesa?.abreMenu(listOf(ItemDeMenu(Icone.copy, "Copiar o nome técnico") { copiarTecnico(c, ctx, a?.tecnico ?: ch!!.chave) })) }.linha(on, 18.dp) { abrirTecnica(k, c, x) }.heightIn(min = 60.dp).padding(vertical = 4.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T(a?.nome ?: ch!!.chave, linhas = 1); S(a?.tecnico ?: nomeDoGrupo(ch!!.grupo), linhas = 1) }; val col = if (quatro) 128.dp else 110.dp
        T(a?.naLinha ?: emTexto(ch!!.valor), Modifier.width(col), if (mudada) Letra.forte else Letra.texto, if (mudada || a != null) Cor.tx else Cor.t2, 1); T(a?.padraoTexto ?: if (ch!!.senha) "" else emTexto(ch.padrao), Modifier.width(col), cor = Cor.t2, linhas = 1)
        if (quatro) S((a?.vale ?: ch!!.vale).let { if (it == "?") "não confirmado" else a?.valeTexto ?: ch!!.valeTexto }, Modifier.width(186.dp)) } }
