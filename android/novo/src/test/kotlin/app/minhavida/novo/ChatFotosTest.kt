package app.minhavida.novo

import app.minhavida.App
import app.minhavida.dados.*
import app.minhavida.nucleo.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

/** As telas do chat com o conteúdo inventado do protótipo. As respostas do servidor também são inventadas: passam pela mesma leitura do app de verdade. */
class ChatFotosTest(escuro: Boolean) : FotoDoNovo(escuro) {
    @Before fun outraVez() { Conversas::class.java.getDeclaredField("unica").apply { isAccessible = true }.set(null, null) }
    private val cs get() = Conversas.de(RuntimeEnvironment.getApplication())
    private fun chat(nome: String, tela: String, vararg p: Pair<String, Any?>, quadros: Int = 60, letra: Float = 1f, antes: () -> Unit = {}) { lido(p.firstOrNull { it.first == "id" }?.second as? String); foto("chat-$nome", tela, *p, dados = "{}", letra = letra, quadros = quadros, rede = ::SERVIDOR_DE_FOTO, antes = antes) }
    /** Tudo lido antes do primeiro quadro: o que gira na tela sai sempre no mesmo ponto. */
    private fun lido(id: String?) { semRede(RuntimeEnvironment.getApplication() as App, ::SERVIDOR_DE_FOTO); runBlocking { cs.lerStatus(); cs.carregarLista(); withTimeoutOrNull(300) { cs.agentes.vigiar() }; if (id != null) { withTimeoutOrNull(300) { cs.agentes.vigiar(id) }; cs.carregar(cs.aberta(id), true) } } }
    private fun conversa(nome: String, id: String = "viagem", quadros: Int = 60, letra: Float = 1f, antes: ConversaAberta.() -> Unit = {}) = chat("conversa-$nome", "chat/conversa", "id" to id, quadros = quadros, letra = letra) { cs.aberta(id).antes() }

