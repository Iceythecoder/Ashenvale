package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.CONFIGS
import dev.openrune.cache.NPC
import dev.openrune.cache.filestore.buffer.BufferReader
import dev.openrune.cache.filestore.buffer.BufferWriter
import dev.openrune.cache.filestore.definition.data.NpcType
import dev.openrune.cache.filestore.definition.decoder.NPCDecoder
import dev.openrune.cache.filestore.definition.encoder.NpcEncoder

internal object GoblinKingPacking {
    private const val BASE_ID = 3028
    private const val KING_ID = 15000
    private const val NAME = "Goblin King"

    fun pack(cache: CacheLibrary): Boolean {
        val archive = checkNotNull(cache.index(CONFIGS).archive(NPC))
        fun decode(id: Int, bytes: ByteArray) =
            NpcType(id).also { NPCDecoder().readLoop(it, BufferReader(bytes)) }

        val existing = cache.data(CONFIGS, NPC, KING_ID)
        check(existing == null || decode(KING_ID, existing).name == NAME) { "Goblin King NPC ID is already in use" }
        val king = decode(BASE_ID, checkNotNull(cache.data(CONFIGS, NPC, BASE_ID))).apply {
            id = KING_ID
            name = NAME
            size = 2
            widthScale *= 2
            heightScale *= 2
            combatLevel = 19
            hitpoints = 100
        }
        val writer = BufferWriter(4096)
        with(NpcEncoder()) { writer.encode(king) }
        val bytes = writer.toArray()
        if (existing != null && existing.contentEquals(bytes)) return false
        archive.add(KING_ID, bytes)
        return true
    }
}
