# BruzTerrain 0.1.0-alpha — source release

Minecraft **1.21.1**, NeoForge **21.1.268**, Java **21**. Strategic industrial terrain for BruzFactions / Create / Create Aeronautics. Independent of BruzFactions; no runtime dependency on KubeJS or Distant Horizons.

**Status:** Java-only geography/deposit engine tested; Minecraft/NeoForge adapter source not dependency-compiled or run. This ZIP is not an installable mod and does not contain a JAR. Distant Horizons 3.4.1, Create 6.0.10 and the supplied full modpack have not been integration-tested. Read `docs/TESTING.md` before using a competitive server. This is an alpha source implementation, not a production-certified release.

## Build and launch

1. Install JDK 21 and Gradle 9.2.1 (or an MDG-compatible Gradle 8.14+). Set `JAVA_HOME`. Internet access is needed for first dependency resolution. Open this folder as a Gradle project, or run `gradle clean build`. Scripts: `scripts/build.bat` / `scripts/build.sh`. To create a standard wrapper locally: `gradle wrapper --gradle-version 9.2.1`. No wrapper binary is bundled.
2. Run `gradle runServer` or `gradle runClient` for a disposable dev test; accept the EULA if prompted. Expected JAR after successful build: `build/libs/bruzterrain-0.1.0-alpha.jar`. Copy the JAR, not this project ZIP, to server and client `mods/`.
3. Use a **NEW world**. In `server.properties` set `level-type=bruzterrain:strategic` (or `bruzterrain:strategic_nether` to keep Nether travel). On singleplayer choose BruzTerrain in World Type. Set `generate-structures=false` for a fully structure-free server. Overworld generator explicitly skips structures either way.
4. For Overworld-only play copy `extras/bruzterrain-progression` (the folder containing `pack.mcmeta`) into the new world's `datapacks/` folder before first start. Optional `extras/bruzterrain-industrial` narrows oil biome eligibility and provides COE biome tags; verify installed mod assets before enabling. Do not install the extras on an unrelated world.
5. Start on a disposable world. `/bruzterrain sample 0 0` should report `PLAINS` with a seed-dependent dry elevation. Optional `/worldborder set 20000`. Keep normal simulation distance low during load tests. Follow `docs/DISTANT-HORIZONS.md` before enabling distant generation. 

## Terrain

- Full -64..319 build range; sea level 63; safe rolling origin. Rolling plains, hills, continental oceans, coherent relief, forests, beaches, deserts, rivers, seas and volcanic ridges. Lightweight deterministic caves and pools in new presets; no vanilla aquifer simulation, structure starts/references or vanilla placed features by default.
- Deterministic 2D value noise, direct singleton section palettes for solid interiors, no work for empty upper sections, one bounded scratch buffer and quart-biome cache per generation thread. Uses vanilla scheduler, standard biome holders, heightmaps and lighting, ordinary chunk save formats. No new executors or mixins.
- Six independent geological provinces; ordinary deposits everywhere, richer/larger bodies in preferred regions. Vanilla ores, Create zinc if installed, deep ancient debris, quartz, glowstone, clay, gravel, magma, soul sand and sealed lava pockets. Deposits are physical, not COE hidden reservoirs. No block-entity placements during terrain generation.
- Cheap local trees, plants, cactus and sugar cane, no cross-chunk writes; normal initial animal spawning can be disabled. Trees use persistent leaves (intentional; clear manually). Standard biome spawn tables and subsequent mob spawning remain intact.
- Two vanilla dimension definitions remain registered for compatibility, while ordinary NeoForge travel to configured destinations is cancelled. Operator commands and mods bypassing travel events need separate testing; this is not a universal dimension firewall.
- No economic tariffs, faction checks, trade gates or enforced ownership; geography works independently of political systems.

## Configure before creating the world

