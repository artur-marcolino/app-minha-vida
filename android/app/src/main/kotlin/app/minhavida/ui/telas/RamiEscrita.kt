package app.minhavida.ui.telas

import app.minhavida.ui.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.key.*
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.kobo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

private val SUGESTOES = listOf("Resumo do dia" to "Resumo do meu dia", "O que vence?" to "O que vence esta semana?", "Criar tarefa" to "Crie uma tarefa: ")

/** O pé da conversa: o que está acontecendo, a fila, os anexos, o campo e os botões. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Escrita(cs: Conversas, c: ConversaAberta, ditar: () -> Unit, gravar: () -> Unit, conversar: () -> Unit, aoCriar: (String) -> Unit, verAgentes: (List<String>) -> (() -> Unit)?) {
    val foco = remember { FocusRequester() }
    var anexar by rememberSaveable { mutableStateOf(false) }; var modelo by rememberSaveable { mutableStateOf(false) }; var permissao by rememberSaveable { mutableStateOf(false) }; var confirmar by rememberSaveable { mutableStateOf(false) }
    val run = c.execucao; val gravando = cs.gravador.gravandoEm === c; val d = c.ditado
    val orienta = run != null && !run.parando && run.com == c.voz && c.anexos.isEmpty() && c.texto.isNotBlank()
    val temAlgo = c.texto.isNotBlank() || c.anexos.isNotEmpty()
    fun mandarJa() { if (!cs.una && c.permissao == Permissao.PERGUNTAR && !(orienta && cs.noMeio == "agora")) confirmar = true else cs.enviar(c, aoCriar = aoCriar) }
    fun mandar() { c.ditado?.enviarAoTerminar(::mandarJa) ?: mandarJa() } // com a fala ainda virando texto, espera a última palavra
    if (d?.fase == Ditado.Fase.OUVINDO) TelaAcesa()
    // quando o ditado acaba, Enviar aparece onde estava Parar: por um instante ele não aceita toque, ou um segundo toque em Parar mandaria a mensagem
    var ditava by remember(c) { mutableStateOf(false) }; LaunchedEffect(d == null) { if (d != null) ditava = true else if (ditava) { delay(700); ditava = false } }

    Column(Modifier.fillMaxWidth().background(Cor.janela)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp).background(Cor.tela).drawBehind { drawRect(Cor.apagado, Offset.Zero, Size(size.width, 1.dp.toPx())) }.naPagina(PAGINA - 8.dp).padding(horizontal = 10.dp)) {
            CompositionLocalProvider(LocalCor provides Cor.ciano) {
                AoVivo(cs, c, verAgentes)
                for (x in c.fila) Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    T(if (cs.outraVozLivre(c, x.run)) (if (cs.vozDe(c, x.run) == RAMI) "[RAMI]" else "[HERMES]") else "[FILA]", estilo = Vt, cor = Cor.ambar)
                    T(semMarcadores(x.texto).ifEmpty { "Anexos" }, Modifier.weight(1f), Vt, linhas = 1)
                    if (x.saindo) T("tirando", estilo = Vt, cor = Cor.lilas) else BotaoIcone(Icone.x, "Tirar da fila", { cs.tirarDaFila(c, x) })
                }
                LaunchedEffect(c.foiPara) { c.foiPara?.let { c.foiPara = null; aoCriar(it) } }
                c.saindo?.takeIf { it.aparece }?.let { x -> Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    T(if (x.parada) "[NÃO ENVIADA]" else "[GUARDADA]", estilo = Vt, cor = Cor.ambar); T(x.texto.trim().ifEmpty { "Anexos" }, Modifier.weight(1f), Vt, linhas = 1)
                    if (x.parada || x.semRede) { BotaoIcone(Icone.sync, "Tentar de novo", { cs.mandarDeNovo(c) }); BotaoIcone(Icone.x, "Tirar a mensagem", { cs.desistirDoEnvio(c) }) } else T("enviando", estilo = Vt, cor = Cor.lilas)
                } }
                c.recado?.let { r ->
                    LaunchedEffect(r) { if (!r.erro) { delay(3500); if (c.recado === r) c.recado = null } }
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
                        T((if (r.erro) "[ERRO] " else "[OK] ") + r.texto, Modifier.weight(1f), Vt, if (r.erro) Cor.ambar else Cor.lilas)
                        if (r.erro) BotaoIcone(Icone.x, "Fechar aviso", { c.recado = null }, cor = Cor.ambar)
                    }
                }
                if (gravando) Gravando(cs) else {
                    if (!temAlgo && run == null && d == null) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for ((n, t) in SUGESTOES) Etiquetinha(n) { c.escrever(t); runCatching { foco.requestFocus() } } }
                    if (orienta) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        for ((v, n) in listOf("agora" to "orientar agora", "depois" to "mandar depois")) {
                            val on = cs.noMeio == v
                            Box(Modifier.heightIn(min = 44.dp).clickable(role = Role.RadioButton) { cs.mudarNoMeio(v) }.semantics { selected = on }, Alignment.Center) { T(n.uppercase(), Modifier.background(if (on) Cor.ciano else Color.Transparent).border(1.dp, Cor.ciano).padding(horizontal = 6.dp, vertical = 3.dp), Letra.rotulo, if (on) Cor.fundo else Cor.ciano, 1) }
                        }
                    }
                    for (a in c.anexos) AnexoDaBarra(cs, c, a)
                    d?.let { Ditando(it) }
                    CampoDaConversa(cs.una, c, foco) { if (temAlgo && !c.enviando && c.anexos.none { it.estado == Anexo.Estado.ENVIANDO }) mandar() }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(2.dp).background(Cor.apagado))
        CompositionLocalProvider(LocalCor provides Cor.texto) {
            Row(Modifier.naPagina().padding(horizontal = 8.dp, vertical = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                if (gravando) {
                    Botao("Cancelar", { cs.gravador.parar(true) }, icone = Icone.x)
                    Spacer(Modifier.weight(1f))
                    Botao("Concluir", { cs.gravador.parar() }, tipo = Tipo.RAMI, icone = Icone.check)
                } else if (d != null) {
                    // o botão do microfone fica onde o dedo já está, e Enviar ao lado: um toque repetido nunca envia
                    val mic: @Composable () -> Unit = { when (d.fase) {
                        Ditado.Fase.OUVINDO -> Botao("Parar", ditar, icone = Icone.voice, tipo = Tipo.RAMI, descricao = "Parar o ditado")
                        Ditado.Fase.TERMINANDO -> Botao("Continuar", ditar, icone = Icone.voice, descricao = "Continuar o ditado")
                        Ditado.Fase.FALHOU -> Botao("Tentar de novo", d::tentar, icone = Icone.sync)
                    } }
                    val enviar: @Composable () -> Unit = { if (temAlgo) Botao(null, ::mandar, icone = Icone.left, giro = Giro.CIMA, tipo = if (d.fase == Ditado.Fase.OUVINDO) Tipo.NORMAL else Tipo.RAMI, descricao = "Enviar mensagem", ligado = d.enviarNoFim == null && c.anexos.none { it.estado == Anexo.Estado.ENVIANDO }) }
                    Botao("Cancelar", d::cancelar, icone = Icone.x, descricao = "Cancelar o ditado")
                    Spacer(Modifier.weight(1f))
                    if (d.comecouVazio) { enviar(); mic() } else { mic(); enviar() }
                } else {
                    BoxWithConstraints(Modifier.weight(1f)) {
                        val porExtenso = cs.una && maxWidth >= 270.dp // num celular estreito, com texto escrito, sobra o cadeado
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Botao(null, { anexar = true }, icone = Icone.plus, descricao = "Anexar arquivo")
                            val quem = if (c.voz == RAMI) "Rami" else if (cs.una) "Agente" else "Hermes"; val m = nomeCurto(cs, c.voz)
                            Botao(if (cs.una && c.pai == null) m.ifEmpty { quem }.uppercase(PT) else quem + if (m.isEmpty()) "" else " · $m", { modelo = true }, Modifier.weight(1f, false), descricao = "Quem responde: $quem. Modelo: ${m.ifEmpty { "padrão" }}")
                            val yolo = c.permissao == Permissao.YOLO || run?.yolo == true
                            Botao(if (porExtenso) c.permissao.nome.uppercase(PT) else null, { permissao = true }, icone = if (porExtenso) null else if (yolo) Icone.bolt else Icone.lock, tipo = if (yolo) Tipo.PERIGO else if (c.permissao == Permissao.PERGUNTAR) Tipo.PRINCIPAL else Tipo.NORMAL, descricao = "Permissão: ${if (run?.yolo == true) "YOLO em uso" else c.permissao.nome}")
                        }
                    }
                    if (temAlgo) {
                        Botao(null, ditar, icone = Icone.voice, descricao = "Ditar", ligado = !c.enviando)
                        Botao(null, ::mandar, icone = Icone.left, giro = Giro.CIMA, tipo = Tipo.RAMI, descricao = "Enviar mensagem", ligado = !ditava && !c.enviando && c.anexos.none { it.estado == Anexo.Estado.ENVIANDO })
                    } else {
                        if (!NO_COMPUTADOR) Botao(null, conversar, icone = Icone.fone, descricao = "Conversar por voz", ligado = !c.enviando)
                        Botao(null, ditar, icone = Icone.voice, tipo = Tipo.RAMI, descricao = "Ditar", ligado = !c.enviando)
                    }
                }
            }
        }
    }
    // os seletores ficam aqui, fora da folha: ela já fechou quando a resposta do Android chega
    val abrir = seletores(cs, c)
    if (anexar) Folha("ANEXAR.MNU", { anexar = false }) {
        Column {
            ItemMenu("Fotos e vídeos", Icone.eye, { anexar = false; abrir.fotos() })
            if (!NO_COMPUTADOR) ItemMenu("Tirar foto", Icone.plus, { anexar = false; abrir.camera() })
            ItemMenu("Arquivos", Icone.disk, { anexar = false; abrir.arquivos() })
            if (c.anexos.none { it.voz }) ItemMenu("Gravar áudio", Icone.voice, { anexar = false; gravar() })
        }
    }
    if (modelo) FolhaModelo(cs, c) { modelo = false }
    if (permissao) FolhaPermissao(cs, c) { permissao = false }
    if (confirmar) Confirmar("Enviar esta mensagem?", semMarcadores(c.texto).take(300).ifEmpty { "Com ${c.anexos.size} ${plural(c.anexos.size, "anexo")}." }, "Enviar", { confirmar = false; cs.enviar(c, aoCriar = aoCriar) }, { confirmar = false })
}

/** "Sonnet 5.6"; vazio = padrão. */
private fun nomeCurto(cs: Conversas, voz: String): String {
    val k = if (voz == RAMI) "rami" else "claude"; val id = cs.pref?.get(k).obj()?.txt("modelo").orEmpty()
    if (id.isEmpty() || id == "padrao") return if (!cs.una) "" else cs.opcoes?.get(k).obj()?.get("modelos").lista()?.firstOrNull().obj()?.txt("atual").orEmpty().removePrefix("Claude ")
    return cs.opcoes?.get(k).obj()?.get("modelos").lista()?.mapNotNull { it.obj() }?.find { it.id == id }?.txt("nome").orEmpty().ifEmpty { id }.removePrefix("Claude ")
}

