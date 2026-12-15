package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.MODELS

internal object VampireSlasherModels {
    const val INVENTORY = 56027
    const val EQUIPPED = 56029
    const val WEAPON_VERTEX_LABEL = 254

    fun pack(cache: CacheLibrary): Boolean {
        val inventory = packGrip(cache, 2566, INVENTORY, 264, (84..95).toList())
        val equipped = packGrip(cache, 513, EQUIPPED, 486, (84..109).toList() + listOf(112, 113))
        return inventory || equipped
    }

    private fun packGrip(cache: CacheLibrary, source: Int, id: Int, colourOffset: Int, gripFaces: List<Int>): Boolean {
        val bytes = checkNotNull(cache.data(MODELS, source, 0)).copyOf()
        for (face in gripFaces) {
            val offset = colourOffset + face * 2
            // These revision 228 Darklight faces form the grip. Matching blade accents stay black.
            check(bytes[offset] == 0x2b.toByte() && bytes[offset + 1] == 0xc0.toByte()) {
                "Unexpected grip colour in Darklight model $source, face $face"
            }
            val red = if (face % 2 == 0) 952 else 940
            bytes[offset] = (red shr 8).toByte()
            bytes[offset + 1] = red.toByte()
        }
        if (id == EQUIPPED) {
            // The equipped Darklight's 64 vertex labels follow its face labels in revision 228.
            for (offset in 292 until 356) {
                check(bytes[offset] == 50.toByte()) { "Unexpected Darklight vertex label at byte $offset" }
                bytes[offset] = WEAPON_VERTEX_LABEL.toByte()
            }
        }
        val existing = cache.data(MODELS, id, 0)
        if (existing != null) {
            check(existing.contentEquals(bytes)) { "Vampire Slasher model ID $id is already in use" }
            return false
        }
        cache.put(MODELS, id, 0, bytes)
        return true
    }
}
