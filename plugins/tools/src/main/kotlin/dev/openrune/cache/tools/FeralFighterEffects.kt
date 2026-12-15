package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.CONFIGS
import java.nio.ByteBuffer

object FeralFighterEffects {
    const val WARRIOR = 3300
    const val MAGE = 3301
    const val PRIEST = 3302

    private const val SPOT_ANIMATIONS = 13
    private const val FERAL_FIGHTER = 1980
    private val sourceColours = intArrayOf(16, 39, 315, 350, 429, 836, 962, 1986, 3010, 3550, 4056, 7322, 7331, 8367, 8379, 54563, 61867)

    fun pack(cache: CacheLibrary): Boolean {
        val source = checkNotNull(cache.data(CONFIGS, SPOT_ANIMATIONS, FERAL_FIGHTER))
        check(source.contentEquals(byteArrayOf(1, 0xA7.toByte(), 0xAD.toByte(), 2, 0x23, 0xBF.toByte(), 0))) {
            "Unexpected revision 228 Feral Fighter effect"
        }

        var changed = false
        for ((id, hue) in listOf(WARRIOR to 896, MAGE to 43904, PRIEST to 0)) {
            val variant = ByteBuffer.allocate(source.size + 2 + sourceColours.size * 4)
            variant.put(source, 0, source.lastIndex)
            variant.put(40).put(sourceColours.size.toByte())
            for (colour in sourceColours) {
                val lightness = colour and 127
                val tint = when {
                    lightness < 24 -> lightness
                    id == PRIEST -> (lightness + 30).coerceAtMost(119)
                    else -> hue + lightness
                }
                variant.putShort(colour.toShort()).putShort(tint.toShort())
            }
            variant.put(0)
            val bytes = variant.array()
            val existing = cache.data(CONFIGS, SPOT_ANIMATIONS, id)
            if (existing?.contentEquals(bytes) == true) continue
            check(existing == null) { "Feral Fighter effect ID $id is already in use" }
            cache.put(CONFIGS, SPOT_ANIMATIONS, id, bytes)
            changed = true
        }
        return changed
    }
}
