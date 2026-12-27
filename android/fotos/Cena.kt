package app.minhavida

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import app.minhavida.ui.telas.TelaRami

/**
 * A conversa com um pedido de aprovação, com dados fixos, para as fotos sem emulador. O mesmo arquivo serve ao Android e ao computador.
 * Nada aqui depende da hora: a conversa é comprida, para a linha com o relógio ficar fora da vista, e a execução "começa" no futuro, para o tempo ficar em 0:00.
 */
object Cena {
    private const val EM = 1_798_030_800_000L // 23/12/2026, 10:00 em São Paulo
    /** Antes de criar as Conversas: o que o app teria guardado da última vez. */
    fun guardar(c: Context) = c.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit()
        .putString("conversa.status", """{"online":true,"rami":true,"una":true,"uso":{"planos":[{"id":"claude","nome":"Claude","janelas":[{"id":"5h","nome":"5 horas","usado":40},{"id":"sem","nome":"Semana","usado":92}]}]}}""")
        .putString("conversa.pref", """{"rami":{"modelo":"padrao","esforco":"none"},"claude":{"modelo":"padrao","esforco":"padrao"}}""")
        .putString("conversa.opcoes", """{"rami":{"modelos":[{"id":"padrao","nome":"Padrão da Rami","atual":"Claude Sonnet 5.6"}]},"claude":{"modelos":[]}}""").commit()

    private fun turnos() = buildList {
        for (i in 1..6) { add(Turno("d$i", "dono", RAMI, "Pergunta número $i, só para encher a tela.", em = EM + i * 60_000)); add(Turno("r$i", "hermes", RAMI, "Resposta $i.\n\n- primeiro item\n- segundo item", em = EM + i * 60_000 + 5000)) }
        add(Turno("d", "dono", RAMI, "Apaga a pasta de rascunhos e me diz o que tinha nela", em = EM + 900_000))
    }
    /** agente = quem pede é um agente desta conversa; senão, a própria Rami, no meio da resposta. */
    fun montar(cs: Conversas, agente: Boolean): ConversaAberta = cs.aberta(if (agente) "cena-agente" else "cena-rami").apply {
        titulo = "Pasta de rascunhos"; carregada = true
        val antes = listOf(BlocoConversa.Texto("Vou olhar a pasta antes de apagar."), BlocoConversa.Etapa("e1", "terminal", "ls ~/rascunhos", "ls ~/rascunhos", "a.md\nb.md", EM, EM + 1200), BlocoConversa.Etapa("e2", "read_file", "a.md", "", "nada", EM, EM + 300, erro = true),
            BlocoConversa.Lista("l1", listOf(ItemDaConversa("Ver o que tem na pasta", "completed"), ItemDaConversa("Apagar os rascunhos", "in_progress"), ItemDaConversa("Contar o que saiu", "pending"))))
        if (agente) {
            turnos = turnos() + Turno("r", "hermes", RAMI, "Pus um agente nisso.", blocos = antes.take(1) + BlocoConversa.Trabalho("t1", "ag1", "Apagar rascunhos antigos", "e1") + BlocoConversa.Texto("Pus um agente nisso."), em = EM + 910_000, duracao = 12_000, passos = true)
            trabalhos = mapOf("ag1" to lerJson("""{"id":"ag1","titulo":"Apagar rascunhos antigos","estado":"rodando","run":"run_foto0001","inicio":0,"pedidos":[{"id":"p1","comando":"rm -rf ~/rascunhos/2025 ~/rascunhos/velhos","motivo":"Apagar arquivos sem volta"}]}""").obj()!!)
        } else {
            turnos = turnos(); val b = antes + BlocoConversa.Aprovar("p1", "run_foto0002", "rm -rf ~/rascunhos/2025 ~/rascunhos/velhos", "Apagar arquivos sem volta"); val futuro = System.currentTimeMillis() + 86_400_000
            execucao = Execucao("run_foto0002", RAMI, futuro, "Apaga", false, false, false).also { it.blocos = b }; viva = Turno("viva", "hermes", RAMI, "Vou olhar a pasta antes de apagar.", blocos = b, em = futuro, viva = true)
        }
    }
    enum class Fala { OUVINDO, SEM_REDE, TERMINANDO, FALHOU }
    /** Ele ditando nesta conversa, em cada estado (dados/Ditado.kt). */
    fun ditando(cs: Conversas, f: Fala): ConversaAberta = cs.aberta("cena-ditado").apply {
        titulo = "Pasta de rascunhos"; carregada = true; turnos = turnos(); escrever("")
        ditado = Ditado(cs, this).also { d ->
            d.tempo = 83_000; d.volume = List(Gravador.BARRAS) { (it * 7 % 10) / 12f }; d.semRede = f == Fala.SEM_REDE
            when (f) { Fala.TERMINANDO -> d.fase = Ditado.Fase.TERMINANDO; Fala.FALHOU -> { d.fase = Ditado.Fase.FALHOU; d.erro = "O reconhecimento de voz não respondeu. O que falta não virou texto." }; else -> {} }
        }
        escrever("Agora vamos implementar uma coisa. Quero ver o quanto vai demorar já para testar. Quero que nossa ferramenta de áudio funcione igual à do Claude: eu vou falando e já na hora ele vai transcrevendo, e vira um texto ali na caixinha de texto, e eu só envio ele. Não preciso mandar o áudio, ele transcreve e aí você vê")
    }
    /** A conversa por voz em cada estado (dados/ConversaPorVoz.kt). O microfone e a voz não são ligados. */
    fun porVoz(cs: Conversas, f: ConversaPorVoz.Fase, dito: String = "", motivo: String = "", portugues: PortuguesLocal = PortuguesLocal.PRONTO): ConversaAberta = (if (f == ConversaPorVoz.Fase.PENSANDO && dito.isEmpty()) montar(cs, false) else cs.aberta("cena-voz")).apply {
        carregada = true; if (turnos.isEmpty()) turnos = turnos(); escrever(dito)
        cs.porVoz = ConversaPorVoz(cs, this).also { v ->
            v.agora = f; v.portugues = portugues; v.motivo = motivo; if (f == ConversaPorVoz.Fase.SEM_REDE) { v.agora = ConversaPorVoz.Fase.PENSANDO; v.semRede = true }
            if (f == ConversaPorVoz.Fase.OUVINDO) { v.volume = List(Gravador.BARRAS) { (it * 7 % 10) / 12f }; v.espera = .4f }
            if (f == ConversaPorVoz.Fase.FALANDO) v.fala = "Só o dentista, às quatro da tarde."
        }
    }
    @Composable fun Tela(c: ConversaAberta) = Kobo { CompositionLocalProvider(LocalNav provides remember { Navegador(listOf(Rota(Area.HOJE), Rota(Area.RAMI, "conversa:${c.id}"))) }) { Box(Modifier.fillMaxSize().pontilhado()) { TelaRami("conversa:${c.id}") } } }
}
