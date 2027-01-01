package app.minhavida.novo.mesa

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.minhavida.dados.*
import app.minhavida.novo.base.*
import app.minhavida.novo.chat.*
import app.minhavida.novo.quadro.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.*
import androidx.compose.foundation.lazy.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.minhavida.novo.pc.*

/* De que frente é: um quadradinho com um ícone branco sobre a cor dela e o nome curto, sempre juntos. O robô é só de agente. */

private val ICONES_DE_FRENTE = mapOf("deviceMobile" to Icone.deviceMobile, "desktop" to Icone.desktop, "gameController" to Icone.gameController, "coins" to Icone.coins, "house" to Icone.house, "mapPin" to Icone.mapPin, "bookOpen" to Icone.bookOpen, "heartbeat" to Icone.heartbeat, "headphones" to Icone.headphones, "shoppingCart" to Icone.shoppingCart, "palette" to Icone.palette, "calendarBlank" to Icone.calendarBlank)
@Composable internal fun Sinal(f: Frente?, lado: Dp = 24.dp, modifier: Modifier = Modifier) { if (f == null) return; val cor = remember(f.cor) { runCatching { Color(android.graphics.Color.parseColor(f.cor)) }.getOrDefault(Color(0xFF6F7D9E)) }; val ic = ICONES_DE_FRENTE[f.icone]
    Box(modifier.size(lado).background(cor, RoundedCornerShape(lado * .3f)).clearAndSetSemantics { }, Alignment.Center) { if (ic != null) Ic(ic, lado * .68f, Color.White) else { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, 1f)) { T(f.letras, estilo = Letra.sForte.copy(fontSize = (lado.value * .46f).sp, lineHeight = (lado.value * .6f).sp), cor = Color.White, linhas = 1) } } } }
/** Sinal e nome numa linha. */
@Composable internal fun FrenteEscrita(f: Frente?, lado: Dp = 24.dp, modifier: Modifier = Modifier, estilo: TextStyle = Letra.sForte, cor: Color = Cor.pl) = Row(modifier, Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Sinal(f, lado); T(f?.nome ?: "Assunto novo", Modifier.weight(1f, false), estilo, cor, 1) }

/* ---------- a linha do que precisa dele, presa em toda tela da Mesa ---------- */
@Composable internal fun LinhaQuePede(lei: LeituraDaMesa, l: List<EsperaEle>, lendo: Boolean, aoAbrir: () -> Unit) { val p = l.firstOrNull() ?: return; val f = lei.frente(p.frente); val ac = Cor.ac; val calmo = LocalCalmo.current; val a = remember(p.id) { Animatable(if (calmo) 1f else 0f) }; LaunchedEffect(p.id) { a.animateTo(1f, some(260)) }
    Row(Modifier.graphicsLayer { translationY = (1 - a.value) * 16 * density; alpha = .3f + .7f * a.value }.toque("${if (l.size > 1) "${l.size} coisas esperam" else "1 coisa espera"} você. ${f?.nome.orEmpty()}: ${p.pergunta}", .98f, aoTocar = aoAbrir).fillMaxWidth().heightIn(min = if (lendo) 56.dp else 60.dp).solta(RoundedCornerShape(26.dp)).padding(start = 16.dp, end = 8.dp, top = if (lendo) 4.dp else 8.dp, bottom = if (lendo) 4.dp else 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Spacer(Modifier.size(10.dp).drawBehind { drawCircle(ac) }); Sinal(f)
        T(buildAnnotatedString { f?.let { withStyle(SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)) { append(it.nome + ":") }; append(" ") }; append(p.pergunta) }, Modifier.weight(1f), Letra.texto.copy(fontSize = 16.sp, lineHeight = 21.sp), linhas = if (lendo) 1 else 3)
        Box(Modifier.height(44.dp).background(Cor.bu, CircleShape).padding(horizontal = 13.dp), Alignment.Center) { T(if (l.size > 1) "Ver ${l.size}" else "Ver", estilo = Letra.forte.copy(fontSize = 16.sp, lineHeight = 21.sp), linhas = 1) }
    } }