    @Test fun inicio() = chat("inicio", "chat/inicio")
    @Test fun menu() = chat("menu", "chat/inicio") { c.menu(true) }
    @Test fun pronta() = conversa("pronta")
    @Test fun passos() = conversa("passos") { trabalhando(this) }
    @Test fun respondendo() = conversa("respondendo") { trabalhando(this, "**Paraty sai mais barata.**\n\nSomei ônibus e quatro noites de pousada para dois, saindo na quinta, 11.") }
    @Test fun pedido() = conversa("pedido") { trabalhando(this, "Escrevi. É a pousada que responde mais rápido, em geral no mesmo dia.", BlocoConversa.Aprovar("ap", "run", "Boa tarde! Tem quarto de casal de 11 a 15 de fevereiro? O café está incluso?", "Mandar este e-mail")) }
    @Test fun fila() = conversa("fila") { trabalhando(this); fila = listOf(NaFila("r2", "E de carro?")) }
    @Test fun erro() = conversa("erro", "extrato") { turnos = turnos.dropLast(1) + turnos.last().copy(texto = "", blocos = turnos.last().blocos.filter { it !is BlocoConversa.Texto }, erro = "O banco pediu login de novo e eu parei.", podeRepetir = true) }
    @Test fun parada() = conversa("parada") { turnos = turnos.dropLast(1) + turnos.last().copy(aviso = "Você parou aqui.", podeRepetir = true) }
    /** A mensagem que não saiu do aparelho (dados/Envio.kt), em cada estado dela. */
    private fun presa(f: Envio.() -> Envio = { this }) { cs.saindo = listOf(Envio("f_foto", "viagem", "", "E quanto fica se a gente for de carro, com o pedágio?", em = System.currentTimeMillis()).f()) }
    @Test fun saindo() = conversa("saindo") { presa() }
    @Test fun saindoSemRede() = conversa("saindo-sem-rede") { presa { copy(semRede = true) } }
    @Test fun naoEnviada() = conversa("nao-enviada") { presa { copy(parada = true) } }
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun naoEnviadaEstreita() = conversa("nao-enviada-360", letra = 1.3f) { presa { copy(parada = true, motivo = "O Hermes está fora do ar (o computador pode estar desligado ou sem internet).") } }
    @Test fun naoEnviadaNoMeio() = conversa("nao-enviada-no-meio") { trabalhando(this); presa { copy(parada = true) } }
    @Test fun naoEnviadaDeFora() = chat("inicio-nao-enviada", "chat/inicio") { presa { copy(parada = true) } }
    @Test fun naoEnviadaSemConversa() = chat("inicio-presa", "chat/inicio") { presa { copy(conversa = "", parada = true) } }
    @Test fun agenteNaConversa() = conversa("agente", "internet")
    @Test fun conversas() = chat("conversas", "chat/conversas")
    @Test fun agentes() = chat("agentes", "chat/agentes")
    @Test fun agente() = chat("agente", "chat/agente", "id" to "internet")
    @Test fun agentePede() = chat("agente-pede", "chat/agente", "id" to "pousadas")
    @Test fun agentePronto() = chat("agente-pronto", "chat/agente", "id" to "feira")
    @Test fun planos() = chat("planos", "chat/planos")
    @Test fun ajustes() = chat("ajustes", "chat/ajustes")
    @Test @Config(qualifiers = "w390dp-h1240dp-320dpi") fun versaoNova() = chat("versao-nova", "chat/ajustes") { c.trocar("chat/inicio"); anda(30); c.trocar("chat/ajustes") }
    /** Ajustes, Voz da conversa: de fábrica, e com as duas chaves ligadas. E a conversa com o nome discreto de quem respondeu. */
    private fun chaves(ligadas: Boolean) { cs.mudarBocaRapida(ligadas); cs.mudarAdiantada(ligadas) }
    @Test fun vozDaConversa() = chat("voz-da-conversa", "chat/ajustes") { chaves(false); app.minhavida.novo.chat.folhaDeQuemFala(c, cs) }
    @Test fun vozDaConversaLigada() = chat("voz-da-conversa-ligada", "chat/ajustes") { chaves(true); app.minhavida.novo.chat.folhaDeQuemFala(c, cs) }
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun vozDaConversaEstreita() = chat("voz-da-conversa-360", "chat/ajustes", letra = 1.3f) { chaves(true); app.minhavida.novo.chat.folhaDeQuemFala(c, cs) }
    private fun faladas(t: Long) = listOf("Vale a pena levar casaco?" to ("Vale. De noite, perto do mar, esfria." to "opus"), "Show, valeu!" to ("Disponha. Agora vai arrumar essa mala." to "sonnet"))
        .flatMapIndexed { n, (ele, ela) -> listOf(Turno("u$n", "dono", RAMI, ele, em = t + n * 60_000), Turno("r$n", "hermes", RAMI, ela.first, em = t + n * 60_000 + 3_000, quem = ela.second)) }
    @Test fun quemRespondeu() = conversa("quem-respondeu") { turnos = faladas(turnos.last().em ?: 0) }
    @Test fun busca() = chat("busca", "chat/busca") { c.topo.escreve("viagem") }
    @Test fun letraGrande() = conversa("letra-grande", letra = 1.3f)
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun estreita() = conversa("360")
    @Test @Config(qualifiers = "w411dp-h914dp-420dpi") fun larga() = conversa("411")
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun agentesEstreita() = chat("agentes-360", "chat/agentes")
    @Test @Config(qualifiers = "w360dp-h740dp-320dpi") fun ajustesEstreita() = chat("ajustes-360", "chat/ajustes")
    @Test @Config(qualifiers = "w411dp-h914dp-420dpi") fun inicioLarga() = chat("inicio-411", "chat/inicio")

    /** Uma resposta no meio: passos correndo, com ou sem texto depois. */
    private fun trabalhando(c: ConversaAberta, texto: String = "", mais: BlocoConversa? = null) {
        val t0 = System.currentTimeMillis() - 40_000; val x = Execucao("run", RAMI, t0, "Compara", interno = false, yolo = false, voz = false)
        fun e(n: Int, previa: String, fim: Boolean, saida: String = "") = BlocoConversa.Etapa("e$n", "web_search", previa, "", saida, t0 + n * 9_000, if (fim) t0 + n * 9_000 + 8_000 else 0)
        val b = listOf(e(0, "ônibus saindo do Tietê", true, "3 cidades"), e(1, "pousadas com nota acima de 8", true, "26 encontradas"), e(2, "somar tudo para dois", texto.isNotEmpty())) + listOfNotNull(texto.takeIf { it.isNotEmpty() }?.let { BlocoConversa.Texto(it) }, mais)
        c.turnos = c.turnos.dropLast(1); x.blocos = b; c.execucao = x; c.viva = Turno("run-run", RAMI, RAMI, texto = texto, blocos = b, em = t0, inicioTurno = t0, viva = true, passos = true)
    }
}

