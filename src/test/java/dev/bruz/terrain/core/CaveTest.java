package dev.bruz.terrain.core;
import java.util.*;
public class CaveTest {
 static int checks;
 static void check(boolean v){checks++;if(!v)throw new AssertionError("check "+checks);}
 static void put(byte[] mask,int x,int z,int lo,int hi,int fluid,int top){
   for(int y=lo;y<=hi;y++){int i=(y+64)*256+z*16+x;byte v=(byte)(fluid!=0&&y<=top?fluid+1:1);if(mask[i]!=0)check(mask[i]==v);mask[i]=v;check(y>-64&&y<=56);if(v==3)check(y<=-55);}
 }
 public static void main(String[] args){
  long[] totals=new long[4];
  for(long seed:new long[]{783219401L,99,1,-100,42}){
   Terrain t=new Terrain(seed,2048);Random r=new Random(7);
   for(int i=0;i<120;i++){int cx=r.nextInt(200)-100,cz=r.nextInt(200)-100;byte[] mask=new byte[128*256];
    Caves.chunk(t,cx,cz,(x,z,lo,hi,f,top)->{check(x>=cx*16&&x<cx*16+16&&z>=cz*16&&z<cz*16+16);put(mask,x-cx*16,z-cz*16,lo,hi,f,top);});
    for(int x=0;x<16;x++)for(int z=0;z<16;z++){int xx=x,zz=z;byte[] col=new byte[128];Caves.column(t,cx*16+x,cz*16+z,(wx,wz,lo,hi,f,top)->{check(wx==cx*16+xx&&wz==cz*16+zz);for(int y=lo;y<=hi;y++)col[y+64]=(byte)(f!=0&&y<=top?f+1:1);});for(int y=0;y<128;y++){byte v=mask[y*256+z*16+x];check(v==col[y]);totals[v]++;}}
   }
  }
  check(totals[1]>0&&totals[2]>0&&totals[3]>0);
  Terrain t=new Terrain(783219401L,2048);long[] sum={0};Caves.Sink sink=(x,z,lo,hi,f,top)->sum[0]+=hi-lo+1;
  for(int i=0;i<10000;i++)Caves.chunk(t,i%251,i/251,sink);
  sum[0]=0;long start=System.nanoTime();for(int i=0;i<50000;i++)Caves.chunk(t,i%251-125,i/251-100,sink);double sec=(System.nanoTime()-start)/1e9;
  System.out.printf("PASS %,d checks; dry %,d water %,d lava %,d; cave-only %, .0f chunks/s; %.1f proposed blocks/chunk%n",checks,totals[1],totals[2],totals[3],50000/sec,sum[0]/50000.0);
 }
}