/** Teclado de verdade: Enter envia, Shift+Enter pula linha. */
internal fun Modifier.enviarComEnter(enviar: () -> Unit) = onPreviewKeyEvent { e ->
    if ((e.key != Key.Enter && e.key != Key.NumPadEnter) || e.isShiftPressed) false else { if (e.type == KeyEventType.KeyDown) enviar(); true }
}

@Composable private fun CampoDaConversa(una: Boolean, c: ConversaAberta, foco: FocusRequester, enviar: () -> Unit) {
    // quando o texto muda por fora (sugestão, rascunho devolvido, ditado), o cursor vai para onde a conversa diz
    var v by remember(c) { mutableStateOf(TextFieldValue(c.texto, TextRange(c.texto.length))) }
    val campo = if (v.text == c.texto) v else TextFieldValue(c.texto, TextRange(c.cursor))
    val convite = if (c.voz == RAMI) "Fale com a Rami" else if (una) "Corrigir este agente" else "Fale com o Hermes"
    val lugar = LocalLugar.current
    // no computador o clique em Ditar ou Parar levaria o foco: ele volta para a caixa, e Enter envia
    if (NO_COMPUTADOR) { var ditou by remember(c) { mutableStateOf(false) }; LaunchedEffect(c.ditado?.fase) { if (c.ditado != null) ditou = true; if (ditou && lugar.emUso()) runCatching { foco.requestFocus() } } }
    // sem o teclado aberto o campo não acompanha o cursor sozinho: no ditado, a palavra nova fica sempre à vista
    val rolagem = rememberScrollState(); var medida by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    LaunchedEffect(medida, c.ditado != null) { val m = medida; if (c.ditado != null && m != null && m.layoutInput.text.text == c.texto) rolagem.scrollTo((m.getCursorRect(c.cursor.coerceIn(0, c.texto.length)).bottom - rolagem.viewportSize).toInt().coerceAtLeast(0)) }
    if (NO_COMPUTADOR) { val cheia = lugar.cheia(); LaunchedEffect(c, cheia, lugar.chamada()) { if (cheia) { delay(80); if (lugar.livre() && lugar.cheia()) runCatching { foco.requestFocus() } } } } // de novo no fim: outra conversa pode ter sido chamada nesse meio-tempo
    Row(Modifier.fillMaxWidth().then(if (NO_COMPUTADOR) Modifier.pointerInput(foco) { detectTapGestures { runCatching { foco.requestFocus() } } } else Modifier).padding(vertical = 10.dp)) {
        T("C:\\HUB>", Modifier.padding(end = 8.dp), Vt.copy(shadow = brilho(Cor.ciano)), linhas = 1)
        Box(Modifier.weight(1f).heightIn(max = with(LocalDensity.current) { (Vt.lineHeight * 6).toDp() }).verticalScroll(rolagem)) {
        BasicTextField(campo, { v = it; c.escrever(it.text, it.selection.end) }, Modifier.fillMaxWidth().focusRequester(foco).then(if (NO_COMPUTADOR) Modifier.enviarComEnter(enviar) else Modifier).semantics { contentDescription = convite }, textStyle = Vt.copy(color = Cor.ciano), minLines = 1, onTextLayout = { medida = it },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), cursorBrush = SolidColor(Cor.ciano)) { dentro ->
            Box { if (campo.text.isEmpty()) T(convite, estilo = Vt, cor = Color(0xFF3F8F9A), linhas = 1); dentro() }
        }
        }
    }
}

