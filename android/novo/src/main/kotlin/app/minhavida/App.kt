package app.minhavida

import android.app.Application
import app.minhavida.dados.Mv

class App : Application() {
    lateinit var mv: Mv
        private set
    override fun onCreate() { super.onCreate(); mv = Mv(this) }
}
