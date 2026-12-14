# Client LOD prototype and private geology

## New worlds
- New strategic presets use `private_geology: true`. The secret file is eight bytes from SecureRandom, persisted under the world directory before generation. Back up both seed and initialized marker; do not include them in client modpacks, public world downloads or public backups. Missing seed with marker present, or an invalid-length seed, aborts startup. If the entire directory is deleted, this safeguard cannot distinguish it from a new world.
- Old worlds retain the serialized default false, preserving their province and ore positions. Do not enable the flag on a populated competitive map without an explicit migration. The public seed continues to govern surface, caves and decoration. Vanilla/modded placed features and third-party hidden reservoirs have independent mechanisms and are not made private by this change.
- The packet does not transmit the ore seed, province map or deposit locations. This is not a guarantee against inference from observed ore samples or other mods.

## Experimental local generation
Use identical new BruzTerrain builds, DH 3.4.1, and Java 21. Add JVM argument `-Dbruzterrain.experimentalClientLods=true` to both the dedicated server and each testing client, BEFORE the launch main class, and create a fresh private-geology test world. Non-strategic, stone-free, vanilla-feature or legacy worlds do not send the packet. The same mod version is required on server and client. DH is optional.

The adapter registers only against the current remote ClientLevel wrapper, not the server or other dimensions. It uses DH's public world generator registration and API_DATA_SOURCES return type. Cached block/biome wrappers and a small reusable column list, no new executor, no actual Minecraft chunks, no ores, caves, trees, structures or building simulation. Surface samples use the same Terrain algorithm and mountain materials. Data are tagged SURFACE, not final authoritative chunk data. DH chooses when/if to request generation. No direct writes into DH databases or overwriteChunkDataAsync calls. Existing server streaming remains untouched. The user must not disable server generation for production until the scheduler works.

## Known blocker
Stock DH multiplayer ordinarily requests generation from the server. The public API documents registration and callbacks but does not promise multiplayer scheduling of client overrides. A registered generator may never receive a callback; no claim that offload works until demonstrated. A version-specific DH client scheduler/queue change may be required, with authoritative server LOD data prioritized over generated previews and server sync-on-load/real-time updates preserved. That scheduler change is not included.

## Acceptance gate
1. Build and run coreTest. Verify seed persistence, separation, missing-file detection, and full-height surface run bounds.
2. Start disposable DH server and two clients with the flag. Look for "Registered experimental client surface generator", then **"First local LOD generation callback completed."** If the second message never occurs, multiplayer scheduling is not working.
3. With DH server distant generation disabled on the test instance only, verify LODs appear beyond visited terrain, and the server's new chunk count does not increase when clients extend render distance. Re-enable streaming afterward.
4. Build a conspicuous tower, change terrain, reconnect from both clients. Real data must win and remain current. Compare shorelines, mountain slopes, negative coordinates, dimension switching, reconnects and fresh caches.
5. Measure client CPU, heap, FPS, LOD generation rates and server MSPT/actual new chunks; a pure model benchmark does not measure the DH renderer or SQLite. Until these gates pass keep the experimental JVM flag disabled on production.

References: https://distant-horizons-team.gitlab.io/distant-horizons/com/seibel/distanthorizons/api/interfaces/override/worldGenerator/IDhApiWorldGenerator.html and https://distant-horizons-team.gitlab.io/distant-horizons/com/seibel/distanthorizons/api/objects/data/IDhApiFullDataSource.html
