package app.minhavida.novo.quadro

import app.minhavida.nucleo.*
import kotlinx.serialization.json.JsonObject

/* As cenas da maquete do Quadro (maquetes-minha-vida/plantao/prototipo/plantao/dados.js), como o servidor as mandaria. Tudo inventado. Servem às fotos do celular e do computador, para comparar com as pranchas. */
object CenaDoQuadro {
    private const val EMAIL = "Boa tarde! Tem quarto de casal de 11 a 15 de fevereiro? Somos dois adultos."
    private fun aj(vararg l: Pair<String, String>) = l.mapIndexed { i, (meta, est) -> objeto("id" to "${i + 1}", "meta" to meta, "estado" to est, "fala" to if (est == "falhou") "O site da rodoviária não abriu." else if (est == "pronto") "Multa de 12 meses, na página 4." else "") }
    private fun etapa(tool: String, previa: String, fim: Long = 0) = objeto("tool" to tool, "previa" to previa, "comando" to "", "fim" to fim)
    private fun ag(id: String, titulo: String, cor: String, estado: String, min: Int, vararg mais: Pair<String, Any?>): Map<String, Any?> { val agora = System.currentTimeMillis(); val vivo = estado == "rodando" || estado == "fila"
        return mapOf<String, Any?>("id" to id, "titulo" to titulo, "estado" to estado, "criado" to agora - min * 60_000L, "inicio" to if (estado == "fila") null else agora - min * 60_000L, "fim" to if (vivo) null else agora - 60_000L, "ultima" to agora - 20_000L, "resultado" to "", "conversa" to objeto("id" to "viagem", "titulo" to "Viagem de fevereiro"), "modelo" to "Claude Opus 5.6", "esforco" to "high", "modo" to "smart", "peso" to "leve", "espera" to "", "cor" to cor, "oficio" to Robo.oficioDe(titulo), "fora" to 0) + mais }

