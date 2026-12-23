package androidx.core.content

import android.content.SharedPreferences

inline fun SharedPreferences.edit(commit: Boolean = false, f: SharedPreferences.Editor.() -> Unit) { val e = edit(); e.f(); if (commit) e.commit() else e.apply() }
object ContextCompat { fun checkSelfPermission(c: android.content.Context, p: String) = 0 }
