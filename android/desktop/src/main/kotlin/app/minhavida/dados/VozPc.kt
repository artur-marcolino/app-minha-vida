package app.minhavida.dados

import app.minhavida.App

/* Par de VozAndroid.kt. A conversa por voz é só do celular nesta versão: o botão não aparece no computador, e este aparelho diz isso se alguém a abrir. */
class AparelhoDeVozDoSistema(@Suppress("UNUSED_PARAMETER") app: App) : AparelhoDeVoz {
    override fun entrar(perdeu: (String) -> Unit) = "A conversa por voz é só no celular, por enquanto."
    override fun sair() {}
    override fun microfone(): Escuta = error("sem conversa por voz no computador")
    override fun sinal(s: Sinal) {}
    override fun boca(comecou: (Int) -> Unit, acabou: (Int) -> Unit) = object : Boca { override fun preparar(pronta: (String?) -> Unit) {}; override fun falar(n: Int, texto: String) {}; override fun calar() {}; override fun fechar() {} }
    override fun verPortugues(e: (PortuguesLocal) -> Unit) = e(PortuguesLocal.NAO_TEM)
    override fun baixarPortugues(e: (PortuguesLocal) -> Unit) {}
    override fun ouvido(mudou: () -> Unit, falhou: (String) -> Unit): Ouvido = error("sem conversa por voz no computador")
}
