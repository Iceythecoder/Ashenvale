package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.CLIENTSCRIPT
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.HexFormat

internal object NoviceStaffSpellbook {
    // Revision 228's spell rune-availability script takes the spell item ID in local 0.
    private const val RUNE_AVAILABILITY = 2620
    private const val ORIGINAL_HASH = "772fcd3147759ea4dcf2c4429916cb412952dce044b22a57a659624bb999cc92"
    private val equippedWeapon = listOf(0 to 94, 0 to 3, 3301 to 0)
    private val runeFreeSpells = listOf(
        33 to 0, 0 to 3273, 8 to 6, // Wind Strike
        33 to 0, 0 to 3275, 8 to 3, // Water Strike
        33 to 0, 0 to 3277, 7 to 2, // Earth Strike
        0 to 1, 21 to 0,
    )

    fun pack(cache: CacheLibrary): Boolean {
        val source = checkNotNull(cache.data(CLIENTSCRIPT, RUNE_AVAILABILITY, 0))
        val codeStart = source.indexOf(0) + 1
        val instructions = equippedWeapon + listOf(0 to NoviceEquipment.STAFF_ID, 8 to 5) +
            equippedWeapon + listOf(0 to UnholyPriestEquipment.STAFF_ID, 7 to runeFreeSpells.size) + runeFreeSpells
        val prefix = encode(instructions)
        if (hasPrefix(source, codeStart, prefix)) return false

        val previousInstructions = equippedWeapon + listOf(0 to NoviceEquipment.STAFF_ID, 7 to runeFreeSpells.size) + runeFreeSpells
        val previousPrefix = encode(previousInstructions)
        val original = if (hasPrefix(source, codeStart, previousPrefix)) {
            val restored = source.copyOfRange(0, codeStart) + source.copyOfRange(codeStart + previousPrefix.size, source.size)
            adjustInstructionCount(restored, -previousInstructions.size)
            restored
        } else {
            source
        }
        val hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(original))
        check(hash == ORIGINAL_HASH) { "Unexpected revision 228 spell rune-availability script" }

        // All original jump and switch targets move together with the original code.
        val patched = original.copyOfRange(0, codeStart) + prefix + original.copyOfRange(codeStart, original.size)
        adjustInstructionCount(patched, instructions.size)
        cache.put(CLIENTSCRIPT, RUNE_AVAILABILITY, 0, patched)
        return true
    }

    private fun encode(instructions: List<Pair<Int, Int>>): ByteArray =
        ByteArrayOutputStream().apply {
            DataOutputStream(this).use { output ->
                for ((opcode, operand) in instructions) {
                    output.writeShort(opcode)
                    if (opcode < 100 && opcode != 21) output.writeInt(operand) else output.writeByte(operand)
                }
            }
        }.toByteArray()
    private fun hasPrefix(source: ByteArray, offset: Int, prefix: ByteArray): Boolean =
        offset + prefix.size <= source.size && source.copyOfRange(offset, offset + prefix.size).contentEquals(prefix)

    private fun adjustInstructionCount(script: ByteArray, delta: Int) {
        val buffer = ByteBuffer.wrap(script)
        val switchLength = buffer.getShort(script.size - 2).toInt() and 0xFFFF
        val footer = script.size - 2 - switchLength - 12
        buffer.putInt(footer, buffer.getInt(footer) + delta)
    }
}
