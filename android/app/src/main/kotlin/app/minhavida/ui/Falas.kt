package app.minhavida.ui

import androidx.compose.runtime.Composable
import app.minhavida.nucleo.*

/** Uma frase curta da Rami com os dados reais da área (as mesmas do app web, k98-casca.js). */
@Composable fun ramiFala(area: Area): String {
    val h = hojeAgora(); val iso = h.iso
    return when (area) {
        Area.HOJE, Area.RAMI, Area.MAIS -> {
            val ev = eventosDe(h).size
            val abertas = itens("tasks").filter { !it.sim("done") && it.txt("due").isNotEmpty() && it.txt("due") <= iso }
            val atras = abertas.count { it.txt("due") < iso }
            "Hoje: $ev ${plural(ev, "compromisso")} e ${abertas.size} ${plural(abertas.size, "tarefa")}." + when (atras) { 0 -> ""; 1 -> " Uma está atrasada."; else -> " $atras estão atrasadas." }
        }
        Area.AGENDA -> {
            val evs = eventosDe(h); val agora = minutoAgora(); val prox = evs.firstOrNull { it.hora.isNotEmpty() && it.hora >= agora }
            if (evs.isEmpty()) "Agenda livre hoje." else "${evs.size} ${plural(evs.size, "compromisso")} hoje." + (prox?.let { " O próximo às ${it.hora}." } ?: "")
        }
        Area.TAREFAS -> {
            val t = itens("tasks").filter { !it.sim("done") && it.txt("due").isNotEmpty() }
            val a = t.count { it.txt("due") < iso }; val n = t.count { it.txt("due") == iso }
            (if (a > 0) "$a ${plural(a, "atrasada")}." else "Nada atrasado.") + if (n == 1) " Hoje vence 1." else " Hoje vencem $n."
        }
        Area.NOTAS -> itens("notes").size.let { if (it > 0) "$it ${plural(it, "nota")}. Toque numa para abrir." else "Nenhuma nota ainda. O + cria a primeira." }
        Area.FINANCAS -> {
            val m = h.mes
            val saldo = itens("tx").filter { it.txt("date").startsWith(m) && it.txt("cat") != "Transferências" }.sumOf { (it.num("amount") ?: 0.0) * if (it.txt("type") == "in") 1 else -1 }
            val prox = itens("bills").filter { it["paid"].obj()?.sim(m) != true }.minByOrNull { it.int("day") }
            val oculto = LocalMvPrefs().getBoolean("ocultar", false)
            (if (oculto) "Valores ocultos." else "Saldo do mês ${reais(saldo)}.") + (prox?.let { " ${it.txt("name")} vence dia ${it.int("day")}." } ?: "")
        }
        Area.HABITOS -> itens("habits").count { !it.sim("arch") }.let { if (it == 0) "Nenhum hábito ainda. O + cria o primeiro." else "$it ${plural(it, "hábito")}. Marque o que já fez." }
        Area.ESTUDOS -> if (itens("decks").isEmpty()) "Nenhum baralho ainda." else "Um pouco por dia vence a prova."
        Area.ZZZ -> "Bateria, resets e banners do ZZZ."
        else -> "Estou aqui. Toque para conversar."
    }
}
@Composable fun LocalMvPrefs() = app.minhavida.ui.kobo.LocalMv.current.prefs
