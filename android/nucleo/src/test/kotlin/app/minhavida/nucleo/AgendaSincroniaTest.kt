package app.minhavida.nucleo

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.random.Random
import kotlin.test.*

/** A fila: aparece na hora, sai quando a rede deixa, volta se o Google recusa, e o que a tela mostrou é o que o Google acaba tendo. */
class AgendaSincroniaTest {
    private class RedeFalsa : Rede {
        var fora = false; val pedidos = ArrayList<Pair<String, JsonObject>>(); var status = 200; var erro = "tool_error"; var eventos = listOf<JsonObject>()
        override suspend fun pedir(metodo: String, caminho: String, corpo: String?, cabecalhos: Map<String, String>): Resposta {
            if (fora) throw SemRede(); val c = corpo?.let { lerJson(it).jsonObject } ?: JsonObject(emptyMap()); val a = caminho.substringAfterLast('/'); pedidos += a to c
            if (a == "agendas") return Resposta(200, lerJson("""{"falta_permissao":false,"agendas":[{"id":"primary","nome":"Eu","principal":true,"escreve":true,"cor":"#fff","avisos":[30]},{"id":"fer","nome":"Feriados","escreve":false,"feriados":true}]}""").jsonObject)
            if (a == "eventos") return Resposta(200, objeto("eventos" to eventos, "falhas" to emptyList<String>()))
            return if (status == 200) Resposta(200, objeto("ok" to true)) else Resposta(status, objeto("error" to objeto("code" to erro, "message" to "não pode")))
        }
        fun mandados() = pedidos.map { it.first }.filter { it != "agendas" && it != "eventos" }
    }
    private val rede = RedeFalsa(); private val disco = Memoria(); private var t = 1_000_000L
    private fun nova() = AgendaSincronia(rede, disco, { "2027-01-12" }, { t })
    private fun AgendaSincronia.titulos() = eventos(estado.value.compromissos).sortedBy { it.dia }.map { it.titulo }
    private fun campos(t: String, dia: String = "2027-01-12", hora: String = "10:00") = objeto("titulo" to t, "dia" to dia, "hora" to hora)
    private val dentista = lerJson("""{"id":"g1","agenda":"primary","titulo":"Dentista","nota":"<b>Levar</b> exame","dia":"2027-01-12","hora":"14:30","fim":"15:30","diaFim":"2027-01-12","organizo":true}""").jsonObject

