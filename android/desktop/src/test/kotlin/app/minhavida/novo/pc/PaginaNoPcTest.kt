package app.minhavida.novo.pc

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import app.minhavida.novo.chat.DaPagina
import app.minhavida.novo.chat.motorDeProva
import app.minhavida.nucleo.*
import app.minhavida.pc.AjudanteDaPagina
import java.io.File
import kotlin.test.*

/** A tela da página HTML no computador, com um motor de mentira: o de verdade se prova com a janela de verdade (roteiros/pagina.pc.sh). */
@OptIn(ExperimentalTestApi::class)
class PaginaNoPcTest : ProvaDoNovoPc() {
    private val abertas = java.util.concurrent.CopyOnWriteArrayList<Boolean>(); private var fala: ((DaPagina, String) -> Unit)? = null
    @AfterTest fun tira() { motorDeProva = null; android.content.Context.aoAbrirFora = null }
    private fun aberta(html: String, f: DesktopComposeUiTest.(MesaPc) -> Unit) { cena(); motorDeProva = { _, rede, m, g -> LaunchedEffect(Unit) { abertas += rede }; fala = g; BasicText("motor de prova", m) }
        val id = "arq_" + "p".repeat(20); val q = ArquivoConversa(id, "a-mesa.html", "text/html", html.toByteArray().size.toLong(), false, 1, "")
        janela { m -> runOnIdle { m.abreConversa("c3") }; ate("aberta") { cs.aberta("c3").carregada }; File(app.cacheDir, "conversas").apply { mkdirs() }.resolve("$id.html").writeText(html); runOnIdle { cs.aberta("c3").let { it.arquivos = it.arquivos + (id to q) }; m.uso.casca.ir("chat/arquivo", "c" to "c3", "id" to id) }; ate("a página") { ha("motor de prova") }; f(m) } }

    @Test fun `abre por cima da mesa, sem internet, e Esc fecha`() = aberta("<h1>oi</h1>") { m -> assertEquals(listOf(false), abertas.toList()); for (b in listOf("Voltar", "Recarregar", "Ver código", "Abrir no navegador", "Permitir internet")) assertTrue(ha(b), b); assertFalse(ha("busca coisas na internet")); foto("pagina"); tecla(Key.Escape); ate("fechou") { m.porCima == null && !ha("motor de prova") } }
    @Test fun `quem quer internet diz, e ela vale so para esta vez`() = aberta("<script src='https://a.com/x.js'></script>") { m -> ate("diz") { ha("Esta página busca coisas na internet.") }; clica("Permitir internet"); ate("com internet") { abertas.toList() == listOf(false, true) }; assertTrue(ha("Desligar a internet")); clica("Voltar"); ate("fechou") { m.porCima == null }; runOnIdle { m.uso.casca.ir("chat/arquivo", "c" to "c3", "id" to "arq_" + "p".repeat(20)) }; ate("de novo") { abertas.size == 3 }; assertFalse(abertas[2]) }
    @Test fun `ver codigo e voltar para a pagina`() = aberta("<h1>oi</h1>\n" + "x".repeat(300_000)) { clica("Ver código"); ate("código") { ha("<h1>oi</h1>") && ha("mais 298.000 letras") }; assertFalse(ha("motor de prova")); clica("Ver a página"); ate("página") { ha("motor de prova") } }
    @Test fun `recarregar comeca de novo`() = aberta("<h1>oi</h1>") { clica("Recarregar"); ate("duas") { abertas.size == 2 } }
    @Test fun `quando o motor cai, diz e deixa tentar`() = aberta("<h1>oi</h1>") { runOnIdle { fala!!(DaPagina.CAIU, "Ela parou de funcionar. O app continua inteiro.") }; ate("disse") { ha("A página não abriu") && ha("O app continua inteiro") }; clica("Tentar de novo"); ate("voltou") { ha("motor de prova") } }
    @Test fun `so link de internet sai, e o motor nao abre mais nada`() { val saiu = java.util.concurrent.CopyOnWriteArrayList<String>(); android.content.Context.aoAbrirFora = { saiu += it }
        aberta("<h1>oi</h1>") { runOnIdle { for (u in listOf("file:///etc/passwd", "tel:190", "javascript:alert(1)", "minhavida:x", "https://exemplo.com/a")) fala!!(DaPagina.LINK, u) }; anda(); assertEquals(listOf("https://exemplo.com/a"), saiu.toList()) } }

    @Test fun `a caixa do Linux nao leva a pasta dele nem a internet`() { val e = mapOf("DISPLAY" to ":7.0", "HOME" to "/home/x", "XAUTHORITY" to "/run/x/auth", "DBUS_SESSION_BUS_ADDRESS" to "unix:path=/run/x/bus", "XDG_RUNTIME_DIR" to "/run/x")
        val l = AjudanteDaPagina.caixaDoLinux(false, "/c/p.html", "/t/p.js", e::get); assertEquals(listOf("bwrap", "--unshare-all"), l.take(2)); assertFalse("--share-net" in l); assertTrue("--clearenv" in l && "--new-session" in l && "--die-with-parent" in l)
        val vistos = l.withIndex().filter { it.value.endsWith("bind") || it.value.endsWith("bind-try") }.map { l[it.index + 1] }; assertTrue(vistos.none { it.startsWith("/home") || it == "/" || it == "/etc" || it == "/run" || it.endsWith("bus") || it == "/run/x" }, "$vistos"); assertTrue("/run/x/auth" in vistos && "/tmp/.X11-unix/X7" in vistos); assertTrue("/etc/resolv.conf" !in vistos)
        assertTrue("--share-net" in AjudanteDaPagina.caixaDoLinux(true, "/c/p.html", "/t/p.js", e::get)); assertFailsWith<IllegalStateException> { AjudanteDaPagina.caixaDoLinux(false, "a", "b") { null } } }
}
