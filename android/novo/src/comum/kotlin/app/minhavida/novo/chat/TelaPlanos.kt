package app.minhavida.novo.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.base.Letra.coluna
import app.minhavida.nucleo.*
import kotlinx.coroutines.*

private var ultimo = "" // o que ele deixou em grande da última vez
internal class LinhaDePlano(val k: String, val plano: String, val j: PlanoJanela, val renovou: Boolean) { val nome get() = "$plano, ${j.longo}" }

/** Quanto de cada plano já foi. Tocar numa linha troca aquele número com o que está em grande. */
@Composable internal fun TelaPlanos(t: TelaViva, pc: Boolean = false) {
    val cs = Conversas.de(LocalContext.current); val vida = LocalLifecycleOwner.current.lifecycle; val e = rememberCoroutineScope(); val v = vibrador(); val lista = rememberLazyListState(); minutoAgora()
    var lendo by remember { mutableStateOf(false) }; var falhou by remember { mutableStateOf(false) }; suspend fun ler() { if (lendo) return; lendo = true; val antes = cs.status; cs.lerStatus(); falhou = cs.status === antes; lendo = false }
    LaunchedEffect(Unit) { vida.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { ler(); delay(60_000) } } }
    val agora = System.currentTimeMillis(); val status = cs.status; val uso = remember(status) { PlanosUso(status?.get("uso").obj()) }
    val linhas = uso.planos.filter { it.erro == null && !it.semUso }.flatMap { p -> p.visiveis.filter { it.temUso }.map { LinhaDePlano(p.nome + it.id, p.nome, it, it.renova != null && it.renova!! <= agora) } }; val outros = uso.planos.filter { it.erro != null || it.semUso }
    var on by remember { mutableStateOf(ultimo) }; val x = linhas.find { it.k == on } ?: linhas.firstOrNull()
    val lido = when { lendo -> "lendo"; falhou -> "sem conexão" + uso.coletado?.let { ", lido ${planosHa(it, agora)}" }.orEmpty(); uso.coletado != null -> "lido ${planosHa(uso.coletado, agora)}" + (if (status?.sim("online") == false) ", computador desligado" else if (uso.velha(agora)) ", os números podem ter mudado" else ""); else -> "" }
    if (pc) return PlanosNoPc(t, x, linhas, outros, x?.let { frase(it, agora, uso) }.orEmpty(), { renova(it, agora) }, lido, lendo, falhou, status == null, { on = it.k; ultimo = it.k }) { e.launch { ler() } }
    Pagina("Planos e uso", lista = lista) {
        if (x == null) { item("nada") { if (lendo && status == null) Demorando { Esqueleto(4, Modifier.padding(top = 26.dp)) } else Vazio("Ainda sem leitura de uso.", if (falhou) "Sem conexão com o computador." else "O computador lê os planos de tempos em tempos.", Modifier.padding(top = 170.dp), "Ler agora") { e.launch { ler() } } } }
        else {
            item("grande") { Column(Modifier.padding(top = 26.dp)) {
                TextoQueTroca(x.nome, estilo = Letra.texto); Row { NumeroQueConta(x.j.pct.toDouble(), Modifier.padding(top = 8.dp, bottom = 14.dp), Letra.numero.copy(fontSize = 76.sp, lineHeight = 84.sp, letterSpacing = (-.03).em)) { it.toInt().toString() + "%" } }
                val a = remember { Animatable(0f) }; LaunchedEffect(x.k, x.j.pct) { a.animateTo(x.j.pct / 100f, tween(560, easing = Curva.sai)) }; val pl = Cor.pl; val tr = Cor.tr
                Spacer(Modifier.fillMaxWidth().height(12.dp).drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(tr, cornerRadius = r); if (a.value > 0f) drawRoundRect(pl, size = Size(maxOf(size.height, size.width * a.value), size.height), cornerRadius = r) })
                T(frase(x, agora, uso), Modifier.padding(top = 12.dp, bottom = 28.dp), cor = Cor.t2)
            } }
            items(linhas.filter { it !== x }, { it.k }) { l -> Row(animado().fillMaxWidth().toqueLinha { on = l.k; ultimo = l.k; v(Vibra.LEVE); e.launch { lista.animateScrollToItem(0) } }.heightIn(min = 70.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(l.nome); S(renova(l, agora)) }; Anel(l.j.pct, 26.dp); T("${l.j.pct}%", Modifier.width(48.dp), Letra.forte.coluna(), alinhar = androidx.compose.ui.text.style.TextAlign.End, linhas = 1) } }
        }
        items(outros, { "o" + it.nome + it.detalhe }) { p -> LinhaLista(p.nome, animado(), fim = { S(p.erro ?: "sem uso na semana") }, aoTocar = null) }
        item("lido") { Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            S(lido)
            if (lendo) Box(Modifier.size(48.dp), Alignment.Center) { Gira(18.dp) } else BotaoIcone(Icone.arrowsClockwise, "Atualizar", tamanho = 18.dp, cor = Cor.t2) { e.launch { ler() } } } }
    }
}
private fun renova(l: LinhaDePlano, agora: Long) = l.j.quandoRenova(agora).let { if (l.renovou) it.replaceFirst("renova", "renovou") else it }.ifEmpty { "sem data" }
private fun frase(l: LinhaDePlano, agora: Long, uso: PlanosUso): String {
    val quando = renova(l, agora).replace(Regex("(renova|renovou) (?=\\d)"), "$1 às ").replaceFirstChar { it.uppercase() }; if (l.renovou) return "$quando. A leitura é de antes disso."
    val p = if (l.j.cincoHoras) l.j.projecao(agora) else null
    return "$quando." + (if (l.j.usado >= 100) " Chegou ao limite." else if (p != null && p >= 100) " No ritmo de agora, acaba antes de renovar." else if (p != null) " No ritmo de agora, sobra até lá." else if (l.j.usado >= 90) " Perto do limite." else "")
}