The terrain seed is an explicit serialized **terrain_seed**, not Minecraft's `level-seed`. This makes biome/terrain output deterministic even when a third-party LOD system uses an alternate RandomState. The bundled preset intentionally has a fixed seed (783219401). Choose a new secret terrain seed for competitive worlds; otherwise anyone with the source can predict ore positions.

Run `python scripts/make-preset.py 815627193 --scale 2048 --richness 4 --output bruzterrain-custom.zip` and install that generated pack in the new world `datapacks/` directory before world creation. Use `level-type=bruzterrain:strategic`. Ensure it has higher priority than mod data and verify the selected preset in-game. The vanilla `level-seed` can be set to the same number for consistency but does not control terrain. Singleplayer custom seed: add the generated pack in the world creation datapack screen. Alternatively edit the preset JSON and rebuild before world creation. Never change seed, scale, or feature settings mid-world: seams or duplicate deposits result.

| Field | Default | Meaning |
|---|---|---|
| `terrain_seed` | 783219401 | signed 64-bit map seed |
| `region_scale` | 2048 | geography / geology scale, 512..8192 |
| `regional_richness` | 4 | extra deposit attempts in preferred province, 0..12 |
| `bulk_sections` | true | singleton-palette fast path; false uses section writes |
| `vanilla_features` | false | if true, vanilla/modded placed features replace cheap decoration; slower and may duplicate ores |
| `populate_animals` | true | initial passive mob generation |
| `block_end` | true | cancel ordinary travel to End |
| `block_nether` | true | cancel ordinary travel to Nether |

Script flags: `--safe-sections`, `--vanilla-features`, `--no-animals`, `--allow-nether`, `--allow-end`. Biome list order is plains, forest, desert, mountain, ocean, river, beach, volcanic. Keep exactly eight entries. Existing level.dat stores generator settings; changing the preset alone does not update an existing world.

## Performance

Run `scripts/core-test.sh` or `scripts/core-test.bat` for the dependency-free Java test and microbenchmark. Results from this environment: `docs/CORE-TEST-RESULTS.txt`. Model chunks are height/land samples plus deposit proposals hashed for verification; **not generated Minecraft chunks**. Actual throughput is limited by chunk lifecycle dependencies, palette writes, heightmaps, lighting, region serialization, compression, disk I/O, networking, mod hooks and DH LOD computation. No 1,000+ fully saved chunks/sec claim is made. See full benchmark plan.

## Files

- `src/main/java/dev/bruz/terrain/core/`: pure Java geography + geology
- `StrategicGenerator.java`, `ProvinceBiomeSource.java`: Minecraft adapter
- `BruzTerrain.java`: registration, dimension travel hook, diagnostic command
- `src/main/resources`: world presets, mod metadata, translation
- `extras`: optional progression and industrial datapacks
- `scripts`: build, test, custom preset, modpack inventory/audit
- `docs`: compatibility, limitations, test plan, design notes and actual test results

## Terrain v2

New Normal worlds (`minecraft:normal`) and strategic presets now use terrain v5; select `bruzterrain:vanilla` for the original Minecraft generator. Existing worlds without `terrain_version` retain v1 geography. Create a new world for v2, and use a new DH cache. `bruzterrain:stone_free` removes normal underground stone/deepslate and retains the surface shell and exposed deposits (no lava deposits or initial animals). It is a debug preset, not a survival world. `stone_free` cannot be combined with vanilla_features. The custom seed script supports `--stone-free`; continue selecting the named strategic preset when using that script.

Distant Horizons 3.4.x: select **Chunks Only** under Distant Generator Plan and **Full** under chunk generation mode for real chunks. Approximate surface-first generation can show false oceans; see docs/DISTANT-HORIZONS.md. Existing cached LODs may need a reset. The core-only v2 benchmark in the authoring environment was 15,909 model chunks/sec; this is not Minecraft chunk throughput.

## Terrain v3 — Battlefield landscape

