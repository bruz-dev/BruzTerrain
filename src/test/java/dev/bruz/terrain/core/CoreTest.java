package dev.bruz.terrain.core;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.SplittableRandom;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class CoreTest {
    private static int checks;
    private static void require(boolean condition,String reason){checks++;if(!condition)throw new AssertionError(reason);}
    private static long digest(Terrain t,int x,int z){
        int[] hs=new int[256];Terrain.Land[] ls=new Terrain.Land[256];t.fillChunk(x,z,hs,ls);
        final long[] h={Arrays.hashCode(hs)};
        for(var l:ls)h[0]=Terrain.mix(h[0]^l.ordinal());
        Deposits.generate(t,x,z,4,(ore,bx,y,bz)->h[0]=Terrain.mix(h[0]^((long)ore.ordinal()<<24)^((long)bx<<16)^((long)y<<8)^bz));
        return h[0];
    }
    public static void main(String[] args)throws Exception{
        PerformanceParityTest.main(new String[0]);
        PrivateGeologyTest.main(new String[0]);
        CaveTest.main(new String[0]);
        OrganicCaveTest.main(new String[0]);
        EconomyTest.main(new String[0]);
        DesertRegionTest.main(new String[0]);
        Terrain t=new Terrain(783219401L,2048),other=new Terrain(99L,2048);
        require(t.column(0,0).height()>Terrain.SEA+8,"safe spawn");
        require(t.column(-192,-192).height()>Terrain.SEA,"safe negative spawn");
        for(long seed:new long[]{783219401L,99L,1L,-100L,42L}){
            Terrain map=new Terrain(seed,2048,5);
            for(int z=-48;z<=48;z+=4)for(int x=-48;x<=48;x+=4){var c=map.column(x,z);require(c.land()==Terrain.Land.PLAINS&&c.height()>Terrain.SEA+3,"safe rolling spawn clearing");}
        }
        var rand=new SplittableRandom(41);var distribution=new EnumMap<Terrain.Land,Integer>(Terrain.Land.class);
        var provs=new EnumMap<Terrain.Province,Integer>(Terrain.Province.class);
        int different=0,maxSlope=0,high=0,peak=0,low=0;
        for(int i=0;i<100000;i++){
            int x=rand.nextInt(-10000,10000),z=rand.nextInt(-10000,10000);
            var c=t.column(x,z);require(c.height()>Terrain.MIN_Y+5&&c.height()<Terrain.MAX_Y-12,"height limit");
            require(c.equals(t.column(x,z)),"determinism");
            require(t.province(x,z)==t.province(x,z),"province deterministic");
            if(c.height()<Terrain.SEA)require(c.land()==Terrain.Land.OCEAN||c.land()==Terrain.Land.RIVER,"submerged surface");
            if(!c.equals(other.column(x,z)))different++;
            if(c.height()>65&&c.height()<115)low++;
            if(c.height()>=240)high++;peak=Math.max(peak,c.height());
            maxSlope=Math.max(maxSlope,Math.abs(c.height()-t.column(x+1,z).height()));
            distribution.merge(c.land(),1,Integer::sum);provs.merge(t.province(x,z),1,Integer::sum);
        }
        require(distribution.getOrDefault(Terrain.Land.OCEAN,0)>10000&&distribution.getOrDefault(Terrain.Land.OCEAN,0)<45000,"compact seas");require(high>500&&peak>=265,"high mountain massifs");require(low>40000,"usable lowland elevations");
        for(int z=-10000;z<=10000;z+=80){int run=0;for(int x=-10000;x<=10000;x+=8){if(t.column(x,z).land()==Terrain.Land.OCEAN){run+=8;require(run<=1700,"bounded ocean transect");}else run=0;}}require(distribution.getOrDefault(Terrain.Land.MOUNTAIN,0)>3000,"mountain variety");require(new Terrain(783219401L,2048,1).column(-192,-192).height()==68,"legacy format preserved");
        require(different>75000,"seeds differ");require(maxSlope<=10,"bounded mountain wall slopes");require(distribution.size()>=7,"terrain variety");require(provs.size()==6,"province variety");
        for(int i=0;i<600;i++){
            int cx=rand.nextInt(-1000,1000),cz=rand.nextInt(-1000,1000);int[] hs=new int[256];Terrain.Land[] ls=new Terrain.Land[256];t.fillChunk(cx,cz,hs,ls);
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){var c=t.column(cx*16+x,cz*16+z);require(c.height()==hs[z*16+x]&&c.land()==ls[z*16+x],"world/chunk coordinate agreement");}
            Deposits.generate(t,cx,cz,4,(ore,x,y,z)->{require(x>=0&&x<16&&z>=0&&z<16,"no cross-chunk writes");require(y>Terrain.MIN_Y&&y<=59,"ore bounds");});
        }
        int n=128;long[] expected=new long[n];for(int i=0;i<n;i++)expected[i]=digest(t,i-64,-i);
        try(var pool=Executors.newFixedThreadPool(4)){
            var tasks=new java.util.ArrayList<java.util.concurrent.Callable<Long>>();for(int i=n-1;i>=0;i--){final int j=i;tasks.add(()->digest(t,j-64,-j));}
            var results=pool.invokeAll(tasks);for(int i=0;i<n;i++)require(results.get(i).get()==expected[n-1-i],"parallel reproducibility");
        }
        System.out.println("PASS "+checks+" assertions; largest sampled adjacent slope="+maxSlope);
        System.out.println("Terrain sample: "+distribution);System.out.println("Province sample: "+provs);
        // Benchmark core only, not Minecraft integration, lighting, network, disk or chunk scheduler.
        int count=args.length==0?20000:Integer.parseInt(args[0]);
        for(int i=0;i<1500;i++)digest(t,i%173,i/173-20);
        long start=System.nanoTime(),sum=0;for(int i=0;i<count;i++)sum^=digest(t,i%511-255,i/511-200);
        double sec=(System.nanoTime()-start)/1e9;
        System.out.printf(java.util.Locale.ROOT,"Core-only single-thread: %,d chunks in %.3fs = %,.0f model chunks/s (checksum %016x)%n",count,sec,count/sec,sum);
    }
}
