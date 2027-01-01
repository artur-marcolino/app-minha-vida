package app.minhavida.nucleo

import kotlin.test.Test
import kotlin.test.assertEquals

/** Os textos e os html são os que cada programa deixa na área de transferência. */
class ColagemTest {
    private fun de(img: Boolean, t: String?, h: String? = null) = oQueColar(img, t, h)
    @Test fun `print da tela e imagem do Chrome vem sem texto`() { assertEquals(Colagem.IMAGEM, de(true, null)); assertEquals(Colagem.IMAGEM, de(true, "", "<img src=\"https://exemplo.com/a.png\" alt=\"Um gato\"/>")) }
    @Test fun `o Firefox manda o endereco da imagem junto, e continua sendo imagem`() { assertEquals(Colagem.IMAGEM, de(true, "https://exemplo.com/fotos/gato.png", "<img src=\"https://exemplo.com/fotos/gato.png\" alt=\"Um gato\">")); assertEquals(Colagem.IMAGEM, de(true, "https://exemplo.com/i?id=3\n")) }
    @Test fun `nome do arquivo e legenda da propria imagem nao contam como texto`() { assertEquals(Colagem.IMAGEM, de(true, "Captura de tela 2026-12-30.png")); assertEquals(Colagem.IMAGEM, de(true, "Um gato", "<html><body><!--StartFragment--><img src=\"x\" alt=\"Um gato\"><!--EndFragment--></body></html>")) }
    @Test fun `planilha e editor copiam um retrato do texto, e vale o texto`() { assertEquals(Colagem.TEXTO, de(true, "Item\tValor\nLuz\t140", "<table><tr><td>Item</td><td>Valor</td></tr></table>")); assertEquals(Colagem.TEXTO, de(true, "Um parágrafo.", "<p class=MsoNormal>Um parágrafo.</p>")); assertEquals(Colagem.TEXTO, de(true, "Um parágrafo.")) }
    @Test fun `trecho com figura no meio traz os dois`() { assertEquals(Colagem.OS_DOIS, de(true, "Olha este gráfico:", "<p>Olha este gráfico:</p><img src=\"file:///C:/x/clip_image001.png\">")); assertEquals(Colagem.OS_DOIS, de(true, "gato", "<p>Meu gato</p><img src=x alt=gato>")) }
    @Test fun `sem imagem nada muda`() { assertEquals(Colagem.TEXTO, de(false, "https://exemplo.com/a.png")); assertEquals(Colagem.TEXTO, de(false, "oi")); assertEquals(Colagem.TEXTO, de(false, " ")); assertEquals(Colagem.NADA, de(false, null)) }
}
