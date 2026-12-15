import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.rsprot.protocol.game.outgoing.misc.player.RunClientScript;
import org.alter.game.Server;
import org.alter.game.model.World;
import org.alter.game.model.entity.Client;
import org.alter.game.model.item.Item;
import org.alter.game.model.move.PawnMoveExtKt;
import org.alter.game.model.timer.TimersKt;
import net.rsprot.protocol.common.client.OldSchoolClientType;

/** Run against a disposable Alter installation configured with an unused game port. */
class PetMountLifecycleCheck {
    private static final int PET_ROCK_ITEM = 3695;
    private static final int PET_ROCK_NPC = 5983;
    private static final int UPDATE_SCRIPT = 15010;

    public static void main(String[] args) {
        try {
            run();
            System.out.println("Pet mount ownership, lifecycle and replication checks passed.");
            System.exit(0);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    private static void run() throws Exception {
        Server server = new Server();
        server.startServer(Path.of("../data/api.yml"));
        World world = server.startGame(Path.of("../data/cache"), Path.of("../game.yml"), Path.of("../dev-settings.yml"));
        Client owner = player(world);
        Client spectator = player(world);
        int initialNpcs = world.getNpcs().count();
        command(world, owner, "mount");
        check(world.getNpcs().count() == initialNpcs, "Cannot mount without a pet item");
        check(updates(spectator).isEmpty(), "Rejected mount sends no update to peers");

        owner.getInventory().set(0, new Item(PET_ROCK_ITEM, 1));
        command(world, owner, "callpet");
        check(world.getNpcs().count() == initialNpcs + 1, "Call creates one follower");
        var mountTimer = owner.getTimers().getTimers().keySet().iterator().next();
        command(world, owner, "callpet");
        check(world.getNpcs().count() == initialNpcs + 1, "Repeated call is idempotent");

        command(world, owner, "ride", Integer.toString(PET_ROCK_NPC));
        check(world.getNpcs().count() == initialNpcs, "Mount removes the follower");
        check(lastUpdate(spectator).equals(List.of(owner.getIndex(), PET_ROCK_NPC, -1)), "Peer sees mount");
        Client joining = player(world);
        command(world, joining, "petmountsync");
        check(lastUpdate(joining).equals(List.of(owner.getIndex(), PET_ROCK_NPC, -1)), "Joining player receives mounted peers");

        command(world, owner, "dismount");
        check(world.getNpcs().count() == initialNpcs + 1, "Dismount restores one follower");
        check(lastUpdate(spectator).equals(List.of(owner.getIndex(), 0, -1)), "Peer sees dismount");
        command(world, owner, "dismount");
        check(world.getNpcs().count() == initialNpcs + 1, "Repeated dismount is idempotent");

        owner.getTimers().set(TimersKt.getACTIVE_COMBAT_TIMER(), 10);
        command(world, owner, "mount");
        check(world.getNpcs().count() == initialNpcs + 1, "Cannot mount during combat");
        owner.getTimers().remove(TimersKt.getACTIVE_COMBAT_TIMER());
        command(world, owner, "mount");
        setTile(owner, 3220, 3220);
        world.getPlugins().executeTimer(owner, mountTimer);
        check(lastUpdate(spectator).equals(List.of(owner.getIndex(), PET_ROCK_NPC, -1)), "Diagonal sprint stays mounted");
        check(world.getNpcs().count() == initialNpcs, "Sprinting keeps the follower hidden");
        PawnMoveExtKt.moveTo(owner, 3221, 3220, 0);
        world.getPlugins().executeTimer(owner, mountTimer);
        check(lastUpdate(spectator).equals(List.of(owner.getIndex(), 0, -1)), "Even a one-tile teleport dismounts");

        command(world, owner, "mount");
        owner.getInventory().set(0, null);
        world.getPlugins().executeTimer(owner, mountTimer);
        check(lastUpdate(spectator).equals(List.of(owner.getIndex(), 0, -1)), "Losing the item clears mount");
        check(world.getNpcs().count() == initialNpcs, "Losing the item cannot create a new follower");

        owner.getInventory().set(0, new Item(PET_ROCK_ITEM, 1));
        command(world, owner, "mount");
        world.getPlugins().executePlayerPreDeath(owner);
        check(lastUpdate(spectator).equals(List.of(owner.getIndex(), 0, -1)), "Death clears mount");
        check(world.getNpcs().count() == initialNpcs, "Death leaves no stray follower");

        command(world, owner, "callpet");
        world.getPlugins().executeLogout(owner);
        check(world.getNpcs().count() == initialNpcs, "Logout removes follower");
        check(owner.getInventory().contains(PET_ROCK_ITEM), "Pet item stays in inventory");
    }

    private static Client player(World world) throws Exception {
        Client player = new Client(world);
        check(world.getPlayers().add(player), "Allocate test player");
        player.setPlayerInfo(world.getNetwork().getPlayerInfoProtocol().alloc(player.getIndex(), OldSchoolClientType.DESKTOP));
        Field username = Client.class.getDeclaredField("loginUsername");
        username.setAccessible(true);
        username.set(player, "mount-test-" + player.getIndex());
        setTile(player, 3218, 3218);
        player.setCurrentHp(10);
        return player;
    }

    private static void setTile(Client player, int x, int z) throws Exception {
        var setTile = java.util.Arrays.stream(Client.class.getMethods())
            .filter(method -> method.getName().startsWith("setTile-")).findFirst().orElseThrow();
        setTile.invoke(player, x | (z << 15));
    }

    private static void command(World world, Client player, String command, String... arguments) {
        check(world.getPlugins().executeCommand(player, command, arguments), "Registered command " + command);
    }

    private static List<List<?>> updates(Client player) throws Exception {
        Field field = Client.class.getDeclaredField("pendingMessages");
        field.setAccessible(true);
        List<List<?>> updates = new ArrayList<>();
        for (Object message : (List<?>) field.get(player)) {
            if (message instanceof RunClientScript) {
                RunClientScript script = (RunClientScript) message;
                if (script.getId() == UPDATE_SCRIPT) updates.add(script.getValues());
            }
        }
        return updates;
    }

    private static List<?> lastUpdate(Client player) throws Exception {
        List<List<?>> updates = updates(player);
        return updates.get(updates.size() - 1);
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
