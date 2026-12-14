package dev.bruz.terrain;

import net.neoforged.fml.ModList;

/** Optional public DH API, no hard dependency or changes to the user's TOML. */
final class DhCompatibility {
    private static final System.Logger LOG=System.getLogger("BruzTerrain/DH");
    private static Object ownedValue, ownedPlan;
    private static Class<?> valueType;

    static void useChunksOnly(){
        if(!ModList.get().isLoaded("distanthorizons")||ownedValue!=null)return;
        try{
            Class<?> delayed=Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed");
            Object configs=delayed.getField("configs").get(null);
            if(configs==null)throw new IllegalStateException("DH configuration not ready");
            Class<?> config=Class.forName("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig");
            Object generation=null;
            for(var m:config.getMethods()){
                if(m.getParameterCount()==0&&m.getReturnType().getSimpleName().equals("IDhApiWorldGenerationConfig")){
                    generation=m.invoke(configs);break;
                }
            }
            if(generation==null)throw new IllegalStateException("No DH generation configuration");
            Class<?> gen=Class.forName("com.seibel.distanthorizons.api.interfaces.config.both.IDhApiWorldGenerationConfig");
            Object value=gen.getMethod("GeneratorPlan").invoke(generation);
            Class<?> type=Class.forName("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue");
            Object current=type.getMethod("getValue").invoke(value);
            if(!(current instanceof Enum<?> plan)||!plan.name().startsWith("SURFACE"))return;
            if(type.getMethod("getApiValue").invoke(value)!=null)return; // respect other overrides
            Object target=null;
            for(Object candidate:plan.getDeclaringClass().getEnumConstants()){
                String name=((Enum<?>)candidate).name();
                if(name.equals("CHUNKS_ONLY")||name.equals("CHUNK_ONLY")){target=candidate;break;}
            }
            if(target==null)throw new IllegalStateException("Chunks Only plan not found");
            boolean ok;
            try{ok=(boolean)type.getMethod("setValue",Object.class,String.class).invoke(value,target,"BruzTerrain");}
            catch(NoSuchMethodException ignored){ok=(boolean)type.getMethod("setValue",Object.class).invoke(value,target);}
            if(ok){ownedValue=value;ownedPlan=target;valueType=type;LOG.log(System.Logger.Level.INFO,"Using DH Chunks Only for BruzTerrain.");}
            else throw new IllegalStateException("DH declined the API override");
        }catch(ReflectiveOperationException|RuntimeException|LinkageError ex){
            LOG.log(System.Logger.Level.WARNING,"Set DH Distant Generator Plan to Chunks Only manually: "+ex);
        }
    }

    static void restore(){
        if(ownedValue==null)return;
        try{
            if(valueType.getMethod("getApiValue").invoke(ownedValue)==ownedPlan)
                valueType.getMethod("clearValue").invoke(ownedValue);
        }catch(ReflectiveOperationException|RuntimeException|LinkageError ex){
            LOG.log(System.Logger.Level.WARNING,"Unable to release DH plan override: "+ex);
        }finally{ownedValue=null;ownedPlan=null;valueType=null;}
    }
}
