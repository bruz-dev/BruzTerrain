# V5: research-driven terrain design

## References and decisions

- SideFX Houdini heightfield terrain creation: https://www.sidefx.com/docs/houdini/heightfields/creation — massing, seeding, lobing, remapping and erosion as separate stages. V5 uses independent regional uplift, lowlands, spurs and material masks instead of a single ridge field.
- Tectonic: https://modrinth.com/project/tectonic — large-scale silhouettes and regional terrain character.
- TerraForged family: https://github.com/foldedapples/TerrainForged — blended regions, coherent mountain chains and erosion features. V5 does not copy its implementation or implement full droplet erosion.
- Red Blob Games: https://www.redblobgames.com/maps/terrain-from-noise/ and https://www.redblobgames.com/maps/mapgen4/ — noise at multiple scales; gameplay-oriented landform control. V5 channels are a local approximation, not a drainage graph or river simulation.
- Gaea: https://docs.gaea.app/reference/nodes/terrain/mountain and https://docs.gaea.app/reference/nodes/derive/slope.html — distinct terrain forms and slope-aware materials.
- Galin et al., A Review of Digital Terrain Modeling: https://doi.org/10.1111/cgf.13657 — realism, control and computational cost tradeoffs.
- Physically-based analytical erosion: https://doi.org/10.1111/cgf.15033 — inspiration for replacing iterative terrain processes with mathematical shaping; V5 is NOT an implementation of this paper.

All new code is original. No third-party source or assets are included.

## Standalone prototype verification

Java 21, Landscape.sample with the existing Terrain.hash, default scale 2048. 100,000 uniformly sampled positions in [-10000,10000) per seed; slope is maximum absolute adjacent x/z difference. Sea spans are sampled along x at 8-block spacing, z every 128 blocks. Lowland is height 66–114 (not a vehicle pathfinding guarantee).

| Seed | Ocean % | Lowland % | Peak | Max slope | Longest sampled sea |
| --- | ---: | ---: | ---: | ---: | ---: |
| 783219401 | 15.085 | 53.860 | 273 | 7 | 1384 |
| 99 | 16.076 | 51.464 | 276 | 9 | 1392 |
| 1 | 13.602 | 47.614 | 275 | 9 | 1384 |
| -100 | 14.486 | 54.213 | 274 | 9 | 1272 |
| 42 | 14.360 | 46.880 | 277 | 8 | 1336 |

All five seeds passed dry grassy spawn checks at 625 positions each. Heightmap-only microbenchmark: 10,548 model chunks/sec, one thread, 2.56 million column samples after warmup. No ore, lighting, scheduler, save, DH, or networking work in benchmark. CoreTest has new V5 regression checks for future local runs; full dependency build and Minecraft/DH visual validation remain outstanding.

## Constraints

No 3D density sampling or hydraulic simulation. Basins are bounded, warped local primitives, not fully natural drainage networks; some regularity may remain. Water uses a single sea level. No automatic guarantee of continuous mountain passes or vehicle clearance. Surface materials and decorations remain ordinary vanilla blocks. New worlds only; older versions preserve height functions. DH uses normal chunks and existing compatibility settings.
