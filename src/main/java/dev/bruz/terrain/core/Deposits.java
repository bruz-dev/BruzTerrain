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
    private static final Ore[] ORES=Ore.values();
    private record Offset(int x,int y,int z,long salt){}
    private static final Offset[][] BODIES={null,body(1),body(2),body(3)};
    private static Offset[] body(int radius){
        // Preserve the original visit order, including overlapping ore attempts.
        var offsets=new java.util.ArrayList<Offset>();
        for(int dz=-radius;dz<=radius;dz++)for(int dy=-radius;dy<=radius;dy++)for(int dx=-radius;dx<=radius;dx++){
            if(dx*dx+dy*dy+dz*dz<=radius*radius)
                offsets.add(new Offset(dx,dy,dz,dx*31L+dy*131L+dz*521L));
        }
        return offsets.toArray(Offset[]::new);
    }

    /**
     * One fractional deposit roll in addition to guaranteed attempts.
     * These are pre-clipping, pre-overlap deposit attempts, NOT ore-block or discovery odds.
     */
    public record Frequency(int guaranteed,int numerator,int denominator,int radius){
        public int attempts(long hash){return guaranteed+(numerator>0&&Terrain.bounded(hash,denominator)<numerator?1:0);}
        public double expected(){return guaranteed+numerator/(double)denominator;}
        public double chance(){return guaranteed>0?1.0:numerator/(double)denominator;}
    }
    public static Frequency frequency(Ore ore,Terrain.Province province,int richness,int profile){
        boolean rich=province==ore.preferred;
        int radius=ore==Ore.DEBRIS||ore==Ore.DIAMOND||ore==Ore.EMERALD||ore==Ore.LAVA?1:rich?3:2;
        if(profile==1||ore==Ore.LAVA){
            if(ore==Ore.DEBRIS||ore==Ore.LAVA)return new Frequency(0,1,rich?3:48,radius);
            return new Frequency(ore.base+(rich?richness:0),0,1,radius);
        }
        // Percent of one deposit per chunk (values >100 mean multiple attempts).
        // The default regional_richness=4 yields the listed home-province rate.
        int rate=switch(ore){
            case IRON -> rich?350:65;
            case ZINC -> rich?240:8;
            case COPPER -> rich?300:25;
            case COAL -> rich?360:70;
            case GOLD -> rich?190:10;
            case REDSTONE -> rich?220:12;
            case DIAMOND -> rich?65:2;
            case LAPIS -> rich?125:8;
            case EMERALD -> rich?65:3;
            case QUARTZ -> rich?240:6;
            case DEBRIS -> rich?28:1;
            case GLOWSTONE -> rich?100:4;
            case MAGMA -> rich?120:8;
            case SOUL_SAND -> rich?100:5;
            case CLAY -> rich?180:45;
            case GRAVEL -> rich?150:55;
            case LAVA -> throw new AssertionError("Handled above");
        };
        if(rich)rate=(rate*(richness+4)+4)/8;
        // Match vein sizes between provinces in the new profile: specialization is driven
        // by frequency rather than hidden radius multipliers.
        radius=ore==Ore.DEBRIS||ore==Ore.DIAMOND||ore==Ore.EMERALD?1:2;
        return new Frequency(rate/100,rate%100,100,radius);
    }
    @FunctionalInterface public interface Sink {void block(Ore ore,int x,int y,int z);}
    public static void generate(Terrain terrain,int cx,int cz,int richness,Sink sink){
        generate(terrain,cx,cz,richness,1,sink);
    }
    public static void generate(Terrain terrain,int cx,int cz,int richness,int profile,Sink sink){
        var province=terrain.province(cx*16+8,cz*16+8);
        for(Ore ore:ORES){
            long h=terrain.hash(cx,cz,0x6283L+ore.ordinal()*0x12a9L);
            Frequency frequency=frequency(ore,province,richness,profile);
            int attempts=frequency.attempts(h);
            for(int i=0;i<attempts;i++){
                h=Terrain.mix(h+i+0x1234567L);
                int x=3+Terrain.bounded(h,10),z=3+Terrain.bounded(h>>>12,10);
                int y=ore.min+Terrain.bounded(Terrain.mix(h),ore.max-ore.min+1);
                int radius=frequency.radius();
                for(Offset d:BODIES[radius]){
                    if(y+d.y<=Terrain.MIN_Y)continue;
                    if(radius>1 && Terrain.bounded(Terrain.mix(h+d.salt),5)==0)continue;
                    sink.block(ore,x+d.x,y+d.y,z+d.z);
                }
            }
        }
    }
    private Deposits(){}
}
