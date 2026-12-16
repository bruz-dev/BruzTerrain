package dev.bruz.terrain;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bruz.terrain.core.Deposits;
import dev.bruz.terrain.core.Caves;
import dev.bruz.terrain.core.CaveColumnCache;
import dev.bruz.terrain.core.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class StrategicGenerator extends ChunkGenerator {
    public static final MapCodec<StrategicGenerator> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
        BiomeSource.CODEC.fieldOf("biome_source").forGetter(g->g.getBiomeSource()),
        Codec.intRange(0,12).optionalFieldOf("regional_richness",4).forGetter(g->g.richness),
        Codec.BOOL.optionalFieldOf("bulk_sections",true).forGetter(g->g.bulk),
        Codec.BOOL.optionalFieldOf("vanilla_features",false).forGetter(g->g.vanillaFeatures),
        Codec.BOOL.optionalFieldOf("populate_animals",true).forGetter(g->g.populateAnimals),
        Codec.BOOL.optionalFieldOf("block_end",true).forGetter(g->g.blockEnd),
        Codec.BOOL.optionalFieldOf("block_nether",true).forGetter(g->g.blockNether),
        Codec.BOOL.optionalFieldOf("stone_free",false).forGetter(g->g.stoneFree),
        Codec.BOOL.optionalFieldOf("caves",false).forGetter(g->g.caves),
        Codec.intRange(1,2).optionalFieldOf("ore_profile",1).forGetter(g->g.oreProfile),
        Codec.intRange(1,2).optionalFieldOf("cave_profile",1).forGetter(g->g.caveProfile),
        Codec.intRange(0,8192).optionalFieldOf("geology_scale",0).forGetter(g->g.geologyScale)
    ).apply(i,StrategicGenerator::new));
    private static final BlockState AIR=Blocks.AIR.defaultBlockState(), STONE=Blocks.STONE.defaultBlockState(),
        DEEP=Blocks.DEEPSLATE.defaultBlockState(), BEDROCK=Blocks.BEDROCK.defaultBlockState(),
        WATER=Blocks.WATER.defaultBlockState(), LAVA=Blocks.LAVA.defaultBlockState(), CAVE_AIR=Blocks.CAVE_AIR.defaultBlockState(), DIRT=Blocks.DIRT.defaultBlockState(), GRASS=Blocks.GRASS_BLOCK.defaultBlockState(),
        SAND=Blocks.SAND.defaultBlockState(), SANDSTONE=Blocks.SANDSTONE.defaultBlockState(),
        GRAVEL=Blocks.GRAVEL.defaultBlockState(), BASALT=Blocks.BASALT.defaultBlockState();
    private static final EnumSet<Heightmap.Types> WG_MAPS=EnumSet.allOf(Heightmap.Types.class);
    private final ProvinceBiomeSource regional;
    private final int richness,oreProfile,caveProfile,geologyScale;
    private final boolean bulk,vanillaFeatures,populateAnimals,blockEnd,blockNether,stoneFree,caves;
    private volatile Terrain depositTerrain;
    private record OrePair(BlockState normal,BlockState deep){}
    private volatile EnumMap<Deposits.Ore,OrePair> ores;
    private static final class Scratch {
        final int[] h=new int[256],styles=new int[256];
        final Terrain.Land[] l=new Terrain.Land[256];
        final java.util.BitSet caveFloors=new java.util.BitSet(128*256),caveCeilings=new java.util.BitSet(128*256);
        // 384 blocks plus the empty-column sentinel fit in nine bits.
        final net.minecraft.util.SimpleBitStorage floor=new net.minecraft.util.SimpleBitStorage(9,256);
        final net.minecraft.util.SimpleBitStorage surface=new net.minecraft.util.SimpleBitStorage(9,256);
    }
    private static final ThreadLocal<Scratch> SCRATCH=ThreadLocal.withInitial(Scratch::new);
    private static final ThreadLocal<CaveColumnCache> COLUMN_CAVES=ThreadLocal.withInitial(CaveColumnCache::new);
    @jdk.jfr.Name("dev.bruz.terrain.ChunkGeneration")
    @jdk.jfr.Label("BruzTerrain noise stage")
    @jdk.jfr.Category({"BruzTerrain","World generation"})
    @jdk.jfr.StackTrace(false)
    static final class GenerationEvent extends jdk.jfr.Event {
        int chunkX,chunkZ;
        @jdk.jfr.Timespan(jdk.jfr.Timespan.NANOSECONDS) long geography;
        @jdk.jfr.Timespan(jdk.jfr.Timespan.NANOSECONDS) long sections;
        @jdk.jfr.Timespan(jdk.jfr.Timespan.NANOSECONDS) long firstHeightmaps;
        @jdk.jfr.Timespan(jdk.jfr.Timespan.NANOSECONDS) long caveCarving;
        @jdk.jfr.Timespan(jdk.jfr.Timespan.NANOSECONDS) long deposits;
        @jdk.jfr.Timespan(jdk.jfr.Timespan.NANOSECONDS) long caveDecoration;
        @jdk.jfr.Timespan(jdk.jfr.Timespan.NANOSECONDS) long finalHeightmaps;
        private long previous;
        long lap(){long now=System.nanoTime(),delta=now-previous;previous=now;return delta;}
    }
    private static final jdk.jfr.EventType GENERATION_EVENT=jdk.jfr.EventType.getEventType(GenerationEvent.class);
    public StrategicGenerator(BiomeSource source,int richness,boolean bulk,boolean vanillaFeatures,boolean populateAnimals,boolean blockEnd,boolean blockNether,boolean stoneFree,boolean caves,int oreProfile,int caveProfile,int geologyScale){
        super(source,biome->generationSettings(source,biome,vanillaFeatures,stoneFree));
        if(!(source instanceof ProvinceBiomeSource p))throw new IllegalArgumentException("bruzterrain:strategic requires bruzterrain:regional biome_source");
        this.regional=p;this.richness=richness;this.bulk=bulk;this.vanillaFeatures=vanillaFeatures;this.populateAnimals=populateAnimals;this.blockEnd=blockEnd;this.blockNether=blockNether;this.stoneFree=stoneFree;this.caves=caves&&!stoneFree;this.oreProfile=oreProfile;this.caveProfile=caveProfile;
        if(geologyScale!=0&&geologyScale<128)throw new IllegalArgumentException("geology_scale must be 0 (legacy) or 128..8192");
        this.geologyScale=geologyScale;
        if(stoneFree&&vanillaFeatures)throw new IllegalArgumentException("stone_free is incompatible with vanilla_features");
    }
    public Terrain terrain(){return regional.terrain;}
    Terrain geology(){
        Terrain surface=terrain();
        int scale=geologyScale==0?surface.scale():geologyScale;
        if(scale==surface.geologyScale())return surface;
        var current=depositTerrain;
        if(current==null||current.seed()!=surface.seed()){
            current=new Terrain(surface.seed(),surface.scale(),surface.version(),scale);
            depositTerrain=current;
        }
        return current;
    }
    // Retain the vanilla placement modifiers, order, random streams and biome filters
    // for selected features, without enabling vanilla ore generation or all mod features.
    private static final java.util.Set<String> SELECTED_FEATURES=java.util.Set.of(
        "amethyst_geode","bamboo_light","bamboo","trees_jungle","patch_sugar_cane",
        "patch_sugar_cane_desert","patch_sugar_cane_swamp","patch_sugar_cane_badlands",
        "kelp_cold","kelp_warm","seagrass_normal","seagrass_simple","seagrass_river",
        "seagrass_deep","seagrass_cold","seagrass_warm","seagrass_deep_cold","seagrass_deep_warm",
        "sculk_vein","sculk_patch_deep_dark","patch_melon","patch_melon_sparse","vines");
    private static net.minecraft.world.level.biome.BiomeGenerationSettings generationSettings(
        BiomeSource source,net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome,
        boolean all,boolean stoneFree){
        var settings=biome.value().getGenerationSettings();
        if(all)return settings;
        if(stoneFree||!(source instanceof ProvinceBiomeSource p)||p.terrain.version()<7)
            return net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY;
        var builder=new net.minecraft.world.level.biome.BiomeGenerationSettings.PlainBuilder();
        var steps=settings.features();
        for(int i=0;i<steps.size();i++)for(var feature:steps.get(i)){
            var key=feature.unwrapKey();
            if(key.isPresent()&&key.get().location().getNamespace().equals("minecraft")
                &&SELECTED_FEATURES.contains(key.get().location().getPath()))builder.addFeature(i,feature);
        }
        return builder.build();
    }
    private boolean selectedWorldgen(){return terrain().version()>=7&&!stoneFree;}
    public boolean blocks(ResourceLocation dimension){return (blockEnd&&dimension.equals(Level.END.location()))||(blockNether&&dimension.equals(Level.NETHER.location()));}
    @Override protected MapCodec<? extends ChunkGenerator> codec(){return CODEC;}
    @Override public int getSeaLevel(){return Terrain.SEA;}
    @Override public int getMinY(){return Terrain.MIN_Y;}
    @Override public int getGenDepth(){return 384;}
    @Override public int getSpawnHeight(LevelHeightAccessor height){return Math.max(height.getMinBuildHeight()+1,Math.min(height.getMaxBuildHeight()-2,terrain().column(0,0).height()+1));}
    // V5 materials derive from actual neighboring column heights, including across chunk edges.
    private int mountainStyle(int h,int slope){
        if(h>=245&&slope<=1)return 2;
        return slope>=2||h>=210?1:0;
    }
    private int columnStyle(int x,int z,Terrain.Column c){
        if(terrain().version()<5||c.land()!=Terrain.Land.MOUNTAIN||stoneFree)return 0;
        int h=c.height(),slope=0;
        slope=Math.max(slope,Math.abs(h-terrain().column(x-1,z).height()));
        slope=Math.max(slope,Math.abs(h-terrain().column(x+1,z).height()));
        slope=Math.max(slope,Math.abs(h-terrain().column(x,z-1).height()));
        slope=Math.max(slope,Math.abs(h-terrain().column(x,z+1).height()));
        return mountainStyle(h,slope);
    }
    private BlockState base(int y,int h,Terrain.Land land,int style){
        if(stoneFree){
            if(y==Terrain.MIN_Y)return BEDROCK;
            if(y>h)return y<=Terrain.SEA?WATER:AIR;
            if(y<h-3)return AIR;
            // Solid, non-falling surface shell; underground ore bodies remain exposed.
            if(land==Terrain.Land.OCEAN||land==Terrain.Land.RIVER||land==Terrain.Land.BEACH||land==Terrain.Land.DESERT)return Blocks.CLAY.defaultBlockState();
            return y==h?GRASS:DIRT;
        }
        if(y==Terrain.MIN_Y)return BEDROCK;
        if(y>h)return y<=Terrain.SEA?WATER:AIR;
        if(y>=h-3){
            return switch(land){
                case DESERT,BEACH -> y>=h-2?SAND:SANDSTONE;
                case OCEAN,RIVER -> y==h?GRAVEL:STONE;
                case MOUNTAIN -> terrain().version()>=5?(style==2?(y==h?Blocks.SNOW_BLOCK.defaultBlockState():STONE):style==1?STONE:y==h?GRASS:DIRT):h>(terrain().version()>=3?190:110)?STONE:y==h?GRASS:DIRT;
                case VOLCANIC -> BASALT;
                default -> y==h?GRASS:DIRT;
            };
        }
        return y<0?DEEP:STONE;
    }
    // Only for fresh standard chunks. Every surface material blocks motion,
    // and water raises all maps except the two ocean-floor variants.
    private static void installHeightmaps(ChunkAccess chunk,Scratch s){
        for(int i=0;i<256;i++){
            s.floor.set(i,s.h[i]+1-Terrain.MIN_Y);
            s.surface.set(i,Math.max(s.h[i],Terrain.SEA)+1-Terrain.MIN_Y);
        }
        for(Heightmap.Types type:WG_MAPS){
            boolean floor=type==Heightmap.Types.OCEAN_FLOOR||type==Heightmap.Types.OCEAN_FLOOR_WG;
            // setHeightmap copies the packed data into the chunk's own storage.
            chunk.setHeightmap(type,(floor?s.floor:s.surface).getRaw());
        }
    }

    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender,RandomState random,StructureManager structures,ChunkAccess chunk){
        // Already called on the scheduler's generation worker. Do not create another pool or block on it.
        Scratch s=SCRATCH.get();int cx=chunk.getPos().x,cz=chunk.getPos().z;
        GenerationEvent event=GENERATION_EVENT.isEnabled()?new GenerationEvent():null;
        if(event!=null){event.chunkX=cx;event.chunkZ=cz;event.begin();event.previous=System.nanoTime();}
        terrain().fillChunk(cx,cz,s.h,s.l);
        java.util.Arrays.fill(s.styles,0);
        if(terrain().version()>=5&&!stoneFree){
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                int n=z*16+x,h=s.h[n],wx=cx*16+x,wz=cz*16+z;
                if(s.l[n]!=Terrain.Land.MOUNTAIN)continue;
                int dx0=x>0?s.h[n-1]:terrain().column(wx-1,wz).height();
                int dx1=x<15?s.h[n+1]:terrain().column(wx+1,wz).height();
                int dz0=z>0?s.h[n-16]:terrain().column(wx,wz-1).height();
                int dz1=z<15?s.h[n+16]:terrain().column(wx,wz+1).height();
                int slope=Math.max(Math.max(Math.abs(h-dx0),Math.abs(h-dx1)),Math.max(Math.abs(h-dz0),Math.abs(h-dz1)));
                s.styles[n]=mountainStyle(h,slope);
            }
        }
        if(event!=null)event.geography=event.lap();
        // Near initial spawn prefer the ordinary chunk setter and preserve section identity.
        boolean safeSpawn=Math.abs(cx)<=4&&Math.abs(cz)<=4;
        BlockPos.MutableBlockPos surfacePos=new BlockPos.MutableBlockPos();
        int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
        for(int h:s.h){min=Math.min(min,h);max=Math.max(max,h);}
        LevelChunkSection[] sections=chunk.getSections();
        boolean fresh=bulk&&!safeSpawn&&!stoneFree&&terrain().version()>=5
            &&chunk.getMinBuildHeight()==Terrain.MIN_Y&&chunk.getHeight()==384
            &&min>Terrain.MIN_Y+4&&max<=Terrain.MAX_Y;
        if(fresh)for(LevelChunkSection section:sections)if(!section.hasOnlyAir()){fresh=false;break;}
        final boolean fast=fresh;
        for(int si=0;si<sections.length;si++){
            int bottom=chunk.getMinBuildHeight()+si*16, top=bottom+15;
            if(top<Terrain.MIN_Y||bottom>Math.max(max,Terrain.SEA))continue;
            LevelChunkSection old=sections[si];
            BlockState uniform=null;
            if(bottom>Terrain.MIN_Y&&top<min-3&&(top<0||bottom>=0))uniform=stoneFree?AIR:top<0?DEEP:STONE;
            else if(bottom>max&&top<=Terrain.SEA)uniform=WATER;
            if(uniform==AIR&&old.hasOnlyAir())continue;
            if(safeSpawn){
                for(int y=0;y<16;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                    int n=z*16+x;
                    BlockState state=uniform==null?base(bottom+y,s.h[n],s.l[n],s.styles[n]):uniform;
                    if(!state.isAir())chunk.setBlockState(surfacePos.set(cx*16+x,bottom+y,cz*16+z),state,false);
                }
                continue;
            }
            if(bulk&&uniform!=null&&old.hasOnlyAir()){
                // New singleton palette, preserve the biome container, never share writable block storage.
                LevelChunkSection filled=new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,uniform,PalettedContainer.Strategy.SECTION_STATES),old.getBiomes());
                filled.recalcBlockCounts();sections[si]=filled;continue;
            }
            // A fully buried mixed section only needs the exceptions to its
            // dominant rock (bedrock or surface). Keep all biome containers.
            boolean rockFilled=fast&&top<=min;
            if(rockFilled){
                BlockState rock=top<0?DEEP:STONE;
                old=new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,rock,
                    PalettedContainer.Strategy.SECTION_STATES),old.getBiomes());
                old.recalcBlockCounts();
                sections[si]=old;
            }
            old.acquire();
            try{
                if(uniform!=null){
                    // Non-bulk fallback: no per-block terrain classification.
                    if(!uniform.isAir())for(int y=0;y<16;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++)
                        old.setBlockState(x,y,z,uniform,false);
                }else{
                    // Mixed sections: visit only non-air spans. Classify the four surface
                    // blocks once each, not the entire section. Keep the original
                    // behavior of leaving existing blocks untouched wherever base is air.
                    for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                        int n=z*16+x,h=s.h[n];
                        if(bottom<=Terrain.MIN_Y&&top>=Terrain.MIN_Y)
                            old.setBlockState(x,Terrain.MIN_Y-bottom,z,BEDROCK,false);
                        if(!stoneFree&&!rockFilled){
                            int lo=bottom,hi=Math.min(top,h-4);
                            int deepEnd=Math.min(hi,-1);
                            for(int y=lo;y<=Math.min(deepEnd,Terrain.MIN_Y-1);y++)old.setBlockState(x,y-bottom,z,DEEP,false);
                            for(int y=Math.max(lo,Terrain.MIN_Y+1);y<=deepEnd;y++)old.setBlockState(x,y-bottom,z,DEEP,false);
                            for(int y=Math.max(lo,0);y<=hi;y++)old.setBlockState(x,y-bottom,z,STONE,false);
                        }
                        for(int y=Math.max(Math.max(bottom,h-3),Terrain.MIN_Y+1);y<=Math.min(top,h);y++)
                            old.setBlockState(x,y-bottom,z,base(y,h,s.l[n],s.styles[n]),false);
                        for(int y=Math.max(Math.max(bottom,h+1),Terrain.MIN_Y+1);y<=Math.min(top,Terrain.SEA);y++)
                            old.setBlockState(x,y-bottom,z,WATER,false);
                    }
                }
            } finally {old.release();}
        }
        if(event!=null)event.sections=event.lap();
        // The vanilla setter must see valid heightmaps before adding deposits.
        if(fast)installHeightmaps(chunk,s);
        else Heightmap.primeHeightmaps(chunk,WG_MAPS);
        if(event!=null)event.firstHeightmaps=event.lap();
        if(caves){
            s.caveFloors.clear();s.caveCeilings.clear();
            // Rasterize only the affected spans. Keep at least seven solid blocks above them.
            // Standard chunk writes keep light sources and heightmap bookkeeping consistent.
            BlockPos.MutableBlockPos cavePos=new BlockPos.MutableBlockPos();
            Caves.chunk(terrain(),cx,cz,caveProfile,(wx,wz,lo,hi,fluid,top)->{
                int x=wx&15,z=wz&15;
                int bottom=Math.max(lo,chunk.getMinBuildHeight()+1);
                int roof=Math.min(Math.min(hi,Caves.roofLimit(s.h[z*16+x])),chunk.getMaxBuildHeight()-1);
                if(caveProfile==2&&bottom<=roof){
                    int n=z*16+x;
                    s.caveFloors.set((bottom-Terrain.MIN_Y)*256+n);
                    s.caveCeilings.set((roof-Terrain.MIN_Y)*256+n);
                }
                // Keep the chunk setter for fluids and any nonstandard chunk.
                int dryStart=fast?(fluid==Caves.AIR?bottom:Math.max(bottom,top+1)):roof+1;
                for(int y=bottom;y<=roof&&y<dryStart;y++){
                    LevelChunkSection section=sections[chunk.getSectionIndex(y)];
                    BlockState prev=section.getBlockState(x,y&15,z);
                    if(prev!=STONE&&prev!=DEEP)continue;
                    chunk.setBlockState(cavePos.set(wx,y,wz),caveState(y,fluid,top),false);
                }
                // Dry carving is buried and precedes lighting. Lock once per
                // section span and retain the section setter for block counts.
                for(int y=dryStart;y<=roof;){
                    LevelChunkSection section=sections[chunk.getSectionIndex(y)];
                    int end=Math.min(roof,y|15);
                    section.acquire();
                    try{
                        for(;y<=end;y++){
                            BlockState prev=section.getBlockState(x,y&15,z);
                            if(prev==STONE||prev==DEEP)section.setBlockState(x,y&15,z,CAVE_AIR,false);
                        }
                    }finally{section.release();}
                }
            });
        }
        if(event!=null)event.caveCarving=event.lap();
        var blocks=oreBlocks();
        BlockPos.MutableBlockPos orePos=new BlockPos.MutableBlockPos();
        Deposits.generate(geology(),cx,cz,richness,oreProfile,(ore,x,y,z)->{
            // The deep pools replace old scattered lava ore pockets in cave-enabled worlds.
            if(caves&&ore==Deposits.Ore.LAVA)return;
            int si=chunk.getSectionIndex(y);
            if(si<0||si>=sections.length||y>=s.h[z*16+x]-4)return;
            LevelChunkSection section=sections[si];BlockState prev=section.getBlockState(x,y&15,z);
            if(stoneFree){if(!prev.isAir()||ore==Deposits.Ore.LAVA)return;}else if(prev!=STONE&&prev!=DEEP)return;
            OrePair pair=blocks.get(ore);if(pair==null)return;
            // Standard chunk write for luminous ores and fluid/light bookkeeping.
            chunk.setBlockState(orePos.set(cx*16+x,y,cz*16+z),y<0?pair.deep():pair.normal(),false);
        });
        if(event!=null)event.deposits=event.lap();
        if(caves&&caveProfile==2)decorateCaves(chunk,cx,cz,s);
        if(event!=null)event.caveDecoration=event.lap();
        // Carving stops at h-8, decorations at h-7 and ores below h-4.
        // None can move a fresh column's solid or water surface.
        if(!fast)Heightmap.primeHeightmaps(chunk,WG_MAPS);
        if(event!=null){event.finalHeightmaps=event.lap();event.end();event.commit();}
        return CompletableFuture.completedFuture(chunk);
    }
    // Decorate only final exposed span boundaries, never replace ores or fluids.
    // No feature dispatch, random ticks, cross-chunk writes or full underground scan.
    private void decorateCaves(ChunkAccess chunk,int cx,int cz,Scratch s){
        BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
        for(int side=0;side<2;side++){
            var candidates=side==0?s.caveFloors:s.caveCeilings;
            int dy=side==0?-1:1;
            for(int i=candidates.nextSetBit(0);i>=0;i=candidates.nextSetBit(i+1)){
                int x=cx*16+(i&15),z=cz*16+((i>>>4)&15),y=(i>>>8)+Terrain.MIN_Y;
                if(y+dy<=chunk.getMinBuildHeight()||y+dy>=chunk.getMaxBuildHeight())continue;
                long h=terrain().hash(x,z,0x61b12L+y*117L+side*901L);
                if(Terrain.bounded(h,3)==0)continue;
                if(!chunk.getBlockState(pos.set(x,y,z)).is(Blocks.CAVE_AIR))continue;
                var support=chunk.getBlockState(pos.set(x,y+dy,z));
                if(support!=STONE&&support!=DEEP)continue;
                // Regional palettes mixed with smaller patches; deep caverns stay darker.
                long region=terrain().hash(Math.floorDiv(x,48),Math.floorDiv(z,48),0x701bL+(y<0?1:0));
                int theme=Terrain.bounded(region,4);
                int detail=Terrain.bounded(h>>>17,12);
                BlockState wall=switch(theme){
                    case 0 -> y>=0?(detail<8?Blocks.MOSS_BLOCK:Blocks.CLAY).defaultBlockState():Blocks.TUFF.defaultBlockState();
                    case 1 -> (detail<9?Blocks.DRIPSTONE_BLOCK:Blocks.CALCITE).defaultBlockState();
                    case 2 -> (detail<8?Blocks.TUFF:Blocks.SMOOTH_BASALT).defaultBlockState();
                    default -> (detail<9?Blocks.CALCITE:Blocks.AMETHYST_BLOCK).defaultBlockState();
                };
                if(detail<8)chunk.setBlockState(pos,wall,false);
                // Only place attached decorations on a verified solid face, away from
                // liquids. Default pointed dripstone is a single TIP.
                if(theme==1&&detail<3){
                    var spike=Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(
                        net.minecraft.world.level.block.state.properties.BlockStateProperties.VERTICAL_DIRECTION,
                        side==0?net.minecraft.core.Direction.UP:net.minecraft.core.Direction.DOWN);
                    chunk.setBlockState(pos.set(x,y,z),spike,false);
                }else if(detail==9&&Terrain.bounded(h>>>29,4)==0){
                    var lichen=Blocks.GLOW_LICHEN.defaultBlockState().setValue(
                        side==0?net.minecraft.world.level.block.state.properties.BlockStateProperties.DOWN:
                            net.minecraft.world.level.block.state.properties.BlockStateProperties.UP,true);
                    chunk.setBlockState(pos.set(x,y,z),lichen,false);
                }else if(theme==0&&side==0&&y>=0&&detail<4){
                    chunk.setBlockState(pos.set(x,y,z),Blocks.MOSS_CARPET.defaultBlockState(),false);
                }
            }
        }
    }
    private static BlockState caveState(int y,int fluid,int top){
        if(y<=top){
            if(fluid==Caves.WATER)return WATER;
            if(fluid==Caves.LAVA)return LAVA;
        }
        return CAVE_AIR;
    }
    void survey(net.minecraft.world.entity.player.Player player){
        // Match the exact chunk-center province used by Deposits.generate.
        var chunk=player.chunkPosition();
        var province=geology().province(chunk.getMiddleBlockX(),chunk.getMiddleBlockZ());
        var blocks=oreBlocks();
        record Resource(Deposits.Ore ore,Deposits.Frequency frequency){}
        var resources=new java.util.ArrayList<Resource>();
        for(var ore:Deposits.Ore.values()){
            if(!blocks.containsKey(ore)||ore==Deposits.Ore.LAVA&&(caves||stoneFree))continue;
            resources.add(new Resource(ore,Deposits.frequency(ore,province,richness,oreProfile)));
        }
        // Equal chances (especially 100%) rank by deposit frequency, then enum order.
        resources.sort(java.util.Comparator.<Resource>comparingDouble(r->r.frequency().chance())
            .thenComparingDouble(r->r.frequency().expected()).reversed());
        var message=net.minecraft.network.chat.Component.empty();
        for(int i=0;i<Math.min(5,resources.size());i++){
            var resource=resources.get(i);
            if(i>0)message.append("\n");
            message.append(blocks.get(resource.ore()).normal().getBlock().getName().copy());
            message.append(String.format(java.util.Locale.ROOT,"  %.1f%%",100*resource.frequency().chance()));
        }
        if(!resources.isEmpty())player.sendSystemMessage(message);
    }
    private EnumMap<Deposits.Ore,OrePair> oreBlocks(){
        var cached=ores;if(cached!=null)return cached;
        synchronized(this){if(ores!=null)return ores;
            var m=new EnumMap<Deposits.Ore,OrePair>(Deposits.Ore.class);
            for(var o:Deposits.Ore.values()){
                String id=switch(o){case ZINC->"create:zinc_ore";case QUARTZ->"minecraft:nether_quartz_ore";case DEBRIS->"minecraft:ancient_debris";case GLOWSTONE->"minecraft:glowstone";case MAGMA->"minecraft:magma_block";case SOUL_SAND->"minecraft:soul_sand";case CLAY->"minecraft:clay";case GRAVEL->"minecraft:gravel";case LAVA->"minecraft:lava";default->"minecraft:"+o.name().toLowerCase(java.util.Locale.ROOT)+"_ore";};
                ResourceLocation key=ResourceLocation.parse(id);if(!BuiltInRegistries.BLOCK.containsKey(key))continue;
                BlockState normal=BuiltInRegistries.BLOCK.get(key).defaultBlockState();
                var deepKey=ResourceLocation.fromNamespaceAndPath(key.getNamespace(),"deepslate_"+key.getPath());
                BlockState deep=BuiltInRegistries.BLOCK.containsKey(deepKey)?BuiltInRegistries.BLOCK.get(deepKey).defaultBlockState():normal;
                m.put(o,new OrePair(normal,deep));
            }
            ores=m;return m;
        }
    }
    @Override public void validate(){if(vanillaFeatures||selectedWorldgen())super.validate();}
    @Override public void buildSurface(WorldGenRegion region,StructureManager structures,RandomState random,ChunkAccess chunk){}
    @Override public void applyCarvers(WorldGenRegion region,long seed,RandomState random,BiomeManager biomes,StructureManager structures,ChunkAccess chunk,GenerationStep.Carving step){
        // Lightweight caves are already carved in fillFromNoise; skip vanilla 3D carving.
    }
    @Override public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures,RandomState random,long seed){
        regional.bindWorldSeed(seed);
        return ChunkGeneratorStructureState.createForFlat(random,seed,getBiomeSource(),selectedWorldgen()
            ?structures.listElements().filter(h->h.unwrapKey().map(k->k.location().equals(ResourceLocation.parse("minecraft:ancient_cities"))).orElse(false)).<net.minecraft.core.Holder<StructureSet>>map(h->h)
            :java.util.stream.Stream.empty());
    }
    @Override public void createStructures(RegistryAccess registries,ChunkGeneratorStructureState state,StructureManager structures,ChunkAccess chunk,StructureTemplateManager templates){
        if(selectedWorldgen())super.createStructures(registries,state,structures,chunk,templates);
    }
    @Override public void createReferences(WorldGenLevel region,StructureManager structures,ChunkAccess chunk){
        if(selectedWorldgen())super.createReferences(region,structures,chunk);
    }
    @Override public void spawnOriginalMobs(WorldGenRegion region){
        if(!populateAnimals)return;
        var center=region.getCenter();int x=center.getMiddleBlockX(),z=center.getMiddleBlockZ();
        var c=terrain().column(x,z);if(c.height()<Terrain.SEA||c.land()==Terrain.Land.VOLCANIC)return;
        NaturalSpawner.spawnMobsForChunkGeneration(region,region.getBiome(new BlockPos(x,c.height()+1,z)),center,
            net.minecraft.util.RandomSource.create(terrain().hash(center.x,center.z,0x6f42L)));
    }
    @Override public void applyBiomeDecoration(WorldGenLevel world,ChunkAccess chunk,StructureManager structures){
        if(vanillaFeatures){super.applyBiomeDecoration(world,chunk,structures);Heightmap.primeHeightmaps(chunk,WG_MAPS);return;}
        if(selectedWorldgen())super.applyBiomeDecoration(world,chunk,structures);
        int cx=chunk.getPos().x,cz=chunk.getPos().z,wx=cx*16,wz=cz*16;
        long hash=terrain().hash(cx,cz,0xabcdeL);
        var center=terrain().column(wx+8,wz+8);
        int trees=center.land()==Terrain.Land.FOREST?(terrain().version()>=3?7:5):center.land()==Terrain.Land.PLAINS&&Terrain.bounded(hash,terrain().version()>=3?15:9)==0?1:0;
        if(terrain().version()>=3&&Math.abs(cx)<=3&&Math.abs(cz)<=3)trees=0;
        for(int i=0;i<trees;i++){
            hash=Terrain.mix(hash+i+1);int x=2+Terrain.bounded(hash,12),z=2+Terrain.bounded(hash>>>15,12);
            var c=terrain().column(wx+x,wz+z);int y=c.height();
            if(c.land()!=Terrain.Land.FOREST&&c.land()!=Terrain.Land.PLAINS)continue;
            if(selectedWorldgen()&&terrain().jungle(wx+x,wz+z,c))continue;
            int slopeLimit=terrain().version()>=3?2:1;
            if(Math.abs(terrain().column(wx+x+2,wz+z).height()-y)>slopeLimit||Math.abs(terrain().column(wx+x,wz+z+2).height()-y)>slopeLimit)continue;
            var p=new BlockPos(wx+x,y+1,wz+z);
            if(!chunk.getBlockState(p.below()).is(Blocks.GRASS_BLOCK)||!chunk.getBlockState(p).isAir())continue;
            int height=4+Terrain.bounded(hash>>>24,terrain().version()>=3?5:3);
            boolean birch=Terrain.bounded(hash>>>32,4)==0;
            boolean spruce=terrain().version()>=5&&c.land()==Terrain.Land.FOREST&&(y>112||Terrain.bounded(hash>>>17,5)==0);
            var log=(spruce?Blocks.SPRUCE_LOG:birch?Blocks.BIRCH_LOG:Blocks.OAK_LOG).defaultBlockState();
            var leaves=(spruce?Blocks.SPRUCE_LEAVES:birch?Blocks.BIRCH_LEAVES:Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
            for(int dy=0;dy<height;dy++)if(chunk.getBlockState(p.above(dy)).isAir())chunk.setBlockState(p.above(dy),log,false);
            for(int dy=height-(spruce?4:2);dy<=height;dy++){
                int r=spruce?(dy==height?0:dy>=height-2?1:2):dy==height?1:2;
                for(int dz=-r;dz<=r;dz++)for(int dx=-r;dx<=r;dx++){
                    if(Math.abs(dx)==r&&Math.abs(dz)==r&&r==2)continue;
                    var leaf=p.offset(dx,dy,dz);if(chunk.getBlockState(leaf).isAir())chunk.setBlockState(leaf,leaves,false);
                }
            }
        }
        for(int i=0;i<10;i++){
            hash=Terrain.mix(hash+i+13);int x=Terrain.bounded(hash,16),z=Terrain.bounded(hash>>>14,16);
            var c=terrain().column(wx+x,wz+z);var pos=new BlockPos(wx+x,c.height()+1,wz+z);
            if(!chunk.getBlockState(pos).isAir())continue;
            var under=chunk.getBlockState(pos.below());
            if(under.is(Blocks.GRASS_BLOCK)){
                if(!selectedWorldgen()&&x>0&&x<15&&z>0&&z<15&&Terrain.bounded(hash>>>19,6)==0){
                    var floor=pos.below();
                    if(chunk.getBlockState(floor.east()).is(Blocks.WATER)||chunk.getBlockState(floor.west()).is(Blocks.WATER)||chunk.getBlockState(floor.north()).is(Blocks.WATER)||chunk.getBlockState(floor.south()).is(Blocks.WATER)){
                        chunk.setBlockState(pos,Blocks.SUGAR_CANE.defaultBlockState(),false);continue;
                    }
                }
                var plant=Terrain.bounded(hash>>>25,8)==0?Blocks.DANDELION:Terrain.bounded(hash>>>27,9)==0?Blocks.POPPY:Blocks.SHORT_GRASS;
                chunk.setBlockState(pos,plant.defaultBlockState(),false);
            } else if(under.is(Blocks.SAND)&&c.land()==Terrain.Land.DESERT&&x>0&&x<15&&z>0&&z<15&&Terrain.bounded(hash>>>20,8)==0){
                if(chunk.getBlockState(pos.east()).isAir()&&chunk.getBlockState(pos.west()).isAir()&&chunk.getBlockState(pos.north()).isAir()&&chunk.getBlockState(pos.south()).isAir())chunk.setBlockState(pos,Blocks.CACTUS.defaultBlockState(),false);
            }
        }
        Heightmap.primeHeightmaps(chunk,WG_MAPS);
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor height,RandomState random){
        var c=terrain().column(x,z);int h=Math.min(height.getMaxBuildHeight()-1,Math.max(c.height(),Terrain.SEA));
        // All mountain styles have a solid top. Avoid four neighbouring
        // terrain samples when the caller only needs the first free Y.
        if(h==Math.max(c.height(),Terrain.SEA)&&c.height()>=height.getMinBuildHeight())
            return (h>c.height()&&!type.isOpaque().test(WATER)?c.height():h)+1;
        int style=columnStyle(x,z,c);
        while(h>=height.getMinBuildHeight()&&!type.isOpaque().test(base(h,c.height(),c.land(),style)))h--;
        return h+1;
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor height,RandomState random){
        var c=terrain().column(x,z);int min=height.getMinBuildHeight();BlockState[] states=new BlockState[height.getHeight()];
        int style=columnStyle(x,z,c);
        for(int i=0;i<states.length;i++)states[i]=base(min+i,c.height(),c.land(),style);
        if(caves){
            // DH and other base-column consumers see the same geometry as real chunks.
            COLUMN_CAVES.get().column(terrain(),x,z,caveProfile,(wx,wz,lo,hi,fluid,top)->{
                int bottom=Math.max(lo,min+1),roof=Math.min(Math.min(hi,Caves.roofLimit(c.height())),min+states.length-1);
                for(int y=bottom;y<=roof;y++){
                    int index=y-min;
                    if(states[index]==STONE||states[index]==DEEP)states[index]=caveState(y,fluid,top);
                }
            });
        }
        return new NoiseColumn(min,states);
    }
    @Override public void addDebugScreenInfo(List<String> lines,RandomState random,BlockPos pos){
        var c=terrain().column(pos.getX(),pos.getZ());lines.add("BruzTerrain v"+terrain().version()+(stoneFree?" [stone-free]":"")+": "+c.land()+" / "+"geology: use surveyor"+" / Y"+c.height());
    }
}