    private fun agentes(): Map<String, Map<String, Any?>> = listOf(
        ag("testes", "Testes do app novo", "ardosia", "fila", 0, "peso" to "pesado", "motivo" to "Espera “Conserto do lembrete”"),
        ag("video", "Vídeo da viagem", "cacau", "fila", 0, "peso" to "pesado", "motivo" to "Depois de “Testes do app novo”", "modelo" to "Claude Sonnet 5.6"),
        ag("aulas", "Resumo das aulas de séries", "ameixa", "fila", 0, "motivo" to "Já há 4 trabalhando"),
        ag("internet", "Internet mais barata", "mostarda", "rodando", 2, "run" to "run_internet", "etapa" to etapa("delegate_task", "", 1), "pedido" to "Fibra de 500 mega ou mais, sem fidelidade, por menos de 99,90.", "ajudantes" to aj("Ler o contrato da Claro" to "trabalhando", "Ler o contrato da TIM" to "trabalhando", "Somar multa e instalação" to "trabalhando"),
            "tarefas" to listOf(objeto("texto" to "Ver quem atende a sua rua", "estado" to "completed"), objeto("texto" to "Comparar preço e multa", "estado" to "in_progress"), objeto("texto" to "Montar a tabela", "estado" to "pending"))),
        ag("lembrete", "Conserto do lembrete", "coral", "rodando", 14, "run" to "run_lembrete", "peso" to "pesado", "etapa" to etapa("terminal", "o lembrete com três horários")),
        ag("vagas", "Vagas de estatística", "ameixa", "rodando", 11, "run" to "run_vagas", "etapa" to etapa("delegate_task", "", 1), "ajudantes" to aj("Ler cada anúncio e preencher a ficha" to "trabalhando", "Refazer os que saíram errados" to "trabalhando", "Conferir se a ficha veio completa" to "trabalhando")),
        ag("capa", "Capa do álbum da viagem", "anil", "rodando", 3, "run" to "run_capa", "etapa" to etapa("vision_analyze", "", 1)),
        ag("guia", "Guia de Paraty", "lilas", "rodando", 5, "run" to "run_guia", "oficio" to "chaleira", "etapa" to etapa("delegate_task", "", 1), "ajudantes" to aj("Procurar restaurantes no centro" to "pronto", "Ler avaliações dos barcos" to "trabalhando", "Procurar praias calmas" to "trabalhando", "Buscar a chuva de fevereiro" to "pronto", "Somar os gastos por dia" to "trabalhando", "Resumir a história do centro" to "pronto", "Conferir os horários de ônibus" to "falhou", "Desenhar o mapa do centro" to "trabalhando", "Escrever a lista da mala" to "trabalhando", "Conferir os endereços" to "trabalhando")),
        ag("downloads", "Arrumar os downloads", "anil", "rodando", 52, "run" to "run_downloads", "oficio" to "chaleira", "ultima" to System.currentTimeMillis() - 42 * 60_000L, "etapa" to etapa("terminal", "os repetidos", 1)),
        ag("pousadas", "Pousadas em Paraty", "anil", "rodando", 6, "run" to "run_pousadas", "oficio" to "chaleira", "pedidos" to listOf(objeto("id" to "p1", "comando" to EMAIL, "motivo" to "Mandar este e-mail")), "aprovar" to true),
        ag("extrato", "Baixar o extrato", "ceu", "falhou", 9, "resultado" to "O banco pediu login de novo", "modelo" to "Claude Sonnet 5.6"),
        ag("fretado", "Planilha do fretado", "mostarda", "pronto", 17, "resultado" to "Planilha pronta, com um mês por aba. Deu 18,40 por dia, em média.", "modelo" to "Claude Sonnet 5.6"),
        ag("academia", "Achar horário na academia", "coral", "pronto", 40, "resultado" to "Abre às 6h de segunda a sexta e às 8h no sábado. Domingo não abre.", "modelo" to "Claude Haiku 5.5", "fim" to System.currentTimeMillis() - 3 * 3600_000L),
    ).associateBy { it["id"] as String }
    private val IDEIAS = listOf(objeto("id" to "seguro", "titulo" to "Comparar o seguro do carro", "texto" to "Comparar o seguro do carro", "porque" to "Vence em março. Você anotou no domingo.", "de" to "dono", "criada" to 4, "oficio" to "luneta"),
        objeto("id" to "luz", "titulo" to "Avisar quando a luz passar da média", "texto" to "Avisar quando a luz passar da média", "porque" to "A de janeiro veio 24 reais acima das três últimas.", "de" to "rami", "criada" to 3, "oficio" to "barras"),
        objeto("id" to "notas", "titulo" to "Juntar as notas repetidas", "texto" to "Juntar as notas repetidas", "porque" to "Achei três pares com o mesmo assunto.", "de" to "rami", "criada" to 2, "oficio" to "datilo"),
        objeto("id" to "capa2", "titulo" to "Capa do álbum da viagem", "texto" to "Capa do álbum da viagem", "porque" to "Com as fotos do centro de Paraty.", "de" to "dono", "criada" to 1, "oficio" to "lapis")).associateBy { it.id }
    private class Cena(val limite: Int, val ideias: List<String>, val quem: List<String>)
    private val CENAS = mapOf(
        "plantao" to Cena(5, IDEIAS.keys.toList(), listOf("testes", "video", "internet", "lembrete", "vagas", "pousadas", "extrato", "fretado", "academia")),
        "parado" to Cena(5, listOf("luz"), listOf("downloads", "pousadas", "extrato", "fretado")), "vazio" to Cena(4, emptyList(), emptyList()),
        "muitos" to Cena(8, IDEIAS.keys.toList(), listOf("testes", "video", "aulas", "internet", "lembrete", "vagas", "guia", "capa", "downloads", "pousadas", "extrato", "fretado", "academia")))
    /** O que GET /api/hermes/agentes responderia. */
    fun lista(cena: String): JsonObject { val c = CENAS.getValue(cena); val a = agentes(); return objeto("agentes" to c.quem.map { id -> objeto(*a.getValue(id).toList().toTypedArray()) }, "ideias" to c.ideias.map { IDEIAS.getValue(it) }, "limite" to c.limite) }
    fun ficha(id: String): JsonObject? = agentes()[id]?.let { objeto("agente" to objeto(*it.toList().toTypedArray())) }
}
