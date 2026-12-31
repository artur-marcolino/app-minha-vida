package app.minhavida

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.Voltar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import app.minhavida.avisos.Avisos
import app.minhavida.dados.*
import app.minhavida.novo.AppNovo
import app.minhavida.novo.pc.TecladoDaMesa
import kotlinx.coroutines.flow.MutableStateFlow
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import app.minhavida.ui.telas.TelaEntrar
import app.minhavida.pc.*
import kotlinx.coroutines.*
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import java.io.RandomAccessFile
import java.nio.file.*

/** Abrir de novo só traz a janela que já existe: duas cópias gravariam os mesmos arquivos. */
private var arquivoAberto: RandomAccessFile? = null // guardado de propósito: solto, o coletor de lixo o fecharia e a trava sumiria
private fun unica(app: App, aviso: String?): Boolean {
    val trava = RandomAccessFile(app.filesDir.resolve("aberto"), "rw").also { arquivoAberto = it }.channel.tryLock(); val sinal = app.filesDir.resolve("mostrar")
    if (trava == null) { if (Sistema.WINDOWS) Windows.cederAFrente(); sinal.writeText(aviso ?: "${System.nanoTime()}"); return false }
    Thread { val w = FileSystems.getDefault().newWatchService(); app.filesDir.toPath().register(w, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_MODIFY)
        while (true) { val k = w.take(); if (k.pollEvents().any { "${it.context()}" == "mostrar" }) { Thread.sleep(60); val t = runCatching { sinal.readText() }.getOrDefault(""); java.awt.EventQueue.invokeLater { if (Avisos.ehToque(t)) Avisos.tocado(app, t) else trazerParaFrente?.invoke() } }; k.reset() } }.apply { isDaemon = true }.start()
    return true
}

