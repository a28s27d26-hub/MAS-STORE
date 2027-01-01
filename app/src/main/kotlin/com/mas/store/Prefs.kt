package com.mas.store

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Small persisted settings: the text size the user picks in «حسابي». */
object Prefs {
    var fontScale by mutableStateOf(1f)
        private set

    fun load(c: Context) {
        fontScale = Store.prefs(c).getFloat("font_scale", 1f)
    }

    fun set(c: Context, v: Float) {
        fontScale = v
        Store.prefs(c).edit().putFloat("font_scale", v).apply()
    }

    val options = listOf(
        1.00f to "عادي",
        1.12f to "كبير",
        1.24f to "أكبر",
        1.36f to "الأقصى"
    )
}
