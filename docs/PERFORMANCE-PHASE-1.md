# Chunk generation performance: phase 1

Goal: 10x saved FULL chunks/sec against the current BruzTerrain master, on the same hardware, seed, settings and modpack. This is a target, not a measured result. Keep V5 heights/biomes, both cave profiles, ore distributions, the spawn-safe path and vanilla scheduling/lighting semantics unchanged.

## Changes

- Mixed non-spawn sections are filled in bedrock, deep stone, stone, surface and water spans, avoiding air writes and repeated base-material classification. The existing singleton-palette path and safe-spawn setters remain.
- V5 skips mountain noise when uplift is zero, skips climate/woodland when the final land class cannot depend on them, and derives the floor remainder from the existing quotient.
- Organic cave lobes outside the requested raster rectangle skip trigonometry.
- Base-column queries reuse a one-chunk, ordered cave raster on each worker after the first repeated request. The first query stays direct for sparse workloads. Cache identity includes terrain instance, profile, chunk coordinates; growth is capped at 16,384 spans, with direct fallback on overflow. This does not change actual chunk cave placement and does not bypass Distant Horizons or vanilla lighting.
- Optional Java Flight Recorder events time geography, section filling, first heightmaps, cave carving, deposits, cave decorations and final heightmaps. No new executor or cross-chunk writes.

## Core checks

Use JDK 21:
    bash scripts/core-test.sh 20000

The suite includes a frozen V5 reference, exact ordered-span cache comparison for both cave profiles, invalidation checks and a warmed cave-column microbenchmark. Compare checksums as well as times. These tests and the Minecraft adapter build have not been executed by the author of this patch; run them before merging.

## Full server baseline

1. Build master and the performance branch with the same Java 21 and Gradle environment (gradle clean build). Use disposable fresh worlds, identical serialized terrain seed, ore/cave/feature flags and identical modpack. Use the same CPU affinity, heap and storage; keep DH disabled for the first comparison.
2. Warm each JVM on an equivalent distinct region. Pregenerate the same 10,000 target chunks with the same compatible pregenerator and worker settings. Count actually saved FULL chunks, not tickets, noise completions or LOD cells. Wait for save/flush; record end-to-end wall time and repeat at least three times. Also compare a cold start.
3. Record throughput, CPU utilization, allocation rate, GC, disk throughput, peak heap, p50/p95/p99 MSPT and TPS. Repeat with the real modpack, DH enabled and representative players/vehicles/factories. A 10x generation speedup that ruins tick latency is a failure.
4. On the server, find the PID using jcmd -l, then start a recording:
    jcmd PID JFR.start name=bruzgen settings=profile duration=120s filename=bruzgen.jfr
   During the recording run the same pregeneration workload. Inspect with JDK Mission Control or:
    jfr print --events dev.bruz.terrain.ChunkGeneration bruzgen.jfr
   Compare stage totals and percentiles, JFR CPU samples and allocation profiles. Record with identical JFR settings on comparison runs; also measure throughput without JFR. Stage timings are noise-stage wall times on individual workers, not saved chunk times.
5. Verify parity with master for block states, biomes, heightmaps, fluids, light, spawn, negative coordinates, all terrain versions and stone-free debug. Compare saved/reloaded chunks and the fast/safe section paths. Validate real chunks versus DH, Create zinc, cave glow lichen and lava lighting. Never test first on the factions production world.

## Next targets, selected by profiling

- If heightmap priming dominates, construct exact heightmaps from the generated surface rather than repeatedly scanning. Keep all heightmap predicates and lifecycle transitions correct.
- If cave/ore block writes dominate, batch only proven-safe mutations, retaining light, fluid and heightmap bookkeeping. No blanket replacement of ChunkAccess.setBlockState.
- If geography dominates, cache lattice corners in bounded chunk-local scratch or evaluate exact row/column batches; compare the frozen sampler for parity.
- If scheduling dominates, tune bounded vanilla worker concurrency and backpressure. Do not introduce nested pools or unbounded futures.
- If lighting, serialization or region-file I/O dominates, focus on those subsystems, using compatible optimizers and pregeneration; changing the noise stage alone cannot provide 10x end-to-end.

10x requires eliminating roughly 90% of baseline end-to-end work at fixed concurrency, or achieving equivalent safe parallel scaling. Measure the bottleneck first. No change to the world format or pregeneration settings is required for this patch.
