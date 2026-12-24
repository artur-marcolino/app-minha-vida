package app.minhavida.ui.telas

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.minhavida.nucleo.*
import app.minhavida.ui.*
import app.minhavida.ui.kobo.*
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.minhavida.App
import app.minhavida.BuildConfig
import app.minhavida.avisos.Avisos
import app.minhavida.dados.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

private val NOMES = mapOf("notes" to "notas", "events" to "compromissos", "tasks" to "tarefas", "tx" to "lançamentos", "bills" to "contas fixas", "habits" to "hábitos", "decks" to "baralhos", "cards" to "cards", "revlog" to "resumo do estudo", "hist" to "histórico do estudo", "zzz" to "ZZZ", "bank" to "banco", "prefs" to "preferências")
/** Os seis módulos que um backup precisa ter para ser aceito (como no app web). */
private val OBRIGATORIOS = listOf("notes", "events", "tasks", "tx", "bills", "habits")

@Composable fun TelaAjustes(arg: String) {
    val c = LocalContext.current; val app = c.applicationContext as App; val mv = LocalMv.current
    val escopo = rememberCoroutineScope()
    val eu by mv.eu.collectAsState(); val sit by mv.sincronia.situacao.collectAsState(); val pend by mv.sincronia.pendentes.collectAsState()
    var sair by rememberSaveable { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    fun fazer(f: suspend () -> Unit) { if (!ocupado) { ocupado = true; escopo.launch { try { f() } catch (e: CancellationException) { throw e } catch (e: Exception) { mv.avisar(e.message ?: "Não deu certo.") } finally { ocupado = false } } } }

    /* avisos */
    var avisos by remember { mutableStateOf(mv.prefs.getBoolean("avisos", true) && Avisos.permitido(c)) }
    fun ligarAvisos() { mv.prefs.edit { putBoolean("avisos", true) }; avisos = true; fazer { Avisos.registrar(app)?.let { mv.avisar(it) } } }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) ligarAvisos() else mv.avisar("O Android está bloqueando os avisos deste app.", "Abrir") { c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    val silencio by mv.silencio.collectAsState(); var calado by remember(silencio) { mutableStateOf(silencio.vale(System.currentTimeMillis())) }
    val dono = LocalLifecycleOwner.current
    LaunchedEffect(silencio, dono) { dono.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { calado = silencio.vale(System.currentTimeMillis()); if (!calado) break; delay(1000) } } } // acaba sozinho, também na tela

    /* backup */
    var restaurar by remember { mutableStateOf<JsonObject?>(null) }
    val guardar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        if (u != null) fazer {
            val o = JsonObject(mv.sincronia.docs.value.mapValues { it.value } + ("exportado" to json(System.currentTimeMillis())))
            withContext(Dispatchers.IO) { c.contentResolver.openOutputStream(u, "wt")!!.use { it.write(o.toString().encodeToByteArray()) } }
            mv.avisar("Backup salvo")
        }
    }
    val abrir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) fazer {
            val o = withContext(Dispatchers.IO) { c.contentResolver.openInputStream(u)!!.use { it.readBytes().decodeToString() } }.let { s -> withContext(Dispatchers.Default) { runCatching { lerJson(s).obj() }.getOrNull() } }
            // o app web grava as listas direto; este grava o documento inteiro. Aceita os dois.
            val docs = o?.let { x -> MODULOS.mapNotNull { m -> when (val v = x[m]) { is JsonArray -> m to objeto("items" to v).let { d -> if (m == "notes" && x["ngroups"] is JsonArray) d.com("groups" to x["ngroups"]) else d }; is JsonObject -> m to v; else -> null } }.toMap() }
            if (docs == null || OBRIGATORIOS.any { it !in docs }) mv.avisar("Este arquivo não é um backup do Minha Vida.") else restaurar = JsonObject(docs)
        }
    }

    /* versão */
    var nova by remember { mutableStateOf<Versao?>(null) }; var baixado by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) { nova = runCatching { Atualizacao.procurar(mv) }.getOrNull() }

    Tela(Area.AJUSTES, voltar = true, buscar = false) {
        item {
            Janela("CONTA.CFG") {
                T(eu?.txt("name").orEmpty().ifEmpty { "Sua conta" }, estilo = Letra.barra)
                eu?.txt("email")?.takeIf { it.isNotEmpty() }?.let { T(it, estilo = Letra.miudo, cor = Cor.apagado) }
                val recusas = remember(pend, sit) { mv.sincronia.recusas() }
                for ((m, motivo) in recusas) T("O servidor recusou ${NOMES[m] ?: m}: $motivo Está guardado só neste aparelho.", Modifier.fillMaxWidth().background(Cor.ambar).padding(8.dp), Letra.miudo)
                T(when { sit == Situacao.ENVIANDO -> "Sincronizando"; pend > 0 -> "Há mudanças guardadas aqui, esperando a conexão."; sit == Situacao.SEM_REDE -> "Sem conexão com o servidor."; sit == Situacao.ERRO -> "A última sincronização falhou."; else -> "Tudo salvo na sua conta." }, estilo = Letra.miudo)
                Botao("Sincronizar agora", { fazer { if (withContext(Dispatchers.IO) { mv.rodarSincronia() }) { mv.google.atualizar(true); mv.avisar("Sincronizado") } else mv.avisar("Não consegui falar com o servidor.") } }, icone = Icone.sync, ligado = !ocupado)
                Botao("Sair", { sair = "este" }, icone = Icone.exit); Botao("Sair de todos os aparelhos", { sair = "todos" }, icone = Icone.exit)
            }
        }
        item {
            Janela("AVISOS.CFG") {
                Interruptor("Avisar quando a Rami responder", avisos, { on ->
                    if (!on) { mv.prefs.edit { putBoolean("avisos", false) }; avisos = false; fazer { Avisos.desligar(app) } }
                    else if (Avisos.permitido(c)) ligarAvisos() else if (Build.VERSION.SDK_INT >= 33) pedir.launch(Manifest.permission.POST_NOTIFICATIONS)
                }, detalhe = if (NO_COMPUTADOR) "Mensagens e pedidos de aprovação, com esta janela aberta ou minimizada" else "Mensagens e pedidos de aprovação, mesmo com o app fechado")
                if (avisos && calado) { T(silencio.texto()); Botao("Voltar a avisar", { mv.voltarAAvisar() }) }
                else if (avisos) Botao("Silenciar por 1 hora", { mv.silenciar() })
            }
        }
        item {
            Janela("BACKUP.DAT") {
                Botao("Salvar uma cópia", { guardar.launch("minha-vida-${mv.hoje.value}.json") }, icone = Icone.disk, ligado = !ocupado)
                Botao("Restaurar uma cópia", { abrir.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }, icone = Icone.import, ligado = !ocupado)
            }
        }
        item {
            Janela("SOBRE.TXT") {
                T("Minha Vida ${BuildConfig.VERSION_NAME}")
                val v = nova; val b = baixado
                if (b != null) Barra(b, descricao = "Baixando")
                else if (v != null) Botao("Atualizar para ${v.nome}", { fazer { baixado = 0f; try { Atualizacao.baixarEInstalar(c, mv, v) { baixado = it } } finally { baixado = null } } }, tipo = Tipo.PRINCIPAL, icone = Icone.import, ligado = !ocupado)
                else if (!NO_COMPUTADOR) Botao("Procurar versão nova", { fazer { nova = Atualizacao.procurar(mv); if (nova == null) mv.avisar("Você já tem a versão mais nova.") } }, icone = Icone.sync, ligado = !ocupado)
            }
        }
    }
    sair?.let { q ->
        Confirmar(if (q == "todos") "Sair de todos os aparelhos?" else "Sair da conta?", (if (pend > 0) "Há mudanças que ainda não subiram e vão se perder. " else "") + "Os dados deste aparelho são apagados; os da conta ficam.", "Sair", { sair = null; mv.escopo.launch { mv.sair(q == "todos") } }, { sair = null })
    }
    restaurar?.let { r ->
        Confirmar("Trocar os dados da conta por esta cópia?", "Tudo o que está na conta hoje é substituído, em todos os aparelhos. Salve uma cópia antes, se ainda não salvou.", "Restaurar", {
            restaurar = null
            for ((m, d) in r) if (m != "bank" && m != "prefs") mv.mudarDoc(m) { (d as JsonObject).com("at" to null) }
            mv.avisar("Cópia restaurada")
        }, { restaurar = null })
    }
}
