package org.alter.game.message.handler

import dev.openrune.cache.tools.KeybindSettingsPacking

import net.rsprot.protocol.game.incoming.resumed.ResumePCountDialog
import org.alter.game.message.MessageHandler
import org.alter.game.model.entity.Client

/**
 * @author Tom <rspsmods@gmail.com>
 */
class ResumePCountDialogHandler : MessageHandler<ResumePCountDialog> {
    override fun consume(
        client: Client,
        message: ResumePCountDialog,
    ) {
        log(client, "Integer input dialog: input=%d", message.count)
        val keybind = message.count - KeybindSettingsPacking.REQUEST_BASE
        if (keybind in 0..1023 && client.interfaces.getModal() == 134) {
            client.world.plugins.keybindSetting(client, keybind / 16, keybind % 16)
            return
        }
        client.queues.submitReturnValue(Math.max(0, message.count))
    }
}
