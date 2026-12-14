package dev.bruz.terrain.core;

import java.nio.file.*;
import java.util.*;
import java.io.IOException;

public final class PrivateLodTest {
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("bruz-geology-test");
        try{
            long first=GeologySeedFile.load(root.resolve("a")),again=GeologySeedFile.load(root.resolve("a")),second=GeologySeedFile.load(root.resolve("b"));
            check(first==again,"seed persistence");check(first!=second,"independent seeds");
            Files.delete(root.resolve("a/bruzterrain-private/geology.seed"));
            try{GeologySeedFile.load(root.resolve("a"));throw new AssertionError("missing seed silently replaced");}catch(IOException expected){}
            var t=new Terrain(783219401L,2048);var a=new Terrain(first,2048);var b=new Terrain(second,2048);
            int changed=0;for(int i=0;i<100;i++){
                long[] hashes={0,0};int x=i-50,z=i*3;
                Deposits.generate(a,x,z,4,2,(o,dx,y,dz)->hashes[0]=Terrain.mix(hashes[0]^o.ordinal()^((long)dx<<32)^((long)y<<16)^dz));
                Deposits.generate(b,x,z,4,2,(o,dx,y,dz)->hashes[1]=Terrain.mix(hashes[1]^o.ordinal()^((long)dx<<32)^((long)y<<16)^dz));
                if(hashes[0]!=hashes[1])changed++;
            }check(changed>70,"independent deposit locations");
            var r=new Random(12);
            for(int i=0;i<20000;i++){
                int x=r.nextInt(20000)-10000,z=r.nextInt(20000)-10000;var c=t.column(x,z);int[] next={Terrain.MIN_Y};
                SurfaceLod.column(t,x,z,c,(lo,hi,m,sky)->{check(lo==next[0]&&hi>lo,"continuous positive runs");check(sky>=0&&sky<=15,"light bounds");next[0]=hi;});
                check(next[0]==Terrain.MAX_Y+1,"complete column");
            }
            long start=System.nanoTime();long[] sum={0};
            for(int i=0;i<300000;i++){int x=i%1000-500,z=i/1000-150;var c=t.column(x,z);SurfaceLod.column(t,x,z,c,(lo,hi,m,sky)->sum[0]+=hi-lo+m.ordinal());}
            System.out.printf(Locale.ROOT,"Private geology and LOD core PASS; %,.0f surface columns/sec, checksum %d%n",300000/((System.nanoTime()-start)/1e9),sum[0]);
        }finally{try(var walk=Files.walk(root)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
