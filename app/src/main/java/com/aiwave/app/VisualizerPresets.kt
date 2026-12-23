package com.aiwave.app.visualizer

enum class VisualizerMode(
    val title: String,
    val description: String
) {
    OFF("OFF", "Visualizer disabled"),
    SPECTRUM_BARS("SPECTRUM BARS", "Classic frequency bars with peak hold"),
    SPECTRUM_RINGS("SPECTRUM RINGS", "Concentric audio-reactive spectrum rings"),
    AURORA("AURORA", "Soft flowing light curtains driven by music"),
    LIQUID_WAVE("LIQUID WAVE", "Fluid layered waveforms"),
    RIBBON_WAVES("RIBBON WAVES", "Interwoven luminous audio ribbons"),
    CIRCLE_EQ("CIRCLE EQ", "Radial circular equalizer"),
    DANCER_SPECTRUM("DANCER SPECTRUM", "Mirrored dancing spectrum columns"),
    MAGMA_FLOW("MAGMA FLOW", "Glowing particles and molten flowing lines");

    companion object {
        fun fromName(name: String): VisualizerMode =
            entries.firstOrNull { it.name == name } ?: AURORA
    }
}

object VisualizerPresets {
    val allModes = VisualizerMode.entries
    val defaultMode = VisualizerMode.AURORA

    fun next(mode: VisualizerMode): VisualizerMode {
        val index = allModes.indexOf(mode).coerceAtLeast(0)
        return allModes[(index + 1) % allModes.size]
    }

    fun previous(mode: VisualizerMode): VisualizerMode {
        val index = allModes.indexOf(mode).coerceAtLeast(0)
        return allModes[(index - 1 + allModes.size) % allModes.size]
    }
}
