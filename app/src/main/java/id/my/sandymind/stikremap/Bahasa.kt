package id.my.sandymind.stikremap

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Dua bahasa: English (bawaan) dan Indonesia. */
var indonesia by mutableStateOf(false)
    private set

fun tl(en: String, id: String) = if (indonesia) id else en

fun simpanan(c: Context) = c.getSharedPreferences("stikremap", Context.MODE_PRIVATE)
fun muatBahasa(c: Context) { indonesia = simpanan(c).getBoolean("indonesia", false) }
fun aturBahasa(c: Context, id: Boolean) { indonesia = id; simpanan(c).edit().putBoolean("indonesia", id).apply() }
