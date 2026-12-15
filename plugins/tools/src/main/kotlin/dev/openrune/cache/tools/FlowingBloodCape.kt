package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.SPRITES
import dev.openrune.cache.TEXTURES
import dev.openrune.cache.filestore.definition.data.ItemType
import java.nio.ByteBuffer

internal object FlowingBloodCape {
    private const val FIRE_CAPE = 6570
    private const val FIRE_TEXTURE = 40
    private const val BLOOD_TEXTURE = 129
    private const val BLOOD_SPRITE = 6500

    fun definition(load: (Int) -> ItemType): ItemType = load(FIRE_CAPE).apply {
        id = 31030
        name = "Cape of the flowing blood"
        examine = "Crimson currents flow around patches of black."
        noteLinkId = -1
        placeholderLink = -1
        originalColours = mutableListOf(127, 6032)
        modifiedColours = mutableListOf(12, 8)
        originalTextureColours = mutableListOf(FIRE_TEXTURE)
        modifiedTextureColours = mutableListOf(BLOOD_TEXTURE)
    }

    fun pack(cache: CacheLibrary): Boolean {
        val original = checkNotNull(cache.data(TEXTURES, 0, FIRE_TEXTURE))
        val texture = original.copyOf()
        val fields = ByteBuffer.wrap(texture)
        // The Fire Cape uses one indexed sprite. Keep its UV scroll direction and speed.
        check(texture.size == 12 && texture[3].toInt() == 1) { "Unexpected Fire Cape texture format" }
        val originalSprite = fields.getShort(4).toInt() and 0xFFFF
        fields.putShort(0, 0x039f) // Red fallback colour for untextured rendering.
        fields.putShort(4, BLOOD_SPRITE.toShort())

        val sprite = checkNotNull(cache.data(SPRITES, originalSprite, 0)).copyOf()
        val footer = sprite.size - 7 - 8 * (ByteBuffer.wrap(sprite).getShort(sprite.size - 2).toInt() and 0xFFFF)
        val colours = sprite[footer + 4].toInt() and 0xFF
        val paletteStart = footer - 3 * colours
        for (index in paletteStart until footer step 3) {
            val heat = sprite[index + 1].toInt() and 0xFF
            // Replace the brightest lava pools with charcoal and retain the channels in crimson.
            val blend = (154 - heat).coerceIn(0, 18)
            sprite[index] = (13 + (146 + heat / 6) * blend / 18).toByte()
            sprite[index + 1] = (9 + 12 * blend / 18).toByte()
            sprite[index + 2] = (10 + 7 * blend / 18).toByte()
        }

        val textureChanged = putNew(cache, TEXTURES, 0, BLOOD_TEXTURE, texture)
        val spriteChanged = putNew(cache, SPRITES, BLOOD_SPRITE, 0, sprite)
        return textureChanged || spriteChanged
    }

    private fun putNew(cache: CacheLibrary, index: Int, archive: Int, file: Int, bytes: ByteArray): Boolean {
        val existing = cache.data(index, archive, file)
        if (existing?.contentEquals(bytes) == true) return false
        check(existing == null) { "Cape of the flowing blood cache slot already in use at $index/$archive/$file" }
        cache.put(index, archive, file, bytes)
        return true
    }
}