@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    // na prova, o Windows chama o programa sem o nosso ambiente. Só vale no primeiro lugar, que o registro do botão preenche: o endereço do clique vem depois
    args.firstOrNull()?.takeIf { it.startsWith("--teste=") }?.let { System.setProperty("mv.teste", it.substringAfter("=")) }
    if ("--novo" in args) System.setProperty("mv.novo", "1")
    val aviso = args.lastOrNull()?.takeIf { Avisos.ehToque(it) } // clique numa notificação do Windows
    // nome da janela para o GNOME ligar ao ícone do instalador
    runCatching { val t = java.awt.Toolkit.getDefaultToolkit(); t.javaClass.getDeclaredField("awtAppClassName").apply { isAccessible = true }.set(t, "minha-vida-app-minhavida-PrincipalKt") }
    val app = App(); if (!unica(app, aviso)) return
    if (Sistema.WINDOWS) {
        // programa de janela não tem onde mostrar erros: ficam num arquivo, refeito a cada abertura
        runCatching { System.setErr(java.io.PrintStream(app.cacheDir.resolve("registro.txt").outputStream(), true, "UTF-8")) }
        Windows.certificados(app.cacheDir)
    }
    if (!BuildConfig.TESTE) Casa.vigiar()
    java.awt.Toolkit.getDefaultToolkit().addAWTEventListener({ Ritmo.mexeu() }, java.awt.AWTEvent.MOUSE_EVENT_MASK or java.awt.AWTEvent.MOUSE_MOTION_EVENT_MASK or java.awt.AWTEvent.MOUSE_WHEEL_EVENT_MASK or java.awt.AWTEvent.KEY_EVENT_MASK)
    ligarImagens(); val mv = app.mv; val p = mv.prefs
    Ritmo.mexeu(); mv.escopo.launch { while (true) { delay(15_000); Ritmo.conferir() } }
    application {
        val salvo = remember { if (p.contains("pc.x")) Lugar(p.getInt("pc.x", 0), p.getInt("pc.y", 0), p.getInt("pc.l", 1366), p.getInt("pc.a", 820)) else null }
        val lugar = remember { val t = telasLigadas(); ondeAbrir(salvo, t) ?: t.firstOrNull()?.noMeio(p.getInt("pc.l", 1366), p.getInt("pc.a", 820)) }
        val janela = rememberWindowState(if (p.getBoolean("pc.max", false)) WindowPlacement.Maximized else WindowPlacement.Floating, size = lugar?.let { DpSize(it.l.dp, it.a.dp) } ?: DpSize(1366.dp, 820.dp), position = if (salvo != null && lugar != null) WindowPosition(lugar.x.dp, lugar.y.dp) else WindowPosition.PlatformDefault)
        var saindo by remember { mutableStateOf(false) }
        fun sair() {
            if (saindo) return; saindo = true
            val max = janela.placement == WindowPlacement.Maximized; p.edit().putBoolean("pc.max", max).apply()
            val onde = janela.position; if (onde.isSpecified && (max || janela.placement == WindowPlacement.Floating)) lugarParaGuardar(Lugar(onde.x.value.toInt(), onde.y.value.toInt(), janela.size.width.value.toInt(), janela.size.height.value.toInt()), lugar, max, telasLigadas())
                .let { p.edit().putInt("pc.x", it.x).putInt("pc.y", it.y).putInt("pc.l", it.l).putInt("pc.a", it.a).apply() }
            // o que falta enviar tem alguns segundos; o resto já está no disco e sobe na próxima abertura
            mv.escopo.launch { mv.sumiu(); if (mv.sincronia.pendentes.value > 0) withTimeoutOrNull(6000) { withContext(Dispatchers.IO) { mv.rodarSincronia() } }; withContext(Dispatchers.IO) { SharedPreferences.descarregar() }; exitApplication() }
        }
        val nav = remember { Navegador() }; val destino = remember { MutableStateFlow<String?>(null) }; var esc by remember { mutableStateOf(false) }
        Window(::sair, janela, title = if (BuildConfig.AO_LADO) "Minha Vida Novo" else "Minha Vida", icon = painterResource("icone.png"), onPreviewKeyEvent = { e ->
            if (BuildConfig.NOVO) mv.logado.value && TecladoDaMesa.antes(e) else
            // o Java manda também a letra do atalho (Ctrl+4 escreveria "4" no campo aberto)
            if (e.type == KeyEventType.Unknown && e.isCtrlPressed && !e.isAltPressed) true
            else if (e.type != KeyEventType.KeyDown || !mv.logado.value || caixasAbertas > 0) false
            else if (e.isCtrlPressed && !e.isAltPressed) when (e.key) {
                Key.K, Key.F -> { nav.ir(Area.BUSCA); true }
                Key.N -> { novoAqui(nav); true }
                Key.R -> { mv.sincronizarLogo(0); mv.escopo.launch { mv.google.atualizar(true) }; mv.avisar("Sincronizando"); true }
                Key.Comma -> { nav.ir(Area.AJUSTES); true }
                else -> listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine).indexOf(e.key).takeIf { it in AREAS_PC.indices }?.let { nav.ir(AREAS_PC[it]); true } ?: false
            } else false
        }, onKeyEvent = { e ->
            if (BuildConfig.NOVO) mv.logado.value && TecladoDaMesa.depois(e)
            // segurar o Esc repete a tecla: vale só a primeira
            else if (e.key != Key.Escape) false else if (e.type == KeyEventType.KeyUp) { esc = false; true } else if (esc) true else { esc = true; Voltar.voltar() }
        }) {
            LaunchedEffect(Unit) {
                window.minimumSize = java.awt.Dimension(760, 560)
                trazerParaFrente = { janela.isMinimized = false; window.isVisible = true; if (Sistema.WINDOWS) { window.isAlwaysOnTop = true; window.toFront(); window.isAlwaysOnTop = false } else window.toFront(); window.requestFocus() }
                fecharPrograma = ::sair
                Context.aoIr = if (BuildConfig.NOVO) ({ d -> destino.value = d }) else ({ d -> runCatching { nav.ir(Area.valueOf(d.substringBefore('|')), d.substringAfter('|', "")) } })
                Context.avisoCopiado = { mv.avisar("Copiado. É só colar onde quiser.") }
                window.addWindowFocusListener(object : WindowFocusListener { override fun windowGainedFocus(e: WindowEvent) { janelaNaFrente = true; Ritmo.mexeu(); mv.apareceu() }; override fun windowLostFocus(e: WindowEvent) { janelaNaFrente = e.oppositeWindow != null } })
                mv.apareceu(); aviso?.let { java.awt.EventQueue.invokeLater { Avisos.tocado(app, it) } } // depois deste desenho: mostrar a janela no meio dele a derruba, e o programa fica vivo sem janela
            }
            CompositionLocalProvider(LocalContext provides app) {
                if (BuildConfig.NOVO) AppNovo(app, destino) { if (!abrirLogin(app, mv)) mv.recadoLogin.value = "Não consegui abrir o navegador." }
                else Kobo {
                    val logado by mv.logado.collectAsState()
                    Box(Modifier.fillMaxSize().onPointerEvent(PointerEventType.Press) { if (it.button == PointerButton.Back) Voltar.voltar() }) {
                        if (logado) CascaPc(nav) else TelaEntrar(aoEntrar = { if (!abrirLogin(app, mv)) mv.recadoLogin.value = "Não consegui abrir o navegador." })
                    }
                }
            }
        }
    }
}
