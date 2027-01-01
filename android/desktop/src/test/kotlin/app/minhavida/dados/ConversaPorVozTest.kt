package app.minhavida.dados

import app.minhavida.App
import app.minhavida.ServidorDeConversas
import app.minhavida.nucleo.*
import kotlinx.coroutines.*
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.*

/** A conversa por voz inteira, do som à resposta falada, com microfone, voz, reconhecedor e servidor de mentira. O código é o mesmo do celular. */
class ConversaPorVozTest {
    private lateinit var c: ConversaAberta; private lateinit var conv: ServidorDeConversas.Conv
    private val v get() = cs.porVoz!!
    @BeforeTest fun preparar() {
        ap = Aparelho(); novoAparelhoDeVoz = { ap }; notebook.zerar(); dela.zerar(); naTela { cs.mudarQuemFala(QuemFala.RAMI) }; cs.mv.prefs.edit().remove("voz.quem").commit(); naTela { cs.mudarBocaRapida(false); cs.mudarAdiantada(false) }
        val id = "voz${++n}"; conv = ServidorDeConversas.conversa(id, "Conversa $n"); naTela { runBlocking { cs.lerStatus() } }; c = naTela { cs.aberta(id) }; naTela { c.carregada = true; cs.aVista += c }
    }
    @AfterTest fun fechar() { ServidorDeConversas.fora = false; ServidorDeConversas.perderResposta = 0; ServidorDeConversas.perderFirmar = 0; ServidorDeConversas.semNome = false; naTela { cs.porVoz?.sair(); cs.aVista -= c }; Thread.sleep(100) }
    private fun <T> naTela(f: () -> T): T = runBlocking { withContext(Dispatchers.Main) { f() } }
    private fun ate(oque: String, s: Int = 12, f: () -> Boolean) { val t = System.nanoTime(); while (!naTela(f)) { if (System.nanoTime() - t > s * 1e9) fail("não aconteceu: $oque. fase ${cs.porVoz?.fase}, texto «${c.texto}», recebidas ${conv.recebidas}, falou ${ap.falou}, motivo ${cs.porVoz?.motivo}  | tela: ${c.turnos.map { it.id + ":" + it.texto.take(40) }}, viva ${c.viva?.texto}  | passos: ${ap.passos.takeLast(40)}  | pedidos: ${ServidorDeConversas.pedidos.toList().filter { conv.id in it || "envios" in it }.takeLast(25)}"); Thread.sleep(20) } }
    private fun abrir() { naTela { cs.conversarPorVoz(c) }; ate("ouvir") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null } }
    /** Ele diz isto (o reconhecedor entende t) e depois fica calado por esse tanto. */
    private fun dizer(t: String, calado: Int = 3400) { ate("microfone aberto") { ap.mic != null }; ap.entende = t; notebook.entende = t; ap.mic!!.tocar(1200, true); Thread.sleep(60); ap.mic?.tocar(calado, false) }
    /** O servidor recebeu, e o app já sabe. O som daqui vem todo de uma vez: tocado com a confirmação a caminho, acabaria antes dela, e o microfone de verdade não para. */
    private fun confirmada(q: Int) { recebeu(q); ate("a confirmação") { !c.enviando } }
    private fun recebeu(q: Int) = ate("o servidor receber $q mensagens") { conv.recebidas.size == q && conv.run != null }
    private fun responde(vararg partes: String) { for (p in partes) { ServidorDeConversas.diz(c.id, p); Thread.sleep(90) }; ServidorDeConversas.termina(c.id, partes.joinToString("")) }

    @Test fun `cinco idas e voltas sem tocar em nada`() {
        abrir(); val pares = listOf("Oi Rami, tudo bem?" to "Tudo ótimo. E você?", "O que eu tenho hoje?" to "Só o dentista, às quatro da tarde.", "Me lembra de levar a carteirinha." to "Anotado. Quer que eu avise antes?", "Sim." to "Combinado, aviso às três.", "Obrigado." to "De nada. Boa consulta.")
        for ((i, p) in pares.withIndex()) {
            dizer(p.first); recebeu(i + 1); assertEquals(p.first, conv.recebidas.last())
            val meio = p.second.length / 2; responde(p.second.take(meio), p.second.drop(meio)); ate("a resposta falada") { ap.falou.joinToString(" ").endsWith(p.second) }; ate("a vez dele de novo") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null }
        }
        assertEquals(pares.joinToString(" ") { it.second }, ap.falou.joinToString(" "), "cada frase uma vez, na ordem"); assertEquals(1, ap.abriu, "o microfone fica aberto do começo ao fim: a vez dele começa assim que ela cala"); assertEquals(5, conv.recebidas.size); assertEquals("", c.texto)
        assertTrue(ServidorDeConversas.corpos.takeLast(5).all { it.sim("voz") }, "toda mensagem falada avisa o servidor")
    }
    @Test fun `a primeira frase sai antes de a resposta acabar`() {
        abrir(); dizer("Me conta o meu dia."); recebeu(1); ServidorDeConversas.diz(c.id, "Hoje tem dentista. Dep"); ate("a primeira frase") { ap.falou == listOf("Hoje tem dentista.") }; assertNotNull(c.execucao, "a resposta ainda está chegando")
        ServidorDeConversas.diz(c.id, "ois, aula."); ServidorDeConversas.termina(c.id, "Hoje tem dentista. Depois, aula."); ate("o resto") { ap.falou == listOf("Hoje tem dentista.", "Depois, aula.") }
    }
    @Test fun `pausa longa no meio da frase nao corta`() {
        abrir(); dizer("Quero comprar café e", 2500); Thread.sleep(500); assertEquals(0, conv.recebidas.size); assertEquals(ConversaPorVoz.Fase.OUVINDO, v.fase); assertTrue(v.espera in .3f..<1f, "a espera aparece na tela: ${v.espera}")
        dizer("Quero comprar café e também açúcar."); recebeu(1); assertEquals("Quero comprar café e também açúcar.", conv.recebidas.single())
    }
    /* ---------- as etapas andam juntas ---------- */
    @Test fun `numa pausa curta a fala ja segue, e nada aparece nem e dito antes do fim`() {
        abrir(); dizer("Me lembra de levar o carro", 500); ate("rascunho") { conv.rascunhos.toList() == listOf("Me lembra de levar o carro") }; ServidorDeConversas.diz(c.id, "Anotado, chefe. "); Thread.sleep(400)
        assertEquals(0, conv.recebidas.size, "ele ainda não confirmou"); assertEquals(emptyList(), ap.falou.toList()); assertNull(c.viva); assertNull(c.execucao); assertEquals("Me lembra de levar o carro", c.texto); assertEquals(ConversaPorVoz.Fase.OUVINDO, v.fase)
        ap.mic!!.tocar(1500, false); recebeu(1); ate("fala o que já tinha chegado") { ap.falou == listOf("Anotado, chefe.") }; assertEquals("", c.texto); assertEquals(1, conv.rascunhos.size); assertTrue(c.turnos.any { it.dono && it.texto == "Me lembra de levar o carro" }); ServidorDeConversas.termina(c.id, "Anotado, chefe. "); ate("a vez dele") { v.fase == ConversaPorVoz.Fase.OUVINDO }
    }
    @Test fun `ele continuou depois do rascunho, e so a frase inteira vale`() {
        abrir(); dizer("Me lembra de comprar café", 500); ate("rascunho") { conv.rascunhos.size == 1 }; ServidorDeConversas.diz(c.id, "Anotei o café. "); ap.entende = "Me lembra de comprar café e também açúcar"; ap.mic!!.tocar(1200, true); ate("largar") { conv.largados.toList() == listOf("Me lembra de comprar café") }; ap.mic!!.tocar(2500, false)
        recebeu(1); assertEquals("Me lembra de comprar café e também açúcar", conv.recebidas.single()); responde("Café e açúcar."); ate("fala") { ap.falou.isNotEmpty() }; assertEquals(listOf("Café e açúcar."), ap.falou.toList(), "a resposta à metade não é dita")
    }
    @Test fun `resposta que acaba antes de ele confirmar espera por ele`() { abrir(); dizer("Que dia é hoje?", 300); ate("rascunho") { conv.rascunhos.size == 1 }; ServidorDeConversas.diz(c.id, "Sábado."); ServidorDeConversas.termina(c.id, "Sábado."); Thread.sleep(300); assertEquals(emptyList(), ap.falou.toList()); ap.mic!!.tocar(1500, false); ate("fala") { ap.falou == listOf("Sábado.") }; ate("a vez dele") { v.fase == ConversaPorVoz.Fase.OUVINDO }; assertEquals(1, conv.recebidas.size) }
    @Test fun `o servidor largou o rascunho antes, e a fala vai do jeito comum, uma vez`() { abrir(); conv.esqueceu = true; dizer("Que dia é hoje?"); recebeu(1); assertEquals(listOf("Que dia é hoje?"), conv.recebidas.toList()); responde("Sábado."); ate("fala") { ap.falou == listOf("Sábado.") } }
    @Test fun `tosse na pausa nao desfaz o rascunho`() { abrir(); dizer("Que dia é hoje?", 300); ate("rascunho") { conv.rascunhos.size == 1 }; ap.mic!!.tocar(300, true); ap.mic!!.tocar(1500, false); recebeu(1); assertEquals(0, conv.largados.size); assertEquals(1, conv.rascunhos.size) }
    @Test fun `no notebook, com o reconhecedor devagar, o rascunho tambem sai antes do fim`() { abrir(); naTela { v.escolher(QuemOuve.NOTEBOOK) }; notebook.demora = 300; dizer("Que dia é hoje?", 0); repeat(16) { ap.mic!!.tocar(100, false); Thread.sleep(100) }; recebeu(1); assertEquals(listOf("Que dia é hoje?"), conv.rascunhos.toList(), "foi como rascunho, não do jeito comum") }
    @Test fun `frase no ar nao vira rascunho`() { abrir(); dizer("Eu queria que você", 1200); Thread.sleep(300); assertEquals(0, conv.rascunhos.size) }

    /* ---------- a fala comprida, de quem pensa em voz alta ---------- */
    /** Um pedaço da fala e a pausa depois dele, no passo de um microfone apressado: dá tempo de o envio sair no meio. */
    private fun pedaco(t: String, pausa: Int) { ap.entende = t; repeat(15) { ap.mic!!.tocar(100, true); Thread.sleep(15) }; Thread.sleep(120); repeat(pausa / 100) { ap.mic!!.tocar(100, false); Thread.sleep(30) } }
    private val monologo = listOf("Eu testei o jogo do dragão ontem" to 1600, "a primeira fase ficou bem mais bonita" to 900, "só que a segunda ainda está fácil" to 2200, "o dragão anda muito devagar" to 2000, "ele avisa cada golpe cedo demais" to 800, "dá tempo de tomar um café" to 2300, "o fogo dele quase não machuca" to 1700,
        "eu queria mais golpes diferentes." to 2400, "tipo um giro com a cauda" to 1300, "ou duas mordidas seguidas." to 2000, "a música podia acelerar no final" to 2500, "o cenário podia escurecer aos poucos" to 1500, "no fim ele cai numa explosão enorme." to 0)
    @Test fun `fala comprida com pausas de quem pensa vai inteira, e quase sem envio pela metade`() {
        abrir(); for ((t, p) in monologo) pedaco(t, p); ap.mic!!.tocar(5000, false); ate("a fala inteira") { conv.recebidas.size == 1 && "explosão" in conv.recebidas[0] }; Thread.sleep(300)
        assertEquals(monologo.flatMap { palavrasDaFala(it.first) }, palavrasDaFala(conv.recebidas.single()), "nenhuma palavra a mais nem a menos"); assertEquals(0, conv.orientacoes.size); assertEquals(emptyList(), ap.falou.toList())
        assertTrue(conv.largados.size <= 5, "três, e mais dois só em frase que acaba com ponto: foram ${conv.largados.size} envios descartados: ${conv.largados.map { it.length }} letras")
        responde("Entendi tudo."); ate("responde") { ap.falou == listOf("Entendi tudo.") }; ate("a vez dele") { v.fase == ConversaPorVoz.Fase.OUVINDO }; dizer("Obrigado.", 1000); recebeu(2) // a fala seguinte, curta, volta ao passo rápido
    }
    @Test fun `ele volta a falar junto com a primeira palavra dela, e é a mesma fala`() {
        abrir(); dizer("Pensei numa coisa para a viagem", 300); ate("rascunho") { conv.rascunhos.size == 1 }; ap.demora = 100_000; ServidorDeConversas.diz(c.id, "Adoro quando você pensa, conta mais disso. "); Thread.sleep(500); ap.mic!!.tocar(1300, false); ate("ela abre a boca") { v.fase == ConversaPorVoz.Fase.FALANDO && ap.falou.isNotEmpty() }
        ap.entende = "a gente podia sair na sexta"; ap.mic!!.tocar(1200, true); ate("juntar") { conv.recebidas.isEmpty() && v.fase == ConversaPorVoz.Fase.OUVINDO && c.texto.startsWith("Pensei") }; ap.demora = 60; ap.mic!!.tocar(4000, false)
        ate("a fala inteira") { conv.recebidas.toList() == listOf("Pensei numa coisa para a viagem a gente podia sair na sexta") }; ate("o começo some da tela") { c.turnos.count { it.dono } == 1 }
    }
    @Test fun `a resposta curta já tinha acabado quando ele volta a falar, e é a mesma fala`() {
        abrir(); dizer("Pensei numa coisa para a viagem", 1500); recebeu(1); ap.demora = 100_000; responde("Conta para mim."); ate("ela abre a boca") { v.fase == ConversaPorVoz.Fase.FALANDO && ap.falou.isNotEmpty() && c.execucao == null }
        ap.entende = "a gente podia sair na sexta"; ap.mic!!.tocar(1200, true); ate("juntar") { conv.recebidas.isEmpty() && v.fase == ConversaPorVoz.Fase.OUVINDO && c.texto.startsWith("Pensei") }; ap.demora = 60; ap.mic!!.tocar(4000, false)
        ate("a fala inteira") { conv.recebidas.toList() == listOf("Pensei numa coisa para a viagem a gente podia sair na sexta") }; ate("só a fala inteira na tela") { c.turnos.filter { it.dono }.map { it.texto } == conv.recebidas.toList() && c.turnos.none { "Conta para mim" in it.texto } }
    }
    @Test fun `a resposta chegou com ele já falando, e nada dela soou, então é a mesma fala`() {
        abrir(); dizer("Pensei numa coisa para a viagem"); recebeu(1); ap.surdo = true; ap.mic!!.tocar(500, true); ServidorDeConversas.diz(c.id, "Adoro quando você pensa, conta mais disso. "); Thread.sleep(500); assertEquals(emptyList(), ap.falou.toList(), "ela espera saber se é ele"); ap.surdo = false; ap.entende = "a gente podia sair na sexta"; ap.mic!!.tocar(1000, true)
        ate("juntar") { conv.recebidas.isEmpty() && c.texto.startsWith("Pensei") }; ap.mic!!.tocar(4000, false); ate("a fala inteira") { conv.recebidas.toList() == listOf("Pensei numa coisa para a viagem a gente podia sair na sexta") }; assertEquals(emptyList(), ap.falou.toList())
    }
    @Test fun `a retomada conta assim que ele volta a falar, mesmo com o texto atrasado`() {
        abrir(); naTela { v.escolher(QuemOuve.NOTEBOOK) }; notebook.entende = "Quero comprar café"; fun som(ms: Int, voz: Boolean) = repeat(ms / 100) { ap.mic!!.tocar(100, voz); Thread.sleep(50) }
        som(1200, true); som(900, false); ate("rascunho") { conv.rascunhos.size == 1 }; notebook.demora = 900; som(800, true); som(2000, false); assertEquals(0, conv.recebidas.size, "dois segundos ainda é pausa de quem já continuou: ${conv.recebidas}"); notebook.entende = "Quero comprar café e açúcar"; notebook.demora = 0; som(3000, false); ate("ir") { conv.recebidas.size == 1 }
    }
    @Test fun `quem ja continuou a frase uma vez ganha mais tempo na pausa seguinte`() {
        abrir(); dizer("Quero comprar café"); confirmada(1); ap.entende = "e também açúcar"; ap.mic!!.tocar(1200, true); ate("ouvir de novo") { v.fase == ConversaPorVoz.Fase.OUVINDO && "açúcar" in c.texto && conv.recebidas.isEmpty() }
        ap.mic!!.tocar(2000, false); Thread.sleep(300); assertEquals(ConversaPorVoz.Fase.OUVINDO, v.fase, "dois segundos ainda é pausa dele"); assertEquals(0, conv.recebidas.size); ap.mic!!.tocar(1000, false); ate("a frase inteira") { conv.recebidas.toList() == listOf("Quero comprar café e também açúcar") }
    }

    /* ---------- ele continua, ou fala por cima ---------- */
    @Test fun `foi enviado e ele continuou a frase, a metade some e vai tudo junto`() {
        abrir(); dizer("Quero comprar café"); confirmada(1); ServidorDeConversas.diz(c.id, "Anotei o ca"); ap.entende = "e também açúcar."; ap.mic!!.tocar(1200, true); ate("ouvir de novo") { v.fase == ConversaPorVoz.Fase.OUVINDO && "açúcar" in c.texto }
        ap.mic!!.tocar(3400, false); ate("a frase inteira") { conv.recebidas.toList() == listOf("Quero comprar café e também açúcar.") }; assertEquals(0, conv.orientacoes.size); assertEquals(emptyList(), ap.falou.toList(), "não fala por cima dele"); ate("a metade some da tela") { c.turnos.filter { it.dono }.map { it.texto } == listOf("Quero comprar café e também açúcar.") }
        responde("Pronto: café e açúcar."); ate("fala só a resposta certa") { ap.falou == listOf("Pronto: café e açúcar.") }
    }
    @Test fun `o desfazer demora mais que a frase dele, e ela vai assim mesmo`() { abrir(); dizer("Quero comprar café"); confirmada(1); conv.lentoParaLargar = 2500; ap.entende = "e também açúcar."; ap.mic!!.tocar(1200, true); ap.mic!!.tocar(3400, false); ate("a frase inteira") { conv.recebidas.toList() == listOf("Quero comprar café e também açúcar.") } }
    @Test fun `ela ja tinha agido, a continuacao vai para a mesma resposta`() {
        abrir(); conv.lentoParaFirmar = 500 /* máquina lenta: ele continua com a confirmação ainda a caminho */; dizer("Quero comprar café"); recebeu(1); conv.agiu = true; ap.entende = "e também açúcar."; ap.mic!!.tocar(1200, true); repeat(34) { ap.mic!!.tocar(100, false); Thread.sleep(40) } /* o microfone não para: som tocado de uma vez acabaria antes da confirmação */; ate("orientar") { conv.orientacoes.size == 1 }; Thread.sleep(300); assertEquals("E também açúcar.", conv.orientacoes[0].replaceFirstChar { it.uppercase() }); assertEquals(1, conv.recebidas.size)
        responde("Pronto: café e açúcar."); ate("fala") { ap.falou == listOf("Pronto: café e açúcar.") }
    }
    private fun elaFala(t: String = "A primeira tarefa é ligar para o banco, e a segunda é estudar regressão. ") { ap.demora = 100_000; ServidorDeConversas.diz(c.id, t); ate("falando") { v.fase == ConversaPorVoz.Fase.FALANDO && ap.falou.isNotEmpty() }; Thread.sleep(200) }
    @Test fun `falar por cima cala na hora, e ela sabe ate onde foi ouvida`() {
        abrir(); dizer("O que eu tenho hoje?"); recebeu(1); elaFala(); Thread.sleep(1200); ap.entende = "Não, eu quero saber de amanhã."; ap.mic!!.tocar(700, true); ate("calar") { v.fase == ConversaPorVoz.Fase.OUVINDO }; ap.mic!!.tocar(500, true); ap.mic!!.tocar(2500, false); recebeu(2)
        assertEquals("Não, eu quero saber de amanhã.", conv.recebidas.last()); assertTrue(conv.paradas > 0, "ela só escrevia: para de gerar"); val ate = ServidorDeConversas.corpos.last().txt("ouviu"); assertTrue(ate.startsWith("A primeira") && ate.length in 10..60, "«$ate»"); ap.demora = 60; responde("Amanhã é livre."); ate("responde") { ap.falou.last() == "Amanhã é livre." }
    }
    @Test fun `tosse, aham e o eco dela nao param a fala`() {
        abrir(); dizer("O que eu tenho hoje?"); recebeu(1); elaFala(); val calou = ap.calou
        for ((nome, t) in listOf("tosse" to "", "aham" to "Aham.", "eco" to "ligar para o banco e a segunda")) { ap.surdo = t.isEmpty(); ap.entende = t; ap.volumes.clear(); ap.mic!!.tocar(500, true); ap.mic!!.tocar(700, false); ate("$nome: abaixa e volta") { ap.volumes.size >= 2 && ap.volumes.first() < 1f && ap.volumes.last() == 1f }; assertEquals(ConversaPorVoz.Fase.FALANDO, v.fase, nome); assertEquals(calou, ap.calou, nome) }
        assertEquals(1, conv.recebidas.size); assertEquals("", c.texto)
    }
    @Test fun `chega cala e nao vira pergunta`() { abrir(); dizer("O que eu tenho hoje?"); recebeu(1); elaFala(); ap.entende = "Chega, Rami."; ap.mic!!.tocar(500, true); ap.mic!!.tocar(3000, false); ate("calar") { v.fase == ConversaPorVoz.Fase.OUVINDO }; Thread.sleep(500); assertEquals(1, conv.recebidas.size); assertEquals("", c.texto); ServidorDeConversas.diz(c.id, "Depois tem aula. "); Thread.sleep(400); assertEquals(1, ap.falou.size, "o resto fica por escrito") }
    @Test fun `chega seguido de um pedido cala e manda o pedido`() { abrir(); dizer("O que eu tenho hoje?"); recebeu(1); elaFala(); ap.entende = "Chega."; ap.mic!!.tocar(400, true); ap.mic!!.tocar(200, false); ate("calar") { v.fase == ConversaPorVoz.Fase.OUVINDO }; ap.entende = "Chega. Me fala de outra coisa agora."; ap.mic!!.tocar(1200, true); ap.mic!!.tocar(2500, false); recebeu(2); assertEquals("Chega. Me fala de outra coisa agora.", conv.recebidas.last()) }
    @Test fun `o reconhecedor muda uma palavra ao reler, e o rascunho continua valendo`() { abrir(); naTela { v.escolher(QuemOuve.NOTEBOOK) }; dizer("Me conta em quatro fases como voa o avião", 300); ate("rascunho") { conv.rascunhos.size == 1 }; notebook.entende = "Me conta em quatro frases como voa o avião"; ap.mic!!.tocar(1500, false); recebeu(1); assertEquals(0, conv.largados.size); assertEquals(1, conv.rascunhos.size) }
    @Test fun `a resposta da confirmação se perdeu, e a fala não vai duas vezes`() { abrir(); ServidorDeConversas.perderFirmar = 1; dizer("Que dia é hoje?"); ate("confirmar") { conv.recebidas.size == 1 }; ate("descobrir que chegou") { cs.saindo.isEmpty() }; Thread.sleep(1500); assertEquals(listOf("Que dia é hoje?"), conv.recebidas.toList()); responde("Sábado."); ate("fala") { "Sábado." in ap.falou } }
    @Test fun `a rede caiu na hora de confirmar, e a fala fica guardada e vai uma vez`() {
        abrir(); dizer("Que dia é hoje?", 300); ate("rascunho") { conv.rascunhos.size == 1 }; ServidorDeConversas.fora = true; ap.mic!!.tocar(1500, false); ate("avisar") { v.fase == ConversaPorVoz.Fase.SEM_REDE }; assertEquals("Que dia é hoje?", c.saindo?.texto, "guardada no aparelho"); assertEquals(0, conv.recebidas.size)
        ServidorDeConversas.fora = false; ate("chegar") { conv.recebidas.size == 1 && cs.saindo.isEmpty() }; Thread.sleep(1500); assertEquals(listOf("Que dia é hoje?"), conv.recebidas.toList()); responde("Sábado."); ate("fala") { "Sábado." in ap.falou }
    }
    @Test fun `com o servidor de antes, que não conhece rascunho, a fala vai no fim, uma vez só`() { ServidorDeConversas.semNome = true; abrir(); dizer("Que dia é hoje?"); recebeu(1); Thread.sleep(800); assertEquals(listOf("Que dia é hoje?"), conv.recebidas.toList()); assertEquals(0, conv.rascunhos.size); assertTrue(naTela { cs.semRascunho }); responde("Sábado."); ate("fala") { ap.falou == listOf("Sábado.") } }
    @Test fun `resposta pronta antes de confirmar, e interrompida, é fala nova e não a continuação da pergunta`() {
        abrir(); dizer("O que eu tenho hoje?", 300); ate("rascunho") { conv.rascunhos.size == 1 }; ap.demora = 100_000; ServidorDeConversas.diz(c.id, "A primeira tarefa é ligar para o banco, e a segunda é estudar regressão. "); Thread.sleep(600); ap.mic!!.tocar(1500, false); recebeu(1); ate("falando") { v.fase == ConversaPorVoz.Fase.FALANDO && ap.falou.isNotEmpty() }; Thread.sleep(1200)
        ap.entende = "Não, eu quero saber de amanhã."; ap.mic!!.tocar(700, true); ate("calar") { v.fase == ConversaPorVoz.Fase.OUVINDO }; ap.mic!!.tocar(500, true); ap.mic!!.tocar(2500, false); recebeu(2); assertEquals(listOf("O que eu tenho hoje?", "Não, eu quero saber de amanhã."), conv.recebidas.toList())
    }
    @Test fun `ele continua depois do fim, com o reconhecedor devagar, e a segunda metade nao se perde`() {
        abrir(); naTela { v.escolher(QuemOuve.NOTEBOOK) }; notebook.entende = "Você acha que eu devia estudar?"; fun som(ms: Int, voz: Boolean) = repeat(ms / 100) { ap.mic!!.tocar(100, voz); Thread.sleep(100) }
        notebook.demora = 500; som(1200, true); som(500, false); notebook.demora = 1400; som(400, false); notebook.entende = "De manhã ou de noite?"; som(1000, true); som(2700, false) // a leitura final da primeira metade só volta com ele já falando a segunda
        ate("a frase inteira") { conv.recebidas.lastOrNull().orEmpty().endsWith("noite?") }; Thread.sleep(500); assertEquals(1, conv.recebidas.size, "${conv.recebidas}"); assertTrue(conv.recebidas[0].startsWith("Você acha que eu devia estudar"), conv.recebidas[0])
    }
    /** A leitura do fim leva 0,45 s no notebook: pedida 0,1 s antes, o texto chega 0,1 s antes. Falso fim custa só uma leitura a mais. */
    @Test fun `no notebook, o fim da frase vai ser lido logo no começo do silêncio, e uma vez só`() {
        abrir(); naTela { v.escolher(QuemOuve.NOTEBOOK) }; notebook.entende = "Que dia é hoje?"; ap.mic!!.tocar(700, true); Thread.sleep(150); assertEquals(0, notebook.pedidos, "menos de 1 s: ainda espera mais som"); ap.mic!!.tocar(200, false); ate("ler no começo do silêncio") { notebook.pedidos == 1 }; assertTrue(notebook.som in 700..1000, "a fala inteira: ${notebook.som}")
        ap.mic!!.tocar(200, false); ate("rascunho") { conv.rascunhos.size == 1 }; assertEquals(1, notebook.pedidos, "o silêncio que veio depois não pede outra leitura")
    }
    @Test fun `por cima, no notebook, a ordem curta que o ditado nao entende tambem para`() { abrir(); naTela { v.escolher(QuemOuve.NOTEBOOK) }; dizer("O que eu tenho hoje?"); recebeu(1); elaFala(); notebook.entende = "Oh."; notebook.ordem = "para"; ap.mic!!.tocar(500, true); ap.mic!!.tocar(600, false); ate("calar") { v.fase == ConversaPorVoz.Fase.OUVINDO }; assertTrue(notebook.comCima > 0) }
    @Test fun `ele ja falava quando ela acabou, e nada se perde`() { abrir(); dizer("O que eu tenho hoje?"); recebeu(1); ap.demora = 700; responde("Nada marcado para hoje."); ate("falando") { v.fase == ConversaPorVoz.Fase.FALANDO }; Thread.sleep(450); ap.entende = ""; ap.mic!!.tocar(300, true); ate("acabar") { v.fase == ConversaPorVoz.Fase.OUVINDO }; ap.entende = "E amanhã, tem prova?"; ap.mic!!.tocar(900, true); ap.mic!!.tocar(2500, false); recebeu(2); assertEquals("E amanhã, tem prova?", conv.recebidas.last()) }
    @Test fun `continuou antes de a primeira parte ir, vai tudo numa mensagem`() {
        abrir(); ap.lento = 1500; dizer("Quero comprar café"); ate("esperando o texto") { v.fase == ConversaPorVoz.Fase.PENSANDO }; ap.entende = "e também açúcar."; ap.lento = 30; repeat(12) { ap.mic!!.tocar(100, true); Thread.sleep(50) }; repeat(30) { ap.mic!!.tocar(100, false); Thread.sleep(30) }
        ate("a frase inteira") { conv.recebidas.toList() == listOf("Quero comprar café e também açúcar.") }
    }
    @Test fun `tosse enquanto ela pensa nao atrapalha a resposta`() { abrir(); dizer("Que dia é hoje?"); recebeu(1); ap.surdo = true; ap.mic!!.tocar(700, true); ap.mic!!.tocar(4000, false); ate("volta a esperar a resposta") { v.fase == ConversaPorVoz.Fase.PENSANDO }; ap.surdo = false; responde("Sábado."); ate("fala") { ap.falou == listOf("Sábado.") }; assertEquals(1, conv.recebidas.size) }
    @Test fun `enquanto ela pensa o microfone segue aberto`() { abrir(); dizer("Pesquisa um voo."); recebeu(1); ap.mic!!.tocar(9000, false); Thread.sleep(200); assertNotNull(ap.mic); assertEquals(ConversaPorVoz.Fase.PENSANDO, v.fase) }
    @Test fun `mandar logo e cancelar`() {
        abrir(); dizer("Isso não era para", 300); ate("aparecer") { c.texto.isNotEmpty() }; naTela { v.cancelar() }; assertEquals("", c.texto); Thread.sleep(300); assertEquals(0, conv.recebidas.size)
        dizer("Cria uma tarefa para", 200); ate("aparecer") { c.texto == "Cria uma tarefa para" }; naTela { v.mandarJa() }; recebeu(1); assertEquals("Cria uma tarefa para", conv.recebidas.single())
    }
    @Test fun `apagar no meio da frase esquece a frase inteira`() {
        abrir(); ap.entende = "Isso não é para"; ap.mic!!.tocar(1500, true); ate("aparecer") { c.texto.isNotEmpty() }; naTela { v.cancelar() }; ap.entende = "mandar de jeito nenhum"; ap.mic!!.tocar(2000, true); ap.mic!!.tocar(6000, false); Thread.sleep(400)
        assertEquals("", c.texto); assertEquals(0, conv.recebidas.size); dizer("Esta sim."); recebeu(1); assertEquals("Esta sim.", conv.recebidas.single())
    }
    @Test fun `um toque cala e volta a ouvir, e a resposta segue por escrito`() {
        ap.demora = 100_000; abrir(); dizer("Conta uma história."); recebeu(1); ServidorDeConversas.diz(c.id, "Era uma vez um gato. El"); ate("falando") { v.fase == ConversaPorVoz.Fase.FALANDO }; naTela { v.calar() }; assertTrue(ap.calou > 0); ate("ouvir de novo") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null }
        responde("e morava na lua. ", "Fim."); ate("a resposta inteira na conversa") { c.execucao == null && c.turnos.any { "morava na lua" in it.texto } || c.viva?.texto?.contains("Fim.") == true }; Thread.sleep(300); assertEquals(listOf("Era uma vez um gato."), ap.falou, "calada, não volta a falar"); assertEquals(ConversaPorVoz.Fase.OUVINDO, v.fase)
        ap.demora = 60; dizer("Outra coisa: que dia é hoje?"); recebeu(2); responde("Sábado."); ate("fala da próxima vez") { ap.falou.last() == "Sábado." }
    }
    @Test fun `rede cai antes de mandar, nada se perde nem repete`() {
        abrir(); ServidorDeConversas.fora = true; dizer("Anota isso aí: comprar pão."); ate("avisar") { v.fase == ConversaPorVoz.Fase.SEM_REDE }; assertEquals("Anota isso aí: comprar pão.", c.saindo?.texto, "guardado no aparelho"); Thread.sleep(500); ServidorDeConversas.fora = false
        recebeu(1); Thread.sleep(3500); assertEquals(listOf("Anota isso aí: comprar pão."), conv.recebidas.toList(), "uma vez só"); responde("Anotado."); ate("segue a conversa") { ap.falou == listOf("Anotado.") && v.fase == ConversaPorVoz.Fase.OUVINDO }
    }
    @Test fun `o envio chegou mas a resposta se perdeu, nao manda de novo`() {
        abrir(); ServidorDeConversas.perderResposta = 1; dizer("Manda um oi."); ate("uma mensagem só") { conv.recebidas.size == 1 }; Thread.sleep(4000); assertEquals(1, conv.recebidas.size); responde("Oi."); ate("a resposta é falada") { ap.falou.last() == "Oi." }
    }
    @Test fun `o reconhecedor do celular falha no meio e o notebook ouve o mesmo som`() {
        abrir(); assertEquals(QuemOuve.CELULAR, v.usando); ap.falharOuvido = true; dizer("Liga para o dentista."); recebeu(1); assertEquals("Liga para o dentista.", conv.recebidas.single()); assertTrue(notebook.som in 1000..4500, "o som foi inteiro: ${notebook.som} ms"); assertEquals(QuemOuve.CELULAR, v.usando, "uma falha só não tira o celular")
        responde("Certo."); ate("ouvir") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null }; dizer("Marca para terça."); recebeu(2); assertEquals("Marca para terça.", conv.recebidas.last()); assertEquals(QuemOuve.NOTEBOOK, v.usando); assertTrue(v.celularFalhou.isNotEmpty())
    }
    @Test fun `o celular nao entendeu nada e o notebook confere antes de desistir`() {
        abrir(); ap.surdo = true; repeat(2) { dizer("Que horas são?"); recebeu(it + 1); responde("Dez."); ate("ouvir") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null } }; assertEquals(QuemOuve.NOTEBOOK, v.usando, "duas vezes seguidas: fica o notebook")
    }
    @Test fun `barulho sem palavra nao vira mensagem`() { abrir(); ap.surdo = true; dizer(""); Thread.sleep(800); ate("continua ouvindo") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null }; assertEquals(0, conv.recebidas.size) }
    @Test fun `no notebook, silencio e a fala dela nao mandam som`() {
        abrir(); naTela { v.escolher(QuemOuve.NOTEBOOK) }; ap.mic!!.tocar(8000, false); Thread.sleep(300); assertEquals(0, notebook.pedidos, "silêncio")
        dizer("Tudo certo por aí?", 6000); recebeu(1); val s = notebook.som; val p = notebook.pedidos; assertTrue(s in 1500..2300, "1,2 s de fala e as beiradas, não os 6 s calado: $s ms"); assertTrue(p in 1..7, "$p pedidos"); responde("Tudo."); ate("falou") { ap.falou.isNotEmpty() }; Thread.sleep(300); assertEquals(p, notebook.pedidos)
    }
    @Test fun `ligacao no meio da fala guarda o que ele disse e continua depois`() {
        abrir(); dizer("Eu queria te contar que", 300); ate("aparecer") { c.texto.isNotEmpty() }; naTela { ap.perdeu("Pausei: uma ligação.") }; assertEquals(ConversaPorVoz.Fase.PAUSADA, v.fase); assertNull(ap.mic); assertFalse(ap.dentro); assertEquals("Eu queria te contar que", c.texto); assertEquals("Eu queria te contar que", cs.mv.prefs.getString("rascunho.conversa.${c.id}", ""), "guardado no disco")
        naTela { v.continuar() }; dizer("passei na prova."); recebeu(1); assertEquals("Eu queria te contar que passei na prova.", conv.recebidas.single())
    }
    @Test fun `pausar enquanto ela fala continua da mesma frase`() { ap.demora = 100_000; abrir(); dizer("Fala aí."); recebeu(1); responde("Primeira frase bem comprida, para não juntar com a outra. ", "Segunda frase, também comprida, dita depois da primeira."); ate("falando") { ap.falou.size == 2 }; naTela { cs.porVoz!!.pausar("x") }; ap.demora = 60; ap.falou.clear(); naTela { v.continuar() }; ate("recomeça") { ap.falou.size == 2 && v.fase == ConversaPorVoz.Fase.OUVINDO }; assertTrue(ap.falou[0].startsWith("Primeira")) }
    @Test fun `sair devolve o rascunho de antes e o que ele disse`() { naTela { c.escrever("Rascunho antigo") }; abrir(); assertEquals("", c.texto); dizer("Uma coisa nova", 200); ate("aparecer") { c.texto == "Uma coisa nova" }; naTela { v.sair() }; ate("os dois") { c.texto == "Rascunho antigo\n\nUma coisa nova" }; assertNull(cs.porVoz); assertNull(ap.mic); assertFalse(ap.dentro); assertEquals(0, conv.recebidas.size) }
    @Test fun `ele fala com ela ainda respondendo e vai como hoje, na mesma sessao`() {
        abrir(); dizer("Procura um voo."); recebeu(1); ate("pensando") { v.fase == ConversaPorVoz.Fase.PENSANDO }; naTela { v.calar() }; dizer("Para sexta-feira."); ate("vira orientação") { conv.orientacoes.toList() == listOf("Para sexta-feira.") }; assertEquals(1, conv.recebidas.size); responde("Achei um na sexta."); ate("fala") { ap.falou == listOf("Achei um na sexta.") }
    }
    @Test fun `noticia de um agente entra quando ele esta calado`() {
        abrir(); val id = c.id; ServidorDeConversas.noticia(id); naTela { }; runBlocking { withContext(Dispatchers.Main) { cs.conferir(c) } }; ServidorDeConversas.diz(id, "O agente terminou o relatório."); ServidorDeConversas.termina(id, "O agente terminou o relatório."); ate("contar") { ap.falou == listOf("O agente terminou o relatório.") }; ate("ouvir") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null };
    }
    @Test fun `pedido de aprovacao e dito uma vez e fica na tela`() { abrir(); dizer("Apaga os rascunhos."); recebeu(1); repeat(3) { ServidorDeConversas.pede(c.id, "ok1", "rm -rf ~/rascunhos") ; Thread.sleep(100) }; ate("avisar") { ap.falou.size == 1 && "OK" in ap.falou[0] }; assertTrue(c.execucao!!.esperando); Thread.sleep(300); assertEquals(1, ap.falou.size); responde("Apaguei."); ate("resultado") { ap.falou.last() == "Apaguei." } }
    @Test fun `resposta que falha avisa e deixa repetir`() { abrir(); dizer("Faz uma conta."); recebeu(1); ServidorDeConversas.falha(c.id, "Limite do plano."); ate("erro") { v.fase == ConversaPorVoz.Fase.ERRO }; assertTrue(v.falhouResposta); assertEquals("Limite do plano.", v.motivo); assertEquals(listOf("A resposta falhou."), ap.falou.toList()); naTela { v.repetir() }; recebeu(2); assertEquals("Faz uma conta.", conv.recebidas.last()); responde("Quatro."); ate("segue") { ap.falou.last() == "Quatro." && v.fase == ConversaPorVoz.Fase.OUVINDO } }
    @Test fun `conversa nova ganha endereco e a voz vai junto`() {
        naTela { cs.aVista -= c }; val nova = naTela { cs.aberta("") }; c = nova; naTela { cs.aVista += nova }; abrir(); var foi = ""; naTela { v.aoCriar = { foi = it } }; dizer("Primeira fala da conversa."); ate("nascer") { foi.isNotEmpty() && v.c.id == foi }; c = v.c; conv = ServidorDeConversas.convs.getValue(foi); naTela { cs.sairDaTela(nova); cs.aVista += c }; recebeu(1); assertNotEquals(ConversaPorVoz.Fase.PAUSADA, v.fase); responde("Oi."); ate("fala") { ap.falou == listOf("Oi.") }
    }
    @Test fun `sair da conversa pausa`() { abrir(); naTela { cs.sairDaTela(c) }; assertEquals(ConversaPorVoz.Fase.PAUSADA, v.fase); assertNull(ap.mic) }
    @Test fun `resposta demorada tem um aviso curto, sem inventar`() { abrir(); dizer("Pesquisa isso."); recebeu(1); ate("sinal", 8) { ap.falou == listOf("Deixa eu ver.") }; ate("volta a esperar") { v.fase == ConversaPorVoz.Fase.PENSANDO }; responde("Pronto, achei."); ate("resultado") { ap.falou.last() == "Pronto, achei." } }
    @Test fun `voz do aparelho que trava e ligada de novo e a frase nao se perde`() {
        abrir(); ap.muda = 1; dizer("Que dia é hoje?"); recebeu(1); responde("Hoje é sábado."); ate("falar na segunda tentativa", 20) { ap.falou == listOf("Hoje é sábado.") }; ate("ouvir") { v.fase == ConversaPorVoz.Fase.OUVINDO }
        ap.muda = 2; dizer("E amanhã?"); recebeu(2); responde("Domingo."); ate("avisar", 40) { v.fase == ConversaPorVoz.Fase.ERRO }; assertTrue("escrita na conversa" in v.motivo)
    }
    @Test fun `microfone que nao abre diz o motivo`() { ap.semMicrofone = "O microfone está ocupado."; naTela { cs.conversarPorVoz(c) }; ate("erro") { v.fase == ConversaPorVoz.Fase.ERRO }; assertEquals("O microfone está ocupado.", v.motivo); ap.semMicrofone = null; naTela { v.continuar() }; ate("tentar de novo funciona") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null } }

    /* ---------- boca rápida e resposta adiantada: os quatro defeitos vistos no teste de voz de 01/01/2027; as falas são inventadas ---------- */
    private fun boca() = naTela { cs.mudarBocaRapida(true) }
    private val falaDoTeste = "Legal, tá vendo? Já delegou para alguém?"
    @Test fun `de fabrica as duas chaves estao desligadas, e nada novo vai ao servidor`() {
        assertFalse(cs.mv.prefs.edit().remove("voz.boca").remove("voz.adiantada").commit().let { cs.bocaRapida || cs.adiantada }); abrir(); dizer("Que dia é hoje?"); recebeu(1); responde("Sábado."); ate("fala") { ap.falou == listOf("Sábado.") }
        val o = ServidorDeConversas.corpos.last(); assertFalse(o.containsKey("boca") || o.containsKey("perdeu"), "$o"); naTela { cs.mudarBocaRapida(true); cs.mudarAdiantada(true) }; assertTrue(cs.mv.prefs.getBoolean("voz.boca", false) && cs.mv.prefs.getBoolean("voz.adiantada", false), "guardadas no aparelho")
    }
    @Test fun `a chave vale na fala seguinte, sem fechar a conversa`() { abrir(); dizer("Oi Rami."); recebeu(1); assertFalse(ServidorDeConversas.corpos.last().sim("boca")); responde("Oi."); ate("a vez dele") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.falou.isNotEmpty() }; boca(); dizer("Boa tarde."); recebeu(2); assertTrue(ServidorDeConversas.corpos.last().sim("boca")) }
    @Test fun `o vou olhar e dito logo, uma vez, e a resposta vem depois`() { boca(); abrir(); dizer("Faz um resumo do projeto."); recebeu(1); ServidorDeConversas.olhar(c.id, "Deixa eu ver isso."); ate("avisar") { ap.falou == listOf("Deixa eu ver isso.") }; ate("volta a esperar") { v.fase == ConversaPorVoz.Fase.PENSANDO }; responde("Falta a parte dois."); ate("resposta") { ap.falou == listOf("Deixa eu ver isso.", "Falta a parte dois.") } }
    @Test fun `o vou olhar atrasado nao e dito, a resposta ja vem`() { boca(); abrir(); dizer("Faz um resumo do projeto."); recebeu(1); Thread.sleep(1400); ServidorDeConversas.olhar(c.id, "Vou matutar nessa."); Thread.sleep(500); assertFalse("Vou matutar nessa." in ap.falou, "${ap.falou}"); responde("Falta a parte dois."); ate("resposta") { ap.falou.last() == "Falta a parte dois." } }
    @Test fun `o vou olhar espera enquanto ele faz som`() { boca(); abrir(); dizer("Faz um resumo do projeto."); recebeu(1); ate("pensando") { v.fase == ConversaPorVoz.Fase.PENSANDO }; ap.entende = ""; ap.mic!!.tocar(150, true); ServidorDeConversas.olhar(c.id, "Deixa eu ver isso."); Thread.sleep(350); assertEquals(emptyList(), ap.falou.toList(), "falou por cima dele") }
    @Test fun `o vou olhar que vem no rascunho so e dito depois de ele terminar`() { boca(); abrir(); dizer("Faz um resumo do projeto", 300); ate("rascunho") { conv.rascunhos.size == 1 }; ServidorDeConversas.olhar(c.id, "Deixa eu ver isso."); Thread.sleep(400); assertEquals(emptyList(), ap.falou.toList()); ap.mic!!.tocar(3000, false); recebeu(1); ate("avisar") { ap.falou == listOf("Deixa eu ver isso.") } }
    @Test fun `defeito 1, perguntar se ja esta fazendo nao para nem repete o pedido`() {
        boca(); conv.acena = { "vendo" in it }; abrir(); dizer("Me conta o que falta na reforma."); recebeu(1); ate("pensando") { v.fase == ConversaPorVoz.Fase.PENSANDO }; dizer(falaDoTeste); ate("dizer que ainda olha") { ap.falou == listOf("Ainda estou olhando.") }
        assertEquals(listOf("Me conta o que falta na reforma."), conv.recebidas.toList()); assertEquals(0, conv.largados.size + conv.paradas + conv.orientacoes.size, "o trabalho não foi tocado"); assertEquals(listOf(falaDoTeste), conv.acenos.toList()); assertTrue(c.turnos.any { it.quem == "sonnet" })
        responde("São três pendências."); ate("a resposta ao pedido") { ap.falou.last() == "São três pendências." }
    }
    @Test fun `continuar a frase com a boca ligada ainda junta tudo`() { boca(); abrir(); dizer("Quero comprar café"); confirmada(1); ap.entende = "e também açúcar."; ap.mic!!.tocar(1200, true); ap.mic!!.tocar(3400, false); ate("a frase inteira") { conv.recebidas.toList() == listOf("Quero comprar café e também açúcar.") }; assertEquals(0, conv.acenos.size) }
    @Test fun `continuou com a confirmacao ainda a caminho, e nada se perde`() {
        boca(); abrir(); conv.lentoParaFirmar = 1500; dizer("Quero comprar café"); recebeu(1); ap.entende = "e também açúcar."; repeat(8) { ap.mic!!.tocar(100, true); Thread.sleep(60) }; repeat(60) { ap.mic!!.tocar(100, false); Thread.sleep(50) } /* em tempo quase real, como o microfone */
        ate("a frase inteira") { conv.recebidas.toList() == listOf("Quero comprar café e também açúcar.") }
    }
    @Test fun `parecia aceno ate a ultima palavra, e era continuacao`() { boca(); abrir(); dizer("Quero comprar café"); confirmada(1); ap.entende = "ah entendi e também açúcar."; ap.mic!!.tocar(1200, true); ap.mic!!.tocar(3400, false); ate("a frase inteira") { conv.recebidas.size == 1 && conv.recebidas[0].startsWith("Quero comprar café") && conv.recebidas[0].endsWith("açúcar.") } }
    @Test fun `parecia aceno, e o servidor diz que nao e`() { boca(); abrir(); dizer("Procura um voo."); confirmada(1); ap.entende = "para amanhã"; ap.mic!!.tocar(1200, true); ap.mic!!.tocar(3400, false); ate("juntar") { conv.recebidas.toList() == listOf("Procura um voo. Para amanhã") || conv.recebidas.toList() == listOf("Procura um voo. para amanhã") }; assertEquals(1, conv.perguntas.size) }
    @Test fun `defeito 2, com a adiantada a fala comprida tem teto de tres envios`() {
        naTela { cs.mudarAdiantada(true) }; abrir(); for ((t, p) in monologo) pedaco(t, p); ap.mic!!.tocar(5000, false); ate("a fala inteira") { conv.recebidas.size == 1 && "explosão" in conv.recebidas[0] }; Thread.sleep(300)
        assertEquals(monologo.flatMap { palavrasDaFala(it.first) }, palavrasDaFala(conv.recebidas.single())); assertTrue(conv.largados.size in 1..3, "foram ${conv.largados.size}: ${conv.largados}"); assertEquals(0, conv.orientacoes.size); assertEquals(emptyList(), ap.falou.toList())
    }
    @Test fun `adiantada, a frase sem ponto segue na pausa, e a que acaba em e espera`() {
        naTela { cs.mudarAdiantada(true) }; abrir(); dizer("Você acha que ficou assim também", 300); ate("adiantar") { conv.rascunhos.size == 1 }; assertEquals(0, conv.recebidas.size, "${ap.passos} ${conv.rascunhos}"); ap.mic!!.tocar(4000, false); recebeu(1); responde("Acho."); ate("fala") { ap.falou == listOf("Acho.") }; ate("a vez dele") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null }; dizer("Eu queria comprar café e", 1500); Thread.sleep(300); assertEquals(1, conv.rascunhos.size)
    }
    @Test fun `adiantada com o reconhecedor devagar nao confirma texto pela metade`() {
        naTela { cs.mudarAdiantada(true) }; abrir(); naTela { v.escolher(QuemOuve.NOTEBOOK) }; notebook.entende = "Me lembra de comprar"; fun som(ms: Int, voz: Boolean) = repeat(ms / 100) { ap.mic!!.tocar(100, voz); Thread.sleep(60) }
        som(600, true); ate("ler o começo") { c.texto.isNotEmpty() }; notebook.demora = 1500; notebook.entende = "Me lembra de comprar pão"; som(600, true); som(3600, false); ate("a fala inteira") { conv.recebidas.size == 1 }; Thread.sleep(1700); assertEquals(listOf("Me lembra de comprar pão"), conv.recebidas.toList())
    }
    @Test fun `defeito 3, comentario com ela falando nao perde a resposta`() {
        boca(); conv.acena = { "saquei" in it.lowercase() }; abrir(); dizer("Me conta o que falta na reforma."); recebeu(1); elaFala("São três pendências no jogo, e a primeira é o mapa. A segunda é o som. A terceira"); ServidorDeConversas.diz(c.id, " é o texto. "); Thread.sleep(1200); ap.entende = "Não, tranquilo, saquei"; ap.mic!!.tocar(900, true); ate("calar") { v.fase == ConversaPorVoz.Fase.OUVINDO }; ap.demora = 60; ap.mic!!.tocar(3400, false)
        val inteira = "São três pendências no jogo, e a primeira é o mapa. A segunda é o som. A terceira é o texto."; Thread.sleep(600); ServidorDeConversas.termina(c.id, inteira); ate("o resto") { ap.falou.last().endsWith("A terceira é o texto.") }; assertTrue(ap.falou.any { "segunda é o som" in it }, "${ap.falou}"); assertEquals(0, conv.paradas + conv.largados.size, "a resposta não foi parada"); assertEquals(1, conv.recebidas.size)
    }
    @Test fun `defeito 3, outra pergunta por cima leva o que ele nao ouviu`() {
        boca(); abrir(); dizer("Me conta o que falta na reforma."); recebeu(1); elaFala("São três pendências no jogo, e a primeira é o mapa. A segunda é o som. A terceira"); ServidorDeConversas.diz(c.id, " é o texto. "); Thread.sleep(1200); ap.entende = "Mas por que demorou mais que o Claude?"; ap.mic!!.tocar(900, true); ate("calar") { v.fase == ConversaPorVoz.Fase.OUVINDO }; ap.mic!!.tocar(3400, false); recebeu(2)
        assertTrue("A segunda é o som." in ServidorDeConversas.corpos.last().txt("perdeu"), "${ServidorDeConversas.corpos.last()}")
    }
    @Test fun `mandar parar nao e perder, e com as chaves desligadas nada muda`() {
        boca(); abrir(); dizer("O que eu tenho hoje?"); recebeu(1); elaFala(); ap.entende = "Chega, Rami."; ap.mic!!.tocar(500, true); ap.mic!!.tocar(3000, false); ate("calar") { v.fase == ConversaPorVoz.Fase.OUVINDO }; ap.demora = 60; dizer("Que dia é hoje?"); ate("a outra") { conv.recebidas.size == 2 }; assertEquals("", ServidorDeConversas.corpos.last().txt("perdeu"))
    }
    @Test fun `o servidor de antes nao conhece a boca, e a conversa segue como sempre`() { boca(); ServidorDeConversas.semNome = true; abrir(); dizer("Que dia é hoje?"); recebeu(1); ap.entende = "ah entendi"; ap.mic!!.tocar(900, true); ap.mic!!.tocar(3400, false); Thread.sleep(500); ate("não trava") { conv.recebidas.isNotEmpty() && v.fase != ConversaPorVoz.Fase.ERRO } }

    /* ---------- pelo caminho de casa (Http.kt), que pode cair a qualquer momento ---------- */
    /** O programa fala com o servidor pela ponte; derrubada, ela fecha as ligações abertas e recusa as novas, como quando o servidor reinicia. */
    private fun pelaCasa(f: (PertoTest.Ponte) -> Unit) { val p = PertoTest.Ponte(ServidorDeConversas.servidor.address.port); Casa.endereco = p.base; try { f(p); assertTrue(p.chegaram.get() > 0, "foi pelo caminho de casa"); assertNull(Casa.endereco, "e largou o que caiu") } finally { Casa.endereco = null; p.fecha() } }
    private fun PertoTest.Ponte.derruba() { modo = PertoTest.Modo.FECHA }
    @Test fun `o caminho de casa cai antes do rascunho, e a fala vai uma vez`() = pelaCasa { p -> abrir(); p.derruba(); dizer("Que dia é hoje?"); recebeu(1); Thread.sleep(1500); assertEquals(listOf("Que dia é hoje?"), conv.recebidas.toList()); assertTrue(p.chegaram.get() > 0 && Casa.endereco == null); responde("Sábado."); ate("fala") { ap.falou == listOf("Sábado.") } }
    @Test fun `o caminho de casa cai entre o rascunho e a confirmação, e a fala vai uma vez`() = pelaCasa { p -> abrir(); dizer("Que dia é hoje?", 300); ate("rascunho") { conv.rascunhos.size == 1 }; p.derruba(); ap.mic!!.tocar(1500, false); ate("chegar") { conv.recebidas.size == 1 && cs.saindo.isEmpty() }; Thread.sleep(1500); assertEquals(listOf("Que dia é hoje?"), conv.recebidas.toList()); responde("Sábado."); ate("fala") { ap.falou == listOf("Sábado.") } }
    @Test fun `a tela confere a conversa com o rascunho no ar, o caminho cai, e ela responde uma vez`() = pelaCasa { p -> abrir(); dizer("Que dia é hoje?", 300); ate("rascunho") { conv.rascunhos.size == 1 }; naTela { }; runBlocking { withContext(Dispatchers.Main) { cs.conferir(c) } }; assertNull(c.execucao, "ainda não é pergunta feita"); p.derruba(); ap.mic!!.tocar(1500, false); ate("chegar") { conv.recebidas.size == 1 && cs.saindo.isEmpty() }; Thread.sleep(1500); responde("Sábado."); ate("fala") { ap.falou.isNotEmpty() }; Thread.sleep(1500); assertEquals(listOf("Sábado."), ap.falou.toList()) }
    @Test fun `o caminho de casa cai no meio da resposta, e ela segue sem repetir nem perder frase`() = pelaCasa { p -> abrir(); dizer("Me conta o meu dia."); recebeu(1); ServidorDeConversas.diz(c.id, "Hoje tem dentista. "); ate("a primeira frase") { ap.falou == listOf("Hoje tem dentista.") }; p.derruba(); ServidorDeConversas.diz(c.id, "Depois, aula."); ServidorDeConversas.termina(c.id, "Hoje tem dentista. Depois, aula."); ate("o resto") { ap.falou == listOf("Hoje tem dentista.", "Depois, aula.") }; ate("a vez dele") { v.fase == ConversaPorVoz.Fase.OUVINDO } }
    @Test fun `o caminho de casa cai enquanto o notebook ouve, e nenhum som se perde`() = pelaCasa { p -> abrir(); naTela { v.escolher(QuemOuve.NOTEBOOK) }; dizer("Que dia é hoje?", 0); ate("ouvir um pedaço") { notebook.pedidos > 0 }; p.derruba(); ap.mic!!.tocar(3400, false); recebeu(1); assertEquals(listOf("Que dia é hoje?"), conv.recebidas.toList()) }
    @Test fun `o caminho de casa cai antes de uma frase, e a voz dela não muda`() = pelaCasa { p -> val x = comVozDela(); abrir(); ate("acordar") { dela.acordadas == 1 }; dizer("Conta tudo."); recebeu(1); ServidorDeConversas.diz(c.id, longa1); ate("a primeira") { x.dito() == longa1.replace(" ", "") }; p.derruba(); ServidorDeConversas.diz(c.id, longa2); ServidorDeConversas.termina(c.id, longa1 + longa2); ate("a segunda") { x.dito() == (longa1 + longa2).replace(" ", "") || ap.falou.isNotEmpty() }; assertEquals(emptyList(), ap.falou.toList(), "a voz do aparelho fica quieta") }
    /* ---------- a voz da Rami, que o notebook gera ---------- */
    private fun comVozDela(): Caixa = Caixa().also { ap.caixa = it }
    private val longa1 = "Primeira frase bem comprida, para não juntar com a outra que vem. "; private val longa2 = "Segunda frase, também comprida, dita depois que a primeira acaba. "; private val longa3 = "Terceira frase, comprida como as outras duas, e ainda não é a última. "; private val longa4 = "Quarta frase, comprida como as outras três, e agora sim acabou."
    @Test fun `a voz dela sai do notebook, na ordem`() {
        val x = comVozDela(); abrir(); ate("acordar o modelo") { dela.acordadas == 1 }; dizer("Conta tudo."); recebeu(1); responde(longa1, longa2, longa3); ate("falar tudo", 20) { x.dito() == (longa1 + longa2 + longa3).replace(" ", "") }; ate("a vez dele") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null }
        assertEquals(emptyList(), ap.falou.toList(), "a voz do aparelho fica quieta"); assertTrue(x.esvaziou > 0 && !x.aberta, "esperou o som sair e soltou a caixa"); dizer("Obrigado."); recebeu(2); responde("De nada."); ate("a segunda resposta") { x.dito().endsWith("Denada.") }
    }
    @Test fun `a proxima frase e pedida enquanto a de agora toca, e so ela`() {
        val x = comVozDela(); x.presa = true; abrir(); dizer("Conta tudo."); recebeu(1); responde(longa1, longa2, longa3, longa4); ate("tocar a primeira") { x.dito().isNotEmpty() }; ate("pedir a segunda") { dela.textos.size == 2 }; Thread.sleep(400); assertEquals(2, dela.textos.size, "a terceira espera"); x.presa = false; ate("o resto") { dela.textos.size == 4 && v.fase == ConversaPorVoz.Fase.OUVINDO }
    }
    @Test fun `notebook sem a voz, fala a do aparelho sem esperar`() {
        val x = comVozDela(); dela.fora = true; abrir(); ate("saber que está fora") { dela.acordadas == 1 }; Thread.sleep(200); dizer("Que dia é hoje?"); recebeu(1); val t = System.nanoTime(); responde("Sábado."); ate("falar") { ap.falou == listOf("Sábado.") }; assertTrue((System.nanoTime() - t) / 1e9 < 1.5, "sem espera"); assertEquals("", x.dito()); assertEquals(0, dela.textos.size)
    }
    @Test fun `notebook demora, a voz do aparelho assume em poucos segundos e a conversa segue`() {
        val x = comVozDela(); abrir(); ate("acordar") { dela.acordadas == 1 }; dela.demora = 20_000; dizer("Que dia é hoje?"); recebeu(1); val t = System.nanoTime(); responde(longa1, longa2); ate("a do aparelho") { ap.falou.size == 2 }; assertTrue((System.nanoTime() - t) / 1e9 < 5, "passou de 5 s"); assertEquals(listOf(longa1.trim(), longa2.trim()), ap.falou.toList()); assertEquals("", x.dito())
        ate("a vez dele") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null }; dizer("E amanhã?"); recebeu(2); responde("Domingo."); ate("segue") { ap.falou.last() == "Domingo." }
    }
    @Test fun `som cortado no meio, a frase recomeca na voz do aparelho e nada se perde`() {
        val x = comVozDela(); abrir(); ate("acordar") { dela.acordadas == 1 }; dela.cortar = 2; dizer("Conta tudo."); recebeu(1); responde(longa1, longa2, longa3); ate("o resto no aparelho") { ap.falou.size == 2 }; assertEquals(listOf(longa2.trim(), longa3.trim()), ap.falou.toList()); assertTrue(x.dito().startsWith(longa1.replace(" ", ""))); ate("a vez dele") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null }
        VozDaRami.DE_NOVO = 0; try { dela.cortar = 0; dizer("E aí?"); recebeu(2); responde("Pronto."); ate("falar") { ap.falou.last() == "Pronto." }; ate("ver que voltou") { dela.acordadas == 2 }; ate("ouvir") { v.fase == ConversaPorVoz.Fase.OUVINDO && ap.mic != null }; dizer("De novo."); recebeu(3); responde("Voltei."); ate("a voz dela de novo") { x.dito().endsWith("Voltei.") } } finally { VozDaRami.DE_NOVO = 15_000 }
    }
    @Test fun `um toque cala a voz dela na hora e nada mais e pedido`() {
        val x = comVozDela(); x.presa = true; abrir(); dizer("Conta tudo."); recebeu(1); responde(longa1, longa2, longa3); ate("tocando") { x.dito().isNotEmpty() && dela.textos.size == 2 }; naTela { v.calar() }; assertFalse(x.aberta, "calou na hora"); x.presa = false; Thread.sleep(500); assertEquals(2, dela.textos.size); assertFalse(longa2.replace(" ", "") in x.dito()); assertEquals(0, ap.falou.size)
        ate("ouvir") { ap.mic != null }; dizer("Outra."); recebeu(2); responde("Certo."); ate("fala da próxima vez") { x.dito().endsWith("Certo.") }; ate("ouvir de novo") { v.fase == ConversaPorVoz.Fase.OUVINDO }
    }
    @Test fun `quem escolheu a voz do aparelho nao manda nada ao notebook`() { val x = comVozDela(); naTela { cs.mudarQuemFala(QuemFala.APARELHO) }; abrir(); dizer("Que dia é hoje?"); recebeu(1); responde("Sábado."); ate("falar") { ap.falou == listOf("Sábado.") }; assertEquals("", x.dito()); assertEquals(0, dela.textos.size + dela.acordadas); assertEquals("aparelho", cs.mv.prefs.getString("voz.fala", null), "guardado") }
    @Test fun `caixa de som que nao abre passa para a voz do aparelho`() { val x = comVozDela(); x.quebrada = true; abrir(); dizer("Que dia é hoje?"); recebeu(1); responde("Sábado."); ate("falar") { ap.falou == listOf("Sábado.") }; ate("ouvir") { v.fase == ConversaPorVoz.Fase.OUVINDO } }

    /** A caixa de som: guarda o que tocou. O som de mentira do servidor é o próprio texto, uma letra por amostra. */
    private class Caixa : SaidaDeSom {
        private val som = java.io.ByteArrayOutputStream(); @Volatile var aberta = false; @Volatile var presa = false; @Volatile var quebrada = false; @Volatile var esvaziou = 0; @Volatile var tocouComMicrofone = false
        fun dito() = synchronized(som) { String(som.toByteArray(), Charsets.UTF_16LE) }.replace("\u0000", "").replace(" ", "")
        override fun abrir(hz: Int) { assertEquals(24_000, hz); if (quebrada) error("sem caixa"); aberta = true }
        override fun tocar(b: ByteArray, de: Int, n: Int) { if (!aberta) return; if (ap.mic != null) tocouComMicrofone = true; synchronized(som) { som.write(b, de, n) }; while (presa && aberta) Thread.sleep(5) }
        override fun esvaziar() { Thread.sleep(30); if (aberta) esvaziou++ }
        override fun calar() { aberta = false }
    }
    /** O /api/voz. */
    private object dela {
        @Volatile var fora = false; @Volatile var demora = 0L; /** corta a frase de número N */ @Volatile var cortar = 0; @Volatile var acordadas = 0; val textos = CopyOnWriteArrayList<String>()
        fun zerar() { fora = false; demora = 0; cortar = 0; acordadas = 0; textos.clear() }
        fun ligar() = ServidorDeConversas.servidor.createContext("/api/voz") { x ->
            val corpo = x.requestBody.readBytes().decodeToString(); val acordar = x.requestURI.path.endsWith("/acordar"); if (acordar) acordadas++ else textos += lerJson(corpo).obj()!!.txt("texto")
            if (fora) { x.sendResponseHeaders(503, -1); x.close(); return@createContext }; if (acordar) { x.sendResponseHeaders(204, -1); x.close(); return@createContext }
            val n = textos.size; Thread.sleep(demora); val b = textos.last().toByteArray(Charsets.UTF_16LE); runCatching { x.responseHeaders.add("content-type", "audio/L16;rate=24000;channels=1"); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.write(b, 0, b.size / 2 or 1); x.responseBody.flush(); if (n != cortar) { Thread.sleep(20); x.responseBody.write(b, b.size / 2 or 1, b.size - (b.size / 2 or 1)) } }; x.close()
        }
    }

    private class Mic(val ap: Aparelho) : Escuta {
        private lateinit var ouvir: (ByteArray, Int) -> Unit
        override fun abrir(ouvir: (ByteArray, Int) -> Unit, perdeu: () -> Unit): String? { ap.semMicrofone?.let { return it }; this.ouvir = ouvir; ap.mic = this; ap.abriu++; return null }
        override fun fechar(depois: () -> Unit) { if (ap.mic === this) ap.mic = null; depois() }
        private var i = 0
        /** Chega de 100 em 100 ms, sem esperar o relógio: o fim da vez conta o som, não o tempo. */
        fun tocar(ms: Int, voz: Boolean) = repeat(ms / 100) { val b = ByteArray(3200); for (k in 0 until 1600) { i++; val x = ((if (voz) .12 * sin(2 * PI * 220 * i / 16000) else 0.0) * 32767).toInt() + i % 3; b[k * 2] = x.toByte(); b[k * 2 + 1] = (x shr 8).toByte() }; ouvir(b, b.size) }
    }
    private class Aparelho : AparelhoDeVoz {
        val passos = CopyOnWriteArrayList<String>(); private val t0 = System.nanoTime(); override fun marcar(o: String) { passos += "${(System.nanoTime() - t0) / 1_000_000} $o" }
        val volumes = CopyOnWriteArrayList<Float>(); @Volatile var abriu = 0; @Volatile var mic: Mic? = null; @Volatile var dentro = false; @Volatile var entende = ""; @Volatile var falharOuvido = false; @Volatile var surdo = false; @Volatile var lento = 30L; @Volatile var semMicrofone: String? = null; @Volatile var demora = 60L; @Volatile var calou = 0; @Volatile var falouComMicrofone = false; /** a voz engole as próximas N vezes em que é chamada, sem avisar */ @Volatile var muda = 0
        val falou = CopyOnWriteArrayList<String>(); lateinit var perdeu: (String) -> Unit; private val e = CoroutineScope(Dispatchers.Main)
        @Volatile var caixa: SaidaDeSom? = null; override fun saida() = caixa
        override fun entrar(perdeu: (String) -> Unit): String? { dentro = true; this.perdeu = perdeu; return null }
        override fun sair() { dentro = false }
        override fun microfone(semEco: Boolean) = Mic(this); override fun sinal(s: Sinal) {}; override fun verPortugues(e: (PortuguesLocal) -> Unit) = e(PortuguesLocal.PRONTO); override fun baixarPortugues(e: (PortuguesLocal) -> Unit) {}
        override fun boca(comecou: (Int) -> Unit, acabou: (Int) -> Unit) = object : Boca {
            private val fila = ArrayDeque<Int>(); private var job: Job? = null
            override fun preparar(pronta: (String?) -> Unit) = pronta(null)
            override fun falar(n: Int, texto: String) { if (muda > 0) { muda--; return }; falou += texto; if (mic != null) falouComMicrofone = true; fila += n; if (job?.isActive != true) job = e.launch { while (fila.isNotEmpty()) { val x = fila.first(); comecou(x); delay(demora); if (fila.firstOrNull() == x) fila.removeFirst(); acabou(x) } } }
            override fun calar() { calou++; fila.clear(); job?.cancel() }; override fun fechar() = calar(); override fun volume(v: Float) { if (volumes.lastOrNull() != v) volumes += v }
        }
        override fun ouvido(mudou: () -> Unit, falhou: (String) -> Unit) = object : Ouvido {
            private var firme = ""; private var atual = ""; private var quebrou = false; private var fim: Job? = null
            override val dito get() = firme + emendar(firme, atual); override val semRede = false; override var emDia = false
            override fun ouvir(som: ByteArray) {
                if (quebrou || surdo) return
                if (falharOuvido) { quebrou = true; e.launch { falhou("erro de mentira") }; return }
                // outra frase combinada: se continua a anterior, corrige; senão, vem depois dela
                if (atual != entende) { emDia = false; if (atual.isNotEmpty() && !entende.startsWith(atual)) firme = dito; atual = entende; mudou() }
            }
            override fun respirou() { emDia = true }
            override fun terminar(pronto: () -> Unit) { fim = e.launch { delay(lento); pronto() } }
            override fun voltar() { fim?.cancel() }
            override fun soltar() { fim?.cancel() }
        }
    }
    /** O /api/ditado: entende sempre a frase combinada, e conta quanto som chegou. */
    private object notebook {
        @Volatile var entende = ""; @Volatile var ordem = ""; @Volatile var comCima = 0; @Volatile var demora = 0L; @Volatile var pedidos = 0; @Volatile var som = 0; fun zerar() { entende = ""; ordem = ""; comCima = 0; demora = 0; pedidos = 0; som = 0 }
        fun ligar() = ServidorDeConversas.servidor.createContext("/api/ditado/") { x ->
            val b = x.requestBody.readBytes(); val entendeu = entende; if (x.requestMethod == "POST") { pedidos++; som += b.size / 32; Thread.sleep(demora) }; val de = x.requestURI.query.orEmpty().substringAfter("de=").substringBefore('&').toIntOrNull() ?: 0; val tem = de + b.size / 2; val fim = "fim=1" in x.requestURI.query.orEmpty()
            val t = objeto("tem" to tem, "base" to if (fim) tem else 0, "firmes" to if (fim) listOf(entendeu) else emptyList(), "parcial" to if (fim) "" else entendeu, "ordem" to if ("cima=1" in x.requestURI.query.orEmpty()) { comCima++; ordem } else null).toString().toByteArray(); x.sendResponseHeaders(200, t.size.toLong()); x.responseBody.use { it.write(t) }
        }
    }
    private companion object {
        var n = 0; lateinit var ap: Aparelho
        val cs: Conversas = run { ServidorDeConversas.servidor; notebook.ligar(); dela.ligar(); Conversas.de(App().apply { Sessao(this).token = "teste" }) }
    }
}
