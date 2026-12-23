package androidx.browser.customtabs

import android.content.Context
import android.net.Uri

class CustomTabsIntent private constructor() {
    fun launchUrl(c: Context, u: Uri) = Context.abrirFora(u)
    class Builder { fun setShareState(s: Int) = this; fun build() = CustomTabsIntent() }
    companion object { const val SHARE_STATE_OFF = 2 }
}
