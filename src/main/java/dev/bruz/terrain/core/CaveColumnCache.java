package dev.bruz.terrain.core;

import java.util.Arrays;

/** One chunk of ordered cave spans. Each instance is confined to one worker.
 * The first query is direct; only repeated queries to that chunk trigger batching.
 * No world/chunk objects or shared mutable state are retained.
 */
public final class CaveColumnCache {
    private static final int STRIDE=5, MAX_SPANS=16384;
    private final int[] heads=new int[256], tails=new int[256];
    private int[] spans=new int[STRIDE*512];
    private Terrain terrain;
    private int cx,cz,profile,used;
    private boolean ready,overflow;

    public void column(Terrain t,int x,int z,int p,Caves.Sink out){
        int chunkX=x>>4,chunkZ=z>>4;
        if(terrain!=t||cx!=chunkX||cz!=chunkZ||profile!=p){
            terrain=t;cx=chunkX;cz=chunkZ;profile=p;ready=false;overflow=false;
            Caves.column(t,x,z,p,out);
            return;
        }
        if(!ready){
            Arrays.fill(heads,-1);
            Arrays.fill(tails,-1);
            used=0;
            Caves.chunk(t,cx,cz,p,this::append);
            ready=true;
        }
        if(overflow){
            Caves.column(t,x,z,p,out);
            return;
        }
        int index=(z&15)*16+(x&15);
        for(int i=heads[index];i!=-1;i=spans[i+4])
            out.span(x,z,spans[i],spans[i+1],spans[i+2],spans[i+3]);
    }

    private void append(int x,int z,int lo,int hi,int fluid,int top){
        if(overflow)return;
        if(used==MAX_SPANS*STRIDE){overflow=true;return;}
        if(used==spans.length)spans=Arrays.copyOf(spans,Math.min(MAX_SPANS*STRIDE,spans.length*2));
        int index=(z&15)*16+(x&15),i=used;
        used+=STRIDE;
        spans[i]=lo;spans[i+1]=hi;spans[i+2]=fluid;spans[i+3]=top;spans[i+4]=-1;
        if(heads[index]==-1)heads[index]=i;
        else spans[tails[index]+4]=i;
        tails[index]=i;
    }
}
