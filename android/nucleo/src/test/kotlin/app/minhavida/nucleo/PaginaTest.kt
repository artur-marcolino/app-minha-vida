package app.minhavida.nucleo

import kotlin.test.*

class PaginaTest {
    private fun arq(nome: String, tipo: String) = ArquivoConversa("a", nome, tipo, 1, false, 0, "")
    @Test fun `html e htm sao pagina, o resto nao`() { for ((n, t) in listOf("a.html" to "text/html", "x" to "text/html; charset=utf-8", "a.HTM" to "application/octet-stream")) assertTrue(arq(n, t).pagina, n); for ((n, t) in listOf("a.md" to "text/markdown", "html.txt" to "text/plain", "a.svg" to "image/svg+xml")) assertFalse(arq(n, t).pagina, n) }
    @Test fun `sem internet a lei nao cita nenhum endereco de fora`() { val l = leiDaPagina(false); assertFalse("http" in l || "ws" in l.replace("allows", ""), l); assertTrue("default-src 'none'" in l && "form-action 'none'" in l) }
    @Test fun `com internet so o que e cifrado, e a pagina segue sem origem`() { val l = leiDaPagina(true); assertTrue("connect-src https: wss:" in l); assertFalse("http:" in l); assertTrue(l.endsWith("frame-src data: blob:")); for (r in listOf(true, false)) { val s = leiDaPagina(r).substringBefore(';'); assertTrue(s.startsWith("sandbox")); assertFalse("same-origin" in s || "top-navigation" in s || "downloads" in s || "modals" in s, s) } }
    @Test fun `link so de internet`() { assertEquals("https://exemplo.com/a?b=1#c", linkDaPagina(" https://exemplo.com/a?b=1#c ")); assertEquals("http://exemplo.com", linkDaPagina("http://exemplo.com"))
        for (u in listOf("tel:123", "intent://x#Intent;scheme=http;end", "file:///etc/passwd", "content://a/b", "javascript:alert(1)", "app.minhavida://entrar?c=1", "minhavida:x", "market://details?id=a", "data:text/html,x", "about:blank", "https://pagina.invalid/x", "https://banco.com@mau.com/", "https:///x", "https://a.com/\u0000x", "")) assertNull(linkDaPagina(u), u) }
    @Test fun `a casa fica fora do alcance`() { for (h in listOf("localhost", "127.0.0.1", "10.0.2.2", "192.168.3.5", "172.20.1.1", "169.254.1.1", "100.100.1.1", "0.0.0.0", "[::1]", "::1", "roteador", "notebook.local", "x.localhost", "0x7f.1", "127.1", "localhost.")) assertTrue(enderecoDeCasa(h), h); for (h in listOf("exemplo.com", "8.8.8.8", "172.32.0.1", "cdn.jsdelivr.net", "192.169.1.1")) assertFalse(enderecoDeCasa(h), h) }
    @Test fun `percebe quem busca coisa na internet`() { for (s in listOf("<script src=\"https://cdn.jsdelivr.net/x.js\"></script>", "<link rel=stylesheet href='//fonts.com/a.css'>", "<style>@import url(https://a.com/b.css)</style>", "fetch(\"https://api.x/y\")", "import a from 'https://esm.sh/x'", "<script>const b = u => fetch(u); b('https://api.x/y')</script>")) assertTrue(pedeInternet(s), s); for (s in listOf("<a href=\"https://exemplo.com\">leia</a>", "<img src=\"data:image/png;base64,AA\">", "// veja https://exemplo.com", "<svg xmlns=\"http://www.w3.org/2000/svg\">", "<script>const l = ['https://exemplo.com']; fala(l)</script>", "<script>fetch('data:x'); e('http://www.w3.org/2000/svg')</script>")) assertFalse(pedeInternet(s), s) }
    @Test fun `codificacao e codigo com foto dentro`() { assertEquals("utf-8", codificacaoDaPagina("maçã".toByteArray())); assertNull(codificacaoDaPagina("maçã".toByteArray(Charsets.ISO_8859_1))); val s = codigoParaLer("<p>oi</p>\n" + "A".repeat(500_000) + "\nfim"); assertTrue(s.length < 2200 && s.endsWith("fim") && "mais 498.000 letras" in s, s.takeLast(60)); assertEquals("curto", codigoParaLer("curto")) }
    /** A lei e a saída desviada não alcançam esta busca: o Android procuraria o nome na rede com a internet desligada. */
    @Test fun nomeNaoSeProcuraSemInternet() {
        val h = "<link rel=\"DNS-prefetch\" href=\"//a.b\"><p>ação</p><script>l.rel='dns-prefetch'</script>"; val r = semBuscaDeNome(h.toByteArray())
        assertFalse(r.decodeToString().contains("dns-prefetch", true)); assertTrue(r.decodeToString().contains("<p>ação</p>")); assertEquals(h.toByteArray().size, r.size)
    }
}
