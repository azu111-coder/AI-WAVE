
package com.aiwave.app.visualizer

enum class VisualizerMode(
    val title: String,
    val description: String
) {
    OFF(
        "OFF",
        "Visualizer disabled"
    ),

    DUAL_VU(
        "DUAL VU",
        "Retro stereo level meters"
    ),

    WAVE(
        "WAVE",
        "Classic audio waveform"
    ),

    SPECTRUM(
        "SPECTRUM",
        "Frequency analyzer"
    ),

    VINYL(
        "VINYL",
        "Spinning vinyl record"
    ),

    PARTICLES(
        "PARTICLES",
        "Animated audio particles"
    ),

    MATRIX(
        "MATRIX",
        "Digital matrix effect"
    );

    companion object {
        fun fromName(name: String): VisualizerMode {
            return entries.firstOrNull {
                it.name == name
            } ?: DUAL_VU
        }
    }
}

object VisualizerPresets {

    val allModes = VisualizerMode.entries

    val defaultMode = VisualizerMode.DUAL_VU

    fun next(mode: VisualizerMode): VisualizerMode {
        val index = allModes.indexOf(mode)
        return allModes[
            (index + 1) % allModes.size
        ]
    }

    fun previous(mode: VisualizerMode): VisualizerMode {
        val index = allModes.indexOf(mode)

        return allModes[
            (index - 1 + allModes.size) % allModes.size
        ]
    }
}
