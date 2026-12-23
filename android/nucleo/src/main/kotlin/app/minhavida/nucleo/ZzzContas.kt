package app.minhavida.nucleo

import kotlinx.serialization.json.*
import java.time.*
import java.util.TreeMap
import kotlin.math.ceil
import kotlin.math.floor

/* As contas do ZZZ, iguais às de src/client/app/zzz.js (paridade em tools/paridade-zzz.mjs). */

private const val DIA = 86_400_000L
private fun dois(n: Number) = n.toString().padStart(2, '0')
private fun arredondar(d: Double) = floor(d + .5)
val ZZZ_NUCLEO = listOf("—", "A", "B", "C", "D", "E", "F")
val ZZZ_HABILIDADES = listOf("Básico", "Esquiva", "Assistência", "Especial", "Cadeia")
val ZZZ_CANAIS = mapOf(2001 to "Exclusivo", 3001 to "Motor", 1001 to "Estável", 5001 to "Bangboo")

fun zzzTeto(ik: Int, c: ZzzCatalogo): ZzzTeto { val n = ik.coerceIn(1, 60); return c.tetos.find { n in it.minIk..it.maxIk } ?: c.tetos.last() }
fun zzzPromo(lv: Int) = when { lv >= 50 -> 5; lv >= 40 -> 4; lv >= 30 -> 3; lv >= 20 -> 2; lv >= 10 -> 1; else -> 0 }

/** "02d 03h 04m" ou "03h 04m 05s". */
fun zzzFalta(ms: Long): String {
    if (ms <= 0) return "Encerrado"
    val s = ms / 1000; val d = s / 86400; val h = s % 86400 / 3600; val m = s % 3600 / 60
    return if (d > 0) "${d}d ${dois(h)}h ${dois(m)}m" else "${dois(h)}h ${dois(m)}m ${dois(s % 60)}s"
}

/* ---------- bateria ---------- */
class ZzzBateria(val atual: Int, val max: Int, val cheiaEm: Long, val faltaMs: Long, val daConta: Boolean, val nota: JsonObject?)
fun zzzBateria(cfg: JsonObject, regras: JsonObject, agora: Long): ZzzBateria {
    val r = regras["bateria"].obj()
    val max = r?.int("maximo")?.takeIf { it != 0 } ?: 240; val porPonto = (r?.int("recargaMinutos")?.takeIf { it != 0 } ?: 6) * 60L
    val base = cfg.longo("batAt").takeIf { it != 0L } ?: agora
    val nota = cfg["syncNote"].obj()
    if (nota != null && nota.longo("at") >= base) {
        val resta = maxOf(0, nota.longo("restoreSec") - maxOf(0, Math.floorDiv(agora - nota.longo("at"), 1000L)))
        val atual = if (resta <= 0) max else maxOf(0, max - ceil(resta.toDouble() / porPonto).toInt())
        return ZzzBateria(atual, max, agora + resta * 1000, resta * 1000, true, nota)
    }
    val passou = maxOf(0, agora - base); val ms = porPonto * 1000
    val atual = (cfg.longo("bat") + passou / ms).coerceIn(0, max.toLong()).toInt()
    val falta = if (atual >= max) 0 else (max - atual) * ms - passou % ms
    return ZzzBateria(atual, max, agora + falta, falta, false, nota)
}
/** "cheia agora", "cheia 21:40", "cheia amanhã 03:58". */
fun zzzHoraCheia(em: Long, agora: Long, fuso: ZoneId = ZoneId.systemDefault()): String {
    if (em <= agora + 1000) return "cheia agora"
    val d = Instant.ofEpochMilli(em).atZone(fuso); val t = Instant.ofEpochMilli(agora).atZone(fuso)
    return (if (d.toLocalDate() == t.toLocalDate()) "cheia " else "cheia amanhã ") + "${dois(d.hour)}:${dois(d.minute)}"
}

