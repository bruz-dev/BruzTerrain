package dev.bruz.terrain.core;

/** Deterministic chunk-local mineral bodies; no random stream shared across workers. */
public final class Deposits {
    public enum Ore {
        IRON(-48,56,4,Terrain.Province.FERRIC), ZINC(-40,56,3,Terrain.Province.FERRIC),
        COPPER(-16,56,4,Terrain.Province.COPPER), COAL(8,56,3,Terrain.Province.CARBON),
        GOLD(-52,24,2,Terrain.Province.PRECIOUS), REDSTONE(-56,-8,3,Terrain.Province.GEM),
        DIAMOND(-58,-28,1,Terrain.Province.GEM), LAPIS(-48,24,2,Terrain.Province.GEM),
        EMERALD(-20,48,1,Terrain.Province.PRECIOUS), QUARTZ(-48,30,2,Terrain.Province.VOLCANIC),
        DEBRIS(-60,-38,0,Terrain.Province.VOLCANIC), GLOWSTONE(-36,8,1,Terrain.Province.VOLCANIC),
        MAGMA(-48,-12,1,Terrain.Province.VOLCANIC), SOUL_SAND(-36,20,1,Terrain.Province.VOLCANIC),
        CLAY(32,55,1,Terrain.Province.COPPER), GRAVEL(24,55,1,Terrain.Province.CARBON),
        LAVA(-56,-32,0,Terrain.Province.VOLCANIC);
        public final int min,max,base; public final Terrain.Province preferred;
        Ore(int min,int max,int base,Terrain.Province p){this.min=min;this.max=max;this.base=base;preferred=p;}
    }
    @FunctionalInterface public interface Sink {void block(Ore ore,int x,int y,int z);}
    public static void generate(Terrain terrain,int cx,int cz,int richness,Sink sink){
        var province=terrain.province(cx*16+8,cz*16+8);
        for(Ore ore:Ore.values()){
            long h=terrain.hash(cx,cz,0x6283L+ore.ordinal()*0x12a9L);
            boolean rich=province==ore.preferred;
            int attempts=ore.base+(rich?richness:0);
            if(ore==Ore.DEBRIS||ore==Ore.LAVA)attempts=Terrain.bounded(h,rich?3:48)==0?1:0;
            for(int i=0;i<attempts;i++){
                h=Terrain.mix(h+i+0x1234567L);
                int x=3+Terrain.bounded(h,10),z=3+Terrain.bounded(h>>>12,10);
                int y=ore.min+Terrain.bounded(Terrain.mix(h),ore.max-ore.min+1);
                int radius=ore==Ore.DEBRIS||ore==Ore.DIAMOND||ore==Ore.EMERALD?1:rich?3:2;
                if(ore==Ore.LAVA)radius=1;
                for(int dz=-radius;dz<=radius;dz++)for(int dy=-radius;dy<=radius;dy++)for(int dx=-radius;dx<=radius;dx++){
                    if(dx*dx+dy*dy+dz*dz>radius*radius||y+dy<=Terrain.MIN_Y)continue;
                    if(radius>1 && Terrain.bounded(Terrain.mix(h+dx*31L+dy*131L+dz*521L),5)==0)continue;
                    sink.block(ore,x+dx,y+dy,z+dz);
                }
            }
        }
    }
    private Deposits(){}
}
