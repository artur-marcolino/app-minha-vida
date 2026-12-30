package app.minhavida.avisos

import app.minhavida.nucleo.*
import kotlin.test.*

class AvisosTest {
    @Test fun toqueDoWindowsSoComOSegredoEUmaVez() {
        val vieram = mutableListOf<String>(); val e = MuralWindows.ESQUEMA
        val s = MuralWindows.guardar("ok-p1") { vieram += it }
        for (ruim in listOf("$e://aviso/${"0".repeat(40)}/sim", "$e://aviso/$s/apagar", "$e://aviso/$s/sim?x=1", "http://aviso/$s/sim", "$e://aviso//sim")) assertFalse(MuralWindows.tocado(ruim), ruim)
        assertTrue(MuralWindows.tocado("$e://aviso/$s/sim")); assertFalse(MuralWindows.tocado("$e://aviso/$s/sim")); assertEquals(listOf("sim"), vieram)
        // aviso trocado por outro do mesmo pedido: o botão antigo morre
        val velho = MuralWindows.guardar("ok-p2") { vieram += it }; val novo = MuralWindows.guardar("ok-p2") { vieram += it }
        assertFalse(MuralWindows.tocado("$e://aviso/$velho/nao")); assertTrue(MuralWindows.tocado("$e://aviso/$novo/nao"))
    }
    /** Os dois instalados ao mesmo tempo: cada um com o seu endereço e o seu nome no Windows. O roteiro não pode trazer nenhum dos dois escrito. */
    @Test fun oAppNovoAvisaPeloProprioEndereco() {
        assertEquals("app.minhavida.pc", MuralWindows.esquemaDe(false)); assertEquals("app.minhavida.pc.novo", MuralWindows.esquemaDe(true)); assertEquals("Minha Vida Novo", MuralWindows.nomeDe(true))
        val r = MuralWindows::class.java.classLoader.getResource("windows/avisar.ps1")!!.readText(); assertFalse("'app.minhavida" in r); assertFalse("'Minha Vida" in r || "URL:Minha" in r)
        assertFalse(MuralWindows.tocado("app.minhavida.pc.novo://aviso/${MuralWindows.guardar("ok-p3") {}}/sim"), "o de sempre não atende o endereço do novo")
    }
    @Test fun roteiroDoWindowsNaoTemAspasDuplas() = assertFalse('"' in MuralWindows::class.java.classLoader.getResource("windows/avisar.ps1")!!.readText())
    @Test fun pedidoIncompletoNaoViraBotao() {
        fun de(t: String) = PedidoNoAviso.de(lerJson(t).obj()!!)
        val p = de("""{"conversa":"conversa1","titulo":"Avisos","pedido":{"id":"p1","run":"run_abc12345","quem":"Publicar","motivo":"Apagar arquivo","comando":"rm a.txt\nrm b.txt"}}""")!!
        assertEquals(listOf("Precisa do seu OK: Publicar", "Apagar arquivo", "Apagar arquivo\nrm a.txt\nrm b.txt"), listOf(p.nome, p.resumo, p.tudo))
        assertNull(de("""{"conversa":"conversa1","pedido":{"id":"","run":"run_abc12345"}}""")); assertNull(de("""{"conversa":"conversa1","pedido":{"id":"p","run":"../../sair"}}""")); assertNull(de("""{"conversa":"x","pedido":{"id":"p","run":"run_abc12345"}}"""))
    }
}
