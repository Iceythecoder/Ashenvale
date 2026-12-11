package org.alter.plugins.content.items

import org.alter.api.ext.player
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.combat.RapidStrike

class RapidStrikePlugin(
    repository: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repository, world, server) {
    init {
        onItemOption("item.rapid_strike", option = 2) {
            RapidStrike.activate(player)
        }
    }
}
