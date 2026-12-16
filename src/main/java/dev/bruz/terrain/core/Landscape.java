package dev.bruz.terrain.core;

/** V5: independent macro geography, masked relief, fold detail and irregular coastal basins. */
final class Landscape {
    private static final int SEA=Terrain.SEA, CELL=1600;
    private static double clamp(double a){return Math.max(0,Math.min(1,a));}
    static double smooth(double a){a=clamp(a);return a*a*(3-2*a);}
    static double mix(double a,double b,double t){return a+(b-a)*t;}
    static double unit(long v){return (v>>>11)*0x1.0p-53;}
    private static double value(Terrain t,ChunkNoise noise,int x,int z,int size,int salt){
        return noise==null?value(t,x,z,size,salt):noise.value(t,x,z,salt);
    }
    static double value(Terrain t,int x,int z,int size,long salt){
        int ix=Math.floorDiv(x,size),iz=Math.floorDiv(z,size);
        double fx=smooth((x-ix*size)/(double)size),fz=smooth((z-iz*size)/(double)size);
        return mix(mix(unit(t.hash(ix,iz,salt)),unit(t.hash(ix+1,iz,salt)),fx),mix(unit(t.hash(ix,iz+1,salt)),unit(t.hash(ix+1,iz+1,salt)),fx),fz);
    }
    private static double dot(long hash,double x,double z){
        return switch((int)hash&7){case 0->x;case 1->-x;case 2->z;case 3->-z;case 4->(x+z)*0.7071067811865476;case 5->(x-z)*0.7071067811865476;case 6->(z-x)*0.7071067811865476;default->(-x-z)*0.7071067811865476;};
    }
    private static double gradient(Terrain t,int x,int z,int size,long salt){
        int ix=Math.floorDiv(x,size),iz=Math.floorDiv(z,size);
        double u=(x-ix*size)/(double)size,v=(z-iz*size)/(double)size;
        double fx=u*u*u*(u*(u*6-15)+10),fz=v*v*v*(v*(v*6-15)+10);
        return mix(mix(dot(t.hash(ix,iz,salt),u,v),dot(t.hash(ix+1,iz,salt),u-1,v),fx),mix(dot(t.hash(ix,iz+1,salt),u,v-1),dot(t.hash(ix+1,iz+1,salt),u-1,v-1),fx),fz);
    }
    private static double ridge(double n){double r=clamp(1-Math.abs(n)*1.65);return r*r;}
    // V6: bounded, jittered, rotated dry regions. Each ellipse plus its irregular
    // edge fits well inside its cell; adjacent deserts cannot join along lattice axes.
    // V5 remains byte-for-byte compatible for worlds with that serialized version.
    static int desertCellSize(int scale){return Math.max(1024,Math.min(2400,scale));}
    private static boolean desert(Terrain t,int x,int z,double radius2,ChunkNoise n){
        if(radius2<=850.0*850)return false;
        int cell=desertCellSize(t.scale());
        int gx=Math.floorDiv(x,cell),gz=Math.floorDiv(z,cell);
        long b=t.hash(gx,gz,391);
        if(Terrain.bounded(b,4)==0)return false;
        double dx=Math.floorMod(x,cell)/(double)cell-0.5-(unit(Terrain.mix(b^17))-0.5)*0.12;
        double dz=Math.floorMod(z,cell)/(double)cell-0.5-(unit(Terrain.mix(b^23))-0.5)*0.12;
        // The maximum radius including edge noise is < 0.35 cell; cheap early reject.
        if(dx*dx+dz*dz>=0.35*0.35)return false;
        double rx=0.24+0.08*unit(Terrain.mix(b^29)),rz=0.20+0.08*unit(Terrain.mix(b^31));
        double angle=Math.PI*unit(Terrain.mix(b^37));
        double cos=StrictMath.cos(angle),sin=StrictMath.sin(angle);
        double u=(dx*cos+dz*sin)/rx,v=(-dx*sin+dz*cos)/rz;
        double edge=0.86+0.28*value(t,n,x,z,Math.max(48,cell/8),397);
        return u*u+v*v<edge;
    }
    static Terrain.Column sample(Terrain t,int x,int z){
        return sample(t,x,z,null);
    }
    static Terrain.Column sample(Terrain t,int x,int z,ChunkNoise n){
        int s=t.scale();
        double radius2=(double)x*x+(double)z*z;
        double home=smooth((radius2-96.0*96)/(850.0*850-96.0*96));
        // Broad coordinate distortion shared by landforms, not high-frequency jitter.
        int wx=x+(int)((value(t,n,x,z,Math.max(320,s/3),301)-0.5)*300);
        int wz=z+(int)((value(t,n,x,z,Math.max(320,s/3),303)-0.5)*300);
        double broad=value(t,n,wx,wz,Math.max(320,s/3),307);
        double hill=value(t,n,x,z,Math.max(110,s/13),311);
        double fine=value(t,n,x,z,Math.max(30,s/48),313);
        double regional=0.68*value(t,n,wx,wz,Math.max(750,s),317)+0.32*value(t,n,wx,wz,Math.max(380,s/2),319);
        double uplift=smooth((regional-0.43)/0.35)*home;
        double rolling=SEA+11+20*broad+13*hill+3*fine;
        double valley=Math.abs(value(t,n,wx,wz,Math.max(500,s/2),331)-0.5);
        double flood=(1-smooth(valley/0.16))*home;
        rolling=mix(rolling,SEA+5+8*hill,0.78*flood);
        double h=rolling;
        // With zero uplift these four noise samples contribute exactly zero.
        // Retain the original arithmetic order for every nonzero-uplift column.
        if(uplift!=0){
            double spine=ridge(gradient(t,wx,wz,Math.max(450,s/2),337));
            double folds=ridge(gradient(t,wx+wz/3,wz-wx/3,Math.max(150,s/9),347));
            double gullies=ridge(gradient(t,x,z,Math.max(48,s/32),349));
            double mountain=36+190*(0.60*spine+0.27*folds+0.13*gullies)+15*hill;
            double pass=smooth((value(t,n,wx,wz,Math.max(230,s/6),353)-0.20)/0.44);
            h=rolling+uplift*mountain*(0.43+0.57*pass);
        }
        // Shallow channels only in lowland corridors; never cut an entire mountain to sea level.
        double channel=(1-smooth(valley/0.014))*home*(1-smooth(uplift/0.20));
        h=mix(h,SEA-4,channel);
        // Warp the basin lattice at regional scale, keeping the local shape bounded.
        int sx=x+(int)((value(t,n,x,z,1100,357)-0.5)*540),sz=z+(int)((value(t,n,x,z,1300,358)-0.5)*540);
        int gx=Math.floorDiv(sx,CELL),gz=Math.floorDiv(sz,CELL);
        long b=t.hash(gx,gz,359);
        double basin=Double.POSITIVE_INFINITY;
        if(Terrain.bounded(b,5)!=0){
            int bx=800+Terrain.bounded(Terrain.mix(b),281)-140,bz=800+Terrain.bounded(Terrain.mix(b^17),281)-140;
            double rx=300+Terrain.bounded(Terrain.mix(b^23),231),rz=270+Terrain.bounded(Terrain.mix(b^29),241);
            double u=(Math.floorMod(sx,CELL)-bx+100*(value(t,n,x,z,240,361)-0.5))/rx;
            double v=(Math.floorMod(sz,CELL)-bz+120*(value(t,n,x,z,310,367)-0.5))/rz;
            double skew=(unit(Terrain.mix(b^37))-0.5)*0.8;
            basin=u*u+v*v+skew*u*v+0.40*(value(t,n,x,z,240,373)-0.5)+0.12*(fine-0.5)+0.20*u*(v*v-0.5);
            // Taper all basin effects before cell edges: no coordinate-boundary seams.
            double edge=Math.min(Math.min(Math.floorMod(sx,CELL),CELL-Math.floorMod(sx,CELL)),Math.min(Math.floorMod(sz,CELL),CELL-Math.floorMod(sz,CELL)));
            double coastalMask=smooth(edge/100.0)*home;
            if(basin<1.35){
                double coast=SEA-1-43*smooth((1-basin)/0.85);
                h=mix(h,mix(coast,h,smooth((basin-0.94)/0.41)),coastalMask);
            }
        }
        // Compression, not clipping, retains the shape of the highest peaks.
        if(h>240)h=240+64*(h-240)/(64+h-240);
        int y=(int)Math.floor(h);
        // Water, beaches and mountains overwrite the woodland classification.
        if(y<SEA)return new Terrain.Column(y,basin<1.35?Terrain.Land.OCEAN:Terrain.Land.RIVER);
        if(y<=SEA+2)return new Terrain.Column(y,Terrain.Land.BEACH);
        double climate=mix(0.5,value(t,n,x,z,Math.max(1200,s*2),379),home);
        if(y>145&&uplift>0.3)return new Terrain.Column(y,climate<0.15?Terrain.Land.VOLCANIC:Terrain.Land.MOUNTAIN);
        if(t.version()>=6 ? desert(t,x,z,radius2,n) : climate<0.18)return new Terrain.Column(y,Terrain.Land.DESERT);
        if(radius2<=96.0*96)return new Terrain.Column(y,Terrain.Land.PLAINS);
        double woodland=0.72*value(t,n,wx,wz,Math.max(110,s/12),383)+0.28*value(t,n,x,z,Math.max(35,s/45),389);
        return new Terrain.Column(y,woodland>0.56?Terrain.Land.FOREST:Terrain.Land.PLAINS);
    }
}
