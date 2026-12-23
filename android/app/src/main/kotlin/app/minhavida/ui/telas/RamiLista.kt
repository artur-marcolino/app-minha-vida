package app.minhavida.ui.telas

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Todas as conversas, por dia. */
@Composable internal fun TelaConversas(cs: Conversas) {
    val nav = LocalNav.current; val h = hojeAgora(); val vida = LocalLifecycleOwner.current; val e = rememberCoroutineScope()
    var busca by rememberSaveable { mutableStateOf("") }; var menu by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(vida) { vida.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { cs.carregarLista(); delay(if (cs.erroLista.isEmpty() && cs.lista?.any { it.trabalhando } == true) 5000 else 30_000) } } }
    val l = cs.lista; val grupos = remember(l, busca, h) { agruparConversas(l.orEmpty(), busca, h) }
    Tela(Area.RAMI, "RAMI.SYS · conversas", true, Faixa.RAMI, aoCriar = { nav.ir(Area.RAMI, "nova") }, criarDescricao = "Nova conversa") {
        item("janela") {
            Janela("CONVERSAS.DIR", faixa = Faixa.RAMI) {
                Campo(busca, { busca = it }, dica = "Procurar conversa")
                if (cs.erroLista.isNotEmpty()) { Etiqueta(cs.erroLista, fundo = Cor.ambar); Botao("Tentar de novo", { e.launch { cs.carregarLista() } }) }
                when {
                    l == null -> if (cs.erroLista.isEmpty()) Carregando()
                    l.isEmpty() -> Vazio("Nenhuma conversa ainda", "Mande a primeira mensagem para a Rami.", "Nova conversa") { nav.ir(Area.RAMI, "nova") }
                    grupos.isEmpty() -> T("Nada com “$busca”.", cor = Cor.apagado)
                    else -> for ((nome, itens) in grupos) Column {
                        Secao(nome)
                        for (x in itens) Linha(onClick = { nav.ir(Area.RAMI, "conversa:${x.id}") }, aoSegurar = { menu = x.id }) {
                            T(x.titulo, Modifier.weight(1f), linhas = 1)
                            if (x.trabalhando) Etiqueta("trabalhando", fundo = Cor.azul) else T(quandoConversa(x.quando, h), estilo = Letra.miudo, cor = Cor.apagado, linhas = 1)
                            BotaoIcone(Icone.dots, "Opções de ${x.titulo}", { menu = x.id })
                        }
                    }
                }
            }
        }
    }
    menu?.let { m -> l?.find { it.id == m }?.let { x -> MudarConversa(cs, x.id, x.titulo, { menu = null }) { menu = null } } }
}

/** Renomear e apagar. */
@Composable private fun MudarConversa(cs: Conversas, id: String, titulo: String, fechar: () -> Unit, extra: @Composable ColumnScope.() -> Unit = {}, aoApagar: () -> Unit) {
    val e = rememberCoroutineScope(); var nome by rememberSaveable(id) { mutableStateOf<String?>(null) }; var apagar by rememberSaveable { mutableStateOf(false) }; var erro by remember { mutableStateOf<String?>(null) }; var ocupado by remember { mutableStateOf(false) }
    fun fazer(depois: () -> Unit, f: suspend () -> Unit) { if (ocupado) return; ocupado = true; erro = null; e.launch { try { f(); depois() } catch (x: CancellationException) { throw x } catch (x: Exception) { erro = x.message ?: "Não consegui." } finally { ocupado = false } } }
    val n = nome
    if (n != null) Folha("RENOMEAR.DLG", fechar, n.trim() != titulo, botoes = { Botao("Cancelar", fechar); Botao("Salvar", { fazer(fechar) { cs.renomear(id, n.trim()) } }, Modifier.weight(1f), Tipo.PRINCIPAL, ligado = n.isNotBlank() && !ocupado) }) { Campo(n, { nome = it.take(120) }, rotulo = "Nome da conversa", erro = erro) }
    else Folha("CONVERSA.MNU", fechar) {
        T(titulo, estilo = Letra.barra, linhas = 2)
        erro?.let { Etiqueta(it, fundo = Cor.ambar) }
        Column { extra(); ItemMenu("Renomear", Icone.note, { nome = titulo }); ItemMenu("Apagar conversa", Icone.trash, { apagar = true }) }
    }
    if (apagar) Confirmar("Apagar esta conversa?", "“$titulo” e os arquivos dela saem do app. Não tem como desfazer.", "Apagar", { apagar = false; fazer(aoApagar) { cs.apagar(id) } }, { apagar = false })
}

/** Os três pontos da conversa aberta. */
@Composable internal fun MenuDaConversa(cs: Conversas, c: ConversaAberta, fechar: () -> Unit, ver: (ArquivoConversa) -> Unit, aoApagar: () -> Unit) {
    val nav = LocalNav.current; var arquivos by rememberSaveable { mutableStateOf(false) }
    if (arquivos) Folha("ARQUIVOS.DIR", fechar) {
        LaunchedEffect(Unit) { cs.lerArquivos(c) }
        val l = c.arquivos.values.sortedByDescending { it.criado }
        if (l.isEmpty()) T("Nenhum arquivo nesta conversa.", cor = Cor.apagado)
        Column { for (a in l) Linha(onClick = { fechar(); ver(a) }) { Pixel(if (a.imagem) Icone.eye else if (a.audio) Icone.voice else if (a.texto) Icone.note else Icone.disk, 16.dp); T(a.nome, Modifier.weight(1f), linhas = 1); T(tamanho(a.tamanho), estilo = Letra.miudo, cor = Cor.apagado) } }
    } else MudarConversa(cs, c.id, c.titulo, fechar, {
        ItemMenu("Nova conversa", Icone.plus, { fechar(); nav.ir(Area.RAMI, "nova") }); ItemMenu("Arquivos", Icone.disk, { arquivos = true })
    }, aoApagar)
}