/** Tudo o que espera por ele, com o que fazer em cada um. */
internal fun folhaDoQueEspera(t: TelaViva, cs: Conversas, est: EstadoDaMesa, aoVer: (String) -> Unit) { val c = t.casca; val lei = est.leitura
    c.folha("O que espera você") { folha -> val l = lei.pedeNaFolha; val ln = Cor.ln; LaunchedEffect(l.isEmpty()) { if (l.isEmpty()) folha.fechar() }
        S(if (l.size == 1) "Espera você" else "${l.size} coisas esperam você")
        for ((n, p) in l.withIndex()) key(p.id) { val f = lei.frente(p.frente); val tom = if (n == 0) Tom.PRINCIPAL else Tom.NEUTRO
            Column(Modifier.fillMaxWidth().then(if (n > 0) Modifier.drawBehind { drawLine(ln, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) } else Modifier).padding(top = 16.dp, bottom = 18.dp)) {
                FrenteEscrita(f, estilo = Letra.forte.copy(fontSize = 16.sp), cor = Cor.tx)
                val pd = est.peca(p.peca)?.takeIf { p.tipo == "ok" }; val x = pd?.conteudo?.get("pedidos").lista()?.firstOrNull()?.obj(); val v = remember(x) { x?.let { Verbos(it.txt("motivo"), it.txt("comando")) } }
                T(v?.titulo ?: p.pergunta, Modifier.padding(top = 4.dp, bottom = 4.dp), Letra.t1); if (p.texto.isNotEmpty()) T(p.texto); if (v?.apoio?.isNotEmpty() == true) S(v.apoio, Modifier.padding(top = 4.dp), linhas = 4)
                val comando = x?.txt("comando").orEmpty(); if (comando.isNotEmpty() && comando != v?.titulo) S(comando, Modifier.padding(top = 6.dp), linhas = 4)
                FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { when (p.tipo) {
                    "ok" -> if (pd != null && v != null) { Botao(v.sim, { est.responde(pd, true) }, tom = tom); Botao(v.nao, { est.responde(pd, false) }, tom = Tom.TEXTO) }
                    "duvida" -> Botao("Escolher", { val fala = est.peca(p.peca)?.conteudo?.txt("fala"); cs.mv.escopo.launch { val d = cs.porta.duvidas.find { it.fala == fala } ?: run { cs.porta.ler(); cs.porta.duvidas.find { it.fala == fala } }; if (d == null) { folha.fechar(); est.rede.jaMudou() } else folhaDoAssunto(c, cs, d) { id -> est.voltaPara(id); est.rede.jaMudou() } } }, tom = tom)
                    "destaque" -> { Botao("Ver grande", { folha.fechar(); aoVer(p.id) }, tom = tom); Botao("Responder", { folha.fechar(); voltaAMesa(c); lei.responde(p) }, tom = Tom.TEXTO) }
                    else -> { Botao("Responder", { folha.fechar(); voltaAMesa(c); lei.responde(p) }, tom = tom); Botao("Não precisa", { lei.dispensa(p) }, tom = Tom.TEXTO) }
                } }
                if (p.tipo == "destaque") Botao("Já falei disso", { est.rede.destaques.find { it.id == p.id }?.let { lei.jaFalei(it) } }, Modifier.offset(x = (-14).dp), Tom.TEXTO)
            } }
    } }
