package android.os

object SystemClock { fun uptimeMillis() = System.nanoTime() / 1_000_000; fun elapsedRealtime() = System.nanoTime() / 1_000_000 }
object Build { object VERSION { const val SDK_INT = 37 } }
class Bundle