/** O que a resposta faz agora, há quanto tempo, e o botão de parar. */
@Composable private fun AoVivo(cs: Conversas, c: ConversaAberta, verAgentes: (List<String>) -> (() -> Unit)?) {
    val run = c.execucao; val agentes = if (cs.una) c.agentesVivos() else emptyList()
    if (run == null && agentes.isNotEmpty()) {
        // a Rami já respondeu e a sessão segue: quem trabalha é um agente, e a caixa de escrever continua livre
        val pedem = c.agentesPedindo(); val rodando = agentes.count { it.txt("estado") == "rodando" }; val cor = if (pedem.isNotEmpty()) Cor.ambar else Cor.lilas
        val abrir = verAgentes((pedem.ifEmpty { agentes }).map { it.id })
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Pixel(Icone.bolt, 16.dp, cor)
            T(if (pedem.size == 1) "1 agente espera o seu OK" else if (pedem.size > 1) "${pedem.size} agentes esperam o seu OK" else if (rodando > 0) agentesTrabalhando(rodando) else agentesNaFila(agentes.size), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, Vt, cor, 1)
            if (abrir != null) Etiquetinha("ver", if (agentes.size == 1 || pedem.size == 1) "Ver o agente" else "Ver os agentes", abrir)
        }
        return
    }
    if (run == null) {
        val n = c.subsVivos().size
        if (n > 0) Row(Modifier.heightIn(min = 40.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Rami(Humor.pensando, 32.dp, Modifier.clearAndSetSemantics {}); T(if (n == 1) "Um agente trabalhando" else "$n agentes trabalhando", estilo = Vt, cor = Cor.lilas) }
        return
    }
    val b = c.viva?.blocos.orEmpty(); val espera = b.any { it is BlocoConversa.Aprovar && it.estado == BlocoConversa.PENDENTE }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Rami(if (espera) Humor.confusa else Humor.pensando, 32.dp, Modifier.clearAndSetSemantics {})
        T(when { run.parando -> "Parando"; run.reconectando -> "Sem conexão. Continuo quando voltar"; espera -> "Esperando sua aprovação"; else -> fazendoAgora(b) }, Modifier.weight(1f), Vt, if (run.reconectando || espera) Cor.ambar else Cor.lilas, 1)
        T(tempoDesde(run.desde), Modifier.clearAndSetSemantics {}, Vt, Cor.lilas)
        if (!run.parando) Etiquetinha("parar", "Parar resposta") { cs.parar(c) }
    }
}

