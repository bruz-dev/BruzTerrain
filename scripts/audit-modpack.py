#!/usr/bin/env python3
"""Inventory candidate worldgen-dependent content and economy recipes; heuristic, not a proof of reachability."""
import argparse,json,pathlib,zipfile,collections
p=argparse.ArgumentParser(description=__doc__);p.add_argument('mods',type=pathlib.Path);p.add_argument('--output',type=pathlib.Path,default=pathlib.Path('modpack-audit.json'));a=p.parse_args()
report={};keywords=('nether','end_stone','ender','shulker','blaze','chorus','ancient_debris','elytra','quartz','glowstone','soul_sand','zinc','oil','ore','diamond','redstone','amethyst','prismarine','echo_shard','sculk','trident','sponge','template','heart_of_the_sea','netherite')
for jar in sorted(a.mods.glob('*.jar')):
 row=collections.defaultdict(list)
 try:
  with zipfile.ZipFile(jar) as z:
   for n in z.namelist():
    if n.startswith('data/') and n.endswith('.json'):
     if '/worldgen/placed_feature/' in n or '/worldgen/configured_feature/' in n or '/neoforge/biome_modifier/' in n:row['worldgen'].append(n)
     elif '/loot_table/chests/' in n or '/worldgen/structure/' in n:row['structure_loot'].append(n)
     elif '/recipe/' in n:
      try:
       d=z.read(n).decode('utf-8').lower()
       if any(k in d for k in keywords):row['resource_recipe_candidates'].append(n)
      except (UnicodeError,KeyError):pass
    elif n.startswith('assets/') and '/blockstates/' in n and n.endswith('.json') and any(k in n for k in ('ore','oil','deposit','crystal')):row['resource_blocks'].append(n)
 except (zipfile.BadZipFile,OSError) as e:row['errors'].append(str(e))
 if row:report[jar.name]=dict(row)
a.output.write_text(json.dumps(report,indent=2)+'\n');print(f'{len(report)} jars with candidate entries: {a.output}')
