package dev.bruz.terrain;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.List;
import java.util.ArrayList;

/** Server to client only. The wire format has no ore seed, geology settings or resource positions. */
record PublicTerrainPayload(long terrainSeed,int scale,int version,List<String> biomes) implements CustomPacketPayload {
    static final Type<PublicTerrainPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("bruzterrain","public_terrain"));
    static volatile PublicTerrainPayload received;
    PublicTerrainPayload{
        biomes=List.copyOf(biomes);
        if(scale<512||scale>8192||version<1||version>5||biomes.size()!=8)throw new IllegalArgumentException("Invalid public terrain settings");
        for(String biome:biomes)ResourceLocation.parse(biome);
    }
    static final StreamCodec<RegistryFriendlyByteBuf,PublicTerrainPayload> CODEC=new StreamCodec<>(){
        @Override public PublicTerrainPayload decode(RegistryFriendlyByteBuf b){
            long seed=b.readLong();int scale=b.readVarInt(),version=b.readVarInt();
            var ids=new ArrayList<String>(8);for(int i=0;i<8;i++)ids.add(b.readUtf(256));
            return new PublicTerrainPayload(seed,scale,version,ids);
        }
        @Override public void encode(RegistryFriendlyByteBuf b,PublicTerrainPayload p){
            b.writeLong(p.terrainSeed);b.writeVarInt(p.scale);b.writeVarInt(p.version);
            for(String id:p.biomes)b.writeUtf(id,256);
        }
    };
    @Override public Type<PublicTerrainPayload> type(){return TYPE;}
    static void register(RegisterPayloadHandlersEvent event){
        event.registrar("1").playToClient(TYPE,CODEC,(data,context)->context.enqueueWork(()->received=data));
    }
}
