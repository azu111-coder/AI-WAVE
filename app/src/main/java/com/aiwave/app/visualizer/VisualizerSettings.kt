
package com.aiwave.app.visualizer

import android.content.Context

object VisualizerSettings {

    private const val PREFS_NAME = "iway_visualizer"
    private const val KEY_MODE = "selected_mode"
    private const val KEY_SPEED = "animation_speed"
    private const val KEY_SHOW_CONTROLS = "show_controls"

    fun saveMode(
        context: Context,
        mode: VisualizerMode
    ) {
        preferences(context)
            .edit()
            .putString(KEY_MODE, mode.name)
            .apply()
    }

    fun loadMode(context: Context): VisualizerMode {
        val name = preferences(context)
            .getString(KEY_MODE, VisualizerPresets.defaultMode.name)

        return VisualizerMode.fromName(name ?: "")
    }

    fun saveSpeed(
        context: Context,
        speed: Float
    ) {
        preferences(context)
            .edit()
            .putFloat(KEY_SPEED, speed.coerceIn(0.25f, 3f))
            .apply()
    }

    fun loadSpeed(context: Context): Float {
        return preferences(context)
            .getFloat(KEY_SPEED, 1f)
            .coerceIn(0.25f, 3f)
    }

    fun saveControlsVisibility(
        context: Context,
        visible: Boolean
    ) {
        preferences(context)
            .edit()
            .putBoolean(KEY_SHOW_CONTROLS, visible)
            .apply()
    }

    fun loadControlsVisibility(context: Context): Boolean {
        return preferences(context)
            .getBoolean(KEY_SHOW_CONTROLS, true)
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )
}
