package app.minhavida.novo.financas

import app.minhavida.nucleo.*
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/**
 * Dados inventados: menos de quatro meses de banco, um gasto sem lugar e a recarga no último dia útil.
 * hoje: 23/12/2026, o relógio parado das fotos. As mesmas listas servem ao roteiro do emulador (escreva-as pela API).
 */
class CenaDeFinancas(private val hoje: LocalDate = LocalDate.of(2026, 12, 23), private val inicio: LocalDate = LocalDate.of(2026, 9, 9)) {
    private val h = hoje.iso
    private class F(val id: String, val nome: String, val banco: String, val v: Double, val dia: Int, val cat: String)
    private val fixos = listOf(F("aluguel", "Aluguel", "PIX IMOBILIARIA CASA BOA", 1450.0, 10, "Moradia"), F("condominio", "Condomínio", "BOLETO COND EDIFICIO SOL", 325.5, 10, "Moradia"), F("energia", "Energia", "DEB AUT ENERGIA", 118.9, 15, "Contas"), F("internet", "Internet", "DEB AUT INTERNET FIBRA", 99.9, 12, "Contas"), F("celular", "Celular", "DEB AUT CELULAR", 45.0, 20, "Contas"),
        F("video", "Streaming de vídeo", "STREAMING VIDEO", 39.9, 5, "Assinaturas"), F("musica", "Streaming de música", "MUSICA MENSAL", 21.9, 8, "Assinaturas"), F("ia", "Inteligência artificial", "IA ASSINATURA", 84.0, 14, "Assinaturas"), F("academia", "Academia", "ACADEMIA CENTRAL", 119.9, 5, "Saúde"), F("estacionamento", "Estacionamento", "ESTACIONAMENTO CENTRAL", 260.0, 3, "Transporte"))
    private fun meses() = generateSequence(inicio.mes) { somaMes(it, 1) }.takeWhile { it <= hoje.mes }.toList()
    private var n = 0
    private fun banco(dia: String, desc: String, v: Double, cat: String, tipo: String = "out") = if (dia < inicio.iso || dia > h) null else { n++; objeto("id" to "t$n", "type" to tipo, "desc" to desc, "amount" to v, "cat" to cat, "date" to dia, "imp" to "p:cena-$n", "bank" to "Banco Teste") }

