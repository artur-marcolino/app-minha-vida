package app.minhavida.novo.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.minhavida.novo.base.*
import app.minhavida.novo.pc.*

@Composable internal fun Bloco(titulo: String, conteudo: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 30.dp)) { T(titulo, Modifier.padding(bottom = 4.dp).semantics { heading() }, Letra.t1); conteudo() }
/** Ajustes no computador: tudo numa página, com os atalhos à vista. Três colunas, duas ou uma, conforme a largura. */
@Composable internal fun MolduraDosAjustes(t: TelaViva, colunas: List<@Composable () -> Unit>) { val livre = minOf(t.largura.value, 1360f) - 112; val n = if (livre > 1000) 3 else if (livre > 640) 2 else 1
    val teclado: @Composable () -> Unit = { Bloco("Teclado") { for ((nome, tecla) in ATALHOS) Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { T(nome, Modifier.weight(1f)); Teclas(tecla) } } }
    val partes = colunas + teclado; val grupos = when (n) { 3 -> partes.map { listOf(it) }; 2 -> listOf(listOf(partes[0], partes[2]), listOf(partes[1])); else -> listOf(partes) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 56.dp, end = 56.dp, top = 22.dp, bottom = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) { Column(Modifier.widthIn(max = 1248.dp).fillMaxWidth()) { TituloPc("Ajustes")
        Row(Modifier.padding(top = 26.dp), Arrangement.spacedBy(if (n == 3) 64.dp else 44.dp)) { for (g in grupos) Column(Modifier.weight(1f)) { for (f in g) f() } } } }
}
