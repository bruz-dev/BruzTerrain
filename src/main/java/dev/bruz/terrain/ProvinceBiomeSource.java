package dev.bruz.terrain;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.bruz.terrain.core.Terrain;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import java.util.List;
import java.util.stream.Stream;

/** V7 binds all custom geography to the real server world seed before generation. */
public final class ProvinceBiomeSource extends BiomeSource {
    public static final MapCodec<ProvinceBiomeSource> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
        Codec.LONG.optionalFieldOf("terrain_seed",0L).forGetter(s->s.configuredSeed),
        Codec.intRange(512,8192).optionalFieldOf("region_scale",2048).forGetter(s->s.terrain.scale()),
        Codec.intRange(1,7).optionalFieldOf("terrain_version",1).forGetter(s->s.terrain.version()),
        Biome.CODEC.listOf().fieldOf("biomes").forGetter(s->s.biomes)
    ).apply(i,ProvinceBiomeSource::new));
    private final long configuredSeed;
    volatile Terrain terrain;
    private final List<Holder<Biome>> biomes;
    private record Sample(int surface,boolean deepDark){}
    private static final class Cache {
        Terrain owner;
        ProvinceBiomeSource source;
        int cx,cz;
        final Sample[] values=new Sample[16];
    }
    private static final ThreadLocal<Cache> CACHE=ThreadLocal.withInitial(Cache::new);
    public ProvinceBiomeSource(long seed,int scale,int version,List<Holder<Biome>> biomes){
        int expected=Terrain.Land.values().length+(version>=7?2:0);
        if(biomes.size()!=expected)throw new IllegalArgumentException("BruzTerrain requires "+expected+" biome holders in documented order");
        this.biomes=List.copyOf(biomes);
        configuredSeed=version>=7?0L:seed;
        terrain=new Terrain(configuredSeed,scale,version);
    }
    void bindWorldSeed(long seed){
        Terrain old=terrain;
        if(old.version()>=7&&old.seed()!=seed)terrain=new Terrain(seed,old.scale(),old.version());
    }
    @Override protected MapCodec<? extends BiomeSource> codec(){return CODEC;}
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes(){return biomes.stream().distinct();}
    @Override public Holder<Biome> getNoiseBiome(int x,int y,int z,Climate.Sampler sampler){
        Terrain t=terrain;Cache c=CACHE.get();int cx=x>>2,cz=z>>2;
        if(c.source!=this||c.owner!=t||c.cx!=cx||c.cz!=cz){
            c.source=this;c.owner=t;c.cx=cx;c.cz=cz;java.util.Arrays.fill(c.values,null);
        }
        int index=(z&3)*4+(x&3);
        Sample sample=c.values[index];
        if(sample==null){
            int wx=(x<<2)+2,wz=(z<<2)+2;
            var col=t.column(wx,wz);
            sample=new Sample(t.jungle(wx,wz,col)?8:col.land().ordinal(),t.deepDark(wx,wz,col));
            c.values[index]=sample;
        }
        return biomes.get(sample.deepDark()&&y<0?9:sample.surface());
    }
}