/* ---------- o servidor inventado ---------- */
private fun em(dia: Int, h: Int, m: Int) = LocalDateTime.of(2026, 12, dia, h, m).atZone(ZoneId.of("America/Sao_Paulo")).toInstant().toEpochMilli()
private fun texto(s: String) = json(s).toString()
private fun conv(id: String, titulo: String, em: Long, mais: String = "") = """{"id":"$id","titulo":"$titulo","criada":$em,"atualizada":$em,"trabalhando":false,"fila":0$mais}"""
private fun dono(n: Int, t: String, em: Long) = """{"id":$n,"papel":"dono","texto":${texto(t)},"ferramentas":[],"em":$em,"com":"rami"}"""
private fun passo(n: Int, previa: String, saida: String, em: Long, erro: Boolean = false) = """{"id":$n,"papel":"hermes","texto":"","ferramentas":["web_search"],"em":$em,"com":"rami","chamadas":[{"id":"c$n","nome":"web_search","previa":${texto(previa)},"comando":"","saida":${texto(saida)},"erro":$erro,"fim":${em + 4000}}]}"""
private fun dela(n: Int, t: String, em: Long) = """{"id":$n,"papel":"hermes","texto":${texto(t)},"ferramentas":[],"em":$em,"com":"rami","custo":{"entrada":21000,"saida":900,"cacheLido":18000,"cacheGravado":0,"modelo":"claude-opus-5-6","usd":0.05}}"""
private fun ag(id: String, titulo: String, estado: String, min: Int, conversa: String, titConversa: String, extra: String) = em(23, 9, 58).let { fim -> """{"id":"$id","titulo":"$titulo","estado":"$estado","criado":${fim - min * 60_000},"inicio":${fim - min * 60_000},"fim":${if (estado == "rodando") "null" else "$fim"},"resultado":"","conversa":{"id":"$conversa","titulo":"$titConversa"},"modelo":"Claude Opus 5.6","esforco":"high","modo":"smart","etapa":null,"ultima":$fim,"pedidos":[],"tarefas":[],"run":"run_$id"$extra}""" }
private val AGENTES_DE_FOTO = mapOf(
    "pousadas" to ag("pousadas", "Pousadas em Paraty", "rodando", 6, "viagem", "Viagem de fevereiro", ""","pedidos":[{"id":"p1","comando":"Boa tarde! Tem quarto de casal de 11 a 15 de fevereiro? O café está incluso? Obrigado, Artur","motivo":"Mandar este e-mail"}],"pedido":"Achar pousada no centro de Paraty com vaga de 11 a 15 de fevereiro, até 800 pelas quatro noites, e pedir a reserva por e-mail.","tarefas":[{"texto":"Buscar no centro","estado":"completed"},{"texto":"Ver vaga e regra","estado":"completed"},{"texto":"Pedir a reserva","estado":"in_progress"},{"texto":"Confirmar o preço","estado":"pending"}]"""),
    "internet" to ag("internet", "Internet mais barata", "rodando", 2, "internet", "Internet mais barata", ""","etapa":{"tool":"web_extract","previa":"os planos da sua rua","fim":0},"pedido":"Fibra de 500 mega ou mais, sem fidelidade, por menos de 99,90.","tarefas":[{"texto":"Ver quem atende a sua rua","estado":"completed"},{"texto":"Comparar preço e multa","estado":"in_progress"},{"texto":"Montar a tabela","estado":"pending"}]"""),
    "extrato" to ag("extrato", "Baixar o extrato", "falhou", 9, "extrato", "Extrato de janeiro", ""","resultado":"O banco pediu login de novo","pedido":"Baixar o extrato de janeiro em PDF.""""),
    "feira" to ag("feira", "Planilha da feira", "pronto", 17, "feira", "Planilha da feira", ""","resultado":"Planilha pronta, com um mês por aba. Deu 62,30 por semana, em média.","pedido":"Juntar os gastos da feira de novembro a janeiro.","tarefas":[{"texto":"Ler as notas","estado":"completed"},{"texto":"Montar a planilha","estado":"completed"}]"""))
private val MENSAGENS_DE_FOTO = mapOf(
    "viagem" to listOf(dono(1, "Compara três cidades para quatro dias em fevereiro", em(23, 9, 40)), passo(2, "ônibus saindo do Tietê", "Paraty 480, Ubatuba 390, Cunha 420.", em(23, 9, 41)), passo(3, "pousadas com nota acima de 8", "26 encontradas", em(23, 9, 41) + 9000),
        dela(4, "**Paraty sai mais barata.**\n\nSomei ônibus e quatro noites de pousada para dois, saindo na quinta, 11.\n\n| Cidade | Total |\n|---|---:|\n| Paraty | 1.140 |\n| Ubatuba | 1.310 |\n| Cunha | 1.420 |\n\nEm Paraty o centro resolve tudo a pé. O que mais pesa é o ônibus: 480 ida e volta para os dois.\n\nUbatuba tem praia melhor, mas pede carro todo dia. Cunha é a mais fresca e a mais cara.", em(23, 9, 42))),
    "internet" to listOf(dono(1, "Acha uma internet mais barata para casa. Fibra de 500 mega ou mais, sem fidelidade", em(23, 8, 0)), """{"id":2,"papel":"hermes","texto":"","ferramentas":["terminal"],"em":${em(23, 8, 0) + 3000},"com":"rami","chamadas":[{"id":"cx","nome":"terminal","previa":"agente criar","comando":"agente criar","fim":${em(23, 8, 0) + 5000},"trabalho":{"id":"internet","titulo":"Internet mais barata"}}]}""", dela(3, "Pus um agente nisso. Ele olha os planos da sua rua e volta com uma tabela.", em(23, 8, 0) + 8000)),
    "extrato" to listOf(dono(1, "Baixa o extrato de janeiro", em(22, 15, 0)), passo(2, "site do banco", "Entrei com o acesso guardado.", em(22, 15, 1)), passo(3, "entrar de novo", "A sessão tinha vencido.", em(22, 15, 9), true), dela(4, "O banco pediu login.", em(22, 15, 9) + 5000)))
internal fun SERVIDOR_DE_FOTO(p: String): String? {
    val partes = p.removePrefix("/api/hermes/").split('/')
    return when {
        p == "/api/hermes/status" -> """{"configurado":true,"online":true,"latencia":20,"rami":true,"una":true,"uso":{"coletado":"2026-12-23T12:58:00Z","recebido":${em(23, 9, 58)},"planos":[{"id":"claude","nome":"Claude Max","janelas":[{"id":"5h","nome":"Sessão de 5 horas","usado":40,"renova":"2026-12-23T16:10:00Z"},{"id":"semana","nome":"Semana","usado":22,"renova":"2026-12-26T12:00:00Z"}]},{"id":"chatgpt","nome":"ChatGPT Plus","janelas":[{"id":"5h","nome":"Sessão de 5 horas","usado":12,"renova":"2026-12-23T18:40:00Z"},{"id":"semana","nome":"Semana","usado":61,"renova":"2026-12-27T23:00:00Z"}]}]}}"""
        p == "/api/hermes/preferencias" -> """{"preferencias":{"rami":{"modelo":"claude-opus-5-6","esforco":"high"}},"opcoes":{"rami":{"modelos":[{"id":"claude-opus-5-6","nome":"Claude Opus 5.6","nota":"","prov":"anthropic","grupo":"Claude","principal":true,"raciocinio":[{"id":"medium","nome":"Médio","nota":""},{"id":"high","nome":"Alto","nota":""}]}]}}}"""
        p == "/api/app/versao" -> """{"codigo":99,"nome":"9.9.9","tamanho":9400000,"sha256":"x"}"""
        p == "/api/hermes/conversas" -> """{"conversas":[${listOf(conv("viagem", "Viagem de fevereiro", em(23, 9, 42)), conv("internet", "Internet mais barata", em(23, 8, 0), ""","agentes":{"rodando":1,"fila":0}"""), conv("pousadas", "Pousada em Paraty", em(23, 7, 0)), conv("extrato", "Extrato de janeiro", em(22, 15, 9)), conv("feira", "Planilha da feira", em(22, 11, 0)), conv("julia", "Presente da Júlia", em(18, 20, 0)), conv("estudos", "Plano de estudos", em(17, 20, 0)), conv("bolo", "Receita com fubá", em(3, 9, 0))).joinToString(",")}]}"""
        p == "/api/hermes/agentes" -> """{"agentes":[${AGENTES_DE_FOTO.values.joinToString(",")}]}"""
        partes[0] == "agentes" -> AGENTES_DE_FOTO[partes.getOrNull(1)]?.let { """{"agente":$it}""" }
        partes[0] == "conversas" && partes.getOrNull(2) == "mensagens" -> MENSAGENS_DE_FOTO[partes[1]]?.let { l -> """{"conversa":{"id":"${partes[1]}","titulo":"Conversa","com":"rami","modo":"smart","novidade":1},"mensagens":[${l.joinToString(",")}],"arquivos":[],"custoTotal":0.05,"trabalhos":[${AGENTES_DE_FOTO.values.filter { "\"conversa\":{\"id\":\"${partes[1]}\"" in it && partes[1] == "internet" }.joinToString(",")}]}""" }
        partes[0] == "conversas" && partes.getOrNull(2) == "trabalhos" -> """{"trabalhos":[${if (partes[1] == "internet") AGENTES_DE_FOTO["internet"] else ""}]}"""
        partes[0] == "conversas" && partes.getOrNull(2) == "execucoes" -> """{"execucoes":[],"agentes":{"rodando":0,"fila":0},"precisa":false,"novidade":1}"""
        partes[0] == "conversas" -> """{"subagentes":[],"arquivos":[]}"""
        else -> null
    }
}
