package org.alter.plugins.content.magic.teleports

import org.alter.api.Spellbook
import org.alter.api.cfg.Varp
import org.alter.api.ext.getSpellbook
import org.alter.api.ext.getVarp
import org.alter.api.ext.player
import org.alter.api.ext.setVarp
import org.alter.game.Server
import org.alter.game.model.World
import org.alter.game.plugin.KotlinPlugin
import org.alter.game.plugin.PluginRepository
import org.alter.plugins.content.magic.TeleportType
import org.alter.plugins.content.magic.canTeleport
import org.alter.plugins.content.magic.teleport

class HomeTeleportPlugin(
    repository: PluginRepository,
    world: World,
    server: Server,
) : KotlinPlugin(repository, world, server) {
    init {
        onLogin {
            if (player.getVarp(Varp.LAST_HOME_TELEPORT_EPOCH_MINUTE) != 0) {
                player.setVarp(Varp.LAST_HOME_TELEPORT_EPOCH_MINUTE, 0)
            }
        }
        // Home Teleport components from the revision 228 spellbook.
        val components = mapOf(
            Spellbook.NORMAL to 7,
            Spellbook.ANCIENTS to 103,
            Spellbook.LUNAR to 104,
            Spellbook.ARCEUUS to 148,
        )
        for ((book, component) in components) {
            onButton(218, component) {
                if (player.getSpellbook() != book || !player.canTeleport(TeleportType.MODERN)) return@onButton

                player.teleport(world.gameContext.home, TeleportType.MODERN)
            }
        }
    }
}
