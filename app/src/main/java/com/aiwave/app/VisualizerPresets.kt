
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
    ),

    TUNNEL_3D("3D TUNNEL", "Infinite perspective tunnel with reactive light geometry"),
    LIQUID_3D("LIQUID 3D", "Volumetric audio-reactive wave surface"),
    GALAXY_3D("PARTICLE UNIVERSE", "Deep spiral galaxy with thousands of particles"),
    DIGITAL_WORLD("DIGITAL WORLD", "Three-dimensional reactive wireframe landscape"),
    ORBITAL_3D("ORBITAL 3D", "Rotating luminous three-dimensional rings");

    companion object {
        fun fromName(name: String): VisualizerMode {
            return entries.firstOrNull {
                it.name == name
            } ?: TUNNEL_3D
        }
    }
}

object VisualizerPresets {

    val allModes = VisualizerMode.entries

    val defaultMode = VisualizerMode.TUNNEL_3D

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
