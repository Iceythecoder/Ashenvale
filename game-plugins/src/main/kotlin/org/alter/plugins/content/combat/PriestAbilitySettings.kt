package org.alter.plugins.content.combat

import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

internal object PriestAbilitySettings {
    private val values = Properties().apply {
        Files.newBufferedReader(Path.of("../data/cfg/priest-abilities.properties")).use { load(it) }
    }

    fun number(key: String, allowed: IntRange = 1..100): Int =
        values.getProperty(key).toInt().also { require(it in allowed) { "Invalid Priest ability setting: $key" } }

    fun range(key: String): IntRange {
        val limits = values.getProperty(key).split('-').map(String::toInt)
        require(limits.size == 2 && limits[0] in 1..limits[1] && limits[1] <= 1000) {
            "Invalid Priest ability range: $key"
        }
        return limits[0]..limits[1]
    }
}
