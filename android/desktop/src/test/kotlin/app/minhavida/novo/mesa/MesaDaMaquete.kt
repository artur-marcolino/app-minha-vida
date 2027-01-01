package app.minhavida.novo.mesa

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import app.minhavida.dados.*
import app.minhavida.novo.CenaDaMesa
import app.minhavida.novo.pc.*
import app.minhavida.nucleo.*
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import kotlin.test.fail
import java.time.LocalDate
import java.time.ZoneId

/** O conteúdo da maquete aprovada (tools/cena-da-maquete.mjs), para comparar foto com foto: 40 respostas e a quantidade de verdade de peças, com palavras inventadas. */
internal object DaMaquete {
    private val j: JsonObject by lazy { lerJson(DaMaquete::class.java.getResource("/mesa-pc.json")!!.readText()).obj()!! }
    private val zero get() = LocalDate.now(ZoneId.of("America/Sao_Paulo")).atStartOfDay(ZoneId.of("America/Sao_Paulo")).toInstant().toEpochMilli()
    private fun JsonElement.naHora(): JsonElement = when (this) { is JsonObject -> JsonObject(mapValues { (k, v) -> if (k == "em") JsonPrimitive(zero + (v as JsonPrimitive).content.toLong() * 60_000) else v.naHora() }); is JsonArray -> JsonArray(map { it.naHora() }); else -> this }
    private fun JsonObject.um(grupo: String, id: String) = this[grupo].obj()!![id]!!.naHora().obj()!!
    private fun JsonElement?.nomes() = lista().orEmpty().map { (it as JsonPrimitive).content }
    fun monta(s: CenaDaMesa, cena: String, chega: Boolean) { val c = j["cenas"].obj()!![cena].obj()!!; s.pecas.clear(); s.frentes = j["frentes"].lista()!!.map { it.obj()!! }; val novas = c["novas"].nomes().toSet(); val np = c.sim("np")
        s.falas = c["falas"].nomes().map { i -> JsonObject(j.um("falas", i) + objeto("vista" to (i !in novas))) }
        for (i in c["trab"].nomes()) j.um("trab", i).let { s.pecas[it.id] = it }; val espera = c["espera"].nomes(); val vem = if (chega) c["chega"].nomes() else emptyList()
        for (i in espera) j["pedidos"].obj()!![i]?.naHora()?.obj()?.let { s.pecas[it.id] = it }; if (!c.sim("nada")) for ((_, p) in j["pecas"].obj()!!) p.naHora().obj()!!.let { s.pecas[it.id] = JsonObject(it + objeto("vista" to (it.sim("vista") || !np))) }
        s.destaques = vem.map { j.um("destaques", it) }; s.pede = (vem + espera).map { j.um("espera", it) }; s.lugares = c["mesa"].nomes().mapIndexed { o, i -> objeto("id" to "pc_$i", "on" to true, "fix" to true, "o" to o, "c" to 0, "r" to 0, "t" to "m") } }
    /** As mesmas falas, como conversas inteiras: é o que abre ao clicar na frente. */
    fun conversas(s: CenaDaMesa, sv: app.minhavida.ServidorDeConversas) { for ((c, l) in s.falas.groupBy { it["conversa"].obj()!!.id }) { val x = sv.conversa(c, l[0]["conversa"].obj()!!.txt("titulo"), 30); for (f in l.sortedBy { it.longo("em") }) { x.mensagens += objeto("id" to "$c-${x.mensagens.size}", "papel" to "dono", "com" to "rami", "texto" to f.txt("texto"), "em" to f.longo("em") - 60_000); x.mensagens += objeto("id" to "$c-${x.mensagens.size}", "papel" to "hermes", "com" to "rami", "texto" to f.txt("resposta"), "em" to f.longo("em")) } } }
    /** Chegam mais coisas com o programa aberto, como a Rami as põe. */
    fun chega(s: CenaDaMesa, vararg ids: String) { s.destaques += ids.map { j.um("destaques", it) }; s.pede = ids.map { j.um("espera", it) } + s.pede }
    private val IMG = File(System.getenv("MV_MAQUETE") ?: "${System.getProperty("user.home")}/Documentos/maquetes-minha-vida/mesa-pc/fonte/img")
    fun figuras(p: (String, ByteArray) -> Unit) { for (n in listOf("cel", "pc", "hoje", "dep", "h34", "h19")) p("arq_$n", File(IMG, "$n.webp").takeIf { it.exists() }?.readBytes() ?: PranchaDeProva.png(if (n == "cel" || n == "pc") 1620 else 900, 2000)) }
}

