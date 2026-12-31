package app.minhavida.dados

import androidx.compose.runtime.*
import androidx.core.content.edit
import app.minhavida.nucleo.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/**
 * A caixa única neste aparelho: quem decide a conversa é o servidor (src/porta.js). Aqui ficam o interruptor, a última fala levada para cada conversa
 * (é ela que a linha "Levei para" mostra) e as falas que esperam ele dizer de qual assunto são.
 */
class PortaUnica internal constructor(private val cs: Conversas) {
    private val prefs get() = cs.mv.prefs; private val http get() = cs.mv.http
    var ligada by mutableStateOf(prefs.getBoolean("porta.ligada", false)); private set
    /** O servidor conhece a caixa única. Um antigo responde 404, e o interruptor nem aparece. */
    var existe by mutableStateOf(prefs.getBoolean("porta.existe", false)); private set
    var duvidas by mutableStateOf<List<FalaDaPorta>>(emptyList()); private set
    var levadas by mutableStateOf<Map<String, FalaDaPorta>>(emptyMap()); private set
    var ocupada by mutableStateOf(false); private set

    private fun marcar(l: Boolean, e: Boolean = true) { if (ligada != l || existe != e) { ligada = l; existe = e; prefs.edit { putBoolean("porta.ligada", l); putBoolean("porta.existe", e) } } }
    internal fun esquecer() { duvidas = emptyList(); levadas = emptyMap(); prefs.edit { remove("porta.tentativa") } }
    /** Ao abrir a caixa: diz se está ligada, traz as falas sem resposta e acorda o carteiro. */
    suspend fun ler() {
        try { val r = http.api("GET", "/api/hermes/porta"); marcar(r.sim("ligada")); duvidas = r["duvidas"].lista().orEmpty().mapNotNull { it.obj()?.let(::falaDaPorta) } }
        catch (e: CancellationException) { throw e } catch (e: ErroServidor) { if (e.status == 404) marcar(false, false) } catch (_: Exception) {}
    }
    /** O interruptor de Ajustes. Vale para todos os aparelhos. Devolve o que dizer se não deu. */
    suspend fun mudar(v: Boolean): String? = try { http.api("PUT", "/api/controle/ajuste/app.porta", objeto("valor" to v)); marcar(v); null }
        catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "Não consegui mudar." }
    /** Enquanto ele escreve ou dita: o carteiro olha antes, e o envio não espera por ele. Falhar aqui não é nada. */
    fun olhar(texto: String) { if (ligada) cs.mv.escopo.launch { try { http.api("POST", "/api/hermes/porta/olhar", objeto("texto" to texto), umaVez = true) } catch (e: CancellationException) { throw e } catch (_: Exception) {} } }

    /** O mesmo, e espera o que ele achou, para a caixa dizer "Vai para" antes de mandar. Nulo: não achou, ou o servidor não sabe dizer. */
    suspend fun paraOnde(texto: String): Assunto? = if (!ligada) null else try { http.api("POST", "/api/hermes/porta/olhar", objeto("texto" to texto, "esperar" to true), umaVez = true)["para"].obj()?.let { Assunto(it.id, it.txt("titulo")) } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    /** Manda a fala. Nulo = a caixa está desligada (ou o servidor não a conhece): quem chamou segue do jeito de sempre. id: o nome da mensagem (Envio), o mesmo em toda repetição. */
    internal suspend fun entrar(id: String, texto: String, aberta: String, voz: Boolean, mesa: JsonObject? = null): FalaDaPorta? {
        val r = try { http.api("POST", "/api/hermes/porta", objeto("id" to id, "texto" to texto, "aberta" to aberta.ifEmpty { null }, "voz" to if (voz) true else null, "mesa" to mesa, "aparelho" to if (!NO_COMPUTADOR) "celular" else if (System.getProperty("os.name").orEmpty().startsWith("Windows")) "windows" else "linux"), envio = true) }
        catch (e: ErroServidor) { if (e.codigo == "porta_desligada" || e.status == 404) { marcar(false, e.status != 404); return null }; throw e }
        val f = falaDaPorta(r) ?: throw IllegalStateException("O servidor respondeu de um jeito que não entendi. Tente de novo.")
        guardar(f); return f
    }
    private fun guardar(f: FalaDaPorta) {
        duvidas = duvidas.filter { it.fala != f.fala } + listOf(f).filter { it.duvida }
        levadas = levadas.filterValues { it.fala != f.fala } + listOfNotNull(f.conversa?.let { it.id to f }).toMap()
    }
    /** Escreveu direto naquela conversa: a linha fala da última mensagem, e esta não passou por aqui. */
    internal fun passou(conversa: String) { if (conversa in levadas) levadas = levadas - conversa }

    /** Responde a uma dúvida ou troca o assunto. Devolve a fala no lugar novo; nulo se não deu (e o recado já saiu em aoErrar). */
    suspend fun levar(f: FalaDaPorta, para: String, aoErrar: (String) -> Unit): FalaDaPorta? {
        if (ocupada) return null; ocupada = true
        try {
            val de = f.conversa?.id; val n = falaDaPorta(http.api("POST", "/api/hermes/porta/${f.fala}/${if (f.duvida) "escolher" else "trocar"}", objeto("para" to para))) ?: return null
            guardar(n); cs.levou(n, de); return n
        } catch (e: CancellationException) { throw e } catch (e: Exception) { aoErrar(e.message ?: "Não consegui trocar."); ler(); return null } finally { ocupada = false }
    }
    /** Uma troca que esperava a resposta terminar: pergunta se já mudou. */
    suspend fun conferir(f: FalaDaPorta): FalaDaPorta? = try { falaDaPorta(http.api("GET", "/api/hermes/porta/${f.fala}"))?.also { n -> if (n != f) { guardar(n); if (!n.espera) cs.levou(n, f.conversa?.id) } } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
}