    fun tx(vezes: Double = 1.0): List<JsonObject> = buildList { n = 0; val corridas = listOf(18.4, 23.9, 15.7, 31.2, 19.8, 26.5, 17.3, 22.6, 29.4); val mercado = listOf(86.3, 142.7, 64.9, 118.2, 97.4); val fora = listOf(38.5, 24.9, 61.8, 33.2, 47.6, 19.9)
        meses().forEachIndexed { i, m -> fun d(x: Int) = diaNoMes(m, x)
            val peso = listOf(1.0, .92, 1.08, 1.34)[i % 4] * vezes
            add(banco(d(7), "SALARIO EMPRESA TESTE", 4200.0 * (if (vezes > 1) 6.8 else 1.0), "Salário", "in")); for (f in fixos) add(banco(d(f.dia), f.banco, f.v, f.cat))
            corridas.forEachIndexed { k, v -> add(banco(d(2 + k * 3), "CORRIDA APP $k", cent(v * peso), "Transporte")) }; mercado.forEachIndexed { k, v -> add(banco(d(3 + k * 5), "MERCADO BOA PRACA", cent(v * peso), "Mercado")) }; fora.forEachIndexed { k, v -> add(banco(d(4 + k * 4), listOf("PIZZARIA DO LARGO", "PADARIA NOVA", "ENTREGA DE COMIDA")[k % 3], cent(v * peso), "Restaurantes")) }
            add(banco(d(11), "FARMACIA SAUDE", cent(42.6 * peso), "Saúde")); add(banco(d(18), "CINEMA CENTRO", cent(58.0 * peso), "Lazer")); add(banco(d(21), "BAR DA ESQUINA JOGOS", cent(49.0 * peso), "Lazer")); add(banco(d(17), "LJ G JOGOS ONLINE", 27.9, "Outros")); add(banco(d(6), "PAGAMENTO FATURA CARTAO", 812.4, TRANSF))
        }
        add(banco("2026-10-19", "TENIS ESPORTIVO", 289.9, "Compras")); add(banco("2026-11-27", "MOCHILA", 189.9, "Compras")); add(banco("2026-12-12", "PRESENTE DE NATAL", 164.0, "Compras")); add(banco("2026-12-01", "APLICACAO CDB", 300.0, TRANSF))
        if (hoje.iso >= "2026-12-19") add(objeto("id" to "mao1", "type" to "out", "desc" to "Feira", "amount" to 27.0, "cat" to "Mercado", "date" to "2026-12-19"))
    }.filterNotNull()
    fun bills() = fixos.map { f -> objeto("id" to f.id, "name" to f.nome, "amount" to f.v, "day" to f.dia, "cat" to f.cat, "paid" to JsonObject(emptyMap()), "chaves" to mapOf(chaveDescricao(f.banco) to 1)) }
    fun anuais() = listOf(objeto("id" to "seguro", "name" to "Seguro do notebook", "amount" to 240.0, "day" to 18, "cat" to "Contas", "cada" to "ano", "quando" to 3, "paid" to JsonObject(emptyMap())), objeto("id" to "jornal", "name" to "Jornal", "amount" to 19.9, "day" to 9, "cat" to "Assinaturas", "ate" to "2026-10", "paid" to JsonObject(emptyMap())))
    fun ajustesDoVr(mudar: Array<Pair<String, Any?>> = emptyArray()) = objeto("id" to "ajustes", "valor" to 1800, "recarga" to "util", "acumula" to true, "inicio" to "2026-11-30", "saldoEm" to "2026-12-01").com(*mudar)
    /** Do dia da recarga, 30/11, até hoje. ate: último dia registrado; peso: quanto gasta. */
    fun vr(ate: String = h, peso: Double = 1.13): List<JsonObject> = buildList { add(ajustesDoVr()); var d = "2026-11-30"; var k = 0; while (d <= ate) { val util = LocalDate.parse(d).dow in 1..5
        if (util) add(registroVr("v$k", cent((29.0 + (k * 7) % 9) * peso), d, "Almoço").com("origem" to "app")); if (k % 7 == 3) add(registroVr("m$k", cent((158.0 + k * 3) * peso), d, "Mercado")); if (k % 6 == 5) add(registroVr("e$k", cent((44.0 + k) * peso), d, "Entrega")); if (k % 5 == 1) add(registroVr("p$k", cent(17.5 * peso), d, "Padaria")); d = somaDias(d, 1); k++ } }
    fun bank(vararg mudar: Pair<String, Any?>): JsonObject = objeto("at" to 1798029600000L, "con" to listOf(mapOf("banco" to "Banco Teste", "status" to "UPDATED", "atualizadoEm" to "2026-12-23T12:20:00Z")), "items" to listOf(mapOf("id" to "c1", "nome" to "Conta Banco Teste", "tipo" to "conta", "final" to "0001", "saldo" to 1286.4), mapOf("id" to "k1", "nome" to "Cartão Banco Teste", "tipo" to "cartao", "final" to "0002", "saldo" to 934.7, "vencimento" to "2027-01-06", "limite" to 3000.0, "disponivel" to 2065.3)),
        "inv" to listOf(mapOf("id" to "i1", "nome" to "CDB Banco Teste", "tipo" to "Renda fixa", "sub" to "CDB", "taxa" to "105% do CDI", "idx" to "CDI", "pct" to 105, "valor" to 6240.35, "bruto" to 6318.2, "aplicado" to 5900.0, "ir" to 77.85, "iof" to 0, "compra" to "2026-04-14", "venc" to "2028-04-13", "em" to "2026-12-22", "liq" to "2026-12-22", "r1" to 1.04, "r12" to 13.2), mapOf("id" to "i2", "nome" to "LCI Banco Teste", "tipo" to "Renda fixa", "sub" to "LCI", "taxa" to "92% do CDI", "idx" to "CDI", "pct" to 92, "isento" to true, "valor" to 3105.9, "bruto" to 3105.9, "aplicado" to 3000.0, "compra" to "2026-08-20", "venc" to "2027-08-20", "em" to "2026-12-22", "liq" to "2027-05-20")),
        "fat" to listOf(mapOf("id" to "f1", "contaId" to "k1", "conta" to "Cartão Banco Teste", "venc" to "2026-12-06", "total" to 812.4, "pago" to 812.4), mapOf("id" to "f2", "contaId" to "k1", "conta" to "Cartão Banco Teste", "venc" to "2026-11-06", "total" to 744.1, "pago" to 744.1))).com(*mudar)
    /** O JSON que semear() espera, um campo por módulo. */
    fun json(tx: List<JsonObject> = tx(), bills: List<JsonObject> = bills(), fixos: List<JsonObject> = anuais(), vr: List<JsonObject> = vr(), ajustes: List<JsonObject> = emptyList()): String = objeto("tx" to tx, "bills" to bills, "fixos" to fixos, "vr" to vr, "ajustes" to ajustes).toString()
    companion object { const val TAXAS = """{"cdi":13.15,"cdiEm":"2026-12-22","selic":13.25,"ipca":4.4,"focus":{"selic":{"data":"2026-12-18","anos":{"2027":11.5,"2028":10.0,"2029":9.5,"2030":9.0}},"ipca":{"data":"2026-12-18","anos":{"2027":4.1,"2028":3.8,"2029":3.6,"2030":3.5}}}}""" }
}
