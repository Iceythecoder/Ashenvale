package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.MODELS
import dev.openrune.cache.filestore.definition.data.ItemType
import java.nio.ByteBuffer

internal object FlowingBloodWarstompers {
    private data class Mesh(val source: Int, val target: Int, val colourOffset: Int, val faceCount: Int, val cuffs: Set<Int>)

    private val inventory = Mesh(
        28044, 56040, 344, 128,
        setOf(27, 28, 31, 32, 38, 39, 40, 41) + (111..118),
    )
    private val male = Mesh(27638, 56041, 533, 125, (28..35).toSet() + (110..117))
    private val female = Mesh(27646, 56042, 533, 125, male.cuffs)

    fun definition(load: (Int) -> ItemType): ItemType = load(11840).apply {
        id = 31032
        name = "Warstompers of the flowing blood"
        examine = "Black plate boots with deep crimson cuffs."
        inventoryModel = inventory.target
        maleModel0 = male.target
        femaleModel0 = female.target
        noteLinkId = -1
        placeholderLink = -1
    }

    fun pack(cache: CacheLibrary): Boolean =
        listOf(inventory, male, female).map { packMesh(cache, it) }.any { it }

    private fun packMesh(cache: CacheLibrary, mesh: Mesh): Boolean {
        val bytes = checkNotNull(cache.data(MODELS, mesh.source, 0)).copyOf()
        val model = ByteBuffer.wrap(bytes)
        for (face in 0 until mesh.faceCount) {
            val offset = mesh.colourOffset + face * 2
            val original = model.getShort(offset).toInt() and 0xFFFF
            // The Dragon boots reuse the cuff colour on the soles. Tint only the actual cuff faces red.
            val colour: Short = when (original) {
                900 -> 787
                912 -> if (face in mesh.cuffs) 928 else 8
                926 -> 16
                43119 -> 31
                else -> error("Unexpected Dragon boots colour $original in model ${mesh.source}, face $face")
            }
            model.putShort(offset, colour)
        }
        val existing = cache.data(MODELS, mesh.target, 0)
        if (existing?.contentEquals(bytes) == true) return false
        check(existing == null) { "Warstompers model ${mesh.target} is already in use" }
        cache.put(MODELS, mesh.target, 0, bytes)
        return true
    }
}
