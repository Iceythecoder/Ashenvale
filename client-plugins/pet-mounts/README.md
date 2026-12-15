# Alter Pet Mounts

The client code is adapted from [BigTunaa4's Pet Mounts 1.4.0](https://github.com/BigTunaa4/Pet-Mounts/tree/82bcb030bf11087eb43caedec13c2001604ad517). See [LICENSE](LICENSE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Alter uses Kotlin 2.0.20, Gradle and RSProt's OSRS 228 protocol. The matching RSProx RuneLite build identifies its launcher API as 1.10.50. This port uses that client's render-listener and colour-picker APIs. It keeps the upstream mount composition, rig, rider motion, saddle, reins, effects, and stable UI. Game meshes, animations and sounds are looked up in the active cache. Until an owned creature has a server mapping, its upstream catalog entry is cosmetic outside Alter and cannot be mounted on Alter.

Alter previously had no pet follower content. The server checks inventory ownership and creates at most one follower per player. Riding replaces the follower with a replicated mount state. Dismounting restores the follower while the owner still holds the item. These pets have no gameplay movement bonus. Logout, death, losing the item, and entering a restricted area clear the state. Teleporting and combat dismount the rider.

The server maps 21 inventory pets, including Pet rock, Hellpuppy, Bloodhound, Vorki and Prince Black Dragon. The RSCM item and NPC mappings live in `PetMountsPlugin.kt` on the server. Add a verified mapping and a compatible client fit when adding an owned mount. On Alter, type `::callpet` to call a follower. Right-click that follower to ride or use `::ride`, `::mount`, or the Mount Stable button. Use `::dismount` to get off, or `::dismisspet` to dismiss the follower.

The server packs scripts 15010 and 15011 in cache index 12 with collision checks. The first sends the player's mount NPC definition and local follower index to the plugin, including a snapshot on login. The second forwards UI actions through the existing game command packet. A matching client cache and the plugin jar are required to see the rider models. Shift reveals the normal player menus on revision 228.

## Build and verification

Run `build.ps1 -Test` with RSProx's RuneLite 1.10.50 repository available. This builds the client jar and runs the vendored unit tests. Install the jar in the matching RSProx profile's `sideloaded-plugins` directory and launch in developer mode.

Build the server with `:game-server:installDist`. For the lifecycle check, run `integration/PetMountLifecycleCheck.java` with Java 17 and the built server's `lib/*` classpath from the `game-server` subdirectory of a disposable Alter installation configured with an unused game port. The check boots an actual server and verifies ownership, repeated actions, peer updates, and cleanup.