internal fun voltaAMesa(c: Casca) { repeat(5) { if (c.pilha.size > 1 && c.topo.id != "chat/mesa") c.voltar() } }
/** Para qual assunto vai a próxima fala. */
internal fun folhaDoDestino(c: Casca, lei: LeituraDaMesa, frentes: List<Frente>) { c.folha("Para qual assunto?") { f -> T("Para qual assunto?", Modifier.padding(bottom = 8.dp), Letra.t1)
    for (x in frentes.filter { it.id == it.conversa }) LinhaLista(x.nome, comeco = { Sinal(x, 28.dp) }) { lei.escolheu = Assunto(x.conversa, x.nome); f.fechar() }
    LinhaLista("Assunto novo", icone = Icone.notePencil) { lei.escolheu = Assunto(ASSUNTO_NOVO, "Assunto novo"); f.fechar() } } }

/* ---------- a barra do que se faz com o que está escolhido ---------- */
@Composable internal fun BarraDoEscolhido(m: Leva, casca: Casca, aoMandar: (String) -> Unit) { val est = m.est; val lei = m.lei; val s = est.sel; val ctx = LocalContext.current; val fala = s.singleOrNull()?.takeIf(::ehFala); val todas = s.isNotEmpty() && s.all(lei::fixada)
    val l = listOfNotNull(Triple("falar", Icone.chatCircle, "Falar"), if (s.size == 1) Triple("refazer", Icone.arrowUUpLeft, "Refazer") else null, if (fala != null) Triple("copiar", Icone.copy, "Copiar") else Triple("juntar", Icone.arrowsMerge, lei.nomeDeJuntar(s)), Triple("fixar", if (todas) Icone.pushPinF else Icone.pushPin, if (todas) "Soltar" else "Fixar"), Triple("guardar", Icone.archive, "Guardar"))
    val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.1f))) { Row(Modifier.fillMaxWidth().padding(6.dp)) { for ((k, ic, nome) in l) key(k) { val on = m.alvo?.let { it.o == Solta.BARRA && it.id == k } == true; DisposableEffect(Unit) { onDispose { m.barra.remove(k) } }
        Column(Modifier.weight(1f).onPlaced { m.barra[k] = it }.toque(nome, .94f) { when (k) { "falar" -> { voltaAMesa(casca); lei.fala(s) }; "refazer" -> { lei.fala(s); aoMandar("Refaz isso") }
            "copiar" -> { copiar(ctx, est.rede.falas.find { it.peca == fala }?.resposta.orEmpty().let(::semMarcadores)); est.soltaTudo(); lei.avisa("Texto copiado.") }; "juntar" -> if (s.size < 2) lei.avisa("Toque na outra") else lei.junta(s[1], s[0]); "fixar" -> lei.fixar(s); else -> lei.guardar(s) } }
            .height(64.dp).background(if (on) Cor.tx else Color.Transparent, RoundedCornerShape(22.dp)), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Ic(ic, 24.dp, if (on) Cor.bg else Cor.tx); T(nome, estilo = Letra.s.copy(lineHeight = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), cor = if (on) Cor.bg else Cor.tx, linhas = 1) } } } } }