@Composable private fun Ditando(d: Ditado) {
    val ouvindo = d.fase == Ditado.Fase.OUVINDO; val fora = d.semRede; val cor = if (fora) Cor.ambar else Cor.lilas
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        if (ouvindo) { Box(Modifier.size(12.dp).background(Cor.rosa)); T(relogio(d.tempo), Modifier.clearAndSetSemantics {}, Vt.copy(shadow = brilho(Cor.rosa)), Cor.rosa) }
        val aviso = when {
            d.fase == Ditado.Fase.FALHOU -> "[ERRO] ${d.erro}"
            ouvindo -> if (fora) "Sem conexão. Pode falar, escrevo quando voltar" else null
            fora -> if (d.enviarNoFim != null) "Sem conexão. Termino e envio quando voltar" else "Sem conexão. Escrevo o resto quando voltar"
            else -> if (d.enviarNoFim != null) "Terminando para enviar" else "Terminando de escrever"
        }
        if (aviso != null) T(aviso, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, Vt, if (d.fase == Ditado.Fase.FALHOU) Cor.ambar else cor)
        else Barras(d.volume, Modifier.weight(1f).semantics { contentDescription = "Ouvindo" })
    }
}
@Composable private fun Barras(volume: List<Float>, modifier: Modifier) = Box(modifier.height(32.dp).drawBehind { val p = size.width / Gravador.BARRAS; volume.forEachIndexed { i, v -> val h = maxOf(3.dp.toPx(), v * size.height); drawRect(Cor.rosa, Offset(i * p, (size.height - h) / 2), Size(p * .55f, h)) } })

