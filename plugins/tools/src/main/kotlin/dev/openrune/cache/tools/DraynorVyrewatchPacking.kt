package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.CONFIGS
import dev.openrune.cache.NPC
import dev.openrune.cache.filestore.buffer.BufferReader
import dev.openrune.cache.filestore.buffer.BufferWriter
import dev.openrune.cache.filestore.definition.data.NpcType
import dev.openrune.cache.filestore.definition.decoder.NPCDecoder
import dev.openrune.cache.filestore.definition.encoder.NpcEncoder

object DraynorVyrewatchPacking {
    const val SCOUT = 15001
    const val RAMPAGER = 15002
    const val TANK = 15003
    const val HOBGOBLIN = 3049

    private data class Variant(
        val id: Int,
        val template: Int,
        val name: String,
        val hp: Int,
        val offencePercent: Int = 100,
        val defencePercent: Int = 100,
        val sizeMultiplier: Int = 1,
    )

    fun pack(cache: CacheLibrary): Boolean {
        val archive = checkNotNull(cache.index(CONFIGS).archive(NPC))
        fun decode(id: Int, bytes: ByteArray) = NpcType(id).also { NPCDecoder().readLoop(it, BufferReader(bytes)) }
        val hobgoblin = decode(HOBGOBLIN, checkNotNull(cache.data(CONFIGS, NPC, HOBGOBLIN)))
        var updated = false
        for (variant in listOf(
            Variant(SCOUT, 3709, "Vyrewatch scout", 200),
            Variant(RAMPAGER, 3717, "Vyrewatch rampager", 150, offencePercent = 125),
            Variant(TANK, 3740, "Vampyre Tank", 350, offencePercent = 65, defencePercent = 125, sizeMultiplier = 2),
        )) {
            val (id, template, name) = variant
            val existing = cache.data(CONFIGS, NPC, id)
            check(existing == null || decode(id, existing).name == name) { "NPC ID $id is already in use" }
            val npc = decode(template, checkNotNull(cache.data(CONFIGS, NPC, template))).apply {
                this.id = id
                this.name = name
                hitpoints = variant.hp
                attack = scale(hobgoblin.attack, variant.offencePercent)
                strength = scale(hobgoblin.strength, variant.offencePercent)
                ranged = scale(hobgoblin.ranged, variant.offencePercent)
                magic = scale(hobgoblin.magic, variant.offencePercent)
                defence = scale(hobgoblin.defence, variant.defencePercent)
                size *= variant.sizeMultiplier
                widthScale *= variant.sizeMultiplier
                heightScale *= variant.sizeMultiplier
                combatLevel = ((hitpoints + defence) * 0.25 + (attack + strength) * 0.325).toInt()
                actions = mutableListOf(null, "Attack", null, null, null)
                if (id == RAMPAGER) {
                    originalColours = mutableListOf(46984, 49804)
                    modifiedColours = mutableListOf(57228, 58256)
                }
            }

            val writer = BufferWriter(4096)
            with(NpcEncoder()) { writer.encode(npc) }
            val bytes = writer.toArray()
            if (existing?.contentEquals(bytes) == true) continue
            archive.add(id, bytes)
            updated = true
        }
        return updated
    }

    private fun scale(level: Int, percent: Int): Int = (level * percent + 50) / 100
}