/* ---------- resets ---------- */
data class ZzzResets(val diario: Long, val semanal: Long, val shiyu: Long, val deadly: Long, val daConta: Boolean)
fun zzzResets(regras: JsonObject, cal: JsonObject?, agora: Long): ZzzResets {
    val r = regras["reset"].obj() ?: JsonObject(emptyMap())
    val fuso = (r.num("utcOffsetHoras") ?: -5.0).times(3_600_000).toLong()
    val srv = agora + fuso; val dia0 = Math.floorDiv(srv, DIA) * DIA
    var d = dia0 + (r.num("diarioHoraServidor")?.toLong() ?: 4) * 3_600_000; if (d <= srv) d += DIA
    val dow = Math.floorMod(Math.floorDiv(srv, DIA) + 4, 7L); val alvo = r.num("semanalDiaSemana")?.toLong() ?: 1
    var w = dia0 + (alvo - dow + 7) % 7 * DIA + (r.num("semanalHoraServidor")?.toLong() ?: 4) * 3_600_000; if (w <= srv) w += 7 * DIA
    val semanal = w - fuso
    fun ciclo(ref: String, dias: Int): Long { val a = zzzInstante(ref) ?: return semanal; val passo = (if (dias == 0) 14 else dias) * DIA; return a + (Math.floorDiv(agora - a, passo) + 1) * passo }
    val t = cal?.get("temporadas").obj()
    fun fimDe(k: String) = zzzInstante(t?.get(k).obj()?.txt("fim") ?: "")?.takeIf { it > agora }
    val sh = fimDe("shiyu"); val da = fimDe("da")
    return ZzzResets(d - fuso, semanal, sh ?: ciclo(r.txt("shiyuReferenciaIso"), r.int("shiyuCicloDias")), da ?: ciclo(r.txt("deadlyAssaultReferenciaIso"), r.int("deadlyAssaultCicloDias")), sh != null || da != null)
}
/** Lutas grátis da Caça Notória já feitas nesta semana (0 a 3). */
fun zzzCacas(cfg: JsonObject, semanal: Long): Int = if (cfg.txt("nhWk") == semanal.toString()) cfg.int("nhDone").coerceIn(0, 3) else 0

/* ---------- banners ---------- */
enum class ZzzFase { ATIVO, BREVE, FIM }
fun zzzFase(b: ZzzBanner, agora: Long): ZzzFase { val i = zzzInstante(b.inicio); val f = zzzInstante(b.fim); return when { i == null || f == null -> ZzzFase.FIM; agora in i until f -> ZzzFase.ATIVO; agora < i -> ZzzFase.BREVE; else -> ZzzFase.FIM } }

/* ---------- materiais ---------- */
/** O que falta para o agente (e o motor equipado) chegar aos alvos. Ordem crescente de id, como no JavaScript. */
fun zzzFaltaParaAgente(a: ZzzAgente, r: ZzzRegAgente, alvo: ZzzAlvos, c: ZzzCatalogo): TreeMap<Int, Double> {
    val m = TreeMap<Int, Double>()
    fun mais(id: Int, q: Double) { val n = ceil(q); if (n > 0) m[id] = (m[id] ?: 0.0) + n }
    fun soma(l: List<ZzzCusto>, de: Int, ate: Int) { for (i in de until ate) l.getOrNull(i)?.forEach { (k, v) -> mais(k, v) } }
    fun exp(l: List<Double>, de: Int, ate: Int, item: Int) { var e = 0.0; for (lv in de until ate) e += l.getOrNull(lv - 1) ?: 0.0; if (e > 0) { mais(item, ceil(e / 3000)); mais(10, arredondar(e * .2)) } }
    val lv = maxOf(r.lv, minOf(60, if (alvo.lv == 0) 60 else alvo.lv)); val promo = r.promo ?: zzzPromo(r.lv)
    exp(c.expAgente, r.lv, lv, 300003)
    soma(a.promocao, promo, maxOf(promo, zzzPromo(lv - 1)))
    val sk = alvo.sk.coerceIn(1, 12)
    for (i in 0 until 5) soma(a.habilidade, maxOf(1, r.sk.getOrNull(i) ?: 1) - 1, sk - 1)
    soma(a.nucleo, r.nucleo, maxOf(r.nucleo, minOf(6, alvo.nucleo)))
    c.motor[r.motor]?.let { w ->
        val ate = maxOf(r.motorLv, minOf(60, if (alvo.motorLv == 0) lv else alvo.motorLv))
        exp(c.expMotor[w.rank].orEmpty(), r.motorLv, ate, 301003)
        soma(w.promocao, zzzPromo(r.motorLv - 1), zzzPromo(ate - 1))
    }
    return m
}
fun zzzFaltaParaEquipe(t: ZzzEquipe, conta: ZzzConta, c: ZzzCatalogo): TreeMap<Int, Double> {
    val s = TreeMap<Int, Double>()
    for (id in t.agentes) { val a = c.agente[id] ?: continue; for ((k, v) in zzzFaltaParaAgente(a, ZzzRegAgente(conta.reg(id), a.motorSig), t.alvos, c)) s[k] = (s[k] ?: 0.0) + v }
    return s
}
/** Tudo o que um motor pede do nível 1 ao 60. */
fun zzzMateriaisMotor(w: ZzzMotor, c: ZzzCatalogo): Map<Int, Double> {
    val m = TreeMap<Int, Double>(); for (p in w.promocao) for ((k, v) in p) m[k] = (m[k] ?: 0.0) + v
    val e = c.expMotor[w.rank].orEmpty().sum(); if (e > 0) { m[301003] = ceil(e / 3000); m[10] = (m[10] ?: 0.0) + arredondar(e * .2) }
    return m
}

