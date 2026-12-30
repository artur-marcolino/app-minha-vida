package app.minhavida.novo.base

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Um ícone Phosphor (256 x 256). O desenho só é lido na primeira vez que aparece. */
class Ph(val nome: String, private vararg val d: String) {
    val caminho: Path by lazy(LazyThreadSafetyMode.NONE) { Path().apply { for (x in d) addPath(PathParser().parsePathString(x).toPath()) } }
}

/** Ícone na cor do texto em volta. Enfeite para o leitor de tela: quem tem nome é o botão. */
@Composable fun Ic(icone: Ph, tamanho: Dp = 24.dp, cor: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    val c = cor.takeOrElse { LocalTinta.current }
    Spacer(modifier.size(tamanho).drawBehind { scale(size.width / 256f, Offset.Zero) { drawPath(icone.caminho, c) } })
}

/** Ícone que troca no mesmo lugar: o velho encolhe e some, o novo cresce, em 160 ms. giro: os botões do alto também rodam. */
@Composable fun IcTroca(icone: Ph, tamanho: Dp = 24.dp, cor: Color = Color.Unspecified, giro: Float = 0f, modifier: Modifier = Modifier) {
    var antes by remember { mutableStateOf<Ph?>(null) }; var agora by remember { mutableStateOf(icone) }; val a = remember { Animatable(1f) }
    if (icone !== agora) { antes = agora; agora = icone }
    LaunchedEffect(icone) { if (antes != null) { a.snapTo(0f); a.animateTo(1f, tween(Tempo.T2, easing = Curva.sai)); antes = null } }
    Box(modifier.size(tamanho)) {
        antes?.let { v -> Ic(v, tamanho, cor, Modifier.graphicsLayer { val x = a.value; alpha = 1 - x; val s = 1 - .4f * x; scaleX = s; scaleY = s; rotationZ = -giro * x }) }
        Ic(agora, tamanho, cor, Modifier.graphicsLayer { if (antes != null) { val x = a.value; alpha = x; val s = .6f + .4f * x; scaleX = s; scaleY = s; rotationZ = giro * (1 - x) } })
    }
}
