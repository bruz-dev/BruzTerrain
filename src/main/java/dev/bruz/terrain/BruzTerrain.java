package dev.bruz.terrain;

import com.mojang.serialization.MapCodec;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(BruzTerrain.ID)
public final class BruzTerrain {
    public static final String ID="bruzterrain";
    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS=DeferredRegister.create(Registries.CHUNK_GENERATOR,ID);
    private static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOMES=DeferredRegister.create(Registries.BIOME_SOURCE,ID);
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(ID);
    public static final DeferredItem<ProspectorItem> PROSPECTOR=ITEMS.registerItem("prospector",ProspectorItem::new,new Item.Properties().stacksTo(1));
    static { GENERATORS.register("strategic",()->StrategicGenerator.CODEC);BIOMES.register("regional",()->ProvinceBiomeSource.CODEC); }
    public BruzTerrain(IEventBus modBus){
        GENERATORS.register(modBus);BIOMES.register(modBus);ITEMS.register(modBus);
        modBus.addListener(this::creativeTab);
        modBus.addListener(PublicTerrainPayload::register);
        NeoForge.EVENT_BUS.addListener(this::aboutToStart);
        NeoForge.EVENT_BUS.addListener(this::stopped);
        NeoForge.EVENT_BUS.addListener(this::playerLogin);
        NeoForge.EVENT_BUS.addListener(this::travel);NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::spawn);
        NeoForge.EVENT_BUS.addListener(this::started);NeoForge.EVENT_BUS.addListener(this::stopping);
    }
    private void creativeTab(BuildCreativeModeTabContentsEvent event){
        if(event.getTabKey().equals(CreativeModeTabs.TOOLS_AND_UTILITIES))event.accept(PROSPECTOR.get());
    }
    private void spawn(LevelEvent.CreateSpawnPosition event){
        if(event.getLevel() instanceof ServerLevel level && level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)
            && level.getChunkSource().getGenerator() instanceof StrategicGenerator g && g.terrain().version()>=3){
            var origin=g.terrain().column(0,0);
            // New worlds only. The v3+ origin is a dry, grassy clearing, no noise-based search required.
            event.getSettings().setSpawn(new BlockPos(0,origin.height()+1,0),0.0F);
            event.setCanceled(true);
        }
    }
    private void aboutToStart(ServerAboutToStartEvent event){
        WorldGeology.open(event.getServer().getWorldPath(LevelResource.ROOT));
    }
    private void stopped(ServerStoppedEvent event){WorldGeology.close();}
    private void playerLogin(PlayerEvent.PlayerLoggedInEvent event){
        if(!Boolean.getBoolean("bruzterrain.experimentalClientLods"))return;
        if(event.getEntity() instanceof ServerPlayer player && player.serverLevel().getServer().overworld().getChunkSource().getGenerator() instanceof StrategicGenerator g && g.allowsPublicLods())
            PacketDistributor.sendToPlayer(player,g.publicTerrain());
    }
    private void started(ServerStartedEvent event){
        if(event.getServer().overworld().getChunkSource().getGenerator() instanceof StrategicGenerator)DhCompatibility.useChunksOnly();
    }
    private void stopping(ServerStoppingEvent event){DhCompatibility.restore();}
    private void travel(EntityTravelToDimensionEvent event){
        if(event.getEntity().level() instanceof ServerLevel level && level.getServer().overworld().getChunkSource().getGenerator() instanceof StrategicGenerator g && g.blocks(event.getDimension().location()))event.setCanceled(true);
    }
    private void commands(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal("bruzterrain").requires(s->s.hasPermission(2))
            .then(Commands.literal("sample").then(Commands.argument("x",IntegerArgumentType.integer(-30000000,30000000)).then(Commands.argument("z",IntegerArgumentType.integer(-30000000,30000000)).executes(c->{
                if(!(c.getSource().getLevel().getChunkSource().getGenerator() instanceof StrategicGenerator g)){c.getSource().sendFailure(Component.literal("Not a BruzTerrain dimension"));return 0;}
                int x=IntegerArgumentType.getInteger(c,"x"),z=IntegerArgumentType.getInteger(c,"z");var t=g.terrain();var v=t.column(x,z);
                c.getSource().sendSuccess(()->Component.literal(v.land()+" Y="+v.height()+", province="+g.geology().province(x,z)),false);return 1;
            })))));
    }
}
