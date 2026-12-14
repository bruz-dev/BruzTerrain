package dev.bruz.terrain.core;

/** Sparse world-space cave primitives: no voxel density noise or neighboring chunk access. */
public final class OrganicCaves {
    private static final int CELL=96, POOL=96;
    private OrganicCaves(){}
    private record Node(int x,int z,int y,long key){}
    private static int pick(long h,int n){return Terrain.bounded(h,n);}
    private static double unit(long h){return (h>>>11)*0x1.0p-53;}
    private static double lerp(double a,double b,double f){return a+(b-a)*f;}
    private static Node node(Terrain t,int gx,int gz,int tier){
        long h=t.hash(gx,gz,0x71bd9L+tier*1709L);
        return new Node(gx*CELL+32+pick(h,33),gz*CELL+32+pick(Terrain.mix(h),33),
            (tier==0?-27:39)+pick(Terrain.mix(h^19),9)-4,h);
    }
    public static void chunk(Terrain t,int cx,int cz,Caves.Sink out){
        raster(t,cx*16,cz*16,cx*16+15,cz*16+15,out);
    }
    public static void column(Terrain t,int x,int z,Caves.Sink out){raster(t,x,z,x,z,out);}
    private static void raster(Terrain t,int x0,int z0,int x1,int z1,Caves.Sink out){
        // Every outgoing edge is owned by its west/north cell. A generous fixed
        // halo includes the complete curve, lobes and radius, at negative coordinates too.
        for(int gz=Math.floorDiv(z0-24,CELL)-1;gz<=Math.floorDiv(z1+24,CELL);gz++)
        for(int gx=Math.floorDiv(x0-24,CELL)-1;gx<=Math.floorDiv(x1+24,CELL);gx++){
            for(int tier=0;tier<2;tier++){
                Node a=node(t,gx,gz,tier);long h=a.key;
                if(intersects(a.x-35,a.z-35,a.x+35,a.z+35,x0,z0,x1,z1)){
                    int rx=11+pick(h>>>12,9),rz=9+pick(h>>>22,10),ry=7+pick(h>>>33,4);
                    lobe(t,a.x,a.z,a.y,rx,rz,ry,h,Caves.AIR,0,x0,z0,x1,z1,out);
                    int dx=pick(Terrain.mix(h^37),23)-11,dz=pick(Terrain.mix(h^41),23)-11;
                    lobe(t,a.x+dx,a.z+dz,a.y+pick(h>>>46,5)-2,
                         8+pick(h>>>18,6),7+pick(h>>>26,6),5+pick(h>>>38,4),h^71,Caves.AIR,0,x0,z0,x1,z1,out);
                }
                for(int axis=0;axis<2;axis++){
                    long e=Terrain.mix(h^(axis==0?0x3901L:0x5707L));
                    if(pick(e,5)==0)continue;
                    Node b=node(t,gx+(axis==0?1:0),gz+(axis==1?1:0),tier);
                    if(!intersects(Math.min(a.x,b.x)-25,Math.min(a.z,b.z)-25,
                                   Math.max(a.x,b.x)+25,Math.max(a.z,b.z)+25,x0,z0,x1,z1))continue;
                    passage(a,b,axis,e,x0,z0,x1,z1,out);
                }
            }
        }
        // Water and lava are separate elevation bands, not a full aquifer simulation.
        for(int gz=Math.floorDiv(z0,POOL);gz<=Math.floorDiv(z1,POOL);gz++)
        for(int gx=Math.floorDiv(x0,POOL);gx<=Math.floorDiv(x1,POOL);gx++)
        for(int fluid=Caves.WATER;fluid<=Caves.LAVA;fluid++){
            long h=t.hash(gx,gz,0x85c31L+fluid*101L);
            if(pick(h,fluid==Caves.WATER?3:4)==0)continue;
            int x=gx*POOL+32+pick(Terrain.mix(h),33),z=gz*POOL+32+pick(Terrain.mix(h^23),33);
            int y=fluid==Caves.WATER?8+pick(h>>>12,5):-54;
            int top=fluid==Caves.WATER?y-2:-55;
            lobe(t,x,z,y,11+pick(h>>>19,8),10+pick(h>>>27,8),fluid==Caves.WATER?7:7,
                 h,fluid,top,x0,z0,x1,z1,out);
            lobe(t,x+pick(h>>>40,15)-7,z+pick(h>>>48,15)-7,y,
                 8,9,5,h^17,fluid,top,x0,z0,x1,z1,out);
        }
    }
    private static boolean intersects(int ax,int az,int bx,int bz,int x0,int z0,int x1,int z1){
        return ax<=x1&&bx>=x0&&az<=z1&&bz>=z0;
    }
    private static void passage(Node a,Node b,int axis,long h,int x0,int z0,int x1,int z1,Caves.Sink out){
        // Four connected rounded segments. The control points and endpoint radii
        // are shared within this edge, so turns cannot tear at chunk boundaries.
        double px=a.x,pz=a.z,py=a.y,pr=4+pick(h>>>8,3),ph=3+pick(h>>>14,3);
        for(int i=1;i<=4;i++){
            double f=i*0.25;
            long v=Terrain.mix(h+i*0x9e3779b97f4a7c15L);
            int bend=i==4?0:pick(v,29)-14;
            double nx=lerp(a.x,b.x,f)+(axis==1?bend:0);
            double nz=lerp(a.z,b.z,f)+(axis==0?bend:0);
            double ny=lerp(a.y,b.y,f)+(i==4?0:pick(v>>>12,7)-3);
            double nr=3.5+pick(v>>>21,7)*0.5,nh=3+pick(v>>>32,4);
            segment(px,pz,py,pr,ph,nx,nz,ny,nr,nh,x0,z0,x1,z1,out);
            px=nx;pz=nz;py=ny;pr=nr;ph=nh;
        }
    }
    private static void segment(double ax,double az,double ay,double ar,double ah,double bx,double bz,double by,double br,double bh,
                                int x0,int z0,int x1,int z1,Caves.Sink out){
        double r=Math.max(ar,br),vx=bx-ax,vz=bz-az,inv=1.0/(vx*vx+vz*vz);
        int lx=Math.max(x0,(int)Math.floor(Math.min(ax,bx)-r)),hx=Math.min(x1,(int)Math.ceil(Math.max(ax,bx)+r));
        int lz=Math.max(z0,(int)Math.floor(Math.min(az,bz)-r)),hz=Math.min(z1,(int)Math.ceil(Math.max(az,bz)+r));
        for(int z=lz;z<=hz;z++)for(int x=lx;x<=hx;x++){
            double f=Math.max(0,Math.min(1,((x-ax)*vx+(z-az)*vz)*inv));
            double dx=x-ax-f*vx,dz=z-az-f*vz,rad=lerp(ar,br,f);
            double q=1-(dx*dx+dz*dz)/(rad*rad);
            if(q<=0)continue;
            double dy=lerp(ah,bh,f)*Math.sqrt(q),cy=lerp(ay,by,f);
            emit(x,z,cy-dy*0.88,cy+dy,Caves.AIR,0,out);
        }
    }
    private static void lobe(Terrain t,int cx,int cz,int cy,int rx,int rz,int ry,long h,int fluid,int top,
                             int x0,int z0,int x1,int z1,Caves.Sink out){
        int bound=Math.max(rx,rz)+3;
        // The raster loop would be empty: avoid trig and other lobe setup entirely.
        if(!intersects(cx-bound,cz-bound,cx+bound,cz+bound,x0,z0,x1,z1))return;
        double angle=unit(Terrain.mix(h))*Math.PI,co=Math.cos(angle),si=Math.sin(angle);
        double ix=1.0/(rx*rx),iz=1.0/(rz*rz);
        for(int z=Math.max(z0,cz-bound);z<=Math.min(z1,cz+bound);z++)
        for(int x=Math.max(x0,cx-bound);x<=Math.min(x1,cx+bound);x++){
            int dx=x-cx,dz=z-cz;
            double u=dx*co+dz*si,v=-dx*si+dz*co;
            double q=1-u*u*ix-v*v*iz;
            if(q< -0.12)continue;
            // Fine scalloping uses one cheap coordinate hash per candidate column;
            // overlapping rotated lobes supply the large-scale organic silhouette.
            q+=(unit(t.hash(x,z,h^0x419L))-0.5)*0.20;
            if(q<=0)continue;
            double dy=ry*Math.sqrt(q);
            emit(x,z,cy-dy*0.78,cy+dy,fluid,top,out);
        }
    }
    private static void emit(int x,int z,double lo,double hi,int fluid,int top,Caves.Sink out){
        int low=Math.max(Terrain.MIN_Y+1,(int)Math.ceil(lo)),high=Math.min(56,(int)Math.floor(hi));
        if(high-low>=1)out.span(x,z,low,high,fluid,top);
    }
}
