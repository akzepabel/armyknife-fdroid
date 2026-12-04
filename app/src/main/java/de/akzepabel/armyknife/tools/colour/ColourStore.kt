package de.akzepabel.armyknife.tools.colour

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object ColourStore {
    private lateinit var context: Context
    private val _current = MutableStateFlow(Rgb(171, 21, 25))
    val current = _current.asStateFlow()

    fun init(context: Context) {
        this.context = context.applicationContext
        val hex = this.context.getSharedPreferences("colours", Context.MODE_PRIVATE).getString("hex", null)
        _current.value = hex?.let(Rgb::fromHex) ?: Rgb(171, 21, 25)
    }
    fun set(rgb: Rgb) {
        if (rgb == _current.value) return
        _current.value = rgb
        if (::context.isInitialized) context.getSharedPreferences("colours", Context.MODE_PRIVATE).edit { putString("hex", rgb.hex) }
    }
}
