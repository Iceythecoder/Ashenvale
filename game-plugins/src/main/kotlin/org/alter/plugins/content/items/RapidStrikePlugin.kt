package org.alter.plugins.content.items

import org.alter.api.ext.player
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.combat.ArcaneSigil
import org.alter.plugins.content.combat.RapidStrike
import org.alter.plugins.content.combat.SigilCooldowns
import org.alter.plugins.content.combat.VampyricBleed

class RapidStrikePlugin(
    repository: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repository, world, server) {
    init {
        onLogin { SigilCooldowns.sync(player) }
        onTimer(SigilCooldowns.inventoryRefresh) { SigilCooldowns.sync(player) }
        for (sigil in ArcaneSigil.entries) {
            onItemOption(sigil.item, option = 2) { sigil.activate(player) }
        }
        onItemOption("item.rapid_strike", option = 2) {
            RapidStrike.activate(player)
        }
        onItemOption("item.vampyric_bleed", option = 2) {
            VampyricBleed.activate(player)
        }
    }
}
