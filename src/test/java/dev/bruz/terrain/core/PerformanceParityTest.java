package dev.bruz.terrain.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class PerformanceParityTest {
    private record Span(int x,int z,int low,int high,int fluid,int top){}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}

    public static void main(String[] args){
        Random random=new Random(76498);
        int columns=0;
        for(long seed:new long[]{783219401L,99,1,-100,42}){
            for(int scale:new int[]{512,2048,8192}){
                Terrain t=new Terrain(seed,scale,5);
                for(int i=0;i<20000;i++){
                    int range=i<5000?850:30000000;
                    int x=random.nextInt(2*range)-range,z=random.nextInt(2*range)-range;
                    check(t.column(x,z).equals(LandscapeBeforePerf.sample(t,x,z)),
                        "V5 output changed at "+seed+"/"+scale+"/"+x+"/"+z);
                    columns++;
                }
            }
        }
        int[] heights=new int[256];
        Terrain.Land[] lands=new Terrain.Land[256];
        Random chunks=new Random(913771);
        for(int version=5;version<=7;version++)for(int scale:new int[]{512,1553,2048,8192}){
            for(int i=0;i<400;i++){
                Terrain t=new Terrain(chunks.nextLong(),scale,version);
                int range=i<100?60:1_875_000;
                int cx=i<4?(i&1)-1:chunks.nextInt(-range,range);
                int cz=i<4?(i>>1)-1:chunks.nextInt(-range,range);
                t.fillChunk(cx,cz,heights,lands);
                for(int j=0;j<256;j++){
                    int x=cx*16+(j&15),z=cz*16+(j>>4);
                    Terrain.Column expected=t.column(x,z);
                    if(heights[j]!=expected.height()||lands[j]!=expected.land())
                        throw new AssertionError("Chunk mismatch at "+t.seed()+"/"+version+"/"+scale+"/"+x+"/"+z);
                    columns++;
                }
            }
        }
        CaveColumnCache cache=new CaveColumnCache();
        for(long seed:new long[]{783219401L,99,-100,42}){
            Terrain t=new Terrain(seed,2048);
            for(int profile=1;profile<=2;profile++)for(int i=0;i<80;i++){
                int cx=random.nextInt(400)-200,cz=random.nextInt(400)-200;
                // Compare ordered spans, not just final masks: overlapping fluids and
                // future decoration callers must see the original order.
                for(int n=0;n<256;n++){
                    int x=cx*16+(n&15),z=cz*16+(n>>>4);
                    List<Span> expected=new ArrayList<>(),actual=new ArrayList<>();
                    Caves.column(t,x,z,profile,(wx,wz,lo,hi,f,top)->expected.add(new Span(wx,wz,lo,hi,f,top)));
                    cache.column(t,x,z,profile,(wx,wz,lo,hi,f,top)->actual.add(new Span(wx,wz,lo,hi,f,top)));
                    check(expected.equals(actual),"Cave spans changed at "+seed+"/"+profile+"/"+x+"/"+z);
                    columns++;
                }
            }
        }
        // Explicitly exercise same-coordinate seed/profile switches and random-access order.
        for(int i=0;i<1000;i++){
            Terrain t=new Terrain(i%2,2048);
            int p=1+i%2,x=-17,z=-16;
            List<Span> expected=new ArrayList<>(),actual=new ArrayList<>();
            Caves.column(t,x,z,p,(wx,wz,lo,hi,f,top)->expected.add(new Span(wx,wz,lo,hi,f,top)));
            for(int j=0;j<3;j++){
                actual.clear();
                cache.column(t,x,z,p,(wx,wz,lo,hi,f,top)->actual.add(new Span(wx,wz,lo,hi,f,top)));
                check(expected.equals(actual),"Cache invalidation failed");
                columns++;
            }
        }
        System.out.printf("PASS %,d performance parity column comparisons%n",columns);
        Terrain t=new Terrain(783219401L,2048);
        for(int i=0;i<2;i++){measure(t,false,128);measure(t,true,128);}
        for(int i=0;i<3;i++){
            Result direct=measure(t,false,1024),batched=measure(t,true,1024);
            check(direct.digest==batched.digest,"benchmark output changed");
            System.out.printf(java.util.Locale.ROOT,
                "Cave profile 2 column queries: direct %.0f/s, batched %.0f/s, %.2fx (not full chunks)%n",
                1024*256e9/direct.nanos,1024*256e9/batched.nanos,(double)direct.nanos/batched.nanos);
        }
    }

    private record Result(long nanos,long digest){}
    private static Result measure(Terrain t,boolean batched,int count){
        CaveColumnCache cache=new CaveColumnCache();
        long[] digest={0};
        Caves.Sink sink=(x,z,lo,hi,f,top)->digest[0]=Terrain.mix(digest[0]^x^((long)z<<32)^((long)lo<<16)^((long)hi<<24)^f^top);
        long start=System.nanoTime();
        for(int i=0;i<count;i++){
            int cx=i%97-48,cz=i/97-5;
            for(int n=0;n<256;n++){
                int x=cx*16+(n&15),z=cz*16+(n>>>4);
                if(batched)cache.column(t,x,z,2,sink);
                else Caves.column(t,x,z,2,sink);
            }
        }
        return new Result(System.nanoTime()-start,digest[0]);
    }
}
