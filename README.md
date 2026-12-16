# BruzTerrain

Minecraft 1.21.1 / NeoForge 21.1.268 strategic world generator. Java 21.

## Quick start

Build with `gradle clean build` (CI uses Gradle 9.2.1). Install the JAR on the server and compatible clients. Create a **new world** using `level-type=bruzterrain:strategic` (Normal also selects BruzTerrain), with `generate-structures=true`. Set Minecraft's normal `level-seed` or leave it blank for a random seed. The Nether is enabled by default; End travel remains blocked. `bruzterrain:vanilla` selects the original generator.

V7 uses Minecraft's world seed for custom surface, caves, ore provinces and deposits. The separate private geology file is no longer used. Custom deterministic formulas and 512-block geology cells are retained, not replaced by vanilla ore generation. The vanilla structure/feature pipeline provides selected features only: amethyst geodes, Ancient Cities, deep dark/sculk, jungle trees (including cocoa), bamboo, sugar cane, kelp, seagrass, vines and melons. All other Overworld structures and vanilla ores remain disabled by default. Nether worldgen is vanilla. Stone-free remains a debug preset without selected features or structures.

The optional progression crafting datapack has been removed. No replacement recipes have been added. The separate optional industrial biome-tag pack remains available. End-exclusive and some structure-exclusive items may still require an explicit server progression policy.

## World safety

Existing terrain versions 1–6 retain their serialized surface seed and terrain formulas. However, legacy private geology is no longer read, so old private-geology worlds would produce different ores in new chunks. **Do not upgrade a live world without a backup and explicit migration plan.** A fresh V7 world and fresh Distant Horizons cache are recommended. No seed files or saved chunks are automatically deleted. The custom preset tool can change scale/richness/cave options; use the normal Minecraft seed rather than a preset seed.

The vanilla Ancient City set uses the normal world seed and deep dark eligibility; this custom noise generator does not implement vanilla terrain adaptation, so verify city access and burial in-game. Enable Generate Structures. Test geodes, vegetation, chunk persistence and DH using a disposable world before deployment.

## Configuration

`region_scale` 512–8192 (default 2048); `geology_scale` 128–8192 or 0 (legacy linked scale; default 512); `regional_richness` 0–12 (default 4); `terrain_version` 7; `ore_profile` and `cave_profile` default 2 in shipped presets. `vanilla_features` optionally enables all biome features, including overlapping ores; leave false for selective worldgen. `block_nether` false, `block_end` true. `bulk_sections` true. Use `python scripts/make-preset.py --help` for custom presets.

Geological Surveyor: `/give @s bruzterrain:prospector`, 256 uses, two-second cooldown, reports five local deposit-attempt probabilities, not guaranteed actual blocks. OP command `/bruzterrain sample x z` reports terrain and province.

See [geology](docs/GEOLOGY.md), [testing](docs/TESTING.md), [economy](docs/ECONOMY.md), [Distant Horizons](docs/DISTANT-HORIZONS.md) and [V5 history](docs/TERRAIN-V5.md). V6 bounded desert regions remain in V7. CI core tests are not full Minecraft runtime validation.