    @Test fun `sem rede guarda, sobrevive ao app fechado e manda em ordem depois`() = runTest {
        rede.eventos = listOf(dentista); var a = nova(); a.atualizar(); rede.fora = true; assertEquals(listOf("Dentista"), a.titulos())
        a.criar("primary", campos("Café")); a.mudar(eventos(a.estado.value.compromissos).first { it.titulo == "Dentista" }, objeto("titulo" to "Dentista novo")); assertFalse(a.enviar()); assertEquals(2, a.estado.value.naFila)
        a = nova(); assertEquals(listOf("Café", "Dentista novo"), a.titulos().sorted()); assertTrue(eventos(a.estado.value.compromissos).all { it.pendente }); a.atualizar(forcar = true); assertEquals(2, a.estado.value.naFila); assertEquals(ConexaoAgenda.OK, a.estado.value.conexao)
        rede.fora = false; assertTrue(a.enviar()); assertEquals(listOf("criar", "mudar"), rede.mandados()); assertEquals(0, a.estado.value.naFila); assertEquals(listOf("Café", "Dentista novo"), a.titulos().sorted()); assertTrue(eventos(a.estado.value.compromissos).none { it.pendente })
        // o Google devolve o que tem: a fila some e nada pisca nem dobra
        val criado = rede.pedidos.first { it.first == "criar" }.second; assertTrue(Regex("mv[a-v0-9]{22}").matches(criado.id)); t += 10; rede.eventos = listOf(dentista.com("titulo" to "Dentista novo"), objeto("id" to criado.id, "agenda" to "primary", "titulo" to "Café", "dia" to "2027-01-12", "hora" to "10:00", "fim" to "11:00", "diaFim" to "2027-01-12"))
        a.atualizar(forcar = true); assertEquals(listOf("Café", "Dentista novo"), a.titulos().sorted()); assertEquals(listOf("Eu", "Feriados"), a.estado.value.agendas.map { it.nome })
    }
    @Test fun `fila que não abre não vira vazia, e o que ele faz depois entra atrás dela`() = runTest {
        rede.fora = true; nova().criar("primary", campos("Café")); rede.fora = false; var fora = true
        val a = AgendaSincronia(rede, object : Armazem by disco { override fun ler(mod: String) = if (fora && mod == "agenda-fila") throw java.io.IOException("não abriu") else disco.ler(mod) }, { "2027-01-12" }, { t })
        assertFalse(a.enviar(true), "não terminou: a fila não foi lida"); assertEquals(emptyList(), rede.mandados()); fora = false; a.criar("primary", campos("Pão")); assertEquals(2, a.estado.value.naFila); assertTrue(a.enviar(true)); assertEquals(listOf("Café", "Pão"), rede.pedidos.map { it.second.txt("titulo") })
    }
    @Test fun `buscar com a fila sem abrir não grava uma vazia por cima`() = runTest {
        rede.fora = true; nova().criar("primary", campos("Café")); rede.fora = false; var fora = true
        val a = AgendaSincronia(rede, object : Armazem by disco { override fun ler(mod: String) = if (fora && mod == "agenda-fila") throw java.io.IOException("não abriu") else disco.ler(mod) }, { "2027-01-12" }, { t })
        a.atualizar(forcar = true); assertTrue("Café" in disco.m["agenda-fila"]!!); fora = false; assertTrue(a.enviar(true)); assertEquals(listOf("criar"), rede.mandados())
    }
    @Test fun `desfazer antes de mandar some da fila, depois manda o contrário, e apagar espera 8 segundos`() = runTest {
        rede.eventos = listOf(dentista); val a = nova(); a.atualizar(); val e = eventos(a.estado.value.compromissos)[0]
        val del = a.apagar(e); assertEquals(emptyList(), a.titulos()); assertFalse(a.enviar()); assertEquals(emptyList(), rede.mandados()); assertTrue(a.desfazer(del)); assertEquals(listOf("Dentista"), a.titulos())
        a.apagar(e); t += 8001; assertTrue(a.enviar()); assertEquals(listOf("apagar"), rede.mandados()); assertFalse(a.desfazer(del))
        val m = nova().also { rede.pedidos.clear() }; val x = m.criar("primary", campos("Café")); m.enviar(); assertTrue(m.desfazer(x)); assertEquals(emptyList(), m.titulos().filter { it == "Café" }); m.enviar(); assertEquals(listOf("criar", "apagar"), rede.mandados()); assertEquals(rede.pedidos[0].second.id, rede.pedidos[1].second.id)
        val b = AgendaSincronia(rede, Memoria(), { "2027-01-12" }, { t }); b.atualizar(); rede.pedidos.clear(); val y = b.mudar(e, objeto("nota" to "outra")); b.enviar(); b.desfazer(y); b.enviar(); assertEquals("<b>Levar</b> exame", rede.pedidos.last().second["campos"].obj()!!.txt("nota"))
        val z = b.apagar(e); assertTrue(b.enviar(tudo = true)); assertFalse(b.desfazer(z)) // o app foi para trás: manda sem esperar
    }
    @Test fun `recusa volta a mudança e deixa tentar, conta desligada guarda a fila`() = runTest {
        rede.eventos = listOf(dentista); val a = nova(); a.atualizar(); val e = eventos(a.estado.value.compromissos)[0]; rede.status = 400; a.mudar(e, objeto("titulo" to "X")); assertTrue(a.enviar())
        assertEquals(listOf("Dentista"), a.titulos()); val r = a.estado.value.recusa!!; assertEquals("não pode", r.motivo); rede.status = 200; a.tentarDeNovo(r); assertNull(a.estado.value.recusa); assertEquals(listOf("X"), a.titulos()); assertTrue(a.enviar())
        rede.status = 502; rede.erro = "google_fora"; a.criar("primary", campos("Y")); assertFalse(a.enviar()); assertEquals(1, a.estado.value.naFila); assertNull(a.estado.value.recusa)
        rede.status = 403; rede.erro = "needs_reauth"; assertFalse(a.enviar()); assertEquals(ConexaoAgenda.CONECTAR, a.estado.value.conexao); assertEquals(1, a.estado.value.naFila); assertEquals(listOf(AGENDA_APP), ondeCriar(a.estado.value).map { it.id }); assertEquals(AGENDA_APP, agendaPadrao(a.estado.value, AjustesAgenda(emptySet(), "primary")))
        rede.status = 200; a.atualizar(forcar = true); assertEquals(0, a.estado.value.naFila); assertEquals(ConexaoAgenda.OK, a.estado.value.conexao); assertEquals("primary", agendaPadrao(a.estado.value, AjustesAgenda(emptySet(), "sumiu")))
        rede.status = 401; a.criar("primary", campos("Z")); assertFailsWith<SemSessao> { a.enviar() }; assertEquals(1, a.estado.value.naFila)
    }
    @Test fun `o que aparece junta o app e o Google, sem as agendas escondidas`() = runTest {
        rede.eventos = listOf(dentista, objeto("id" to "f", "agenda" to "fer", "titulo" to "Feriado", "dia" to "2027-01-12", "hora" to "", "diaFim" to "2027-01-12")); val a = nova(); a.atualizar(); val app = criarNoApp(emptyList(), "l", campos("Só aqui", hora = "09:00"))
        assertEquals(listOf("Feriado", "Só aqui", "Dentista"), agendaVisivel(a.estado.value, app, ajustesAgenda(emptyList())).map { it.titulo }); val aj = mostrarAgenda(emptyList(), "fer", false); assertEquals(listOf("Só aqui", "Dentista"), agendaVisivel(a.estado.value, app, ajustesAgenda(aj)).map { it.titulo })
        assertEquals(emptySet(), ajustesAgenda(mostrarAgenda(aj, "fer", true)).ocultas)
    }

