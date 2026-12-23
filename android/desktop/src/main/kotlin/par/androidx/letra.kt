package androidx.compose.ui.text.font

import androidx.compose.ui.text.platform.Font as FontePc

fun Font(resId: Int, weight: FontWeight = FontWeight.Normal, style: FontStyle = FontStyle.Normal): Font = FontePc(app.minhavida.R.font.arquivos[resId], weight, style)
