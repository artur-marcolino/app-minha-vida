package app.minhavida.novo.controle

import androidx.compose.runtime.Composable
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.quemResponde
import app.minhavida.novo.pc.ajustesNaPaleta

/** No computador é uma tela só, com os assuntos ao lado: por isso a mesma composição em todas, e trocar de assunto não a refaz. */
private val PC: @Composable (TelaViva) -> Unit = { ControlePc(it) }
private fun tela(nome: String, celular: @Composable (TelaViva) -> Unit) = Tela("controle/$nome", if (nome == "geral") Alto.MENU else Alto.VOLTAR, larguraMin = 760, pc = PC, celular = celular)

val AreaControle = Area("controle", "Controle", Icone.slidersHorizontal, "controle/geral", 50, listOf(
    tela("geral") { Geral(it) }, tela("modelos") { Modelos(it) }, tela("permissoes") { Permissoes(it) }, tela("ferramentas") { TelaFerramentas(it) }, tela("conexoes") { Conexoes(it) }, tela("skills") { Skills(it) }, tela("skill") { UmaSkill(it) }, tela("memoria") { Memoria(it) },
    tela("agentes") { Agentes(it) }, tela("agendadas") { Agendadas(it) }, tela("saude") { SaudeDoSistema(it) }, tela("historico") { Historico(it) }, tela("avancado") { Avancado(it) }),
    novo = { c -> EstadoDoControle.agora()?.let { novaAgendada(it, c) } },
    busca = { q -> EstadoDoControle.agora()?.let { k -> BuscaDeAjuste(k.todos().filter { it.id != "skills.disabled" }).acha(q, 4).map { a -> Achado(Icone.slidersHorizontal, a.nome, "Controle, ${nomeDoAssunto(a.area).lowercase()}", a.naLinha) { c -> c.abrirAjuste(k, a.id) } } }.orEmpty() },
    destino = { c, x -> val s = x.substringBefore(':').ifEmpty { "geral" }; c.trocar(if (c.existe("controle/$s")) "controle/$s" else "controle/geral") }).also { ajustesNaPaleta = ::ajustesNaBusca; quemResponde = { QuemRespondeAoLado() } }
