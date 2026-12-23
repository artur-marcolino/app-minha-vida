package androidx.activity.result

class ActivityResultLauncher<I>(private val f: (I) -> Unit) { fun launch(i: I) = f(i) }
class PickVisualMediaRequest(val tipo: Any? = null)
