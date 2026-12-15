package org.alter.game.model.social

import net.rsprot.protocol.game.outgoing.friendchat.MessageFriendChannel
import net.rsprot.protocol.game.outgoing.friendchat.UpdateFriendChatChannelFull.FriendChatEntry
import net.rsprot.protocol.game.outgoing.friendchat.UpdateFriendChatChannelFullV2
import org.alter.game.model.attr.AttributeKey
import org.alter.game.model.entity.Player
import org.alter.game.model.World

object FriendsChat {
    private val channel = AttributeKey<String>()
    private val validName = Regex("[a-z0-9]+(?: [a-z0-9]+)*")
    private const val WORLD_ID = 1
    private var messageCounter = 0

    fun members(player: Player): List<Player> {
        val name = player.attr[channel] ?: return emptyList()
        return members(player.world, name)
    }

    private fun members(world: World, name: String): List<Player> = buildList {
        world.players.forEach { player ->
            if (player.isOnline && player.attr[channel] == name) add(player)
        }
    }

    fun joinOrLeave(player: Player, input: String?) {
        if (input.isNullOrEmpty()) {
            leave(player)
            player.write(UpdateFriendChatChannelFullV2(UpdateFriendChatChannelFullV2.LeaveUpdate))
            return
        }
        val name = input.trim().lowercase().replace('_', ' ').replace('-', ' ')
        if (name.length !in 1..12 || !validName.matches(name)) {
            player.writeMessage("Enter a channel name of up to 12 letters, numbers or spaces.")
            return
        }
        if (player.attr[channel] != name) {
            if (members(player.world, name).size >= 100) {
                player.writeMessage("That Friends Chat channel is full.")
                return
            }
            leave(player)
            player.attr[channel] = name
        }
        updateRoster(player.world, name)
    }

    fun leave(player: Player) {
        val name = player.attr[channel] ?: return
        player.attr.remove(channel)
        updateRoster(player.world, name)
    }

    fun send(player: Player, text: String) {
        val name = player.attr[channel]
        if (name == null) {
            player.writeMessage("Join a Friends Chat channel first.")
            return
        }
        messageCounter = (messageCounter + 1) and 0xFFFFFF
        val packet = MessageFriendChannel(player.username, name, WORLD_ID, messageCounter, player.privilege.icon, text)
        members(player).forEach { it.write(packet) }
    }

    private fun updateRoster(world: World, name: String) {
        val players = members(world, name)
        val entries = players.map { FriendChatEntry(it.username, WORLD_ID, 0, "Alter") }
        val packet = UpdateFriendChatChannelFullV2(UpdateFriendChatChannelFullV2.JoinUpdate(name, name, 127, entries))
        players.forEach { it.write(packet) }
    }
}
