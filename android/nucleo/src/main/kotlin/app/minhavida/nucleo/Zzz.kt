package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.OffsetDateTime

/* Zenless Zone Zero: o catálogo do jogo (public/zzz) e a leitura do módulo "zzz" (docs/DADOS.md). As contas estão em ZzzContas.kt. */

typealias ZzzCusto = Map<Int, Double>

class ZzzAdicional(val texto: String, val mesmoEl: Boolean, val mesmaFac: Boolean, val esps: List<Int>, val els: List<Int>)
class ZzzAgente(val id: Int, val nome: String, val en: String, val rank: String, val el: Int, val elEsp: String, val esp: Int, val fac: Int, val motorSig: Int,
    val adicional: ZzzAdicional?, val promocao: List<ZzzCusto>, val habilidade: List<ZzzCusto>, val nucleo: List<ZzzCusto>, val icone: String, val retrato: String)
class ZzzMotor(val id: Int, val nome: String, val en: String, val rank: String, val esp: Int, val atk: Int, val sub: String, val passiva: String, val passivaDesc: String, val promocao: List<ZzzCusto>, val icone: String)
class ZzzBangboo(val id: Int, val nome: String, val rank: String, val desc: String, val icone: String)
class ZzzDisco(val id: Int, val nome: String, val p2: String, val p4: String, val icone: String)
class ZzzMaterial(val id: Int, val nome: String, val rank: String, val icone: String)
class ZzzObtencao(val cat: String, val texto: String, val detalhe: String)
class ZzzTeto(val minIk: Int, val maxIk: Int, val nivelMax: Int, val patente: String)
/** De onde sai um material: o modo, o lugar e quanto custa. */
class ZzzFonte(val chave: String, val modo: String, val local: String, val dica: String, val bateria: Int, val bateriaExtra: Int, val rendimento: Double, val porTier: Map<String, Double>, val gratis: Int, val farmavel: Boolean, val chefe: String = "")
class ZzzFaixa(val exato: Int?, val min: Int?, val max: Int?, val fonte: String)
data class ZzzBanner(val id: String, val versao: String, val fase: String, val titulo: String, val inicio: String, val fim: String, val agentesS: List<Int>, val agentesA: List<Int>, val motoresS: List<Int>, val motoresA: List<Int>, val nota: String)
class ZzzEvento(val id: Int, val nome: String, val ini: Long, val fim: Long, val mono: Int, val got: Int) { val falta get() = maxOf(0, mono - got) }

