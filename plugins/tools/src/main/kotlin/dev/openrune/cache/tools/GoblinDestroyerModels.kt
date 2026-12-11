package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.MODELS

internal object GoblinDestroyerModels {
    const val INVENTORY = 56025
    const val EQUIPPED = 56026

    fun pack(cache: CacheLibrary): Boolean {
        // Revision 228 iron scimitar face-colour tables. These faces form the blade's thin edge.
        val inventory = packModel(cache, 2373, INVENTORY, 167, intArrayOf(13, 14, 17, 18, 22, 23, 27, 33, 38, 39))
        val equipped = packModel(cache, 490, EQUIPPED, 230, intArrayOf(25, 26, 29, 30, 34, 35, 39, 45, 50, 51))
        return inventory || equipped
    }

    private fun packModel(cache: CacheLibrary, source: Int, id: Int, colourOffset: Int, edgeFaces: IntArray): Boolean {
        val bytes = checkNotNull(cache.data(MODELS, source, 0)).copyOf()
        for (face in edgeFaces) {
            val offset = colourOffset + face * 2
            check(bytes[offset] == 0.toByte() && bytes[offset + 1] == 61.toByte()) {
                "Unexpected blade colour in iron scimitar model $source, face $face"
            }
            bytes[offset + 1] = 9
        }
        val existing = cache.data(MODELS, id, 0)
        if (existing != null) {
            check(existing.contentEquals(bytes)) { "Custom model ID $id is already in use" }
            return false
        }
        cache.put(MODELS, id, 0, bytes)
        return true
    }
}
