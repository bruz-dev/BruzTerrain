package dev.bruz.terrain.core;

/** Fixed-cost chunk-local rasterization of deterministic underground geometry. */
public final class Caves {
    public static final int AIR=0,WATER=1,LAVA=2;
    private static final int CELL=64,POOL=96;
    @FunctionalInterface public interface Sink {void span(int x,int z,int low,int high,int fluid,int fluidTop);}
    private Caves(){}
    private static int pick(long h,int n){return Terrain.bounded(h,n);}
    public static int roofLimit(int surface){return surface-8;}
    public static void chunk(Terrain t,int cx,int cz,int profile,Sink sink){
        if(profile==2)OrganicCaves.chunk(t,cx,cz,sink);else chunk(t,cx,cz,sink);
    }
    public static void column(Terrain t,int x,int z,int profile,Sink sink){
        if(profile==2)OrganicCaves.column(t,x,z,sink);else column(t,x,z,sink);
    }
    public static void chunk(Terrain t,int cx,int cz,Sink sink){int x=cx*16,z=cz*16;raster(t,x,z,x+15,z+15,sink);}
    public static void column(Terrain t,int x,int z,Sink sink){raster(t,x,z,x,z,sink);}
    private static void raster(Terrain t,int x0,int z0,int x1,int z1,Sink sink){
        for(int gz=Math.floorDiv(z0-10,CELL);gz<=Math.floorDiv(z1+10,CELL);gz++)for(int gx=Math.floorDiv(x0-10,CELL);gx<=Math.floorDiv(x1+10,CELL);gx++){
            for(int tier=0;tier<2;tier++){
                int base=tier==0?-23:47;long salt=0x49d10L+tier*0x1000L;
                long h=t.hash(gx,gz,salt);int ox=gx*CELL,oz=gz*CELL;
                int x=ox+22+pick(h,21),z=oz+22+pick(Terrain.mix(h),21),y=base+pick(Terrain.mix(h^7),7)-3;
                ellipsoid(x,z,y,6+pick(h>>>12,5),6+pick(h>>>20,5),4+pick(h>>>28,3),AIR,0,x0,z0,x1,z1,sink);
                for(int side=0;side<4;side++){
                    boolean vertical=side<2;int ex=gx+(side==1?1:0),ez=gz+(side==3?1:0);
                    long edge=t.hash(ex,ez,salt+(vertical?31:79));
                    if(pick(edge,3)==0)continue;
                    int along=12+pick(Terrain.mix(edge),41);
                    int endX=vertical?ex*CELL:ox+along,endZ=vertical?oz+along:ez*CELL;
                    int endY=base+pick(Terrain.mix(edge^11),7)-3;
                    tunnel(x,z,y,endX,endZ,endY,3+pick(edge>>>17,2),2+pick(edge>>>23,2),x0,z0,x1,z1,sink);
                }
            }
        }
        for(int gz=Math.floorDiv(z0,POOL);gz<=Math.floorDiv(z1,POOL);gz++)for(int gx=Math.floorDiv(x0,POOL);gx<=Math.floorDiv(x1,POOL);gx++){
            for(int fluid=WATER;fluid<=LAVA;fluid++){
                long h=t.hash(gx,gz,0x85b19L+fluid*97L);
                if(pick(h,fluid==WATER?3:4)==0)continue;
                int x=gx*POOL+24+pick(Terrain.mix(h),49),z=gz*POOL+24+pick(Terrain.mix(h^23),49);
                int y=fluid==WATER?20+pick(h>>>12,13)-6:-53;
                int top=fluid==WATER?y-1:-55;
                ellipsoid(x,z,y,8+pick(h>>>19,9),7+pick(h>>>27,9),fluid==WATER?7:8,fluid,top,x0,z0,x1,z1,sink);
            }
        }
    }
    private static void ellipsoid(int cx,int cz,int cy,int rx,int rz,int ry,int fluid,int top,int x0,int z0,int x1,int z1,Sink sink){
        double ix=1.0/(rx*rx),iz=1.0/(rz*rz);
        for(int z=Math.max(z0,cz-rz);z<=Math.min(z1,cz+rz);z++)for(int x=Math.max(x0,cx-rx);x<=Math.min(x1,cx+rx);x++){
            int dx=x-cx,dz=z-cz;double remaining=1-dx*dx*ix-dz*dz*iz;if(remaining<=0)continue;
            int dy=(int)(ry*Math.sqrt(remaining));if(dy>=1)sink.span(x,z,cy-dy,cy+dy,fluid,top);
        }
    }
    private static void tunnel(int ax,int az,int ay,int bx,int bz,int by,int r,int ry,int x0,int z0,int x1,int z1,Sink sink){
        int vx=bx-ax,vz=bz-az;double inv=1.0/(vx*vx+vz*vz),ir=1.0/(r*r);
        for(int z=Math.max(z0,Math.min(az,bz)-r);z<=Math.min(z1,Math.max(az,bz)+r);z++)for(int x=Math.max(x0,Math.min(ax,bx)-r);x<=Math.min(x1,Math.max(ax,bx)+r);x++){
            double f=Math.max(0,Math.min(1,((x-ax)*vx+(z-az)*vz)*inv));
            double dx=x-ax-f*vx,dz=z-az-f*vz,remaining=1-(dx*dx+dz*dz)*ir;if(remaining<=0)continue;
            int dy=(int)(ry*Math.sqrt(remaining)),y=(int)Math.round(ay+(by-ay)*f);
            if(dy>=1)sink.span(x,z,y-dy,y+dy,AIR,0);
        }
    }
}
