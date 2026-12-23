package app.minhavida.ui

import androidx.compose.runtime.*
import app.minhavida.nucleo.*
import app.minhavida.ui.kobo.LocalMv
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/** O documento de um módulo, atualizado sozinho. A tela só redesenha quando este módulo muda. */
@Composable fun doc(mod: String): JsonObject? {
    val s = LocalMv.current.sincronia
    return remember(mod) { s.docs.map { it[mod] }.distinctUntilChanged { a, b -> a === b } }.collectAsState(s.docs.value[mod]).value
}
/** Os itens de um módulo ("tasks", "tx", ...). */
@Composable fun itens(mod: String): List<JsonObject> { val d = doc(mod); return remember(d) { d?.get("items").lista().orEmpty().filterIsInstance<JsonObject>() } }
@Composable fun hojeAgora(): LocalDate = LocalMv.current.hoje.collectAsState().value

/** "HH:MM" de agora, atualizado a cada virada de minuto. */
@Composable fun minutoAgora(): String {
    var h by remember { mutableStateOf(horaAgora()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000 - System.currentTimeMillis() % 60_000 + 20); h = horaAgora() } }
    return h
}

/** Compromissos do app e do Google juntos. */
@Composable fun eventos(): List<Evento> {
    val g by LocalMv.current.google.eventos.collectAsState(); val l = itens("events")
    return remember(g, l) { l.map(::eventoLocal) + g }
}
@Composable fun eventosDe(d: LocalDate): List<Evento> { val e = eventos(); return remember(e, d) { e.doDia(d) } }
