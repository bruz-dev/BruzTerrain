package dev.bruz.terrain.core;
import java.util.Random;
import java.util.Arrays;

/** Compare complete chunk rasterization to individual world-coordinate queries. */
public final class OrganicCaveTest {
    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        long[] totals=new long[4];int chunks=0;
        for(long seed:new long[]{783219401L,99L,1L,-100L,42L}){
            Terrain t=new Terrain(seed,2048);Random random=new Random(72);
            for(int k=0;k<60;k++){
                int cx=random.nextInt(120)-60,cz=random.nextInt(120)-60;
                byte[] mask=new byte[128*256];
                Caves.chunk(t,cx,cz,2,(x,z,lo,hi,f,top)->{
                    require(x>=cx*16&&x<cx*16+16&&z>=cz*16&&z<cz*16+16,"chunk bounds");
                    for(int y=lo;y<=hi;y++){
                        require(y>Terrain.MIN_Y&&y<=56,"vertical bounds");
                        byte v=(byte)(f!=0&&y<=top?f+1:1);
                        require(v!=3||y<=-55,"lava level");
                        int index=(y+64)*256+(z&15)*16+(x&15);
                        require(mask[index]==0||mask[index]==v,"conflicting fluid spans");
                        mask[index]=v;
                    }
                });
                for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                    byte[] col=new byte[128];int wx=cx*16+x,wz=cz*16+z;
                    Caves.column(t,wx,wz,2,(a,b,lo,hi,f,top)->{
                        require(a==wx&&b==wz,"column bounds");
                        for(int y=lo;y<=hi;y++)col[y+64]=(byte)(f!=0&&y<=top?f+1:1);
                    });
                    for(int y=0;y<128;y++){
                        byte v=mask[y*256+z*16+x];require(v==col[y],"chunk/column parity");totals[v]++;
                    }
                }
                chunks++;
            }
        }
        require(totals[1]>0&&totals[2]>0&&totals[3]>0,"dry/water/lava variety");
        Terrain t=new Terrain(783219401L,2048);long[] count={0};
        Caves.Sink sink=(x,z,lo,hi,f,top)->count[0]+=hi-lo+1;
        for(int i=0;i<5000;i++)Caves.chunk(t,i%151,i/151,2,sink);
        count[0]=0;long start=System.nanoTime();
        for(int i=0;i<20000;i++)Caves.chunk(t,i%151-75,i/151-60,2,sink);
        double sec=(System.nanoTime()-start)/1e9;
        System.out.printf(java.util.Locale.ROOT,"Organic caves: %d chunks checked, voxel totals %s; raster-only %,.0f chunks/s, %.1f proposed blocks/chunk%n",chunks,Arrays.toString(totals),20000/sec,count[0]/20000.0);
    }
}
