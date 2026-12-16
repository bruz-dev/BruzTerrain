# Geological economy, profile 2

Each chunk is assigned the same province as its center. Voronoi geological regions use a separate `geology_scale` (512 blocks by default in new presets), independent of surface `region_scale`, biome and terrain height. A geological cell has nominal area 512² blocks (1024 chunks), one-sixteenth of the old 2048² scale; actual cells are irregular and adjacent cells of the same province may form larger contiguous resource districts. Existing saves without `geology_scale` (or with 0) retain the old terrain-linked scale. V7 uses the normal Minecraft world seed for both terrain and geology. Legacy private seed files are ignored; start a fresh world to avoid ore discontinuities. `scripts/make-preset.py --geology-scale 256` selects smaller cells; allowed values are 128–8192 or 0 for legacy. The surveyor and generation both call Deposits.frequency. Rates are in deposit attempts per fresh chunk, before placement, ore overlap, cave clipping and surface clipping.

| Resource | Preferred province | Home attempts | Elsewhere | Ratio |
| --- | --- | ---: | ---: | ---: |
| Iron | Ferric | 3.50 | 0.65 | 5.38 |
| Zinc | Ferric | 2.40 | 0.08 | 30 |
| Copper | Copper | 3.00 | 0.25 | 12 |
| Coal | Carbon | 3.60 | 0.70 | 5.14 |
| Gold | Precious | 1.90 | 0.10 | 19 |
| Redstone | Gem | 2.20 | 0.12 | 18.33 |
| Diamond | Gem | 0.65 | 0.02 | 32.5 |
| Lapis | Gem | 1.25 | 0.08 | 15.63 |
| Emerald | Precious | 0.65 | 0.03 | 21.67 |
| Quartz | Volcanic | 2.40 | 0.06 | 40 |
| Ancient debris | Volcanic | 0.28 | 0.01 | 28 |
| Glowstone | Volcanic | 1.00 | 0.04 | 25 |
| Magma | Volcanic | 1.20 | 0.08 | 15 |
| Soul sand | Volcanic | 1.00 | 0.05 | 20 |
| Clay | Copper | 1.80 | 0.45 | 4 |
| Gravel | Carbon | 1.50 | 0.55 | 2.73 |

The integer part of the rate is guaranteed attempts and the fractional part is one additional deterministic Bernoulli attempt. For rates >=1, at least one attempt is guaranteed, not at least one successful deposit. Deposit size is the same in each province for each resource in this profile. Richness 4 gives the table above; preferred rates scale with (richness+4)/8, rounded to the nearest 0.01. All rates are nonzero so trade is incentivized rather than enforced. Existing lava pocket policy is preserved where applicable, and underground caves/pools are unaffected.

## Usage

The Geological Surveyor has no built-in crafting recipe. Obtain it from the Tools & Utilities creative tab or use `/give @s bruzterrain:prospector` to test; right-click in air to survey. The report lists only the five available resources with the highest chance of at least one deposit attempt per fresh chunk, as percentages (highest first; equal chances are ranked by expected frequency). Reports are server-side and private, two-second cooldown, one durability consumed per successful survival-mode survey (256 base uses), no ore-coordinate or chunk scanning, and work in existing BruzTerrain worlds using their own serialized profile. The item uses its own survey-instrument model texture.

New worlds select ore_profile 2; old generator data defaults to 1. Changing existing generator data will not rewrite previously generated chunks. No automated migration. Use a fresh world for a fair economy.

## Pack balance

Create cobblestone processing, renewable iron/gold/zinc recipes, Ultimate Factory, villager trades and Create Ore Excavation reservoirs can undermine the geological economy. This commit does not override recipes or third-party deposits. Audit those production chains using JEI/KubeJS; prioritize renewable routes requiring geographically scarce industrial inputs instead of ownership gates. This feature cannot guarantee player trade without that audit. Test ore rates and mining yields in-game before launch. Full modpack runtime validation is still required.
