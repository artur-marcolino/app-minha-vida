package app.minhavida.nucleo

import kotlinx.serialization.json.*

/*
 * Merge de 3 vias: tradução de src/shared/merge3.ts. As duas versões têm de dar o mesmo resultado,
 * porque o mesmo documento passa pelas duas; MergeTest confere com casos gerados pelo original.
 * Aqui null (do Kotlin) é o "undefined" do JavaScript.
 */
data class Contexto(val mod: String? = null, /** não se sabe como estava antes */ val semBase: Boolean = false)

private val CONJUNTOS = setOf("h", "skip", "tags", "days")
private val CONTADORES = setOf("n", "t", "nw", "rv", "rok", "ry", "ryok")

private fun numeroDe(v: JsonElement?): Double? = (v as? JsonPrimitive)?.takeIf { it !is JsonNull && !it.isString && it.booleanOrNull == null }?.doubleOrNull?.takeIf { it.isFinite() }
private fun simples(v: JsonElement) = v is JsonPrimitive
private fun idDe(v: JsonElement?): String? {
    val p = (v as? JsonObject)?.get("id") as? JsonPrimitive ?: return null
    return if (p is JsonNull || (!p.isString && p.booleanOrNull != null)) null else p.content
}
/** Representação única de um valor simples (1 e 1.0 são o mesmo número). */
private fun chave(v: JsonElement): String {
    val p = v as JsonPrimitive
    return when {
        p is JsonNull -> "0"
        p.isString -> "s" + p.content
        p.booleanOrNull != null -> "b" + p.content
        else -> "n" + (numeroDe(p) ?: return "0")
    }
}

fun igual(a: JsonElement?, b: JsonElement?): Boolean {
    if (a === b) return true
    if (a is JsonArray || b is JsonArray) {
        if (a !is JsonArray || b !is JsonArray || a.size != b.size) return false
        return a.indices.all { igual(a[it], b[it]) }
    }
    if (a is JsonObject || b is JsonObject) {
        if (a !is JsonObject || b !is JsonObject || a.size != b.size) return false
        return a.all { (k, v) -> igual(v, b[k]) } // como no original: campo nulo e campo ausente se equivalem
    }
    return chave(a ?: JsonNull) == chave(b ?: JsonNull)
}

fun merge3(b: JsonElement?, m: JsonElement?, t: JsonElement?, key: String? = null, cx: Contexto = Contexto()): JsonElement? {
    if (igual(m, b)) return t
    if (igual(t, b) || igual(m, t)) return m
    val nm = numeroDe(m); val nt = numeroDe(t)
    if (cx.mod == "revlog" && key != null && key in CONTADORES && nm != null && nt != null && (b == null || numeroDe(b) != null)) {
        val base = numeroDe(b) ?: 0.0
        return numero(if (cx.semBase) maxOf(nm, nt) else base + (nm - base) + (nt - base))
    }
    if (m is JsonObject && t is JsonObject) {
        val bb = b as? JsonObject ?: JsonObject(emptyMap())
        val out = LinkedHashMap<String, JsonElement>()
        for (k in t.keys + m.keys) merge3(bb[k], m[k], t[k], k, cx)?.let { out[k] = it }
        return JsonObject(out)
    }
    if (m is JsonArray && t is JsonArray) {
        val bb: List<JsonElement> = b as? JsonArray ?: emptyList()
        val todos = m + t
        if (todos.all { idDe(it) != null }) {
            val mb = bb.mapNotNull { x -> idDe(x)?.let { it to x } }.toMap()
            val mm = m.associateBy { idDe(it)!! }
            val mt = t.associateBy { idDe(it)!! }
            val out = ArrayList<JsonElement>()
            for (x in t) {
                val id = idDe(x)!!
                if (id in mm) merge3(mb[id], mm[id], x, null, cx)?.let(out::add) else if (id !in mb) out.add(x)
            }
            for (x in m) {
                val id = idDe(x)!!
                if (id !in mt && (id !in mb || !igual(x, mb[id]))) out.add(x)
            }
            return JsonArray(out)
        }
        if (todos.all(::simples)) {
            if (key != null && key in CONJUNTOS) {
                val bs = bb.filter(::simples).map(::chave).toSet(); val ms = m.map(::chave).toSet(); val ts = t.map(::chave).toSet()
                return JsonArray(t.filter { chave(it) !in bs || chave(it) in ms } + m.filter { chave(it) !in bs && chave(it) !in ts })
            }
            val mesmoTamanho = m.size == t.size && (b !is JsonArray || b.size == m.size)
            if (mesmoTamanho && key == "a" && cx.mod == "revlog" && todos.all { numeroDe(it) != null }) {
                return JsonArray(m.indices.map { i ->
                    val v = numeroDe(m[i])!!; val tv = numeroDe(t[i])!!; val bv = numeroDe(bb.getOrNull(i)) ?: 0.0
                    numero(if (cx.semBase) maxOf(v, tv) else bv + (v - bv) + (tv - bv))
                })
            }
            if (mesmoTamanho && key == "sk" && b is JsonArray) return JsonArray(m.indices.map { if (igual(m[it], bb[it])) t[it] else m[it] })
        }
    }
    return m
}
