package app.minhavida.novo.agenda

import app.minhavida.novo.base.*

/** Agenda: o dia, a semana, o mês, os compromissos do Google e do app, e os lembretes. Prova: ferramentas/roteiros/novo_agenda.py. */
val AreaAgenda = Area("agenda", "Agenda", Icone.calendarBlank, "agenda/inicio", 10,
    telas = listOf(Tela("agenda/inicio", larguraMin = 700, pc = { t -> SemPuxadores { AgendaDoComputador(t) } }) { t -> AgendaDoCelular(t) }),
    novo = { c -> c.trocar("agenda/inicio", "novo" to 1) },
    busca = { texto -> achadosDaAgenda(texto) },
    destino = { c, x -> when { x.startsWith("dia:") -> c.trocar("agenda/inicio", "d" to x.substringAfter(':')); x == "novo" -> c.trocar("agenda/inicio", "novo" to 1); x.startsWith("novo:") -> c.trocar("agenda/inicio", "texto" to x.substringAfter(':')); x.startsWith("evento:") -> c.trocar("agenda/inicio", "abre" to x.substringAfter(':')); else -> c.trocar("agenda/inicio") } })
