package app.minhavida.novo.pc

import androidx.compose.ui.input.key.*
import kotlinx.coroutines.launch

/** A janela entrega as teclas à mesa mesmo quando nada tem o foco (Principal do computador). */
object TecladoDaMesa {
    internal var mesa: MesaPc? = null
    fun antes(e: KeyEvent) = mesa?.teclaAntes(e) ?: false
    fun depois(e: KeyEvent) = mesa?.teclaDepois(e) ?: false
}
/** Os atalhos, para a tela de Ajustes e a busca mostrarem. */
val ATALHOS = listOf("Buscar ou criar" to "Ctrl+K", "Conversa nova, ou item novo da área" to "Ctrl+N", "Ir para a área" to "Ctrl+1 a 6", "Sincronizar" to "Ctrl+R", "Ajustes" to "Ctrl+,", "Recolher o menu" to "Ctrl+B", "Coluna da direita" to "Ctrl+J", "Abrir ao lado" to "Alt+clique",
    "Enviar" to "Enter", "Quebrar a linha" to "Shift+Enter", "Desfazer a última mudança" to "Ctrl+Z", "Fechar o que está por cima, ou voltar" to "Esc")
private val NUMEROS = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six)

/** Antes de quem tem o foco: os atalhos da mesa. A janela e a raiz da tela entregam a mesma tecla; a segunda vez não conta. */
internal fun MesaPc.teclaAntes(e: KeyEvent): Boolean {
    // o Java manda também a letra do atalho (Ctrl 4 escreveria "4" no campo aberto)
    if (e.type == KeyEventType.Unknown) return e.isCtrlPressed && !e.isAltPressed
    if (e.nativeKeyEvent === ultimaTecla) return false; ultimaTecla = e.nativeKeyEvent
    if (e.type != KeyEventType.KeyDown) { if (e.key == Key.Escape) escPreso = false; return false }
    porTecla = true; dicaSai()
    if (!temCamada && !escPreso && uso.tela.tecla?.invoke(e, true) == true) { if (e.key == Key.Escape) escPreso = true; return true }
    if (e.key == Key.Escape) { if (escPreso) return true; escPreso = true; return false } // segurar o Esc repete a tecla: vale só a primeira
    if (e.isAltPressed) { if (e.key == Key.DirectionLeft && !e.isCtrlPressed) { voltar(); return true }; return false }
    if (!e.isCtrlPressed && !e.isMetaPressed) return false
    when (e.key) {
        Key.K, Key.F -> abrePaleta()
        Key.B -> recolhe()
        Key.J -> if (painel != null) fechaPainel() else paineis().first().acao()
        Key.N -> if (!temCamada) novo(); Key.R -> if (!temCamada) sincroniza(); Key.Comma -> if (!temCamada) trocar("chat/ajustes")
        in NUMEROS -> if (!temCamada) atalhosDeArea().getOrNull(NUMEROS.indexOf(e.key))?.invoke()
        else -> return false
    }
    return true
}
/** Depois de quem tem o foco: um campo de texto usa o Ctrl Z e o Esc dele primeiro. */
internal fun MesaPc.teclaDepois(e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    if (!temCamada && uso.tela.tecla?.invoke(e, false) == true) return true
    if (e.key == Key.Escape) { if (!voltar()) { if (painel != null) fechaPainel() else return false }; return true }
    if (e.key == Key.V && e.isCtrlPressed && !e.isAltPressed && !temCamada) { val f = uso.tela.cola ?: return false; raiz.escopo.launch { f() }; return true }
    return e.key == Key.Z && e.isCtrlPressed && !e.isShiftPressed && desfaz()
}
/** Ctrl 1: a conversa mais recente. Ctrl 2 em diante: as áreas, na ordem do menu. */
internal fun MesaPc.atalhosDeArea(): List<() -> Unit> = listOf({ if (!uso.conversa) abreConversa(ultimaConversa) else foca() }) + noMenu().map { x -> { if (x.construida) trocar(x.tela) else raiz.aviso("${x.nome} ainda está em construção.") } }
