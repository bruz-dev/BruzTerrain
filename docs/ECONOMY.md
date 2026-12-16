# Economy, modpack integration and progression

Physical deposits: ferric = iron/zinc; copper = copper/clay; carbon = coal/gravel; precious = gold/emerald; gem = diamond/redstone/lapis; volcanic = quartz/glowstone/ancient debris/magma/soul sand/lava. The geographic provinces are independent of surface biomes. Baseline common ores appear outside the preferred province; rare debris/lava have a lower chance elsewhere. Rich deposits have extra attempts and bigger radii. Ore bodies are chunk-local and can be partially overwritten by earlier ore types; only stone/deepslate is replaced. Balance by actual output measurements, not attempt counts alone. Default resource weights are intentionally provisional.

Create Ore Excavation 1.6.8 has its own hidden-vein placement and recipe system. This mod does not intercept that system or equate it with physical deposits. Optional `bruzterrain-industrial` pack supplies biome tags for custom vein definitions and replaces Diesel Generators' documented `createdieselgenerators:oil_biomes` tag with desert/badlands. Confirm the exact installed jar's tag and placement behavior before using. COE recipes can be configured through KubeJS / datapacks, but version-specific APIs and recipe definitions must be validated. Existing default veins remain unless explicitly replaced. Do not use an untested KubeJS removal script on the live server. Prefer finite high-output regional veins if supported. Disable or reprice universal renewable ores in Create Ultimate Factory and other addons if they erase meaningful scarcity.

The optional progression recipe pack has been removed. V7 restores selected natural features and Ancient Cities, and enables Nether travel. End-exclusive items and other disabled structure loot still need an explicit progression policy.

Run `python scripts/audit-modpack.py /path/to/mods --output audit.json` against the actual mod jars. It inventories worldgen feature definitions, structure and chest loot, ore-like blockstates and recipes referencing resource keywords. This heuristic helps find mods that need manual integration; it is not a recipe graph solver. Add custom alternative recipes or loot as needed. No mod jars were supplied in the prompt, so exact resource IDs and every mod's progression graph cannot be validated here.

References:
- https://github.com/tom5454/Create-Ore-Excavation
- https://github.com/tom5454/Create-Ore-Excavation/issues/171 (KubeJS version-specific caveat)
- https://www.create-france.com/en/wiki/oil-deposits (documented oil biome tag)
- https://mappings.dev/1.21.1/net/minecraft/world/level/chunk/ChunkGenerator.html
- https://docs.neoforged.net/docs/1.21.1/concepts/registries/
