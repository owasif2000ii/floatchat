package com.example.floatchat

import androidx.compose.runtime.mutableStateListOf

data class Msg(val text: String, val mine: Boolean)

object ChatStore {
    val messages = mutableStateListOf(Msg("Hello! This is a test chat.", false))
    var onChange: (() -> Unit)? = null

    fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        messages.add(Msg(t, true))
        messages.add(Msg("Echo: $t", false))
        onChange?.invoke()
    }
}
