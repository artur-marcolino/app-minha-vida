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

@Composable fun TelaMais() {
    val nav = LocalNav.current
    Tela(Area.MAIS) {
        item {
            Janela("MAIS.DIR") {
                val l = listOf(Area.FINANCAS, Area.HABITOS, Area.NOTAS, Area.ESTUDOS, Area.ZZZ, Area.PLANOS, Area.AJUSTES)
                Column { l.forEachIndexed { i, a -> Linha(onClick = { nav.ir(a) }, ultima = i == l.lastIndex) { Box(Modifier.size(40.dp), Alignment.Center) { Pixel(a.icone, 24.dp, Cor.azul) }; T(a.nome, Modifier.weight(1f).padding(vertical = 14.dp), Letra.barra); Pixel(Icone.left, 14.dp, Cor.apagado, Giro.DIREITA) } } }
            }
        }
    }
}
