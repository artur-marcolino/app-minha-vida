package app.minhavida.novo.base

import androidx.compose.runtime.*
import app.minhavida.dados.Mv
import app.minhavida.nucleo.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/** Dados, rede, sessão e preferências: a mesma peça do app de sempre (dados/Mv.kt). Gravar: mv.criar, editar, apagar, mudarItens, mudarDoc. */
val LocalMv = staticCompositionLocalOf<Mv> { error("sem Mv") }
/** O documento de um módulo, atualizado sozinho. A tela só redesenha quando este módulo muda. */
@Composable fun doc(mod: String): JsonObject? { val s = LocalMv.current.sincronia; return remember(mod) { s.docs.map { it[mod] }.distinctUntilChanged { a, b -> a === b } }.collectAsState(s.docs.value[mod]).value }
/** Os itens de um módulo ("notes", "tx", ...). */
@Composable fun itens(mod: String): List<JsonObject> { val d = doc(mod); return remember(d) { d?.get("items").lista().orEmpty().filterIsInstance<JsonObject>() } }
/** O dia de hoje: muda sozinho à meia-noite. Nunca guarde LocalDate.now(). */
@Composable fun hojeAgora(): LocalDate = LocalMv.current.hoje.collectAsState().value
/** "HH:MM" de agora, atualizado a cada virada de minuto. */
@Composable fun minutoAgora(): String { var h by remember { mutableStateOf(horaAgora()) }; LaunchedEffect(Unit) { while (true) { delay(60_000 - System.currentTimeMillis() % 60_000 + 20); h = horaAgora() } }; return h }
/** Compromissos do app e do Google juntos. */
@Composable fun eventos(): List<Evento> { val g by LocalMv.current.google.eventos.collectAsState(); val l = itens("events"); return remember(g, l) { l.map(::eventoLocal) + g } }
/** Esconder valores (Ajustes): em Finanças, troque os números por ••• quando for true. */
@Composable fun valoresOcultos(): Boolean = LocalMv.current.oculto.collectAsState().value