private fun JsonObject?.objetos(k: String) = this?.get(k).lista().orEmpty().filterIsInstance<JsonObject>()
private fun JsonObject.inteiros(k: String): List<Int> = this[k].lista().orEmpty().mapNotNull { (it as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt() }
private fun custos(e: JsonElement?): List<ZzzCusto> = e.lista().orEmpty().map { c -> c.obj().orEmpty().mapNotNull { (k, v) -> k.toIntOrNull()?.let { id -> (v as? JsonPrimitive)?.doubleOrNull?.let { id to it } } }.toMap() }
/** Data ISO com fuso ("...-05:00" ou "...Z") em milissegundos; null se não der para ler. */
fun zzzInstante(s: String): Long? = if (s.isEmpty()) null else runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()

/** Tudo o que vem de public/zzz. Lido uma vez, em segundo plano. */
class ZzzCatalogo(dados: JsonObject, val regras: JsonObject, banners: JsonArray, farm: JsonObject, obtencao: JsonObject) {
    val versao = dados.txt("versao")
    val elementos = dados["elementos"].obj().orEmpty().map { (k, v) -> k.toInt() to v.jsonObject.txt("nome") }.toMap()
    val especialidades = dados["especialidades"].obj().orEmpty().map { (k, v) -> k.toInt() to v.jsonObject.txt("nome") }.toMap()
    val faccoes = dados["faccoes"].obj().orEmpty().map { (k, v) -> k.toInt() to v.jsonObject.txt("nome") }.toMap()
    val expAgente = dados["expAgente"].lista().orEmpty().map { it.jsonPrimitive.double }
    val expMotor = dados["expMotor"].obj().orEmpty().mapValues { (_, v) -> v.jsonArray.map { it.jsonPrimitive.double } }
    val agentes = dados.objetos("agentes").map { a ->
        val c = a["adicional"].obj()
        ZzzAgente(a.int("id"), a.txt("nome"), a.txt("en"), a.txt("rank"), a.int("el"), a.txt("elEsp"), a.int("esp"), a.int("fac"), a.int("motorSig"),
            c?.let { ZzzAdicional(it.txt("texto"), it.sim("sameEl"), it.sim("sameFac"), it.inteiros("esps"), it.inteiros("els")) },
            custos(a["promocao"]), custos(a["skillCustos"]), custos(a["core"]), a.txt("icone"), a.txt("retrato").ifEmpty { a.txt("icone") })
    }
    val motores = dados.objetos("motores").map { w -> val p = w["passiva"].obj(); ZzzMotor(w.int("id"), w.txt("nome"), w.txt("en"), w.txt("rank"), w.int("esp"), w.int("atk"), w.txt("sub"), p?.txt("nome") ?: "", p?.txt("desc") ?: "", custos(w["promocao"]), w.txt("icone")) }
    val bangboos = dados.objetos("bangboos").map { ZzzBangboo(it.int("id"), it.txt("nome"), it.txt("rank"), it.txt("desc"), it.txt("icone")) }
    val discos = dados.objetos("discos").map { ZzzDisco(it.int("id"), it.txt("nome"), it.txt("p2"), it.txt("p4"), it.txt("icone")) }
    val materiais = dados["materiais"].obj().orEmpty().map { (k, v) -> val m = v.jsonObject; k.toInt() to ZzzMaterial(k.toInt(), m.txt("nome"), m.txt("rank"), m.txt("icone")) }.toMap()
    val agente = agentes.associateBy { it.id }
    val motor = motores.associateBy { it.id }
    val bangboo = bangboos.associateBy { it.id }
    val disco = discos.associateBy { it.id }
    val obtencao = obtencao.map { (k, v) -> k.toInt() to v.jsonObject.let { ZzzObtencao(it.txt("cat"), it.txt("texto"), it.txt("detalhe")) } }.toMap()
    val banners = banners.filterIsInstance<JsonObject>().map(::zzzBanner)
    val tetos = regras.objetos("tetoNivelInterKnot").map { ZzzTeto(it.int("minIk"), it.int("maxIk"), it.int("nivelMax"), it.txt("patente")) }
    val expPorItem = regras["expPorItem"].obj().orEmpty().map { (k, v) -> k.toInt() to v.jsonPrimitive.double }.toMap()
    private val fontes = farm["fontes"].obj().orEmpty().mapValues { (k, v) -> val f = v.jsonObject
        ZzzFonte(k, f.txt("modo"), f.txt("local"), f.txt("dica"), f.int("bateria"), f.int("bateriaExtra"), f.num("rendimento") ?: 0.0, f["rendimentoPorTier"].obj().orEmpty().mapValues { it.value.jsonPrimitive.double }, f.int("gratisPorSemana"), f["farmavel"] != JsonPrimitive(false)) }
    private val faixas = farm.objetos("porFaixaId").map { ZzzFaixa(it.num("exato")?.toInt(), it.num("min")?.toInt(), it.num("max")?.toInt(), it.txt("fonte")) }
    private val chefes = farm["chefes"].obj().orEmpty().mapValues { it.value.jsonPrimitive.content }

    /** Onde se consegue este material. */
    fun fonte(id: Int): ZzzFonte? = faixas.find { it.exato == id || (it.min != null && id >= it.min && id <= (it.max ?: 0)) }?.let { fontes[it.fonte] }
        ?.let { f -> ZzzFonte(f.chave, f.modo, f.local, f.dica, f.bateria, f.bateriaExtra, f.rendimento, f.porTier, f.gratis, f.farmavel, chefes[id.toString()] ?: "") }

    companion object {
        /** ler devolve o texto de "dados.json", "regras.json"... */
        fun de(ler: (String) -> String) = ZzzCatalogo(lerJson(ler("dados.json")).jsonObject, lerJson(ler("regras.json")).jsonObject, lerJson(ler("banners.json")).jsonArray, lerJson(ler("farm.json")).jsonObject, lerJson(ler("motores-obtencao.json")).jsonObject)
    }
}

private fun zzzBanner(b: JsonObject) = ZzzBanner(b.txt("id"), b.txt("versao"), b.txt("fase"), b.txt("titulo"), b.txt("inicio"), b.txt("fim"), b.inteiros("agentesS"), b.inteiros("agentesA"), b.inteiros("motoresS"), b.inteiros("motoresA"), b.txt("nota"))

/** O agente como está na conta. */
class ZzzRegAgente(val o: JsonObject?, motorPadrao: Int = 0) {
    val tem = o?.sim("owned") == true
    val lv = naoZero("lv", 1); val promo = o?.num("promo")?.toInt(); val mind = o?.int("mind") ?: 0; val nucleo = o?.int("core") ?: 0
    val sk: List<Int> = o?.get("sk").lista()?.map { (it as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 1 } ?: List(5) { 1 }
    val motor = if (o == null) motorPadrao else o.int("wid"); val motorLv = naoZero("wlv", 1); val motorRef = naoZero("wref", 1)
    val d4 = o?.int("d4") ?: 0; val d2 = o?.int("d2") ?: 0; val d4g = o?.int("d4g") ?: 0; val d2g = o?.int("d2g") ?: 0
    val discosProntos = o?.txt("dst") == "pronto"
    /** Veio da HoYoLAB: nível, habilidades, núcleo, motor e discos em uso ficam travados. */
    val daConta = tem && o?.txt("src") == "hoyolab"
    val lidoEm = o?.longo("detAt") ?: 0L
    private fun naoZero(k: String, p: Int) = o?.int(k)?.takeIf { it != 0 } ?: p
}
class ZzzAlvos(val lv: Int, val sk: Int, val nucleo: Int, val motorLv: Int)
class ZzzEquipe(val o: JsonObject, teto: Int) {
    val id = o.id; val nome = o.txt("nome"); val agentes = o.inteiros("ags"); val bangboo = o.int("bb"); val daConta = o.txt("src") == "hoyolab"
    val alvos = o["alvos"].obj()?.let { ZzzAlvos(it.int("lv"), it.num("sk")?.toInt() ?: 11, it.num("core")?.toInt() ?: 6, it.int("wlv")) } ?: ZzzAlvos(teto, 11, 6, teto)
}
class ZzzPuxada(val id: String, val canal: Int, val rank: String, val nome: String, val quando: String, val item: Int, val tipo: String)
class ZzzDesejo(val id: String, val tipo: String, val item: Int, val prio: Int, val nota: String)

fun zzzCfgNova(agora: Long): JsonObject = objeto("id" to "cfg", "interKnot" to 50, "uid" to "", "bat" to 180, "batAt" to agora, "cafe" to true, "syncAt" to 0, "syncErr" to "",
    "gacha" to objeto("poly" to 0, "tapes" to 0, "pity" to 0, "guar" to false, "pityW" to 0, "guarW" to false, "alvo" to ""), "wish" to emptyList<Any>(), "inv" to objeto(), "pulls" to emptyList<Any>())

/** O módulo "zzz" pronto para consultar. */
class ZzzConta(val itens: List<JsonObject>, agora: Long = System.currentTimeMillis()) {
    private val porId = itens.associateBy { it.id }
    val cfg: JsonObject = porId["cfg"] ?: zzzCfgNova(agora)
    val cal: JsonObject? = porId["cal"]
    val gacha: JsonObject = cfg["gacha"].obj() ?: JsonObject(emptyMap())
    val interKnot = cfg.int("interKnot").takeIf { it != 0 } ?: 50
    val sincronizada = cfg.longo("syncAt") > 0
    val inventario: Map<Int, Double> = cfg["inv"].obj().orEmpty().mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to ((v as? JsonPrimitive)?.doubleOrNull ?: 0.0) } }.toMap()
    fun reg(agente: Int): JsonObject? = porId["ag:$agente"]
    fun agente(id: Int) = ZzzRegAgente(reg(id))
    fun motor(id: Int): JsonObject? = porId["wp:$id"]
    fun bangboo(id: Int): JsonObject? = porId["bb:$id"]
    fun temMotor(id: Int) = motor(id)?.sim("owned") == true
    fun temBangboo(id: Int) = bangboo(id)?.sim("owned") == true
    fun equipes(teto: Int) = itens.filter { it.txt("tipo") == "tm" }.map { ZzzEquipe(it, teto) }
    val meusAgentes: List<Int> = itens.filter { it.txt("tipo") == "ag" && it.sim("owned") }.map { it.int("aid") }
    val puxadas by lazy { cfg.objetos("pulls").map { ZzzPuxada(it.id, it.int("tp"), it.txt("rk"), it.txt("nm"), it.txt("tm"), it.int("itemId"), it.txt("itemType")) } }
    val desejos by lazy { cfg.objetos("wish").map { ZzzDesejo(it.id, it.txt("tipo"), it.int("itemId"), it.int("prio").takeIf { p -> p != 0 } ?: 2, it.txt("nota")) }.sortedBy { it.prio } }
    val eventos by lazy { cal.objetos("eventos").mapNotNull { e -> zzzInstante(e.txt("fim"))?.let { fim -> ZzzEvento(e.int("id"), e.txt("nome"), zzzInstante(e.txt("ini")) ?: 0, fim, e.int("mono"), e.int("got")) } } }
    fun nome(id: Int, c: ZzzCatalogo) = c.agente[id]?.nome ?: c.motor[id]?.nome ?: cal?.get("nomes").obj()?.txt(id.toString())?.ifEmpty { null } ?: "#$id"
    /** Os banners da conta, quando já sincronizou; senão os do catálogo. */
    fun banners(c: ZzzCatalogo): List<ZzzBanner> {
        val l = cal.objetos("banners"); if (l.isEmpty()) return c.banners
        val notas = c.banners.filter { it.nota.isNotEmpty() }.flatMap { b -> b.agentesS.map { it to b.nota } }.toMap()
        return l.map { o ->
            val b = zzzBanner(o); val s = b.agentesS.firstOrNull() ?: 0; val ag = c.agente[s]
            b.copy(titulo = ag?.nome ?: b.titulo.ifEmpty { nome(s, c) }, motoresS = if (ag != null && ag.motorSig != 0 && ag.motorSig in o.inteiros("wS")) listOf(ag.motorSig) else b.motoresS, nota = notas[s] ?: "")
        }
    }
}