/* ---------- rotina de farm ---------- */
class ZzzTarefa(val id: String, val material: Int, val titulo: String, val grupo: String, val modo: String, val local: String, val dica: String, val icone: String, val qtd: Double, val lutas: Int, val porLuta: Int, val prio: Int, val farmavel: Boolean) { val bateria get() = lutas * porLuta }
class ZzzPasso(val titulo: String, val icone: String, val modo: String, var lutas: Int, var bateria: Int)
class ZzzDia(val dia: Int, val data: LocalDate, val usada: Int, val max: Int, val passos: List<ZzzPasso>)
class ZzzPlano(val falta: Map<Int, Double>, val tarefas: List<ZzzTarefa>, val dias: List<ZzzDia>, val porDia: Int) { val bateria get() = tarefas.sumOf { it.bateria }; val grupos get() = tarefas.groupBy { it.grupo } }

private val PREFIXO_NUCLEO = Regex("^Higher Dimensional Data:\\s*", RegexOption.IGNORE_CASE)
fun zzzPlanoDeFarm(materiais: Map<Int, Double>, conta: ZzzConta, c: ZzzCatalogo, agora: Long, hoje: LocalDate): ZzzPlano {
    val porDia = if (conta.cfg["cafe"] == JsonPrimitive(false)) 240 else 300
    val usadas = zzzCacas(conta.cfg, zzzResets(c.regras, conta.cal, agora).semanal)
    val falta = TreeMap<Int, Double>()
    for ((id, q) in materiais) { val r = maxOf(0.0, ceil(q) - maxOf(0.0, conta.inventario[id] ?: 0.0)); if (r > 0) falta[id] = r }
    val l = ArrayList<ZzzTarefa>()
    for ((id, q) in falta) {
        val it = c.materiais[id]; val f = c.fonte(id); val nome = it?.nome ?: "Item $id"; val ic = it?.icone ?: ""
        fun por(pre: String, titulo: String, grupo: String, modo: String, dica: String, qtd: Double, lutas: Int, bat: Int, prio: Int, farmavel: Boolean = true, local: String = f?.local ?: "") { l += ZzzTarefa("$pre:$id", id, titulo, grupo, modo, local, dica, ic, qtd, lutas, bat, prio, farmavel) }
        when {
            f == null -> por("m", nome, "Outros", "Outros", "", q, 1, 0, 5, false, "Verificar no jogo")
            !f.farmavel -> por("m", nome, "Itens especiais (não farmáveis)", f.modo, f.dica, q, 0, 0, 9, false)
            f.chave == "notorious_hunt" -> {
                val lutas = q.toInt(); val gratis = minOf(lutas, if (f.gratis == 0) 3 else f.gratis); val extra = lutas - gratis; val chefe = if (f.chefe.isEmpty()) "" else " · ${f.chefe}"
                if (gratis > 0) por("nhf", "Caça Notória (grátis): $nome$chefe", "Caça Notória (Chefe Semanal)", "Notorious Hunt (grátis)", f.dica, gratis.toDouble(), gratis, 0, 1)
                if (extra > 0) por("nhe", "Caça Notória (extra): $nome$chefe", "Caça Notória (Chefe Semanal)", "Pursuit to the Depths", "Além das 3 grátis semanais: custa 60 bateria ou aguarde o reset de segunda-feira.", extra.toDouble(), extra, if (f.bateriaExtra == 0) 60 else f.bateriaExtra, 2)
            }
            f.chave == "expert_challenge" -> por("ec", "Desafio de Especialista: ${nome.replace(PREFIXO_NUCLEO, "")}", "Desafio de Especialista (Núcleo)", f.modo, f.dica, q, ceil(q / (if (f.rendimento == 0.0) 5.0 else f.rendimento)).toInt(), if (f.bateria == 0) 40 else f.bateria, 2)
            f.chave == "denny" -> por("dn", "Simulação HIA: Denny", "Simulação de Combate (HIA)", f.modo, f.dica, q, ceil(q / (if (f.rendimento == 0.0) 25000.0 else f.rendimento)).toInt(), if (f.bateria == 0) 20 else f.bateria, 4)
            f.chave == "exp_agente" || f.chave == "exp_motor" -> por("ex", if (f.chave == "exp_agente") "Simulação HIA: EXP de Agente" else "Simulação HIA: EXP de Motor", "Simulação de Combate (HIA)", f.modo, f.dica, q, ceil(q * (c.expPorItem[id] ?: 3000.0) / (if (f.rendimento == 0.0) 7500.0 else f.rendimento)).toInt(), if (f.bateria == 0) 20 else f.bateria, 4)
            else -> por("hi", "Simulação HIA: $nome", when (f.chave) { "selo_promocao" -> "Promoção de Agente (HIA)"; "chip_habilidade" -> "Habilidades de Agente (HIA)"; else -> "Modificação de Motor (HIA)" }, f.modo, f.dica, q, maxOf(1, ceil(q / (f.porTier[it?.rank?.ifEmpty { null } ?: "2"] ?: 2.0)).toInt()), if (f.bateria == 0) 20 else f.bateria, 3)
        }
    }
    val fila = l.filter { it.farmavel && it.lutas > 0 }.sortedWith(compareBy<ZzzTarefa> { it.prio }.thenByDescending { it.bateria }); val resta = IntArray(fila.size) { fila[it].lutas }
    val dias = ArrayList<ZzzDia>()
    while (resta.any { it > 0 } && dias.size < 90) {
        var sobra = porDia; val passos = ArrayList<ZzzPasso>()
        var gratis = if (dias.size % 7 == 0) (if (dias.isEmpty()) 3 - usadas else 3) else 0 // 3 grátis por semana, somando todos os chefes
        fila.forEachIndexed { i, t -> if (resta[i] > 0 && t.porLuta == 0 && gratis > 0) { val n = minOf(resta[i], gratis); gratis -= n; resta[i] -= n; passos += ZzzPasso(t.titulo, t.icone, t.modo, n, 0) } }
        var andou = true
        while (sobra >= 20 && andou) {
            andou = false
            fila.forEachIndexed { i, t ->
                if (resta[i] <= 0 || t.porLuta <= 0 || t.porLuta > sobra) return@forEachIndexed
                val n = minOf(resta[i], sobra / t.porLuta); val gasto = n * t.porLuta; resta[i] -= n; sobra -= gasto; andou = true
                passos.find { it.titulo == t.titulo }?.let { it.lutas += n; it.bateria += gasto } ?: passos.add(ZzzPasso(t.titulo, t.icone, t.modo, n, gasto))
            }
        }
        if (passos.isEmpty()) break
        dias += ZzzDia(dias.size + 1, hoje.plusDays(dias.size.toLong()), porDia - sobra, porDia, passos)
    }
    return ZzzPlano(falta, l, dias, porDia)
}
private val TIRAR = listOf("^Simulação HIA:\\s*", "^Desafio de Especialista:\\s*", "^Caça Notória \\((?:grátis|extra)\\):\\s*", "\\s*—\\s*conferir nome no jogo").map { Regex(it, RegexOption.IGNORE_CASE) }
/** O passo sem o nome do modo, para as linhas curtas. */
fun zzzPassoCurto(s: String) = TIRAR.fold(s) { a, r -> a.replace(r, "") }

