package dev.bruz.terrain.core;

/** Cheap ore-free surface columns as a few vertical runs. No Minecraft chunks or voxel arrays. */
public final class SurfaceLod {
    public enum Material { AIR, STONE, DEEPSLATE, BEDROCK, GRASS, DIRT, SAND, SANDSTONE, GRAVEL, BASALT, SNOW, WATER }
    @FunctionalInterface public interface Sink {void run(int bottom,int topExclusive,Material material,int skyLight);}
    private SurfaceLod(){}
    private static void run(Sink out,int bottom,int top,Material m,int sky){if(top>bottom)out.run(bottom,top,m,sky);}
    public static void column(Terrain t,int x,int z,Terrain.Column c,Sink out){
        int h=c.height(),style=0;
        if(t.version()>=5&&c.land()==Terrain.Land.MOUNTAIN){
            int slope=Math.max(Math.max(Math.abs(h-t.column(x-1,z).height()),Math.abs(h-t.column(x+1,z).height())),
                Math.max(Math.abs(h-t.column(x,z-1).height()),Math.abs(h-t.column(x,z+1).height())));
            style=h>=245&&slope<=1?2:slope>=2||h>=210?1:0;
        }
        int top=h+1,sub=h-3,seaTop=Terrain.SEA+1;
        run(out,Terrain.MIN_Y,Terrain.MIN_Y+1,Material.BEDROCK,0);
        run(out,Terrain.MIN_Y+1,Math.min(0,sub),Material.DEEPSLATE,0);
        run(out,0,sub,Material.STONE,0);
        switch(c.land()){
            case DESERT,BEACH -> {run(out,sub,h-2,Material.SANDSTONE,0);run(out,h-2,top,Material.SAND,0);}
            case OCEAN,RIVER -> {run(out,sub,h,Material.STONE,0);run(out,h,top,Material.GRAVEL,0);}
            case VOLCANIC -> run(out,sub,top,Material.BASALT,0);
            case MOUNTAIN -> {
                boolean rock=t.version()>=5?style!=0:h>(t.version()>=3?190:110);
                run(out,sub,h,rock?Material.STONE:Material.DIRT,0);
                run(out,h,top,style==2?Material.SNOW:rock?Material.STONE:Material.GRASS,0);
            }
            default -> {run(out,sub,h,Material.DIRT,0);run(out,h,top,Material.GRASS,0);}
        }
        run(out,top,seaTop,Material.WATER,12);
        run(out,Math.max(top,seaTop),Terrain.MAX_Y+1,Material.AIR,15);
    }
}