@Composable private fun Gravando(cs: Conversas) {
    val g = cs.gravador
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics(mergeDescendants = true) { contentDescription = "Gravando áudio" }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(Cor.rosa)); T(relogio(g.tempo), estilo = Vt.copy(shadow = brilho(Cor.rosa)), cor = Cor.rosa)
        Barras(g.volume, Modifier.weight(1f))
    }
}

@Composable private fun AnexoDaBarra(cs: Conversas, c: ConversaAberta, a: Anexo) {
    val erro = a.estado == Anexo.Estado.ERRO; val som = a.tipo.startsWith("audio/")
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val k = "barra:" + a.local
        if (som) BotaoTocar(cs, k, { a.arquivo.takeIf { it.exists() } ?: cs.anexador.baixar(a.meta!!) }) { c.recado = Recado(it) } else Pixel(if (a.tipo.startsWith("image/")) Icone.eye else Icone.disk, 16.dp)
        Column(Modifier.weight(1f)) {
            T(if (a.voz) "Mensagem de voz" else a.nome, estilo = Vt, linhas = 1)
            if (cs.tocador.aberto == k) Barrinha(cs.tocador.parte) { cs.tocador.irPara(k, it) }
            else T(when (a.estado) { Anexo.Estado.ENVIANDO -> "Enviando ${(a.progresso * 100).toInt()}%"; Anexo.Estado.ERRO -> a.erro; else -> if (a.dur > 0) relogio(a.dur) else tamanho(a.tamanho) }, estilo = Letra.miudo, cor = if (erro) Cor.ambar else Cor.lilas, linhas = 2)
        }
        if (erro) Etiquetinha("de novo", "Tentar enviar de novo") { cs.anexador.tentar(c, a) }
        BotaoIcone(Icone.x, "Remover ${if (a.voz) "mensagem de voz" else a.nome}", { if (cs.tocador.aberto == k) cs.tocador.parar(); cs.anexador.tirar(c, a) })
    }
}

