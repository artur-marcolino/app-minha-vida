package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import kotlinx.serialization.json.JsonObject
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import java.time.Instant
import java.time.ZoneId

/** Uso dos planos de IA: quanto já foi de cada janela e quando renova. Relê ao abrir e a cada minuto, enquanto está à vista. */
@Composable fun TelaPlanos() {
    val mv = LocalMv.current; val dono = LocalLifecycleOwner.current; val escopo = rememberCoroutineScope(); minutoAgora()
    // a última leitura fica no aparelho só para abrir já desenhado; sai junto com a conta
    var status by remember { mutableStateOf(mv.prefs.getString("planos", null)?.let { runCatching { lerJson(it).obj() }.getOrNull() }) }
    var lendo by remember { mutableStateOf(false) }; var erro by remember { mutableStateOf<String?>(null) }; var visto by remember { mutableStateOf(false) }
    suspend fun ler() {
        if (lendo) return
        lendo = true
        try { val r = mv.http.api("GET", "/api/hermes/status"); status = r; visto = true; erro = null; mv.prefs.edit { putString("planos", r.toString()) } }
        catch (e: CancellationException) { throw e } catch (e: Exception) { erro = e.message ?: "Não consegui ler o uso." } finally { lendo = false }
    }
    LaunchedEffect(dono) { dono.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { ler(); delay(60_000) } } }

    val agora = System.currentTimeMillis(); val uso = remember(status) { PlanosUso(status?.get("uso").obj()) }; val velha = uso.velha(agora)
    Tela(Area.PLANOS, voltar = true) {
        item {
            Janela("PLANOS.DAT") {
                if (uso.planos.isEmpty()) { if (lendo) Carregando("Lendo") else T(if (erro != null) erro!! else "Ainda sem leitura de uso.") }
                else {
                    val (titulo, texto) = uso.previsao(agora)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { T(titulo, estilo = Letra.titulo.copy(fontSize = Letra.leitura.fontSize * 1.3f, lineHeight = Letra.leitura.lineHeight)); T(texto, estilo = Letra.miudo, cor = Cor.apagado) }
                    for (p in uso.planos) Column(Modifier.fillMaxWidth().pontosEmbaixo().padding(bottom = 10.dp), Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { T(p.nome, estilo = Letra.barra, linhas = 1); T(p.detalhe, Modifier.weight(1f), Letra.miudo, Cor.apagado, 1); if (p.noLimite) Etiqueta("quase no limite", fundo = Cor.ambar) }
                        when { p.erro != null -> T(p.erro!!, Modifier.semantics { contentDescription = p.erro + ". " + p.erroDetalhe }, Letra.miudo); p.semUso -> T("Sem uso", estilo = Letra.miudo, cor = Cor.apagado); else -> for (j in p.visiveis) PlanoLinha(j, agora) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val ligado = visto && erro == null && status?.sim("online") == true
                    Box(Modifier.size(10.dp).background(if (ligado) Cor.azul else Cor.apagado).border(1.dp, Color.Black))
                    Column(Modifier.weight(1f)) {
                        T(if (!visto) (if (erro != null) "Sem conexão" else "Lendo") else if (erro != null) "Sem conexão" else if (ligado) "Computador ligado" else "Computador desligado", estilo = Letra.miudo, linhas = 1)
                        uso.coletado?.let { val h = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()); T("coletado ${relativa(h.toLocalDate(), hojeAgora())}, %02d:%02d (${planosHa(it, agora)})".format(h.hour, h.minute), estilo = Letra.miudo, cor = Cor.apagado, linhas = 2) }
                    }
                    Botao(null, { escopo.launch { ler() } }, icone = Icone.sync, giro = zzzGirando(lendo), descricao = if (lendo) "Atualizando" else "Atualizar", ligado = !lendo)
                }
                if (velha) T("Leitura antiga: os números podem ter mudado.", Modifier.fillMaxWidth().background(Cor.ambar).border(1.dp, Color.Black).padding(horizontal = 8.dp, vertical = 6.dp), Letra.miudo)
            }
        }
        val dica = if (velha) "" else uso.dica(agora)
        if (dica.isNotEmpty()) item { Row(Modifier.fillMaxWidth().telaTerminal().border(1.dp, Cor.rosa).padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Rami(Humor.neutra, 32.dp); T("RAMI> $dica", Modifier.weight(1f), Letra.terminal, Cor.rosa) } }
    }
}
/** Rótulo, barra, porcentagem e quando renova. De 90% em diante a barra fica âmbar. */
@Composable private fun PlanoLinha(j: PlanoJanela, agora: Long) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    T(j.curto, Modifier.width(34.dp), Letra.rotulo, Cor.apagado, 1)
    Barra((j.usado / 100).toFloat(), Modifier.weight(1f), if (j.usado >= 90) Cor.ambarEscuro else Cor.azul, "${j.longo}: ${j.pct}%")
    T("${j.pct}%", Modifier.width(38.dp), Letra.barra, linhas = 1, alinhar = TextAlign.End)
    // a leitura é de antes da renovação: não promete um horário que já passou
    T(j.quandoRenova(agora).let { if (j.renova != null && j.renova!! <= agora) it.replaceFirst("renova", "renovou") else it }, Modifier.width(134.dp), Letra.miudo, Cor.apagado, 1, alinhar = TextAlign.End)
}