@OptIn(ExperimentalTestApi::class)
abstract class ProvaDaMesa : ProvaDoNovoPc() {
    protected lateinit var s: CenaDaMesa
    /** Cada janela começa como quem acabou de entrar: sem isto a peça aberta, a arrumação e a conversa de uma passam para a outra. */
    private fun limpa() { kotlinx.coroutines.runBlocking { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { Conversas::class.java.getDeclaredMethod("esquecer").apply { isAccessible = true }.invoke(cs); cs.mesa.javaClass.getDeclaredMethod("marcar", Boolean::class.java, Boolean::class.java).apply { isAccessible = true }.invoke(cs.mesa, true, true) } }; sv.convs.clear(); sv.corpos.clear(); sv.fora = false; EstadoDaMesa.esquece() }
    protected fun mesa(cena: String = "cheia", larg: Int = 1920, alt: Int = if (larg == 1366) 768 else if (larg == 3440) 1440 else 1080, escuro: Boolean = false, chega: Boolean = false, letra: Float = 1f, antes: () -> Unit = {}, f: DesktopComposeUiTest.(MesaPc) -> Unit) {
        limpa(); app.mv.prefs.edit().putBoolean("mesa.ligada", true).putBoolean("mesa.existe", true).putFloat("novo.letra", letra).commit(); cena(); s = CenaDaMesa(System.currentTimeMillis(), 0); DaMaquete.monta(s, cena, chega); DaMaquete.conversas(s, sv); DaMaquete.figuras { id, b -> sv.conteudos[id] = b }; File(app.cacheDir, "conversas").listFiles()?.forEach { it.delete() }; antes(); sv.quadro = s::responder
        janela(larg, alt, escuro, inicio = "chat/mesa") { m -> ate("a mesa abriu") { m.uso.tela.id == "chat/mesa" && (b.est.pronta || sv.fora) }; anda(); f(m) } }
    internal val b get() = EstadoDaMesa.de(cs, "bancada").bancada
    /** Um dos ícones da Mesa (o menu tem um "Agentes" também). Com a gaveta aberta há dois de cada: vale o de cima. */
    protected fun ComposeUiTest.icone(n: String) = clicaEm(onAllNodes(SemanticsMatcher("ícone $n") { it.config.getOrNull(SemanticsProperties.Selected) != null && it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { d -> d.startsWith(n) } }).onLast().fetchSemanticsNode().boundsInRoot.center)
    protected fun ComposeUiTest.nos(t: String) = onAllNodes(hasContentDescription(t, true))
    /** Uma peça da mesa pelo título, ou uma linha da lista. */
    protected fun ComposeUiTest.peca(n: String): Rect = onAllNodes(hasContentDescription("Peça ", true) and hasContentDescription(n, true)).onFirst().fetchSemanticsNode().boundsInRoot
    protected fun ComposeUiTest.naMesa(n: String) = onAllNodes(hasContentDescription("Peça ", true) and hasContentDescription(n, true)).fetchSemanticsNodes().isNotEmpty()
    protected fun ComposeUiTest.aberta(n: String) = onAllNodes(hasContentDescription("Peça ", true) and hasContentDescription(n, true)).fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.StateDescription) == "aberta"
    private fun ehLinha() = SemanticsMatcher("linha da lista") { it.config.getOrNull(SemanticsActions.CustomActions).orEmpty().any { a -> a.label == "Fixar" } && it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().none { d -> d.startsWith("Peça ") } }
    protected fun ComposeUiTest.linha(n: String): Rect = onAllNodes(ehLinha() and hasContentDescription(n, true)).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: fail("não achei a linha «$n» em ${linhas().map { it.take(30) }}, listas ${b.listas}")
    /** Rola a lista até a linha aparecer, como a mão faria. */
    protected fun ComposeUiTest.procura(n: String): Rect { repeat(14) { onAllNodes(ehLinha() and hasContentDescription(n, true)).fetchSemanticsNodes().firstOrNull()?.let { x -> if (x.boundsInRoot.height > 40) return x.boundsInRoot }; val l = onAllNodes(hasContentDescription("Lista de ", true)).onLast().fetchSemanticsNode().boundsInRoot; onRoot().performMouseInput { moveTo(l.center); scroll(2f) }; anda(200) }; return linha(n) }
    protected fun ComposeUiTest.linhas(): List<String> = onAllNodes(ehLinha()).fetchSemanticsNodes().sortedWith(compareBy({ it.boundsInRoot.left.toInt() / 300 }, { it.boundsInRoot.top })).map { it.config[SemanticsProperties.ContentDescription].first() }
    protected fun ComposeUiTest.clicaEm(p: Offset, shift: Boolean = false, direito: Boolean = false) { if (shift) onRoot().performKeyInput { keyDown(androidx.compose.ui.input.key.Key.ShiftLeft) }; onRoot().performMouseInput { moveTo(p); if (direito) { press(MouseButton.Secondary); release(MouseButton.Secondary) } else { press(); advanceEventTime(30); release() } }; if (shift) onRoot().performKeyInput { keyUp(androidx.compose.ui.input.key.Key.ShiftLeft) }; anda() }
    protected fun ComposeUiTest.leva(de: Offset, para: Offset, solta: Boolean = true) { onRoot().performMouseInput { moveTo(de); press(); for (i in 1..14) { moveTo(de + (para - de) * (i / 14f)); advanceEventTime(16) } }; anda(300); if (solta) { onRoot().performMouseInput { release() }; anda() } }
    protected fun Rect.em(x: Float, y: Float) = Offset(left + width * x, top + height * y)
    protected fun ComposeUiTest.caixa() = onNode(hasSetTextAction() and SemanticsMatcher("a caixa") { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { d -> d == "Fale com a Rami" || d == "Responder" || d == "O que fazer com isso?" || d.startsWith("Falar em ") } })
    protected fun ComposeUiTest.escrito() = caixa().fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    protected fun ComposeUiTest.focada() = caixa().fetchSemanticsNode().config[SemanticsProperties.Focused]
    /** Voz e ditado sem microfone nenhum: quem "ouve" é este objeto vazio. */
    protected val mics = java.util.concurrent.CopyOnWriteArrayList<BooleanArray>()
    protected fun semMicrofone() { fun escuta() = object : Escuta { val on = booleanArrayOf(false).also(mics::add); override fun abrir(ouvir: (ByteArray, Int) -> Unit, perdeu: () -> Unit): String? { on[0] = true; return null }; override fun fechar(depois: () -> Unit) { on[0] = false; depois() } }
        novaEscuta = { escuta() }
        novoAparelhoDeVoz = { object : AparelhoDeVoz { override fun entrar(perdeu: (String) -> Unit): String? = null; override fun sair() {}; override fun microfone(semEco: Boolean) = escuta(); override fun sinal(s: Sinal) {}; override fun verPortugues(e: (PortuguesLocal) -> Unit) = e(PortuguesLocal.NAO_TEM); override fun baixarPortugues(e: (PortuguesLocal) -> Unit) {}; override fun ouvido(mudou: () -> Unit, falhou: (String) -> Unit): Ouvido = error("")
            override fun boca(comecou: (Int) -> Unit, acabou: (Int) -> Unit) = object : Boca { override fun preparar(pronta: (String?) -> Unit) = pronta(null); override fun falar(n: Int, texto: String) {}; override fun calar() {}; override fun fechar() {} } } } }
    protected fun ComposeUiTest.anexa(nome: String) = runOnIdle { cs.anexador.por(b.est.caixa, Anexo("x_$nome", nome, "text/plain", 3, File(app.filesDir, "anexos/$nome").apply { parentFile.mkdirs(); writeText("abc") })) }
}
