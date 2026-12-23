package app.minhavida.nucleo

import kotlinx.serialization.json.*

/* O que as telas do ZZZ gravam. Recebem a lista do momento da gravação e preservam o que não conhecem. */

/** Troca o item, ou cria com `novo` se ainda não existe. */
private fun List<JsonObject>.trocar(id: String, novo: () -> JsonObject, f: (JsonObject) -> JsonObject): List<JsonObject> = if (any { it.id == id }) map { if (it.id == id) f(it) else it } else this + f(novo())

fun zzzMudarCfg(l: List<JsonObject>, agora: Long, f: (JsonObject) -> JsonObject): List<JsonObject> = l.trocar("cfg", { zzzCfgNova(agora) }, f)
fun zzzMudarGacha(l: List<JsonObject>, agora: Long, f: (JsonObject) -> JsonObject): List<JsonObject> = zzzMudarCfg(l, agora) { it.com("gacha" to f(it["gacha"].obj() ?: JsonObject(emptyMap()))) }

fun zzzPorBateria(l: List<JsonObject>, valor: Int, agora: Long): List<JsonObject> = zzzMudarCfg(l, agora) { it.com("bat" to valor.coerceIn(0, 240), "batAt" to agora) }
/** Gasta ou ganha a partir do valor de agora, não do que estava guardado. */
fun zzzSomarBateria(l: List<JsonObject>, delta: Int, regras: JsonObject, agora: Long): List<JsonObject> = zzzMudarCfg(l, agora) { it.com("bat" to (zzzBateria(it, regras, agora).atual + delta).coerceIn(0, 240), "batAt" to agora) }

fun zzzDiaria(cfg: JsonObject, k: String, hoje: String): Boolean = cfg["dailyHoje"].obj()?.let { it.txt("dt") == hoje && it.sim(k) } ?: false
fun zzzMarcarDiaria(l: List<JsonObject>, k: String, feita: Boolean, hoje: String, agora: Long): List<JsonObject> = zzzMudarCfg(l, agora) {
    val d = it["dailyHoje"].obj()?.takeIf { d -> d.txt("dt") == hoje } ?: objeto("dt" to hoje, "cafe" to false, "vhs" to false, "scratch" to false)
    it.com("dailyHoje" to d.com(k to feita))
}
fun zzzMarcarCacas(l: List<JsonObject>, n: Int, semanal: Long, agora: Long): List<JsonObject> = zzzMudarCfg(l, agora) { it.com("nhWk" to semanal.toString(), "nhDone" to n.coerceIn(0, 3)) }

data class ZzzFormAgente(val tem: Boolean, val lv: Int, val promo: Int, val mind: Int, val nucleo: Int, val sk: List<Int>, val motor: Int, val motorLv: Int, val motorRef: Int, val d4: Int, val d2: Int, val d4g: Int, val d2g: Int, val prontos: Boolean) {
    companion object { fun de(r: ZzzRegAgente) = ZzzFormAgente(r.tem, r.lv, r.promo ?: zzzPromo(r.lv - 1), r.mind, r.nucleo, r.sk, r.motor, r.motorLv, r.motorRef, r.d4, r.d2, r.d4g, r.d2g, r.discosProntos) }
}
/** Agente que veio da HoYoLAB: só as metas de discos mudam aqui; o resto é da conta. */
fun zzzSalvarAgente(l: List<JsonObject>, id: Int, f: ZzzFormAgente): List<JsonObject> {
    val metas = arrayOf<Pair<String, Any?>>("d4g" to f.d4g, "d2g" to f.d2g, "dst" to if (f.prontos) "pronto" else "andamento")
    if (l.any { it.id == "ag:$id" && ZzzRegAgente(it).daConta }) return l.map { if (it.id == "ag:$id") it.com(*metas) else it }
    val lv = f.lv.coerceIn(1, 60); val wlv = f.motorLv.coerceIn(1, 60); val wref = f.motorRef.coerceIn(1, 5)
    val r = l.trocar("ag:$id", { objeto("id" to "ag:$id", "tipo" to "ag", "aid" to id) }) {
        it.com("owned" to f.tem, "lv" to lv, "promo" to f.promo.coerceIn(0, 5), "mind" to f.mind.coerceIn(0, 6), "core" to f.nucleo.coerceIn(0, 6), "sk" to List(5) { i -> (f.sk.getOrNull(i) ?: 1).coerceIn(1, 12) },
            "wid" to f.motor, "wlv" to wlv, "wref" to wref, "d4" to f.d4, "d2" to f.d2, *metas)
    }
    if (!f.tem || f.motor == 0) return r
    // motor equipado passa a constar no inventário, com o maior nível e refinamento já vistos
    return r.trocar("wp:${f.motor}", { objeto("id" to "wp:${f.motor}", "tipo" to "wp", "wid" to f.motor, "owned" to true, "lv" to wlv, "ref" to wref, "qty" to 1) }) { it.com("owned" to true, "lv" to maxOf(wlv, it.int("lv")), "ref" to maxOf(wref, it.int("ref"))) }
}
fun zzzSalvarMotor(l: List<JsonObject>, id: Int, tem: Boolean, lv: Int, ref: Int, qtd: Int): List<JsonObject> = l.trocar("wp:$id", { objeto("id" to "wp:$id", "tipo" to "wp", "wid" to id) }) { it.com("owned" to tem, "lv" to lv.coerceIn(1, 60), "ref" to ref.coerceIn(1, 5), "qty" to qtd.coerceIn(1, 20)) }
fun zzzSalvarEquipe(l: List<JsonObject>, id: String, nome: String, ags: List<Int>, bb: Int, a: ZzzAlvos): List<JsonObject> = l.trocar(id, { objeto("id" to id, "tipo" to "tm") }) {
    it.com("nome" to nome.trim().take(50), "ags" to ags.filter { x -> x > 0 }.distinct().take(3), "bb" to bb, "alvos" to objeto("lv" to a.lv.coerceIn(1, 60), "sk" to a.sk.coerceIn(1, 12), "core" to a.nucleo.coerceIn(0, 6), "wlv" to a.motorLv.coerceIn(1, 60)))
}
/** O mesmo item já desejado só troca a prioridade e a observação. */
fun zzzDesejar(l: List<JsonObject>, tipo: String, item: Int, prio: Int, nota: String, agora: Long, novo: String = novoId()): List<JsonObject> = zzzMudarCfg(l, agora) { c ->
    val w = c["wish"].lista().orEmpty().filterIsInstance<JsonObject>(); val n = nota.trim().take(60)
    c.com("wish" to if (w.any { it.txt("tipo") == tipo && it.int("itemId") == item }) w.map { if (it.txt("tipo") == tipo && it.int("itemId") == item) it.com("prio" to prio, "nota" to n) else it } else w + objeto("id" to novo, "tipo" to tipo, "itemId" to item, "prio" to prio, "nota" to n))
}
fun zzzMudarDesejos(l: List<JsonObject>, agora: Long, f: (List<JsonObject>) -> List<JsonObject>): List<JsonObject> = zzzMudarCfg(l, agora) { it.com("wish" to f(it["wish"].lista().orEmpty().filterIsInstance<JsonObject>())) }
/** Só os materiais tocados mudam; 0 tira da lista. */
fun zzzSalvarInventario(l: List<JsonObject>, novos: Map<Int, Long>, agora: Long): List<JsonObject> = zzzMudarCfg(l, agora) { c -> c.com("inv" to (c["inv"].obj() ?: JsonObject(emptyMap())).com(*novos.map { (k, v) -> k.toString() to v.takeIf { it > 0 } }.toTypedArray())) }