    private fun aparelho(base: String, cli: HttpClient): Rede {
        val cookie = cli.send(HttpRequest.newBuilder(URI("$base/auth/dev")).build(), HttpResponse.BodyHandlers.ofString()).headers().firstValue("set-cookie").get().substringBefore(';')
        return object : Rede {
            override suspend fun pedir(metodo: String, caminho: String, corpo: String?, cabecalhos: Map<String, String>): Resposta {
                val b = HttpRequest.newBuilder(URI(base + caminho)).header("cookie", cookie).header("origin", base).header("content-type", "application/json")
                val r = cli.send(b.method(metodo, corpo?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString())
                return Resposta(r.statusCode(), runCatching { lerJson(r.body()).jsonObject }.getOrNull())
            }
        }
    }

    /** O desfazer, com a mudança já no Google: tudo volta como estava. Roda contra o Google de mentira e contra a agenda de teste do de verdade (tools/prova/agenda.sh). */
    @Test fun oDesfazerVoltaTudoComoEstava() = runBlocking {
        val base = System.getenv("MV_TESTE_URL").orEmpty().ifEmpty { return@runBlocking }
        val http = aparelho(base, HttpClient.newHttpClient()); val agenda = System.getenv("MV_TESTE_AGENDAS").orEmpty().ifEmpty { "primary" }.split(",")[0]
        val hoje = "2027-08-02"; val disco = Memoria(); var t = System.currentTimeMillis(); val a = AgendaSincronia(http, disco, { hoje }, { t }) // uma segunda-feira
        suspend fun chega() { t += 9000; assertTrue(a.enviar(), "ficou na fila"); assertNull(a.estado.value.recusa, "recusa: ${a.estado.value.recusa?.motivo} ${a.estado.value.recusa?.op}"); t += 10; a.atualizar(forcar = true); assertEquals(0, a.estado.value.naFila) }
        fun foto() = a.estado.value.compromissos.filter { it.txt("dia") in "2027-08-01".."2027-09-30" }.map { "${it.id} ${it.txt("dia")} ${it.txt("hora")}-${it.txt("fim")} a ${it.txt("diaFim")} ${it.txt("titulo")} | ${it.txt("local")} | ${it.txt("nota")} | ${it["avisos"]} | ${it["repete"]}" }.sorted()
        fun pega(titulo: String, dia: String) = eventos(a.estado.value.compromissos).first { it.titulo == titulo && it.diaInicio == dia }
        a.atualizar(forcar = true); val vazia = foto()
        val sexta = Repeticao("semana", listOf(1, 5)).json()
        val c = a.criar(agenda, objeto("titulo" to "Volta", "nota" to "trazer pasta", "local" to "Rua 1", "dia" to "2027-08-03", "hora" to "22:30", "fim" to "23:20", "diaFim" to "2027-08-03", "avisos" to listOf(10))); chega(); assertNotEquals(vazia, foto())
        assertTrue(a.desfazer(c)); chega(); assertEquals(vazia, foto(), "desfazer criar")
        val s = a.criar(agenda, objeto("titulo" to "Série que some", "dia" to "2027-08-03", "hora" to "10:00", "repete" to sexta, "avisos" to listOf(10))); chega(); assertNotEquals(vazia, foto()); assertTrue(a.desfazer(s)); chega(); assertEquals(vazia, foto(), "desfazer criar repetido")
        a.criar(agenda, objeto("titulo" to "Um", "nota" to "trazer pasta", "local" to "Rua 1", "dia" to "2027-08-03", "hora" to "22:30", "fim" to "23:20", "diaFim" to "2027-08-03", "avisos" to null))
        a.criar(agenda, objeto("titulo" to "Série", "local" to "Sala 1", "dia" to "2027-08-02", "hora" to "09:00", "fim" to "10:00", "diaFim" to "2027-08-02", "repete" to sexta, "avisos" to null)); chega()
        a.mudar(pega("Série", "2027-08-09"), objeto("nota" to "só desta", "avisos" to listOf(25))); chega(); val antes = foto()
        val mudancas = listOf("texto" to objeto("titulo" to "Outro", "local" to "", "nota" to "x"), "aviso" to objeto("avisos" to listOf(15)), "sem aviso" to objeto("avisos" to emptyList<Int>()),
            "dia e hora" to objeto("dia" to "2027-08-11", "hora" to "23:30", "fim" to "00:30", "diaFim" to "2027-08-12"), "dia inteiro" to objeto("dia" to "2027-08-06", "hora" to "", "fim" to "", "diaFim" to "2027-08-07"))
        for ((titulo, dia) in listOf("Um" to "2027-08-03", "Série" to "2027-08-06", "Série" to "2027-08-09")) for ((nome, m) in mudancas) {
            val op = a.mudar(pega(titulo, dia), m); chega(); assertNotEquals(antes, foto(), "$titulo $dia, $nome: não mudou"); assertTrue(a.desfazer(op)); chega(); assertEquals(antes, foto(), "$titulo $dia, desfazer $nome")
        }
        // várias de uma vez, e apagar: o desfazer é a espera de 8 segundos; nada chega ao Google
        val e = pega("Série", "2027-08-13"); val passos = Alcance.entries.map { "apagar $it" to { a.apagar(e, it) } } + listOf(Alcance.SEGUINTES, Alcance.TODOS).map { "mudar $it" to { a.mudar(e, objeto("titulo" to "Z", "dia" to "2027-08-14", "hora" to "11:00", "fim" to "12:00"), it) } } + ("apagar o único" to { a.apagar(pega("Um", "2027-08-03")) })
        for ((nome, f) in passos) { val op = f(); assertNotEquals(antes, foto(), "$nome: a tela não mostrou"); assertFalse(a.enviar(), "$nome: saiu antes dos 8 segundos"); assertTrue(a.desfazer(op)); assertEquals(antes, foto(), "$nome, na tela"); chega(); assertEquals(antes, foto(), "$nome, no Google") }
        // depois dos 8 segundos chega lá, e aí já não dá para desfazer
        val op = a.apagar(e, Alcance.SEGUINTES); chega(); assertFalse(a.desfazer(op)); assertTrue(foto().any { "Série" in it && "2027-08-09" in it && "só desta" in it && "[25]" in it }, "o dia que ele mexeu fica como estava, antes do corte"); assertTrue(foto().none { "Série" in it && it.split(' ')[1] >= "2027-08-13" })
        a.apagar(pega("Série", "2027-08-06"), Alcance.TODOS); a.apagar(pega("Um", "2027-08-03")); chega(); assertEquals(vazia, foto(), "limpou")
        println("desfazer: ${3 * mudancas.size + 2 + passos.size} casos")
    }

    /** Contra o servidor de verdade e o Google de mentira (tools/prova/agenda.sh): sorteia mudanças, vê o que a tela mostraria sem rede e compara com o que o Google ficou tendo. */
    @Test fun oQueATelaMostrouEOQueOGoogleTem() = runBlocking {
        val base = System.getenv("MV_TESTE_URL").orEmpty().ifEmpty { return@runBlocking }; val cli = HttpClient.newHttpClient()
        val http = aparelho(base, cli)
        val hoje = System.getenv("MV_TESTE_HOJE").orEmpty().ifEmpty { java.time.LocalDate.now().toString() }; val r = Random(System.getenv("MV_TESTE_SORTEIO").orEmpty().toIntOrNull() ?: 20270112); var feitas = 0; val vistos = HashSet<String>()
        fun <T> um(l: List<T>) = l[r.nextInt(l.size)]
        fun foto(a: AgendaSincronia) = a.estado.value.compromissos.filter { it.txt("dia") <= somaDias(hoje, 60) }.map { // na borda do período, a série que andou de dia só se completa quando o Google responde
            "${it.txt("dia")} ${it.txt("hora")}-${it.txt("fim")} a ${it.txt("diaFim")} ${it.txt("titulo")} | ${it.txt("local")} | ${it["avisos"].lista()} | ${it.txt("agenda")} | ${Repeticao.de(it["repete"].obj())?.let { x -> x.copy(vezes = 0) }}" }.sorted()
        val agendas = System.getenv("MV_TESTE_AGENDAS").orEmpty().ifEmpty { "primary,trabalho@group" }.split(","); val rodadas = System.getenv("MV_TESTE_RODADAS").orEmpty().toIntOrNull() ?: 60
        for (rodada in 0 until rodadas) {
            val a = AgendaSincronia(http, Memoria(), { hoje }); a.atualizar(); 
            repeat(1 + r.nextInt(3)) { k ->
                val dia = somaDias(hoje, r.nextInt(40)); val hora = um(listOf("", "08:00", "14:30", "21:15")); val fim = if (hora.isEmpty()) "" else AgendaRegras.umaHoraDepois(hora)
                val repete = um(listOf(null, Repeticao("semana"), Repeticao("semana", listOf(dowDe(dia), (dowDe(dia) + 2) % 7).sorted()), Repeticao("semana", listOf(dowDe(dia)), 2), Repeticao("dia", ate = somaDias(dia, 9)), Repeticao("mes"), Repeticao("semana", listOf(dowDe(dia)), vezes = 5)))
                val meus = eventos(a.estado.value.compromissos).filter { it.podeEditar && it.agenda != "pt.brazilian#holiday@group.v.calendar.google.com" && it.repete?.f != "outra" && it.dia == it.diaInicio }
                if (k == 0 || meus.isEmpty() || r.nextInt(3) == 0) { a.criar(um(agendas), objeto("titulo" to "N$rodada$k", "local" to um(listOf("", "Rua 1")), "dia" to dia, "hora" to hora, "fim" to fim, "diaFim" to dia, "repete" to repete?.json(), "avisos" to um(listOf(listOf(10), listOf(5, 30))))); vistos += "criar ${repete?.f}" }
                else { val e = um(meus); val alc = if (e.serie.isEmpty()) Alcance.ESTE else um(Alcance.entries); val d = somaDias(e.diaInicio, um(listOf(0, 0, 1, 2)))
                    when (r.nextInt(4)) { 0 -> { a.apagar(e, alc); vistos += "apagar $alc" }; 1 -> { a.mudar(e, objeto("titulo" to "M$rodada$k", "local" to "Lá"), alc); vistos += "texto $alc" }
                        2 -> { val h = um(listOf("09:00", "16:45")); a.mudar(e, objeto("dia" to d, "hora" to h, "fim" to AgendaRegras.umaHoraDepois(h), "diaFim" to d), alc); vistos += "hora $alc" }
                        else -> { a.mudar(e, objeto("avisos" to listOf(15)), alc); vistos += "aviso $alc" } } }
                feitas++
            }
            val tela = foto(a); val fila = a.estado.value.naFila; val ops = a.pendentes(); assertTrue(a.enviar(tudo = true), "rodada $rodada ficou na fila"); assertNull(a.estado.value.recusa, "rodada $rodada: ${a.estado.value.recusa?.motivo} ${a.estado.value.recusa?.op}")
            a.atualizar(forcar = true); val google = foto(a); val so1 = tela.toMutableList().also { l -> google.forEach { l.remove(it) } }; val so2 = google.toMutableList().also { l -> tela.forEach { l.remove(it) } }
            if (so1.isNotEmpty() || so2.isNotEmpty()) fail("rodada $rodada, $fila mudanças\nOPS\n${ops.joinToString("\n")}\nSÓ NA TELA ${so1.size}\n${so1.take(6).joinToString("\n")}\nSÓ NO GOOGLE ${so2.size}\n${so2.take(6).joinToString("\n")}")
        }
        assertTrue(vistos.size >= if (rodadas < 60) 8 else 14, "$vistos"); println("$feitas mudanças, ${vistos.size} tipos")
    }
}