/* ---------- escolher arquivos ---------- */
private class Seletores(val fotos: () -> Unit, val camera: () -> Unit, val arquivos: () -> Unit)
@Composable private fun seletores(cs: Conversas, c: ConversaAberta): Seletores {
    val e = cs.mv.escopo; var foto by rememberSaveable { mutableStateOf<String?>(null) }
    val fotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_ANEXOS)) { l -> if (l.isNotEmpty()) e.launch { cs.anexador.juntar(c, l) } }
    val arquivos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> if (l.isNotEmpty()) e.launch { cs.anexador.juntar(c, l) } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> foto?.let(Uri::parse)?.let { u -> foto = null; e.launch { cs.anexador.fotoTirada(c, u, ok) } } }
    fun tentar(f: () -> Unit) = try { f() } catch (_: android.content.ActivityNotFoundException) { c.recado = Recado("Este aparelho não tem um app para isso.") }
    return Seletores({ tentar { fotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) } },
        { val u = cs.anexador.lugarDaFoto(); if (u == null) c.recado = Recado("Não consegui abrir a câmera.") else { foto = u.toString(); try { camera.launch(u) } catch (_: android.content.ActivityNotFoundException) { foto = null; e.launch { cs.anexador.fotoTirada(c, u, false) }; c.recado = Recado("Este aparelho não tem câmera.") } } },
        { tentar { arquivos.launch(arrayOf("*/*")) } })
}

/* ---------- quem responde, modelo, esforço ---------- */
@Composable private fun FolhaModelo(cs: Conversas, c: ConversaAberta, fechar: () -> Unit) {
    val e = rememberCoroutineScope(); var erro by remember { mutableStateOf("") }; var gemini by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { cs.lerPref() }
    fun escolher(k: String, campo: String, v: String) { e.launch { erro = cs.escolher(k, campo to v).orEmpty() } }
    val op = cs.opcoes
    Folha("MODELO.CFG", fechar, faixa = Faixa.RAMI) {
        if (erro.isNotEmpty()) T(erro, Modifier.fillMaxWidth().background(Cor.ambar).padding(6.dp), Letra.miudo)
        if (cs.temRami && !cs.una && c.pai == null) { Secao("Quem responde"); Opcoes(listOf(RAMI to "Rami", HERMES to "Hermes"), c.voz) { c.falarCom(it) } }
        if (op == null) Carregando() else if (cs.una) {
            for ((k, nome) in listOf("rami" to "Modelo da Rami", "claude" to "Modelo dos agentes")) {
                val meu = op[k].obj(); val pref = cs.pref?.get(k).obj(); val m = pref?.txt("modelo").orEmpty().ifEmpty { "padrao" }
                Secao(nome); ListaDeModelos(meu, m) { escolher(k, "modelo", it) }
                // o da Rami vem com cada modelo: só o que ele aceita, do mais rápido ao mais lento
                val dela = opcoesDe(opcoesDe(meu, "modelos").find { it.id == m }, "raciocinio")
                if (dela.isNotEmpty()) {
                    val v = pref?.txt("esforco").orEmpty().ifEmpty { "none" }; Secao("Raciocínio da Rami"); Opcoes(dela.map { it.id to it.txt("nome") }, v) { escolher(k, "esforco", it) }
                    dela.find { it.id == v }?.txt("nota")?.takeIf { it.isNotEmpty() }?.let { T(it, estilo = Letra.miudo, cor = Cor.apagado) }
                }
                val esf = opcoesDe(meu, "esforcos").filter { x -> x.txt("so").isEmpty() || m == "padrao" || x.txt("so") == opcoesDe(meu, "modelos").find { it.id == m }?.txt("prov") }
                if (esf.isNotEmpty()) { Secao("Raciocínio dos agentes"); Opcoes(esf.map { it.id to it.txt("nome") }, pref?.txt("esforco").orEmpty().ifEmpty { "padrao" }) { escolher(k, "esforco", it) } }
            }
        } else {
            val k = if (c.voz == RAMI) "rami" else "claude"; val meu = op[k].obj(); val pref = cs.pref?.get(k).obj(); val m = pref?.txt("modelo").orEmpty().ifEmpty { "padrao" }
            Secao(if (k == "rami") "Modelo da Rami" else "Modelo do Hermes"); ListaDeModelos(meu, m) { escolher(k, "modelo", it) }
            val esf = opcoesDe(meu, "esforcos").filter { x -> x.txt("so").isEmpty() || m == "padrao" || x.txt("so") == opcoesDe(meu, "modelos").find { it.id == m }?.txt("prov") }
            if (esf.isNotEmpty()) { Secao("Esforço"); Opcoes(esf.map { it.id to it.txt("nome") }, pref?.txt("esforco").orEmpty().ifEmpty { "padrao" }) { escolher(k, "esforco", it) } }
            if (k == "claude") {
                Secao("Gemini e papéis", acao = if (gemini) "Fechar" else "Abrir") { gemini = !gemini }
                if (gemini) {
                    val g = op["gemini"].obj(); val pg = cs.pref?.get("gemini").obj(); val papeis = op["papeis"].obj(); val pp = cs.pref?.get("papeis").obj()
                    T("Modelo do Gemini", estilo = Letra.miudo, cor = Cor.apagado); ListaDeModelos(g, pg?.txt("modelo").orEmpty()) { escolher("gemini", "modelo", it) }
                    T("Esforço do Gemini", estilo = Letra.miudo, cor = Cor.apagado); Opcoes(opcoesDe(g, "esforcos").map { it.id to it.txt("nome") }, pg?.txt("esforco").orEmpty()) { escolher("gemini", "esforco", it) }
                    for (f in opcoesDe(papeis, "funcoes")) { T(f.txt("nome"), estilo = Letra.miudo, cor = Cor.apagado); Opcoes(opcoesDe(papeis, "modelos").map { it.id to it.txt("nome").removePrefix("Claude ") }, pp?.txt(f.id).orEmpty().ifEmpty { "auto" }) { escolher("papeis", f.id, it) } }
                }
            }
        }
        Interruptor("Ler a resposta em voz alta", cs.lerAuto, { cs.mudarLerAuto(it) }, detalhe = "Quando você manda uma mensagem de voz.")
    }
}
private fun opcoesDe(o: JsonObject?, k: String) = o?.get(k).lista().orEmpty().mapNotNull { it.obj() }
@Composable private fun ListaDeModelos(o: JsonObject?, valor: String, aoMudar: (String) -> Unit) {
    val l = opcoesDe(o, "modelos"); var mais by rememberSaveable { mutableStateOf(false) }
    val outros = l.filter { it["principal"] != null && !it.sim("principal") && it.id != valor }
    Column {
        for (x in if (mais) l else l - outros.toSet()) Linha(Modifier.semantics { selected = x.id == valor }, { aoMudar(x.id) }) {
            Box(Modifier.size(18.dp).background(Cor.campo).relevo(true).drawBehind { if (x.id == valor) drawRect(Cor.azul, Offset(5.dp.toPx(), 5.dp.toPx()), Size(size.width - 10.dp.toPx(), size.height - 10.dp.toPx())) })
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) { T(x.txt("nome")); if (x.txt("nota").isNotEmpty()) T(x.txt("nota"), estilo = Letra.miudo, cor = Cor.apagado) }
        }
        if (outros.isNotEmpty() && !mais) Linha(onClick = { mais = true }, ultima = true) { T("Mais modelos", cor = Cor.azul) }
    }
}

