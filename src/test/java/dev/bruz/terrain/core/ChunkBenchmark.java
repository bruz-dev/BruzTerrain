package dev.bruz.terrain.core;

import java.util.Arrays;
import java.util.Locale;

/** Run on the same JVM settings against both revisions. Excludes Minecraft chunk writes. */
public final class ChunkBenchmark {
    public static void main(String[] args){
        Terrain t=new Terrain(783219401L,2048,7,512);
        int[] h=new int[256];
        Terrain.Land[] l=new Terrain.Land[256];
        long[] digest={0};
        Caves.Sink cave=(x,z,a,b,f,y)->digest[0]=31*digest[0]+x+17L*z+a*13+b*7+f+y;
        Deposits.Sink ore=(o,x,y,z)->digest[0]=31*digest[0]+o.ordinal()+17*x+13*y+z;
        for(boolean full:new boolean[]{false,true}){
            long[] times=new long[7];
            for(int pass=-4;pass<times.length;pass++){
                digest[0]=0;
                long start=System.nanoTime();
                for(int i=0;i<4096;i++){
                    // 64 separate 8x8 regions with both signs and varying terrain.
                    int x=(i&7)+(i/64*997%2048)-1024,z=(i/8&7)+(i/64*541%2048)-1024;
                    t.fillChunk(x,z,h,l);
                    for(int j=0;j<256;j++)digest[0]=31*digest[0]+h[j]*8+l[j].ordinal();
                    if(full){
                        Caves.chunk(t,x,z,2,cave);
                        Deposits.generate(t,x,z,4,2,ore);
                    }
                }
                long elapsed=System.nanoTime()-start;
                if(pass>=0)times[pass]=elapsed;
            }
            Arrays.sort(times);
            System.out.printf(Locale.ROOT,"%s median %.2f us/chunk, digest %016x%n",
                full?"Surface + spans + deposits":"Surface",times[3]/4096e3,digest[0]);
        }
    }
}
