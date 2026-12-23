package com.aiwave.app.visualizer

enum class VisualizerMode(
    val title: String,
    val description: String
) {
    OFF("ВЫКЛ", "Визуализация отключена"),
    SPECTRUM_BARS("СПЕКТР", "Частотные полосы с фиксацией пиков"),
    SPECTRUM_RINGS("КОЛЬЦА СПЕКТРА", "Кольца, реагирующие на музыку"),
    AURORA("АВРОРА", "Световые волны, движущиеся в ритме музыки"),
    LIQUID_WAVE("ЖИДКАЯ ВОЛНА", "Плавные многослойные волны"),
    RIBBON_WAVES("СВЕТОВЫЕ ЛЕНТЫ", "Переплетающиеся световые ленты"),
    CIRCLE_EQ("КРУГОВОЙ ЭКВАЛАЙЗЕР", "Круговой эквалайзер"),
    DANCER_SPECTRUM("ТАНЦУЮЩИЙ СПЕКТР", "Зеркальные колонки спектра"),
    MAGMA_FLOW("ПОТОК МАГМЫ", "Светящиеся частицы и текучие линии");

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
