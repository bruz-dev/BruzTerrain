package dev.bruz.terrain;

import dev.bruz.terrain.core.GeologySeedFile;
import java.nio.file.Path;
import java.io.IOException;

/** Loaded before any server worldgen tasks; fail closed rather than use a public seed. */
final class WorldGeology {
    private static volatile Long secret;
    private WorldGeology(){}
    static void open(Path world){
        secret=null;
        try{secret=GeologySeedFile.load(world);}
        catch(IOException e){throw new IllegalStateException("Unable to initialize private BruzTerrain geology",e);}
    }
    static long seed(){
        Long value=secret;
        if(value==null)throw new IllegalStateException("Private geology is not initialized on this server");
        return value;
    }
    static void close(){secret=null;}
}