/* ---------- a caixa ---------- */
/** aqui: a conversa da tela aberta (a peça); nula na Mesa. */
@Composable internal fun CaixaDaLeitura(t: TelaViva, cs: Conversas, est: EstadoDaMesa, m: Leva, aqui: Pair<Frente?, Assunto>? = null) { val lei = est.leitura; val casca = t.casca; val cx = est.caixa; val foco = LocalFocusManager.current; val ctx = LocalContext.current; val ditado = cx.ditado
    val vai = { x: String -> if (cx.anexos.any { it.estado == Anexo.Estado.ENVIANDO }) { lei.avisa("Espere os anexos subirem."); false } else lei.manda(x, aqui?.second?.id) { e -> lei.avisa(e); if (t.escrito.text.isEmpty()) t.escreve(x) }.also { if (it) { foco.clearFocus(); voltaAMesa(casca) } } }
    val mic = microfone(casca); val abrir = seletores(cs, cx); val colar: (List<android.net.Uri>) -> Unit = { l -> if (l.isEmpty()) lei.avisa(NAO_LEU_A_COPIADA) else { cs.mv.escopo.launch { cs.anexador.juntar(cx, l) } } }
    val vazio by remember { derivedStateOf { t.escrito.text.isBlank() } }; LaunchedEffect(vazio) { if (vazio) { lei.escolheu = null; lei.achou = null } }
    // "Vai para": o que o carteiro já descobre enquanto ele escreve
    if (cs.porta.ligada && cs.una && lei.alvo == null && aqui == null) LaunchedEffect(t) { val o = Olhadas(); snapshotFlow { t.escrito.text.toString() }.collectLatest { x -> if (x.isBlank()) o.deve("") else { delay(400); if (lei.escolheu == null && o.deve(x)) cs.porta.paraOnde(x.trim())?.let { lei.achou = it } } } }
    val alvo = lei.alvo ?: aqui; val d = lei.escolheu ?: lei.achou; val a = lei.aviso; val ph = if (lei.resp != null) "Responder" else alvo?.let { (f, c) -> (f?.nome ?: c.titulo).let { if (it.isEmpty() || it.length > 12) "Falar aqui" else "Falar em $it" } } ?: if (LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 372) "Fale comigo" else "Fale com a Rami" // cortado não se lê
    val linha = if (a != null) LinhaCaixa(a.texto, if (a.desfaz) "Desfazer" else null) { lei.semAviso(); lei.desfaz() } else if (est.presa != null) linhaDaMesa(t, cs, est)
        else if (lei.alvo != null) LinhaCaixa(if (lei.resp != null) "Respondendo em" else "Sobre isto, em", fechar = { lei.tira() }, sinal = { FrenteEscrita(lei.alvo?.first, estilo = Letra.forte.copy(fontSize = 16.sp), cor = Cor.tx) })
        else if (!vazio && aqui == null && d != null) (if (d.id == ASSUNTO_NOVO) LinhaCaixa("Começa um assunto novo", "Trocar") { foco.clearFocus(); folhaDoDestino(casca, lei, est.rede.frentes.values.toList()) } else LinhaCaixa("Vai para", "Trocar", sinal = { FrenteEscrita(lei.frente(d.id) ?: Frente(d.id, d.id, d.titulo, "", "#6F7D9E", d.titulo.take(2).uppercase()), estilo = Letra.forte.copy(fontSize = 16.sp), cor = Cor.tx) }) { foco.clearFocus(); folhaDoDestino(casca, lei, est.rede.frentes.values.toList()) })
        else if (est.rede.semRede) linhaDaMesa(t, cs, est) else null
    val atual = est.atual; t.UsaCaixa(Caixa(ph, vai, mais = { folhaDeAnexar(casca, cx, abrir, if (temImagemCopiada(ctx)) ({ colar(imagensCopiadas(ctx)) }) else null, est.passado.lastOrNull()?.let { it.rot.replaceFirstChar { c -> c.lowercase() } to { lei.desfaz() } }) { mic { cs.gravar(cx) } } }, cola = colar, mic = { mic { cx.escrever(t.escrito.text.toString()); cs.ditar(cx) } }, voz = { mic { t.ir("chat/voz", "id" to est.abreVoz().id) } },
        parar = if (atual?.execucao != null && atual.execucao?.parando != true) ({ est.paraEla(); Unit }) else null, linha = linha, plano = planoDaCaixa(cs, atual ?: cx) { folhaDoPlano(casca, cs, atual ?: cx) }, extra = if (cx.anexos.isEmpty()) null else ({ AnexosDaCaixa(cs, cx) }), pode = cx.anexos.isNotEmpty() && cx.anexos.none { it.estado == Anexo.Estado.ENVIANDO },
        modo = if (est.sel.isNotEmpty()) ModoCaixa("escolhido", 76.dp) { BarraDoEscolhido(m, casca) { vai(it) } } else if (cs.gravador.gravandoEm === cx) modoGravador(cs) else if (ditado != null) modoDitado(cs, cx, ditado) { if (vai(cx.texto.trim())) t.escreve("") } else null)) }