Terrain v3 introduced rolling, grass-covered ridges, wide lowland valleys, river corridors, irregular woodland patches, open grassland and deep coastal basins. Higher rocky summits are reserved for major uplands. A versioned formula keeps v1/v2 saved geography intact. **Use a new world and fresh DH LOD data for v3.** World spawn in v3 is set to the actual surface at the origin at creation, avoiding the old fixed Y=69 spawn and the vanilla noise-based spawn search (this bypasses vanilla bonus chest generation). The nearby 9×9 chunk area uses ordinary chunk setters and preserves section identity; heightmaps are primed before deposit placement and again after. These changes address plausible spawn defects but do not establish the root cause without logs and an in-game reproduction.

Core Java 21 test: 2,882,065 assertions passed; largest sampled adjacent slope 3 blocks; 10,920 model chunks/s in a 10,000-chunk single-thread run (not Minecraft throughput). Five seeds passed the central clearing checks. Full game compilation, spawn lighting and DH remain to be tested.

## Terrain v4 — Mountain walls and compact inland seas

New Normal, Strategic and Stone-free Debug worlds use terrain_version=4. Existing worlds keep their serialized v1–v3 geography. Create a new world for v4 and use fresh Distant Horizons LOD data. The quadratic ridge profile rises steeply toward a variable Y278–302 crest, with a 17+ block gap to the build ceiling. Lowlands retain rolling hills and forest patches. Independent jittered inland-sea basins fit within 1600-block cells, instead of multi-thousand-block oceans; most cells contain a basin. Rivers are separate and can connect bodies of water. At 128 DH chunks (2048 blocks) or higher, the opposite shore is within the geometric distance target for individual seas, although mountain occlusion, fog and LOD availability affect actual visibility.

Standalone Java 21 geography checks (five seeds, 100,000 random positions and horizontal ocean-span transects per seed): 23.1–24.1% ocean; maximum sampled height Y299–300; maximum sampled adjacent slope 7 blocks; longest sampled ocean span 1248 blocks (8-block transect resolution). A single-thread heightmap-only run measured 19,872 model chunks/s for 10,000 chunks, excluding ore generation, Minecraft, lighting and saving. Runtime compilation and modpack integration not verified. The existing direct heightmap and bulk palette pipeline is unchanged.

## Terrain v5 — authored procedural landscapes

V5 replaces uniform ridge walls with regional uplift masks, broad foothills, ridged gradient-noise spurs, variable saddles, lowland-only channels and irregular warped coastal basins. Upper elevations are compressed rather than clipped. The Minecraft adapter derives rock and snow masks from actual neighboring slopes, reusing in-chunk heights and sampling across chunk edges only as required; base-column queries use the same material rules. Forests include spruce and broadleaf trees. Older terrain versions retain their original geography. New Normal and strategic presets use V5; create a new world and new DH cache. See `docs/TERRAIN-V5.md` for research and measured prototype results. Full NeoForge/DH integration is not yet verified.

## Underground update (V5)

New Normal and Strategic worlds enable `caves: true`. The serialized codec defaults to false when absent, preserving older saves. Stone-free Debug disables caves; `scripts/make-preset.py --no-caves` disables them in a custom preset. Dry interconnected chambers and passages center on Y−23 and Y47; isolated underground water chambers have local surfaces at Y13–25 and deep lava pools have a surface at Y−55. Cave geometry is bounded and deterministic, clipped to the current chunk, and leaves at least seven solid blocks beneath the terrain surface. The existing scattered lava deposits are skipped when caves are enabled. These are mining-access caves, not surface-opening caves or a complete simulation of vanilla aquifers. Ordinary ore deposits still generate in the remaining stone; cave blocks are written through the vanilla chunk setter before ore generation. Base-column queries include the same caves and pools. See `docs/UNDERGROUND.md` for validation and limits. Create a new world for the new preset to apply; do not change an existing world's serialized settings mid-world.

