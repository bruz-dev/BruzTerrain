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

/** Vanilla biome holders preserve spawn tables, foliage colors and common mod biome tags. */
public final class ProvinceBiomeSource extends BiomeSource {
    public static final MapCodec<ProvinceBiomeSource> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
        Codec.LONG.fieldOf("terrain_seed").forGetter(s->s.terrain.seed()),
        Codec.intRange(512,8192).optionalFieldOf("region_scale",2048).forGetter(s->s.terrain.scale()),
        Codec.intRange(1,5).optionalFieldOf("terrain_version",1).forGetter(s->s.terrain.version()),
        Biome.CODEC.listOf().fieldOf("biomes").forGetter(s->s.biomes)
    ).apply(i,ProvinceBiomeSource::new));
    final Terrain terrain;
    private final List<Holder<Biome>> biomes;
    // One fixed-size cache per thread avoids computing a column for each vertical quart.
    private static final class Cache {
        ProvinceBiomeSource owner;
        int cx,cz;
        final Object[] values=new Object[16];
    }
    private static final ThreadLocal<Cache> CACHE=ThreadLocal.withInitial(Cache::new);
    public ProvinceBiomeSource(long seed,int scale,int version,List<Holder<Biome>> biomes){
        if(biomes.size()!=Terrain.Land.values().length)throw new IllegalArgumentException("BruzTerrain requires 8 biome holders in documented order");
        this.biomes=List.copyOf(biomes);terrain=new Terrain(seed,scale,version);
    }
    List<String> biomeIds(){return biomes.stream().map(b->b.unwrapKey().orElseThrow().location().toString()).toList();}
    @Override protected MapCodec<? extends BiomeSource> codec(){return CODEC;}
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes(){return biomes.stream().distinct();}
    @Override @SuppressWarnings("unchecked") public Holder<Biome> getNoiseBiome(int x,int y,int z,Climate.Sampler sampler){
        Cache c=CACHE.get(); int cx=x>>2,cz=z>>2;
        if(c.owner!=this||c.cx!=cx||c.cz!=cz){c.owner=this;c.cx=cx;c.cz=cz;java.util.Arrays.fill(c.values,null);}
        int index=(z&3)*4+(x&3);
        if(c.values[index]==null)c.values[index]=biomes.get(terrain.column((x<<2)+2,(z<<2)+2).land().ordinal());
        return (Holder<Biome>)c.values[index];
    }
}
