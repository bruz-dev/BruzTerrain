package dev.bruz.terrain.core;

import java.nio.file.*;
import java.util.*;
import java.io.IOException;

public final class PrivateGeologyTest {
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("bruz-geology-test");
        try{
            long first=GeologySeedFile.load(root.resolve("a")),again=GeologySeedFile.load(root.resolve("a")),second=GeologySeedFile.load(root.resolve("b"));
            check(first==again,"seed persistence");check(first!=second,"independent seeds");
            Files.delete(root.resolve("a/bruzterrain-private/geology.seed"));
            try{GeologySeedFile.load(root.resolve("a"));throw new AssertionError("missing seed silently replaced");}catch(IOException expected){}
            var a=new Terrain(first,2048);var b=new Terrain(second,2048);
            int changed=0;for(int i=0;i<100;i++){
                long[] hashes={0,0};int x=i-50,z=i*3;
                Deposits.generate(a,x,z,4,2,(o,dx,y,dz)->hashes[0]=Terrain.mix(hashes[0]^o.ordinal()^((long)dx<<32)^((long)y<<16)^dz));
                Deposits.generate(b,x,z,4,2,(o,dx,y,dz)->hashes[1]=Terrain.mix(hashes[1]^o.ordinal()^((long)dx<<32)^((long)y<<16)^dz));
                if(hashes[0]!=hashes[1])changed++;
            }check(changed>70,"independent deposit locations");
            System.out.println("Private geology PASS: seed persistence, missing-file protection and independent deposits");
        }finally{try(var walk=Files.walk(root)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