## Regional economy and geological surveyor

New presets select `ore_profile: 2`: strong geological specialization, with all resources still obtainable (at lower deposit frequencies) outside their preferred provinces. Existing saves without this field keep the original profile 1. Create a new world to use the new economy. The Geological Surveyor (`bruzterrain:prospector`) has no built-in crafting recipe; obtain it from the Tools & Utilities creative tab or with `/give @s bruzterrain:prospector`, or supply a custom acquisition route in your modpack. Right-click in the air to see only the five available resources with the highest chance of at least one deposit attempt per newly generated chunk in the local chunk-center province, sorted highest first. Equal probabilities are ranked by expected deposit frequency. The surveyor has 256 base durability and consumes one durability per successful survival-mode survey. No actual blocks or ore coordinates are scanned. The probabilities are before overlap and terrain/cave clipping and exclude third-party features, recipes and hidden extraction reservoirs. See `docs/GEOLOGY.md` for balance and integration notes.

## Organic caves (cave_profile 2)

New Normal and Strategic presets use organic caves: curved variable-width tunnels, overlapping asymmetric chambers, scalloped walls, irregular underground lakes, deep lava chambers, and sparse moss, dripstone, calcite, tuff, basalt, amethyst and glow lichen decoration. Existing saves default to profile 1 (original geometry). `--no-caves` still disables caves; stone-free mode always disables them. The surface terrain and ore profile are unchanged. Create a new world for the new preset. The model is deterministic, bounded and only rasterizes intersecting primitives; no full 3D noise or vanilla cave feature dispatch. The adapter decorates final exposed floor and ceiling boundaries after ore placement, without replacing ores or writing into neighboring chunks. Base-column queries reproduce cavity and liquid geometry, not decorations or ore blocks. No claim of full chunk throughput or runtime compatibility until in-game testing.

## Private geology

New presets use `private_geology: true`. The server creates an independent random seed in `<world>/bruzterrain-private/geology.seed` before world generation. Back up that entire directory, never distribute it to clients. Both geological provinces and deposit attempts use that seed, and the surveyor uses the same geology. Older saves retain the public legacy layout unless deliberately migrated. No migration is supplied. Vanilla and third-party placed features are not covered by this seed separation. Public geometry and cave decorations remain predictable by design.

Distant Horizons uses its standard generation, caching and multiplayer streaming. BruzTerrain does not send a public terrain seed packet or register a client-side LOD generator. See `docs/DISTANT-HORIZONS.md` for the existing compatibility settings.

## Compact geological provinces

New Normal, Strategic and Stone-free presets use `geology_scale: 512`, independently of the unchanged 2048-block surface `region_scale`. This is one quarter of the previous nominal geological cell width and one sixteenth of its area. Actual Voronoi boundaries vary, and adjacent cells of the same ore province may merge. Ore sizes, depth bands, frequencies, richness and private server geology seed are unchanged. The surveyor and `/bruzterrain sample` use the same chunk-center assignment as deposit generation. Set `--geology-scale 256` (128–8192 allowed; 0 = legacy) in the preset script to adjust the scale before world creation. Existing saves retain their serialized settings and previously generated ore blocks are not rewritten. Use a new world to apply the new default.

## Terrain V6 — bounded deserts

New Normal, Strategic, Strategic Nether and Stone-free presets select `terrain_version: 6`. V6 retains V5 elevations, river/coast geometry, mountain materials, caves and geological seed/scale. It replaces only dry-lowland desert selection with jittered, rotated, irregular regions bounded within 1024–2400-block cells, and excludes deserts within 850 blocks of spawn. Existing serialized versions 1–5 retain their previous output; use a fresh world and new Distant Horizons cache to adopt V6. Changing the version of an existing world is not an automatic migration and may create biome/material seams. The core regression checks both coordinate axes, negative coordinates, multiple seeds/scales, spawn and unchanged elevations.
