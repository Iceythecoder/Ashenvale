package dev.openrune.cache.tools

import com.displee.cache.CacheLibrary
import dev.openrune.cache.CONFIGS
import dev.openrune.cache.ITEM
import dev.openrune.cache.filestore.buffer.BufferReader
import dev.openrune.cache.filestore.buffer.BufferWriter
import dev.openrune.cache.filestore.definition.data.ItemType
import dev.openrune.cache.filestore.definition.decoder.ItemDecoder
import dev.openrune.cache.filestore.definition.encoder.ItemEncoder
import java.nio.file.Path

object SquireItemPacking {
    private data class Variant(val id: Int, val template: Int, val name: String)

    private val variants = listOf(
        Variant(31000, 12231, "Squire's helm"),
        Variant(31001, 12225, "Squire's platebody"),
        Variant(31002, 12227, "Squire's platelegs"),
        Variant(31003, 12233, "Squire's shield"),
        Variant(31004, 1293, "Squire's sword"),
    )

    @JvmStatic
    fun pack(cachePath: Path) {
        val library = CacheLibrary(cachePath.toString())
        try {
            val decoder = ItemDecoder()
            val archive = checkNotNull(library.index(CONFIGS).archive(ITEM))
            fun decode(id: Int, data: ByteArray) = ItemType(id).also { decoder.readLoop(it, BufferReader(data)) }
            fun definition(id: Int) = checkNotNull(
                library.data(CONFIGS, ITEM, id)?.let { decode(id, it) },
            ) { "Item definition $id is missing from the cache" }

            val swordStats = definition(1323).params
            val starterItems = variants.map { variant ->
                definition(variant.template).apply {
                    id = variant.id
                    name = variant.name
                    noteLinkId = -1
                    placeholderLink = -1
                    if (variant.template == 1293) params = swordStats
                }
            }
            val flowingBloodItems = listOf(
                FlowingBloodCape.definition(::definition),
                FlowingBloodDeflector.definition(::definition),
                FlowingBloodWarstompers.definition(::definition),
                BloodTouchAmulet.definition(::definition),
            ).onEach { item ->
                item.params = item.params.orEmpty() + ArmourOfTheDark.wearRequirements
            }
            val updates = (starterItems + WarriorQuestItems.definitions(::definition) +
                ArmourOfTheDark.definitions(::definition) + NoviceEquipment.definitions(::definition) +
                BlessedNoviceEquipment.definitions(::definition) + flowingBloodItems + ArcaneQuestItems.definitions(::definition) +
                UnholyPriestEquipment.definitions(::definition) + FortifiedPaladinEquipment.definitions(::definition) +
                CrimsonEclipseEquipment.definitions(::definition)).mapNotNull { item ->
                val oldData = library.data(CONFIGS, ITEM, item.id)
                val oldName = oldData?.let { decode(item.id, it).name }
                val renamedSlasher = item.id == 31013 && oldName == "Forgotten Vampire Slasher (T1)"
                check(oldName == null || oldName == item.name || renamedSlasher) {
                    "Custom item ID ${item.id} is already in use"
                }
                val writer = BufferWriter(4096)
                with(ItemEncoder()) { writer.encode(item) }
                val data = writer.toArray()
                if (oldData != null && oldData.contentEquals(data)) null else item.id to data
            }
            val modelsUpdated = GoblinDestroyerModels.pack(library)
            val slasherModelsUpdated = VampireSlasherModels.pack(library)
            val keybindsUpdated = KeybindSettingsPacking.pack(library)
            val draynorVyrewatchUpdated = DraynorVyrewatchPacking.pack(library)
            val goblinKingUpdated = GoblinKingPacking.pack(library)
            val fangStanceUpdated = FangStancePacking.pack(library)
            val petMountScriptsUpdated = PetMountScripts.pack(library)
            val noviceSpellbookUpdated = NoviceStaffSpellbook.pack(library)
            val bloodCapeUpdated = FlowingBloodCape.pack(library)
            val feralFighterUpdated = FeralFighterEffects.pack(library)
            val warstompersUpdated = FlowingBloodWarstompers.pack(library)
            if (updates.isNotEmpty() || modelsUpdated || slasherModelsUpdated || keybindsUpdated || goblinKingUpdated || draynorVyrewatchUpdated ||
                fangStanceUpdated || petMountScriptsUpdated || noviceSpellbookUpdated || bloodCapeUpdated || warstompersUpdated || feralFighterUpdated
            ) {
                updates.forEach { (id, data) -> archive.add(id, data) }
                library.update()
            }
        } finally {
            library.close()
        }
    }
}