/** As tarefas que a rotina cria no módulo "tasks"; o que já está na lista não se repete. */
fun zzzTarefasDeFarm(nome: String, dias: List<ZzzDia>, tarefas: List<JsonObject>, novo: () -> String = ::novoId): List<JsonObject> {
    val ja = tarefas.filter { !it.sim("done") }.map { it.txt("title") to it.txt("due") }.toHashSet()
    return dias.flatMap { d -> d.passos.mapNotNull { p ->
        val t = "[ZZZ · $nome] ${p.titulo} (${p.lutas}×${if (p.bateria > 0) " · ${p.bateria} bat." else " · grátis"})"
        if (ja.add(t to d.data.iso)) objeto("id" to novo(), "title" to t, "due" to d.data.iso, "prio" to 2, "done" to false) else null
    } }
}

/* ---------- sinergia ---------- */
enum class ZzzSinergia { ATIVA, INATIVA, VERIFICAR }
fun zzzSinergia(a: ZzzAgente, time: List<ZzzAgente>): ZzzSinergia {
    val c = a.adicional ?: return ZzzSinergia.VERIFICAR
    if (!c.mesmoEl && !c.mesmaFac && c.esps.isEmpty() && c.els.isEmpty()) return ZzzSinergia.VERIFICAR
    return if (time.any { it.id != a.id && ((c.mesmoEl && it.el == a.el) || (c.mesmaFac && it.fac == a.fac) || it.esp in c.esps || it.el in c.els) }) ZzzSinergia.ATIVA else ZzzSinergia.INATIVA
}

