package br.com.swinglivre

import android.content.Context
import br.com.swinglivre.core.Sensitivity
import br.com.swinglivre.core.Sport
import br.com.swinglivre.core.SwingConfig

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var sport: Sport
        get() = Sport.valueOf(prefs.getString("sport", null) ?: Sport.TENNIS.name)
        set(v) = prefs.edit().putString("sport", v.name).apply()
    var sensitivity: Sensitivity
        get() = Sensitivity.valueOf(prefs.getString("sensitivity", null) ?: Sensitivity.MEDIUM.name)
        set(v) = prefs.edit().putString("sensitivity", v.name).apply()
    var leftHanded: Boolean
        get() = prefs.getBoolean("left", false)
        set(v) = prefs.edit().putBoolean("left", v).apply()
    var sound: Boolean
        get() = prefs.getBoolean("sound", true)
        set(v) = prefs.edit().putBoolean("sound", v).apply()
    var voice: Boolean
        get() = prefs.getBoolean("voice", true)
        set(v) = prefs.edit().putBoolean("voice", v).apply()

    fun swingConfig() = SwingConfig(sport, leftHanded, sensitivity)
}