/* ---------- permissão ---------- */
@Composable private fun FolhaPermissao(cs: Conversas, c: ConversaAberta, fechar: () -> Unit) {
    var yolo by rememberSaveable { mutableStateOf(false) }
    Folha("PERMISSAO.CFG", fechar) {
        Column {
            for (p in Permissao.entries) Linha(Modifier.semantics { selected = p == c.permissao }, { if (p == Permissao.YOLO && c.permissao != p) yolo = true else { cs.mudarPermissao(c, p); fechar() } }) {
                Box(Modifier.size(18.dp).background(Cor.campo).relevo(true).drawBehind { if (p == c.permissao) drawRect(Cor.azul, Offset(5.dp.toPx(), 5.dp.toPx()), Size(size.width - 10.dp.toPx(), size.height - 10.dp.toPx())) })
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) { T(p.nome); T(if (cs.una) p.naConversa() else p.texto, estilo = Letra.miudo, cor = Cor.apagado) }
            }
        }
    }
    if (yolo) Confirmar(if (cs.una) "Ligar YOLO nesta conversa?" else "Usar YOLO na próxima resposta?", if (cs.una) "A Rami e os agentes desta conversa vão apagar, publicar e mudar o que for preciso sem perguntar, mesmo com o app fechado. Vale até você desligar." else Permissao.YOLO.texto, if (cs.una) "Ligar YOLO" else "Usar YOLO", { yolo = false; cs.mudarPermissao(c, Permissao.YOLO); fechar() }, { yolo = false })
}
