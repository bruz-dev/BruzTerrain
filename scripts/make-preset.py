#!/usr/bin/env python3
"""Create a server datapack that overrides the shipped strategic world preset before world creation."""
import argparse, json, pathlib, zipfile
p=argparse.ArgumentParser(description=__doc__)
p.add_argument('seed',type=int);p.add_argument('--scale',type=int,default=2048);p.add_argument('--richness',type=int,default=4)
p.add_argument('--geology-scale',type=int,default=512,help='ore province cell scale, 128..8192 blocks; 0 preserves terrain-linked scale');p.add_argument('--legacy-geology',action='store_true');p.add_argument('--cave-profile',type=int,choices=(1,2),default=2);p.add_argument('--no-caves',action='store_true');p.add_argument('--stone-free',action='store_true');p.add_argument('--allow-nether',action='store_true');p.add_argument('--allow-end',action='store_true');p.add_argument('--safe-sections',action='store_true');p.add_argument('--vanilla-features',action='store_true');p.add_argument('--no-animals',action='store_true');p.add_argument('--output',type=pathlib.Path,default=pathlib.Path('bruzterrain-custom.zip'))
a=p.parse_args()
if not -(2**63)<=a.seed<2**63 or not 512<=a.scale<=8192 or not 0<=a.richness<=12:p.error('seed must be a signed long, scale 512..8192, richness 0..12')
if a.geology_scale!=0 and not 128<=a.geology_scale<=8192:p.error('geology scale must be 0 or 128..8192')
root=pathlib.Path(__file__).resolve().parents[1]
path='data/bruzterrain/worldgen/world_preset/strategic.json'
data=json.loads((root/'src/main/resources'/path).read_text());g=data['dimensions']['minecraft:overworld']['generator'];g['biome_source'].update(terrain_seed=a.seed,region_scale=a.scale)
if a.stone_free and a.vanilla_features:p.error('stone-free cannot be combined with vanilla features')
g.update(geology_scale=a.geology_scale,private_geology=not a.legacy_geology,cave_profile=a.cave_profile,caves=not (a.no_caves or a.stone_free),stone_free=a.stone_free,regional_richness=a.richness,bulk_sections=not a.safe_sections,vanilla_features=a.vanilla_features,populate_animals=not (a.no_animals or a.stone_free),block_end=not a.allow_end,block_nether=not a.allow_nether)
with zipfile.ZipFile(a.output,'w',zipfile.ZIP_DEFLATED) as z:
 z.writestr('pack.mcmeta',json.dumps({'pack':{'pack_format':48,'description':'BruzTerrain custom world settings'}}));z.writestr(path,json.dumps(data,indent=2))
print(a.output)
