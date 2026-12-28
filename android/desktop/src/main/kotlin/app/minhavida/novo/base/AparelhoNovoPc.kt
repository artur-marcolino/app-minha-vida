package app.minhavida.novo.base

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

/* O par de novo/src/main/kotlin/.../AparelhoNovo.kt. No computador o Voltar é o Esc e o botão do mouse, sem prévia. */
@Composable fun GestoDeVoltar(ligado: Boolean, andando: (Float, Float) -> Unit, desistiu: () -> Unit, voltou: () -> Unit) = BackHandler(ligado, voltou)
fun letrasAParte(c: Context): androidx.compose.ui.text.font.FontFamily.Resolver = androidx.compose.ui.text.font.createFontFamilyResolver()
@Composable fun leitorDeTelaLigado(): Boolean = false
@Composable fun menosMovimento(): Boolean = false
@Composable fun BarrasDoSistema(escuro: Boolean) {}
fun avisarTemaAoSistema(c: Context, t: TemaEscolhido) {}
@Composable fun alvoDoTeclado(): Int = 0
fun abrirAjustesDoApp(c: Context) {}
