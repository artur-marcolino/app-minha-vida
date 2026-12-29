package app.minhavida.novo

import app.minhavida.novo.agenda.AreaAgenda
import app.minhavida.novo.chat.AreaChat
import app.minhavida.novo.controle.AreaControle
import app.minhavida.novo.financas.AreaFinancas
import app.minhavida.novo.notas.AreaNotas

/** Todas as áreas. Cada dono mexe só no arquivo da própria área; esta lista já está completa. */
val AREAS = listOf(AreaChat, AreaAgenda, AreaFinancas, AreaNotas, AreaControle)
