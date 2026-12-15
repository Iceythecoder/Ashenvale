package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.CLIENTSCRIPT
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.HexFormat

object KeybindSettingsPacking {
    const val REQUEST_BASE = 1_731_000_000
    const val RESET_SETTING = 58

    fun pack(cache: CacheLibrary): Boolean {
        // Settings dropdown callback. Locals 10 and 2 hold the setting ID and option index.
        val dropdown = patch(
            cache, 3852, "8745d5c78d991b97be7ac433a781faa1a03c33865d49e42dbd4dd90cea0bd19b",
            33 to 10, 0 to 16, 9 to 12,
            33 to 10, 0 to 29, 10 to 9,
            33 to 10, 0 to 16, 4002 to 0, 33 to 2, 4000 to 0,
            0 to REQUEST_BASE, 4000 to 0, 4106 to 0, 3104 to 0,
        )
        val reset = patch(
            cache, 3969, "0ae21181355e9740f9977205f58c5d45d6755b10c76a65ad45b2caf81a6849c7",
            33 to 0, 0 to RESET_SETTING, 7 to 3, 0 to (REQUEST_BASE + RESET_SETTING * 16),
            4106 to 0, 3104 to 0,
        )
        return dropdown || reset
    }

    private fun patch(cache: CacheLibrary, id: Int, expectedHash: String, vararg instructions: Pair<Int, Int>): Boolean {
        val source = checkNotNull(cache.data(CLIENTSCRIPT, id, 0))
        val prefix = ByteArrayOutputStream().apply {
            DataOutputStream(this).use { output ->
                for ((opcode, operand) in instructions) {
                    output.writeShort(opcode)
                    if (opcode < 100) output.writeInt(operand) else output.writeByte(operand)
                }
            }
        }.toByteArray()
        val codeStart = source.indexOf(0) + 1
        if (source.copyOfRange(codeStart, minOf(source.size, codeStart + prefix.size)).contentEquals(prefix)) return false
        val hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source))
        check(hash == expectedHash) { "Unexpected revision 228 settings script $id" }

        val patched = source.copyOfRange(0, codeStart) + prefix + source.copyOfRange(codeStart, source.size)
        val buffer = ByteBuffer.wrap(patched)
        val switchLength = buffer.getShort(patched.size - 2).toInt() and 0xFFFF
        val footer = patched.size - 2 - switchLength - 12
        buffer.putInt(footer, buffer.getInt(footer) + instructions.size)
        cache.put(CLIENTSCRIPT, id, 0, patched)
        return true
    }
}