/* ---------- sinais ---------- */
/** Em qual tiro saiu cada S, na ordem da lista ("63º"); o mais antigo, sem o começo do histórico, fica "S". null = não é S. */
fun zzzTiroDoS(puxadas: List<ZzzPuxada>): List<String?> {
    val r = arrayOfNulls<String>(puxadas.size)
    for (canal in puxadas.indices.groupBy { puxadas[it].canal }.values) {
        var n = 0; var viuS = false
        for (i in canal.asReversed()) { n++; if (puxadas[i].rank == "S") { r[i] = if (viuS || n > 1) "${n}º" else "S"; n = 0; viuS = true } }
    }
    return r.asList()
}
class ZzzTiros(g: JsonObject) {
    val poly = maxOf(0, g.int("poly")); val fitas = maxOf(0, g.int("tapes")); val mono = maxOf(0, g.int("mono")); val fitasEstavel = maxOf(0, g.int("stdTapes")); val boopon = maxOf(0, g.int("boopon"))
    val pity = g.int("pity").coerceIn(0, 89); val pityMotor = g.num("pityW")?.toInt()?.coerceIn(0, 79)
    val pityEstavel = g.num("pityStd")?.toInt(); val pityBangboo = g.num("pityBb")?.toInt()
    val garantido = g.sim("guar"); val motorGarantido: Boolean? = if (g["guarW"] == null || g["guarW"] is JsonNull) null else g.sim("guarW")
    val membro = g.sim("interKnotPass"); val membroAte = g.longo("memberAte")
    val agora = (poly + mono) / 160 + fitas
    val ateSuave = maxOf(0, 74 - pity); val ateCerto = maxOf(0, 90 - pity); val ateGarantido = if (garantido) ateCerto else ateCerto + 90
}
/** Quantos tiros dá para ter até o banner acabar. */
class ZzzObjetivo(val banner: ZzzBanner, val dias: Int, val diasMembro: Int, val polyEventos: Int, val extra: Int, val total: Int, val faltaCerto: Int, val faltaGarantido: Int)
fun zzzObjetivo(conta: ZzzConta, banners: List<ZzzBanner>, agora: Long): ZzzObjetivo? {
    val g = conta.gacha; val t = ZzzTiros(g)
    val b = banners.find { it.id == g.txt("alvo") } ?: banners.find { zzzFase(it, agora) == ZzzFase.ATIVO } ?: return null
    val fim = zzzInstante(b.fim) ?: return null; val dias = maxOf(0, ceil((fim - agora) / DIA.toDouble()).toInt())
    // 60 por dia das diárias, 90 por dia da Membership enquanto durar e o que falta pegar nos eventos que abrem antes do fim
    val membro = if (!t.membro) 0 else if (t.membroAte > 0) minOf(dias.toLong(), Math.floorDiv(t.membroAte - agora, DIA)).coerceAtLeast(0).toInt() else dias
    val ev = conta.eventos.filter { it.fim > agora && it.ini < fim }.sumOf { it.falta }
    val extra = (dias * 60 + membro * 90 + ev) / 160; val total = t.agora + extra
    return ZzzObjetivo(b, dias, membro, ev, extra, total, maxOf(0, t.ateCerto - total), maxOf(0, t.ateGarantido - total))
}

