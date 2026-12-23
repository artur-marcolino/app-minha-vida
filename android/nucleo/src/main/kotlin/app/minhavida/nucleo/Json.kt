package app.minhavida.nucleo

import kotlinx.serialization.json.*

/** O app inteiro usa este leitor. Os itens ficam como JsonObject: campo que o app não conhece volta intacto ao servidor. */
val J = Json { ignoreUnknownKeys = true; isLenient = false; explicitNulls = true }

fun lerJson(s: String): JsonElement = J.parseToJsonElement(s)
fun JsonElement?.obj(): JsonObject? = this as? JsonObject
fun JsonElement?.lista(): JsonArray? = this as? JsonArray

fun JsonObject.txt(k: String): String = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content ?: ""
fun JsonObject.num(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toDoubleOrNull()?.takeIf { it.isFinite() }
fun JsonObject.int(k: String, padrao: Int = 0): Int = num(k)?.toInt() ?: padrao
fun JsonObject.longo(k: String, padrao: Long = 0): Long = num(k)?.toLong() ?: padrao

/** Verdadeiro como no JavaScript: true, número diferente de 0, texto não vazio, objeto ou lista. */
fun JsonObject.sim(k: String): Boolean = verdadeiro(this[k])
fun verdadeiro(v: JsonElement?): Boolean = when (v) {
    null, JsonNull -> false
    is JsonObject, is JsonArray -> true
    is JsonPrimitive -> if (v.isString) v.content.isNotEmpty() else v.booleanOrNull ?: (v.doubleOrNull?.let { it != 0.0 && !it.isNaN() } ?: false)
}

/** Cópia com campos trocados; valor null tira o campo. */
fun JsonObject.com(vararg campos: Pair<String, Any?>): JsonObject {
    val m = LinkedHashMap(this)
    for ((k, v) in campos) if (v == null) m.remove(k) else m[k] = json(v)
    return JsonObject(m)
}
fun objeto(vararg campos: Pair<String, Any?>): JsonObject = JsonObject(emptyMap()).com(*campos)

fun json(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is JsonElement -> v
    is String -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is Double -> numero(v)
    is Float -> numero(v.toDouble())
    is Number -> JsonPrimitive(v)
    is Map<*, *> -> JsonObject(v.entries.associate { it.key.toString() to json(it.value) })
    is Iterable<*> -> JsonArray(v.map(::json))
    else -> error("não sei gravar ${v::class.simpleName}")
}

/** Número escrito como o JavaScript escreveria: 12 e não 12.0. */
fun numero(d: Double): JsonPrimitive =
    if (!d.isFinite()) JsonNull else if (d == Math.rint(d) && Math.abs(d) < 9e15) JsonPrimitive(d.toLong()) else JsonPrimitive(d)

val JsonObject.id: String get() = txt("id")

/** Id novo, no mesmo formato do app web: tempo em base 36 + acaso. */
fun novoId(): String = System.currentTimeMillis().toString(36) + (1..6).map { "0123456789abcdefghijklmnopqrstuvwxyz".random() }.joinToString("")
