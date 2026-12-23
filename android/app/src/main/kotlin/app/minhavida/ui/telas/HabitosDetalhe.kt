package app.minhavida.ui.telas

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import java.time.LocalDate
import java.time.YearMonth
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.serialization.json.JsonObject

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun DetalheHabito(id: String) {
    val mv = LocalMv.current; val nav = LocalNav.current; val hoje = hojeAgora()
    val o = itens("habits").find { it.id == id }
    val h = remember(o, hoje) { o?.let { Habito(it, hoje) } }
    var editar by rememberSaveable { mutableStateOf(false) }
    var mes by rememberSaveable { mutableStateOf(YearMonth.from(hoje).toString()) }
    var quantia by rememberSaveable { mutableStateOf<String?>(null) }
    if (h == null) { Tela(Area.HABITOS, voltar = true) { item { Janela("HABITO.DAT") { Vazio("Hábito não encontrado", "Ele pode ter sido apagado em outro aparelho.", "Ver os hábitos", Icone.bars) { virarPagina(nav, Area.HABITOS) } } } }; return }

    fun arquivar() {
        val era = h.arquivado
        fun por(v: Boolean) = mv.editar("habits", id) { if (v) it.com("arch" to 1) else it.com("arch" to null) }
        por(!era); mv.avisar(if (era) "${h.nome} voltou para a lista" else "${h.nome} arquivado. O histórico fica guardado.", "Desfazer") { por(era) }
    }
    Tela(Area.HABITOS, h.nome, voltar = true, buscar = false) {
        item(key = "dados") {
            Janela("HABITO.DAT", faixa = if (h.arquivado) Faixa.INATIVA else Faixa.AZUL) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.background(Cor.campo).relevo(true).padding(8.dp)) { IconeHabito(catalogo().de(h.o), 36.dp, corDe(h.o.txt("color"))) }
                    T(h.nome, Modifier.weight(1f), Letra.titulo)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Etiqueta(h.frequencia); if (h.periodo.isNotEmpty()) Etiqueta(PERIODOS.first { it.first == h.periodo }.second)
                    if (h.meta > 0) Etiqueta("${quantia(h.meta)} ${h.unidade}".trim() + " por dia"); if (h.arquivado) Etiqueta("Arquivado", fundo = Cor.ambar)
                }
                if (h.o.txt("cue").isNotEmpty()) T("Depois de ${h.o.txt("cue")}.")
                if (h.o.txt("why").isNotEmpty()) T(h.o.txt("why"), cor = Cor.apagado)
                if (!h.arquivado && hoje >= h.inicio) Column { Secao("Hoje"); LinhaHabito(h, hoje, true, {}) { quantia = hoje.iso } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val m = Modifier.weight(1f); val u = when (h.freq) { 'w' -> "sem."; 's' -> plural(h.sequencia, "vez", "vezes"); else -> plural(h.sequencia, "dia") }
                    Quadro("${h.sequencia} $u", "Sequência", m, Cor.azul); Quadro("${h.recorde}", "Recorde", m)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { val m = Modifier.weight(1f); Quadro(remember(h) { h.constancia() }?.let(::porCento) ?: "–", "Constância 30 dias", m); Quadro(porCento(h.forca), "Força", m) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Botao("Editar", { editar = true }, tipo = Tipo.PRINCIPAL); Botao(if (h.arquivado) "Reativar" else "Arquivar", ::arquivar)
                    Botao(null, { mv.apagar("habits", id, "${h.nome} apagado"); nav.voltar() }, icone = Icone.trash, descricao = "Apagar hábito")
                }
            }
        }
        item(key = "calendario") { Janela("CALENDARIO.CAL") { Calendario(h, YearMonth.parse(mes), { mes = it.toString() }) { d -> if (h.meta > 0) quantia = d.iso else marcarHabito(mv, id, d, valor = alternar(d)) } } }
        item(key = "evolucao") {
            Janela("EVOLUCAO.GRF") {
                val s = h.serie; val pts = remember(s) { (maxOf(0, s.size - 180) until s.size).map { h.inicio.plusDays(it.toLong()) to s[it] } }
                Secao("Força"); GraficoForca(pts, "Força de ${h.nome}")
                if (h.freq != 'w') { Secao("Dias da semana"); BarrasSemana(remember(h) { porDiaDaSemana(listOf(h), hoje) }, hoje) }
                // 66 repetições: a média até um hábito ficar automático (estudo da UCL)
                Secao("Formação do hábito"); Barra(h.repeticoes / 66f, descricao = "Formação do hábito"); T(if (h.repeticoes >= 66) "${h.repeticoes} repetições" else "${h.repeticoes} de 66 repetições", estilo = Letra.miudo, cor = Cor.apagado)
            }
        }
    }
    if (editar) FolhaHabito(h.o, null) { editar = false }
    quantia?.let { q -> val d = data(q); if (d != null) FolhaQuantidade(h, d) { quantia = null } }
}

@Composable private fun Calendario(h: Habito, m: YearMonth, mudar: (YearMonth) -> Unit, tocar: (LocalDate) -> Unit) {
    val hoje = h.hoje; val este = YearMonth.from(hoje)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Botao(null, { mudar(m.minusMonths(1)) }, icone = Icone.left, descricao = "Mês anterior", ligado = m > YearMonth.from(h.inicio))
        T(nomeMes(m), Modifier.weight(1f), Letra.barra, alinhar = TextAlign.Center)
        Botao(null, { mudar(m.plusMonths(1)) }, icone = Icone.left, giro = Giro.DIREITA, descricao = "Próximo mês", ligado = m < este)
    }
    Column {
        Row { for (s in SEMANA) T(s.take(1).uppercase(), Modifier.weight(1f), Letra.miudo, Cor.apagado, alinhar = TextAlign.Center) }
        val vazios = m.atDay(1).dow
        for (l in 0 until (vazios + m.lengthOfMonth() + 6) / 7) Row {
            for (c in 0..6) {
                val n = l * 7 + c - vazios + 1
                if (n !in 1..m.lengthOfMonth()) Spacer(Modifier.weight(1f)) else {
                    val d = m.atDay(n)
                    Box(Modifier.weight(1f).height(48.dp).clickable(h.podeMarcar(d), role = Role.Button) { tocar(d) }.semantics { contentDescription = "${longa(d)}: ${if (d > hoje) "ainda não chegou" else estadoDoDia(h, d)}" }, Alignment.Center) {
                        Box(if (d == hoje) Modifier.border(2.dp, Color.Black).padding(3.dp) else Modifier) { QuadroDia(h, d, 32.dp, "$n") }
                    }
                }
            }
        }
    }
}
