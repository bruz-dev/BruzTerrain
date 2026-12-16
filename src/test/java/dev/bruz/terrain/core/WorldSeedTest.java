package dev.bruz.terrain.core;

/** The same world seed controls both geography and deposits; different seeds change both. */
public final class WorldSeedTest {
    public static void main(String[] args){
        int jungle=0,deep=0,changed=0,provinceChanged=0;
        for(long seed:new long[]{0,1,42,-100,783219401L}){
            Terrain a=new Terrain(seed,2048,7),b=new Terrain(seed,2048,7,512);
            Terrain other=new Terrain(seed+1,2048,7,512);
            for(int z=-8000;z<=8000;z+=128)for(int x=-8000;x<=8000;x+=128){
                var c=a.column(x,z);
                if(!c.equals(b.column(x,z)))throw new AssertionError("Geology scale changed terrain");
                if(a.jungle(x,z,c)){
                    if(c.land()!=Terrain.Land.FOREST||c.height()>145)throw new AssertionError("Invalid jungle");
                    jungle++;
                }
                if(a.deepDark(x,z,c)){
                    if(c.height()<115)throw new AssertionError("Invalid deep dark");
                    deep++;
                }
                if(!c.equals(other.column(x,z)))changed++;
                if(b.province(x,z)!=other.province(x,z))provinceChanged++;
            }
        }
        if(jungle==0||deep==0||changed==0||provinceChanged==0)throw new AssertionError("Missing world-seed or biome diversity");
        System.out.printf("PASS world seed model: %,d jungle, %,d deep dark, %,d changed terrain, %,d changed provinces%n",jungle,deep,changed,provinceChanged);
    }
}
