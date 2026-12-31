package app.minhavida.novo

import app.minhavida.nucleo.*
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** O servidor da Mesa nas provas e nas fotos: guarda o que a tela manda, como o de verdade (src/pecas.js), com conteúdo inventado. */
class CenaDaMesa(agora: Long, quais: Int = 5) {
    @Volatile var ligada = true; private var vez = 0; @Volatile var paradas = 0
    val pecas = LinkedHashMap<String, JsonObject>(); @Volatile var falas = emptyList<JsonObject>(); @Volatile var lugares = emptyList<Any?>(); val mudancas = java.util.concurrent.CopyOnWriteArrayList<Pair<String, JsonObject>>()
    private val casa = objeto("conversa" to "casa", "titulo" to "Casa"); private val estudo = objeto("conversa" to "estudo", "titulo" to "Estatística"); private val app = objeto("conversa" to "app", "titulo" to "Aplicativo"); private val m = 60_000L; private val t = agora
    fun peca(id: String, tipo: String, titulo: String, resumo: String, dono: JsonObject?, estado: String, em: Long, conteudo: JsonObject, vararg acoes: String) = objeto("id" to id, "tipo" to tipo, "titulo" to titulo, "resumo" to resumo, "dono" to dono, "estado" to estado, "origem" to objeto("tipo" to "fala", "id" to id), "aparelho" to null, "conteudo" to conteudo, "acoes" to acoes.toList(), "em" to em, "versao" to 1)
    fun tabela(id: String, titulo: String, em: Long, vararg l: Pair<String, String>, dono: JsonObject = casa) = peca(id, "numero", titulo, "${l.size} linhas: Item, Valor", dono, "pronta", em, objeto("colunas" to listOf("Item", "Valor"), "linhas" to l.map { listOf(it.first, it.second) }), "abrir")
    init {
        val l = listOf(
            tabela("pc_gastos01", "Gastos do mês", t - 5 * m, "Mercado" to "R$ 820,00", "Luz" to "R$ 140,00", "Internet" to "R$ 99,90"),
            peca("pc_agente01", "agente", "Gráfico de gastos", "Trabalhando", app, "fazendo", t - 3 * m, objeto("agente" to "ag_1", "estado" to "rodando", "cor" to "coral", "oficio" to "lapis", "passo" to 2, "de" to 4, "item" to "Montando o gráfico"), "abrir", "parar"),
            peca("pc_decide01", "agente", "Publicar a correção", "Pede o seu OK: Publicar", app, "esperando_ele", t - 2 * m, objeto("agente" to "ag_2", "estado" to "rodando", "cor" to "ceu", "oficio" to "carteiro", "run" to "run_2", "pedidos" to listOf(objeto("id" to "ok_2", "comando" to "servidor/instalar.sh", "motivo" to "Publicar"))), "responder", "abrir", "parar"),
            peca("pc_texto001", "texto", "Resumo da aula", "Amostragem estratificada divide antes de sortear.", estudo, "pronta", t - 8 * m, objeto("texto" to "Amostragem estratificada divide a população em grupos parecidos e sorteia dentro de cada um.\n\n- Reduz o erro quando os grupos são bem diferentes entre si.\n- Pede saber o tamanho de cada grupo antes.\n- A conta junta as médias pelo peso do grupo."), "abrir"),
            peca("pc_tarefa01", "tarefa", "Comprar café", "Tarefa, 24/12", casa, "pronta", t - 9 * m, objeto("mod" to "tasks", "item" to "cafe", "dia" to "2026-12-24", "hora" to "", "feita" to false), "abrir"),
            tabela("pc_gastos02", "Gastos de novembro", t - 60 * m, "Mercado" to "R$ 760,00", "Luz" to "R$ 140,00", "Internet" to "R$ 99,90"),
            peca("pc_compro01", "compromisso", "Dentista", "Compromisso, 28/12 14:30", casa, "pronta", t - 70 * m, objeto("mod" to "gcal", "item" to "x", "dia" to "2026-12-28", "hora" to "14:30", "feita" to false), "abrir"),
            tabela("pc_notas001", "Notas da turma", t - 80 * m, *(1..12).map { "Prova $it" to "%d,%d".format(5 + it % 5, it * 3 % 10) }.toTypedArray(), dono = estudo),
        ) + (1..6).map { i -> tabela("pc_outra00$i", "Orçamento $i", t - (90 + i) * m, "Material" to "R$ ${100 * i},00", "Frete" to "R$ 30,00") }
        for (p in l.take(quais)) pecas[p.id] = p
        if (quais > 0) falas = listOf(fala("r1", casa, t - 9 * m, "anota comprar café", "Anotei para quinta."), fala("r2", casa, t - 5 * m, "quanto gastei este mês?", "O mercado pesa mais. O resto está na peça."))
    }
    fun fala(run: String, c: JsonObject, em: Long, texto: String, resposta: String) = objeto("run" to run, "conversa" to objeto("id" to c.txt("conversa"), "titulo" to c.txt("titulo")), "em" to em, "texto" to texto, "resposta" to resposta, "andando" to resposta.isEmpty())
    /** Um trabalho das mãos num computador, como eventoDaMao o deixa. */
    fun mao(em: Long) { val p = peca("pc_mao00001", "passo", "Abrir o relatório", "Abrindo relatorio.pdf no Windows", casa, "fazendo", em, objeto("passo" to 2, "de" to 4, "imagem" to false), "parar"); pecas[p.id] = JsonObject(p + objeto("aparelho" to "windows")) }
    /** Uma peça com as imagens entregues juntas, como juntarArquivos a deixa. */
    fun imagens(em: Long, l: List<JsonObject>) { val p = peca("pc_fotos001", "arquivo", "${l[0].txt("nome")} e mais ${l.size - 1}", "${l.size} arquivos entregues juntos", app, "pronta", em, JsonObject(l[0] + objeto("arquivos" to l)), "abrir"); pecas[p.id] = p }
    fun muda(id: String, vararg p: Pair<String, Any?>) { pecas[id] = JsonObject(pecas.getValue(id) + objeto(*p)); vez++ }
    /** m, caminho e corpo de um pedido. Nulo: não é da Mesa. */
    @Synchronized fun responder(metodo: String, p: String, b: JsonObject?): Pair<Int, JsonObject>? { if (!p.startsWith("/api/hermes/mesa")) return null; val id = p.substringAfterLast('/')
        return 200 to when { p == "/api/hermes/mesa" -> if (!ligada) objeto("ligada" to false) else objeto("ligada" to true, "marca" to "", "pecas" to pecas.values.toList(), "lugares" to lugares, "vez" to 1, "falas" to falas, "maos" to false, "voz" to false)
            p.endsWith("/maos/parar") -> { paradas++; objeto("ok" to true) }
            metodo == "PUT" -> { lugares = b!!["lugares"].lista()!!; objeto("ok" to true, "vez" to 1) }
            id in pecas -> { mudancas += id to b!!; val era = pecas.getValue(id).toMutableMap(); if ("guardada" in b) { if (b.sim("guardada")) era["guardada"] = objeto("x" to 1)["x"]!! else era.remove("guardada") }; if ("edicao" in b) { if (b["edicao"] is JsonNull) era.remove("edicao") else era["edicao"] = b.getValue("edicao") }; era["versao"] = objeto("x" to pecas.getValue(id).longo("versao") + 1)["x"]!!; pecas[id] = JsonObject(era); objeto("ok" to true, "versao" to pecas.getValue(id).longo("versao")) }
            else -> return 404 to objeto("error" to objeto("code" to "not_found", "message" to "Essa peça não existe mais.")) } }
    companion object {
        fun arquivo(id: String, nome: String, tamanho: Long, tipo: String = "image/png") = objeto("arquivo" to id, "nome" to nome, "tipo" to tipo, "tamanho" to tamanho)
        private val SEIS = listOf("Casa", "Estudo", "Viagem", "Jogo", "Aplicativo", "Compras")
        /** Um resumo comprido como ela escreve: frase, tabela, seis frentes com lista, e uma pergunta no fim. */
        val SEIS_FRENTES = "**Resumo das frentes.** Duas esperam você.\n\n| Frente | Como está | Falta |\n|---|---|---|\n" + SEIS.joinToString("\n") { "| $it | Em andamento desde ontem | Um passo |" } + "\n\n" +
            SEIS.mapIndexed { i, f -> "## ${i + 1}. $f\n\n${"Nesta frente, $f andou bem e o próximo passo já está escolhido. ".repeat(4).trim()}\n\n- Pronto: a primeira parte de $f.\n- Falta: a segunda parte de $f." }.joinToString("\n\n") + "\n\nQuer que eu siga com as seis?"
    }
}
