package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.ANIMATIONS
import dev.openrune.cache.CONFIGS
import dev.openrune.cache.SEQUENCE
import dev.openrune.cache.SKELETONS
import dev.openrune.cache.filestore.buffer.BufferReader
import dev.openrune.cache.filestore.buffer.BufferWriter
import dev.openrune.cache.filestore.definition.data.SequenceType
import dev.openrune.cache.filestore.definition.decoder.SequenceDecoder
import dev.openrune.cache.filestore.definition.encoder.SequenceEncoder

internal object FangStancePacking {
    private const val SWORD_IDLE = 808
    private const val FANG_IDLE = 15004
    private const val MAIN_HAND_LABEL = 50
    private const val RIGHT_ELBOW = 17
    private const val RIGHT_FOREARM = 19
    private const val RIGHT_HAND = 27
    private const val RIGHT_SHOULDER = 21
    private val rightArmBelowShoulder = listOf(RIGHT_ELBOW, 18, RIGHT_FOREARM, 20, RIGHT_HAND)
    private const val WEAPON = VampireSlasherModels.WEAPON_VERTEX_LABEL

    private data class Transform(val type: Int, val labels: List<Int>, val x: Int, val y: Int, val z: Int)

    private val gripPose = listOf(
        // Turn the hand around the wrist, where it meets the sleeve.
        Transform(0, listOf(RIGHT_HAND), 2, -8, 6),
        Transform(2, listOf(RIGHT_HAND), -22, -12, 0),
        // Lower the blade by rotating around the grip, then seat the grip in the palm.
        Transform(0, listOf(WEAPON), 0, 2, 14),
        Transform(2, listOf(WEAPON), 44, -21, 0),
        Transform(1, listOf(WEAPON), 3, 2, -3),
        // Swing the forearm, hand and sword together at the elbow.
        Transform(0, listOf(RIGHT_ELBOW), 0, 0, 0),
        Transform(2, listOf(RIGHT_FOREARM, RIGHT_HAND, WEAPON), -5, 0, 0),
        // Keep the pauldron fixed and angle the arm back and out, carrying the sword in the hand.
        Transform(0, listOf(RIGHT_SHOULDER), 0, 3, 0),
        Transform(2, rightArmBelowShoulder + WEAPON, 19, 0, -10),
    )

    fun pack(cache: CacheLibrary): Boolean {
        val source = checkNotNull(cache.data(CONFIGS, SEQUENCE, SWORD_IDLE))
        val sequence = SequenceType(FANG_IDLE)
        SequenceDecoder().readLoop(sequence, BufferReader(source))
        val references = checkNotNull(sequence.frameIDs)
        val frames = references.map { reference ->
            checkNotNull(cache.data(ANIMATIONS, reference ushr 16, reference and 0xffff))
        }
        val skeletonId = (frames.first()[0].unsigned() shl 8) or frames.first()[1].unsigned()
        val originalSkeleton = checkNotNull(cache.data(SKELETONS, skeletonId, 0))
        val skeleton = shareMainHandTransforms(originalSkeleton)
        val slotCount = skeleton[0].unsigned()
        check(slotCount + gripPose.size <= 255)

        fun put(index: Int, archive: Int, file: Int, data: ByteArray): Boolean {
            val existing = cache.data(index, archive, file)
            if (existing?.contentEquals(data) == true) return false
            check(existing == null) { "Fang stance cache entry $index/$archive/$file is already in use" }
            cache.put(index, archive, file, data)
            return true
        }

        var updated = put(SKELETONS, FANG_IDLE, 0, withGripPose(skeleton, slotCount))
        if (!originalSkeleton.contentEquals(skeleton)) {
            cache.put(SKELETONS, skeletonId, 0, skeleton)
            updated = true
        }
        frames.forEachIndexed { index, frame ->
            check(frame[0] == frames.first()[0] && frame[1] == frames.first()[1])
            if (put(ANIMATIONS, FANG_IDLE, index, applyGripPose(frame, slotCount))) updated = true
        }
        sequence.frameIDs = frames.indices.map { (FANG_IDLE shl 16) or it }.toMutableList()
        val writer = BufferWriter(256)
        with(SequenceEncoder()) { writer.encode(sequence) }
        return put(CONFIGS, SEQUENCE, FANG_IDLE, writer.toArray()) || updated
    }

    private fun shareMainHandTransforms(skeleton: ByteArray): ByteArray {
        val slotCount = skeleton[0].unsigned()
        val countsStart = 1 + slotCount
        val labelsStart = countsStart + slotCount
        val counts = skeleton.copyOfRange(countsStart, labelsStart)
        val weapon = VampireSlasherModels.WEAPON_VERTEX_LABEL.toByte()
        val labels = BufferWriter(skeleton.size)
        var offset = labelsStart
        for (slot in counts.indices) {
            val end = offset + counts[slot].unsigned()
            val group = skeleton.copyOfRange(offset, end)
            group.forEach { labels.writeByte(it.unsigned()) }
            if (MAIN_HAND_LABEL.toByte() in group && weapon !in group) {
                counts[slot] = (counts[slot].unsigned() + 1).toByte()
                labels.writeByte(weapon.unsigned())
            }
            offset = end
        }
        return skeleton.copyOfRange(0, countsStart) + counts + labels.toArray() +
            skeleton.copyOfRange(offset, skeleton.size)
    }

    private fun withGripPose(skeleton: ByteArray, slotCount: Int): ByteArray {
        val countsStart = 1 + slotCount
        val labelsStart = countsStart + slotCount
        val labelsEnd = labelsStart + (countsStart until labelsStart).sumOf { skeleton[it].unsigned() }
        return byteArrayOf((slotCount + gripPose.size).toByte()) +
            skeleton.copyOfRange(1, countsStart) + gripPose.map { it.type.toByte() }.toByteArray() +
            skeleton.copyOfRange(countsStart, labelsStart) + gripPose.map { it.labels.size.toByte() }.toByteArray() +
            skeleton.copyOfRange(labelsStart, labelsEnd) +
            gripPose.flatMap { it.labels }.map { it.toByte() }.toByteArray() +
            skeleton.copyOfRange(labelsEnd, skeleton.size)
    }

    private fun applyGripPose(frame: ByteArray, slotCount: Int): ByteArray {
        val maskCount = frame[2].unsigned()
        check(maskCount <= slotCount)
        val valuesStart = 3 + maskCount
        val transforms = gripPose.flatMap { listOf(it.x, it.y, it.z) }.map { value ->
            check(value in -64..63)
            (value + 64).toByte()
        }.toByteArray()
        return byteArrayOf((FANG_IDLE ushr 8).toByte(), FANG_IDLE.toByte(), (slotCount + gripPose.size).toByte()) +
            frame.copyOfRange(3, valuesStart) + ByteArray(slotCount - maskCount) +
            ByteArray(gripPose.size) { 7 } + frame.copyOfRange(valuesStart, frame.size) + transforms
    }

    private fun Byte.unsigned() = toInt() and 0xff
}
