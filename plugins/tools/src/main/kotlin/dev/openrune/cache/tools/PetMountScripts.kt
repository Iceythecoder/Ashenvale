package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.CLIENTSCRIPT
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

object PetMountScripts {
    const val UPDATE = 15010
    const val COMMAND = 15011

    fun pack(cache: CacheLibrary): Boolean {
        val update = script(5, 3, 0) {
            repeat(3) { writeShort(33); writeInt(it) }
            writeShort(3)
            writeBytes("alterPetMount")
            writeByte(0)
            writeShort(6599)
            writeByte(0)
        }
        val command = script(2, 0, 1) {
            writeShort(35)
            writeInt(0)
            writeShort(3104)
            writeByte(0)
        }
        var changed = false
        for ((id, bytes) in listOf(UPDATE to update, COMMAND to command)) {
            val existing = cache.data(CLIENTSCRIPT, id, 0)
            if (existing?.contentEquals(bytes) == true) continue
            check(existing == null) { "Pet mount client script $id is already in use" }
            cache.put(CLIENTSCRIPT, id, 0, bytes)
            changed = true
        }
        return changed
    }

    private fun script(instructions: Int, ints: Int, strings: Int, body: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().apply {
            DataOutputStream(this).use { output ->
                output.writeByte(0)
                output.body()
                output.writeShort(21)
                output.writeByte(0)
                output.writeInt(instructions + 1)
                output.writeShort(ints)
                output.writeShort(strings)
                output.writeShort(ints)
                output.writeShort(strings)
                output.writeByte(0)
                output.writeShort(1)
            }
        }.toByteArray()
}
