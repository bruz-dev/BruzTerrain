# Lightweight underground generation

The original surface algorithm is unchanged. The new optional serialized `caves` field is enabled in the new Normal / Strategic presets. Missing field defaults to false, and stone-free mode always disables carving.

## Geometry
- Dry networks: two independent layers centered on Y−23 and Y47, with 64-block spatial cells, deterministic jittered hubs, ellipsoid chambers and 5–7-block-high passages. Shared boundary hashes give matching tunnel endpoints; not every edge is open, and shallow rock/sea-floor clipping can interrupt connections.
- Water: isolated ellipsoid chambers with local source-water surfaces at Y13–25. Vanilla aquifer levels vary; Y20 is a common band, not a fixed vanilla level.
- Lava: isolated chambers with lava source blocks at Y−55 and below, with air above. Vanilla deep cave lava similarly occurs below Y−54.
- No 3D density noise, iterative aquifer solver, or cross-chunk writes. Rasterization visits only intersecting horizontal bounds, then emits vertical spans. Pools and dry layers are separated by rock. At least seven blocks of cover remain; no surface openings. Bedrock remains intact. The old scattered lava deposits are suppressed when cave generation is enabled.
- The adapter writes through ChunkAccess.setBlockState before ore placement; a column query uses the same rasterizer and roof limit. Lighting and saving remain vanilla. Modded features or subsequent mining can alter cave geometry and fluid behavior.

## Test and performance
Java 21 standalone CaveTest, using the existing Terrain hash implementation: 20,208,363 checks passed across 600 chunks / five seeds. Checks cover output bounds, identical overlapping span values, lava depth, and exact chunk-vs-column agreement. Rasterizer-only benchmark: 307,528 chunks/s in a 50,000-chunk warmed-up single-thread run, approximately 645.6 proposed blocks/chunk (including overlapping spans, before roof clipping). This does NOT measure Minecraft block writes, lighting, save time, fluid behavior, or DH. The standalone test is included in CoreTest. Full NeoForge adapter build, in-game fluid behavior and Distant Horizons 3.4.1 parity remain unverified.

References: https://minecraft.wiki/w/Aquifer and https://minecraft.wiki/w/Lava .

## Profile 2 — organic karst

New worlds select cave_profile=2. Profile 1 remains available for existing saves. The 96-block lattice has two staggered dry networks centered near Y−27 and Y39. Four rounded tapered segments with seeded bends and variable elevation form each connection; overlapping rotated lobes create larger irregular rooms. Water chambers center at Y8–12 and deep lava chambers at Y−54, separated in elevation from dry tunnels; clipping can interrupt passages. No surface entrances are introduced. Cave decoration runs after ore placement and only on final exposed dry floor/ceiling boundaries; it does not replace ore or fluids. Sparse supported glow lichen and pointed dripstone use vanilla states. Decorations are not emitted in base-column queries. The core test checks geometry and fluid parity but does not test Minecraft lighting, block survival, liquid ticks, visual quality or full generation speed.
