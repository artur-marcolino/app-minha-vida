package app.minhavida.nucleo

import kotlinx.coroutines.test.runTest
import kotlin.test.*

/** O teto e a regra do VR podem chegar ao servidor antes de o aparelho sincronizar pela primeira vez: o que ele ajustou à mão vence, e o que ele não tocou vem de lá. */
class AjustesNoServidorTest {
    private val sv = ServidorFalso()
    private fun aparelho() = Sincronia(sv, Memoria()) { 1L }.also { it.carregar() }
    private fun Sincronia.l(mod: String) = docs.value[mod]?.get("items").lista().orEmpty().mapNotNull { it.obj() }
    private fun noServidor(mod: String, vararg i: kotlinx.serialization.json.JsonObject) { sv.docs[mod] = 1L to objeto("items" to i.toList(), "at" to 1) }

    @Test fun `aparelho que nao mexeu recebe os valores do servidor`() = runTest {
        noServidor("ajustes", objeto("id" to "financas", "teto" to 2700)); noServidor("vr", objeto("id" to "ajustes", "valor" to 1234, "recarga" to "util", "acumula" to true, "inicio" to "2026-12-27"))
        val a = aparelho(); assertTrue(a.sincronizar()); assertEquals(2700.0, ajustesFinancas(a.l("ajustes")).teto); val v = ajustesVr(a.l("vr"), "2026-12-27"); assertEquals(1234.0, v.valor); assertTrue(v.util)
    }
    @Test fun `teto ajustado antes de sincronizar vence o do servidor, sem perder o resto`() = runTest {
        noServidor("ajustes", objeto("id" to "financas", "teto" to 2700))
        val a = aparelho(); a.mudarItens("ajustes") { ajustar(ajustar(it, "financas", "teto" to 2800), "agenda", "padrao" to "x") }; assertTrue(a.sincronizar())
        assertEquals(2800.0, ajustesFinancas(a.l("ajustes")).teto); val outro = aparelho(); outro.sincronizar(); assertEquals(2800.0, ajustesFinancas(outro.l("ajustes")).teto); assertNotNull(outro.l("ajustes").find { it.id == "agenda" })
    }
    @Test fun `so a meta foi mexida, o teto do servidor fica`() = runTest {
        noServidor("ajustes", objeto("id" to "financas", "teto" to 2700)); val a = aparelho(); a.mudarItens("ajustes") { ajustar(it, "financas", "meta" to 50000) }; assertTrue(a.sincronizar())
        val f = ajustesFinancas(a.l("ajustes")); assertEquals(2700.0, f.teto); assertEquals(50000.0, f.meta)
    }
    @Test fun `regra do VR posta a mao antes de sincronizar vence`() = runTest {
        noServidor("vr", objeto("id" to "ajustes", "valor" to 1234, "recarga" to "util", "acumula" to true, "inicio" to "2026-12-27")); val a = aparelho()
        a.mudarItens("vr") { listOf(objeto("id" to "ajustes", "valor" to 1300, "recarga" to 5, "acumula" to true, "inicio" to "2026-12-27")) }; assertTrue(a.sincronizar()); val v = ajustesVr(a.l("vr"), "2026-12-27"); assertEquals(1300.0, v.valor); assertEquals(5, v.recarga)
    }
}
