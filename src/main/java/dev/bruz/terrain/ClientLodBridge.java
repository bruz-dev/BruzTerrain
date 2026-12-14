package dev.bruz.terrain;

import dev.bruz.terrain.core.SurfaceLod;
import dev.bruz.terrain.core.Terrain;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Experimental DH public API adapter. No internal DH mixins, and no synthetic
 * writes into its authoritative chunk-data repository. DH must schedule local
 * generator callbacks for multiplayer; registration by itself does not do this.
 */
@EventBusSubscriber(modid="bruzterrain",value=Dist.CLIENT)
public final class ClientLodBridge {
    private static final System.Logger LOG=System.getLogger("BruzTerrain/ClientLOD");
    private static final String API="com.seibel.distanthorizons.api.";
    private static Object registeredLevel;
    private static LocalGenerator active;
    private static int retry;
    private static boolean failed;
    private ClientLodBridge(){}

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){
        PublicTerrainPayload.received=null;reset();
    }
    private static void reset(){
        if(active!=null)active.closed.set(true);
        active=null;registeredLevel=null;retry=0;failed=false;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!Boolean.getBoolean("bruzterrain.experimentalClientLods")||!ModList.get().isLoaded("distanthorizons"))return;
        var mc=Minecraft.getInstance();var settings=PublicTerrainPayload.received;
        if(mc.level==null||!mc.level.dimension().equals(Level.OVERWORLD)||mc.getSingleplayerServer()!=null||settings==null){
            if(registeredLevel!=null)reset();return;
        }
        if(registeredLevel==mc.level||failed||++retry%40!=0)return;
        try{
            Class<?> delayed=type("DhApi$Delayed"),levelType=type("interfaces.world.IDhApiLevelWrapper");
            Object world=delayed.getField("worldProxy").get(null),factory=delayed.getField("wrapperFactory").get(null);
            if(world==null||factory==null)return;
            Class<?> wp=type("interfaces.world.IDhApiWorldProxy");
            if(!(boolean)wp.getMethod("worldLoaded").invoke(world))return;
            for(Object wrapper:(Iterable<?>)wp.getMethod("getAllLoadedLevelWrappers").invoke(world)){
                if(levelType.getMethod("getWrappedMcObject").invoke(wrapper)!=mc.level)continue;
                var gen=new LocalGenerator(settings,wrapper,factory);
                Class<?> generator=type("interfaces.override.worldGenerator.IDhApiWorldGenerator");
                Object proxy=Proxy.newProxyInstance(generator.getClassLoader(),new Class<?>[]{generator},gen);
                Object register=type("DhApi").getField("worldGenOverrides").get(null);
                Object result=type("interfaces.override.worldGenerator.IDhApiWorldGeneratorOverrideRegister")
                    .getMethod("registerWorldGeneratorOverride",levelType,generator).invoke(register,wrapper,proxy);
                if(!(boolean)result.getClass().getField("success").get(result))throw new IllegalStateException("DH rejected generator registration: "+result);
                active=gen;registeredLevel=mc.level;
                LOG.log(System.Logger.Level.INFO,"Registered experimental client surface generator. Awaiting actual DH callbacks.");
                return;
            }
        }catch(ReflectiveOperationException|RuntimeException|LinkageError ex){
            failed=true;LOG.log(System.Logger.Level.WARNING,"Local LOD adapter unavailable; leaving standard DH streaming unchanged: "+ex);
        }
    }
    private static Class<?> type(String name)throws ClassNotFoundException{return Class.forName(API+name);}
    @SuppressWarnings({"unchecked","rawtypes"})
    private static Object enumValue(String cls,String value)throws ReflectiveOperationException{return Enum.valueOf((Class)type(cls),value);}

    private static final class LocalGenerator implements InvocationHandler {
        final Terrain terrain;
        final Object[] blocks=new Object[SurfaceLod.Material.values().length],biomes=new Object[8];
        final Method point,put,width;
        final Object surfaceStep,returnType;
        final AtomicBoolean closed=new AtomicBoolean(),reported=new AtomicBoolean();
        LocalGenerator(PublicTerrainPayload p,Object level,Object factory)throws ReflectiveOperationException{
            terrain=new Terrain(p.terrainSeed(),p.scale(),p.version());
            Class<?> levelClass=type("interfaces.world.IDhApiLevelWrapper"),factoryClass=type("interfaces.factories.IDhApiWrapperFactory");
            Class<?> blockType=type("interfaces.block.IDhApiBlockStateWrapper"),biomeType=type("interfaces.block.IDhApiBiomeWrapper");
            Method block=factoryClass.getMethod("getDefaultBlockStateWrapper",String.class,levelClass),
                biome=factoryClass.getMethod("getBiomeWrapper",String.class,levelClass);
            String[] ids={"air","stone","deepslate","bedrock","grass_block","dirt","sand","sandstone","gravel","basalt","snow_block","water"};
            for(int i=0;i<ids.length;i++)blocks[i]=Objects.requireNonNull(block.invoke(factory,"minecraft:"+ids[i],level));
            for(int i=0;i<8;i++)biomes[i]=Objects.requireNonNull(biome.invoke(factory,p.biomes().get(i),level));
            Class<?> source=type("objects.data.IDhApiFullDataSource"),step=type("enums.worldGeneration.EDhApiWorldGenerationStep");
            point=type("objects.data.DhApiTerrainDataPoint").getMethod("create",byte.class,int.class,int.class,int.class,int.class,blockType,biomeType);
            put=source.getMethod("setApiDataPointColumn",int.class,int.class,step,List.class);
            width=source.getMethod("getWidthInDataColumns");
            surfaceStep=enumValue("enums.worldGeneration.EDhApiWorldGenerationStep","SURFACE");
            returnType=enumValue("enums.worldGeneration.EDhApiWorldGeneratorReturnType","API_DATA_SOURCES");
        }
        @Override public Object invoke(Object proxy,Method method,Object[] args)throws Throwable{
            return switch(method.getName()){
                case "getReturnType" -> returnType;
                case "getSmallestDataDetailLevel" -> (byte)0;
                case "getLargestDataDetailLevel" -> (byte)6;
                case "runApiValidation" -> true;
                case "preGeneratorTaskStart","finishDelayedSetup" -> null;
                case "getDelayedSetupComplete" -> true;
                case "close" -> {closed.set(true);yield null;}
                case "generateLod" -> generate(args);
                case "toString" -> "BruzTerrainClientSurface";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy==args[0];
                default -> {if(method.isDefault())yield InvocationHandler.invokeDefault(proxy,method,args);throw new UnsupportedOperationException(method.getName());}
            };
        }
        @SuppressWarnings("unchecked") private CompletableFuture<Void> generate(Object[] args){
            int cx=(int)args[0],cz=(int)args[1];byte detail=(byte)args[4];
            Object source=args[5];ExecutorService executor=(ExecutorService)args[7];Consumer<Object> result=(Consumer<Object>)args[8];
            return CompletableFuture.runAsync(()->{
                try{
                    if(closed.get())throw new CancellationException();
                    if(detail<0||detail>6)throw new IllegalArgumentException("Unsupported LOD detail");
                    int size=(int)width.invoke(source),stride=1<<detail;
                    if(size<1||size>256)throw new IllegalArgumentException("Unsupported LOD width");
                    ArrayList<Object> column=new ArrayList<>(8);
                    for(int z=0;z<size;z++){
                        if(closed.get()||Thread.currentThread().isInterrupted())throw new CancellationException();
                        for(int x=0;x<size;x++){
                            int wx=cx*16+x*stride+stride/2,wz=cz*16+z*stride+stride/2;
                            var c=terrain.column(wx,wz);Object biome=biomes[c.land().ordinal()];
                            column.clear();
                            SurfaceLod.column(terrain,wx,wz,c,(bottom,top,mat,sky)->{
                                try{column.add(point.invoke(null,detail,0,sky,bottom-Terrain.MIN_Y,top-Terrain.MIN_Y,blocks[mat.ordinal()],biome));}
                                catch(ReflectiveOperationException ex){throw new CompletionException(ex);}
                            });
                            put.invoke(source,x,z,surfaceStep,column);
                        }
                    }
                    if(closed.get())throw new CancellationException();
                    result.accept(source);
                    if(reported.compareAndSet(false,true))LOG.log(System.Logger.Level.INFO,"First local LOD generation callback completed.");
                }catch(ReflectiveOperationException ex){throw new CompletionException(ex);}
            },executor);
        }
    }
}