/* ---------- relatório ---------- */
class ZzzLinha(val a: ZzzAgente, val r: ZzzRegAgente, val noTeto: Boolean, val motor: ZzzMotor?, val d4: ZzzDisco?, val d2: ZzzDisco?)
fun zzzRelatorio(conta: ZzzConta, c: ZzzCatalogo): List<ZzzLinha> { val teto = zzzTeto(conta.interKnot, c).nivelMax
    return conta.meusAgentes.mapNotNull { id -> c.agente[id]?.let { a -> val r = conta.agente(id); ZzzLinha(a, r, r.lv >= teto, c.motor[r.motor], c.disco[r.d4], c.disco[r.d2]) } }.sortedWith(compareByDescending<ZzzLinha> { it.r.lv }.thenBy { it.a.rank != "S" }.thenBy { norm(it.a.nome) }) }
fun zzzCsv(conta: ZzzConta, c: ZzzCatalogo): String {
    val teto = zzzTeto(conta.interKnot, c).nivelMax
    fun l(v: List<Any>) = v.joinToString(";") { "\"" + it.toString().replace("\"", "\"\"") + "\"" }
    return "\uFEFF" + (listOf(l(listOf("Agente", "Rank", "Atributo", "Especialidade", "Facção", "Nível", "Teto Inter-Knot", "No Teto", "Promoção", "Mindscape", "Núcleo", "Habilidades (B/E/A/S/C)", "Motor Equipado", "Nível Motor", "Refinamento", "Discos"))) + zzzRelatorio(conta, c).map { x ->
        l(listOf(x.a.nome, x.a.rank, x.a.elEsp.ifEmpty { c.elementos[x.a.el] ?: "" }, c.especialidades[x.a.esp] ?: "", c.faccoes[x.a.fac] ?: "", x.r.lv, teto, if (x.noTeto) "Sim" else "Não", x.r.promo ?: zzzPromo(x.r.lv - 1), "M${x.r.mind}", ZZZ_NUCLEO[x.r.nucleo], x.r.sk.joinToString("/"),
            x.motor?.nome ?: "—", if (x.motor != null) x.r.motorLv else "", if (x.motor != null) x.r.motorRef else "", listOfNotNull(x.d4?.let { "4× ${it.nome}" }, x.d2?.let { "2× ${it.nome}" }).joinToString(" + ")))
    }).joinToString("\r\n")
}

/* ---------- leitura automática da HoYoLAB ---------- */
/** Bateria e diárias: relê quando a última leitura passou de 10 min, com pelo menos 5 min entre tentativas. */
fun zzzRelerNota(cfg: JsonObject, tentou: Long, agora: Long) = cfg.longo("syncAt") > 0 && agora - (cfg["syncNote"].obj()?.longo("at") ?: 0) >= 600_000 && agora - tentou >= 300_000
/** Sinais, moedas e pity: 15 min, com 5 min entre tentativas. */
fun zzzRelerSinais(cfg: JsonObject, tentou: Long, agora: Long) = cfg.longo("syncAt") > 0 && agora - maxOf(cfg.longo("pullsAt"), cfg["gacha"].obj()?.longo("syncAt") ?: 0) >= 900_000 && agora - tentou >= 300_000
