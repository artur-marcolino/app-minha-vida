package app.minhavida.novo.base

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.minhavida.novo.pc.Copiado

/* O par de novo/src/main/kotlin/.../novo/base/ColarNaCaixa.kt. No computador a caixa é outra (CaixaPc), e quem cola nela é pranchetaDaCaixa (AparelhoDaMesaPc.kt). */
@Composable internal fun Modifier.recebeColado(campo: androidx.compose.foundation.text.input.TextFieldState, f: ((List<Uri>) -> Unit)?): Modifier = this
fun temImagemCopiada(c: android.content.Context): Boolean = Copiado.agora()?.haAnexo == true
/** O que "Colar imagem" do menu pega: a imagem ou o arquivo, mesmo que haja texto junto. Lê e grava: chame fora da linha da tela. */
fun imagensCopiadas(c: android.content.Context): List<Uri> = Copiado.agora()?.pega().orEmpty()
