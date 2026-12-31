package app.minhavida.novo.chat

import app.minhavida.novo.base.Alto
import app.minhavida.novo.base.Area
import app.minhavida.novo.base.Tela
import app.minhavida.novo.mesa.TelaConsultar
import app.minhavida.novo.mesa.TelaDaMesa
import app.minhavida.novo.mesa.TelaDaPeca
import app.minhavida.novo.quadro.TelaQuadro
import app.minhavida.novo.quadro.TelaQuadroPc

/** Tudo o que não é agenda, nota, dinheiro nem controle. */
val AreaChat = Area("chat", "Conversas", null, "chat/inicio", 0, listOf(
    Tela("chat/inicio", pc = CHAT_PC, celular = CHAT),
    Tela("chat/conversa", pc = CHAT_PC, celular = CHAT),
    Tela("chat/mesa", larguraMin = 600, pc = { TelaDaMesa(it, true) }) { TelaDaMesa(it) },
    Tela("chat/consultar", Alto.VOLTAR) { TelaConsultar(it) },
    Tela("chat/peca", Alto.VOLTAR) { TelaDaPeca(it) },
    Tela("chat/voz", Alto.FECHAR) { TelaVoz(it) },
    Tela("chat/conversas") { TelaConversas(it) },
    Tela("chat/agentes", larguraMin = 760, pc = { TelaQuadroPc(it) }, lado = { AgentesAoLado(it) }) { TelaQuadro(it) },
    Tela("chat/agente", Alto.VOLTAR, lado = { AgenteAoLado(it) }) { TelaAgente(it) },
    Tela("chat/planos", larguraMin = 600, pc = { TelaPlanos(it, true) }, lado = { TelaPlanos(it, true) }) { TelaPlanos(it) },
    Tela("chat/busca", Alto.VOLTAR) { TelaBusca(it) },
    Tela("chat/ajustes", larguraMin = 600, pc = { TelaAjustes(it, true) }) { TelaAjustes(it) },
    Tela("chat/imagens", Alto.FECHAR) { TelaImagens(it) },
    Tela("chat/arquivo", Alto.FECHAR, lado = { TelaArquivo(it, true) }) { TelaArquivo(it) },
))
