package dev.bruz.terrain.core;

/** Per-worker interpolation scratch. Rebuilt from the current terrain for each chunk. */
final class ChunkNoise {
    private static final ThreadLocal<ChunkNoise> LOCAL=ThreadLocal.withInitial(ChunkNoise::new);
    private final double[] left=new double[16],right=new double[16];
    private final double[][] planes=new double[97][];
    private int x0,z0;

    private ChunkNoise(){
        for(int salt:new int[]{301,303,311,313,357,358,361,367,373,379,389,397})
            planes[salt-301]=new double[256];
    }
    private final Field broad=new Field(),region=new Field(),detail=new Field(),valley=new Field(),
        pass=new Field(),woods=new Field();

    static ChunkNoise prepare(Terrain t,int x,int z){
        ChunkNoise n=LOCAL.get();
        n.x0=x;n.z0=z;
        int s=t.scale(),warp=Math.max(320,s/3);
        n.plane(t,warp,301);
        n.plane(t,warp,303);
        n.plane(t,Math.max(110,s/13),311);
        n.plane(t,Math.max(30,s/48),313);
        n.plane(t,1100,357);
        n.plane(t,1300,358);
        n.plane(t,240,361);
        n.plane(t,310,367);
        n.plane(t,240,373);
        n.plane(t,Math.max(1200,s*2),379);
        n.plane(t,Math.max(35,s/45),389);
        n.plane(t,Math.max(48,Landscape.desertCellSize(s)/8),397);
        int wx=x+8+(int)((n.planes[0][136]-0.5)*300);
        int wz=z+8+(int)((n.planes[2][136]-0.5)*300);
        n.broad.init(t,wx,wz,warp,307);
        n.region.init(t,wx,wz,Math.max(750,s),317);
        n.detail.init(t,wx,wz,Math.max(380,s/2),319);
        n.valley.init(t,wx,wz,Math.max(500,s/2),331);
        n.pass.init(t,wx,wz,Math.max(230,s/6),353);
        n.woods.init(t,wx,wz,Math.max(110,s/12),383);
        return n;
    }

    double value(Terrain t,int x,int z,int salt){
        return switch(salt){
            case 307 -> broad.sample(t,x,z);
            case 317 -> region.sample(t,x,z);
            case 319 -> detail.sample(t,x,z);
            case 331 -> valley.sample(t,x,z);
            case 353 -> pass.sample(t,x,z);
            case 383 -> woods.sample(t,x,z);
            default -> planes[salt-301][(z-z0)*16+x-x0];
        };
    }

    // Split at lattice boundaries. Interpolate X first exactly as in Landscape.value.
    private void plane(Terrain t,int size,int salt){
        double[] dst=planes[salt-301];
        for(int row=0;row<16;){
            int gz=Math.floorDiv(z0+row,size),dz=z0+row-gz*size;
            int end=Math.min(16,row+size-dz);
            for(int col=0;col<16;){
                int gx=Math.floorDiv(x0+col,size),dx=x0+col-gx*size;
                int stop=Math.min(16,col+size-dx);
                double a=Landscape.unit(t.hash(gx,gz,salt)),b=Landscape.unit(t.hash(gx+1,gz,salt));
                double c=Landscape.unit(t.hash(gx,gz+1,salt)),d=Landscape.unit(t.hash(gx+1,gz+1,salt));
                for(;col<stop;col++){
                    double f=Landscape.smooth(dx++/(double)size);
                    left[col]=Landscape.mix(a,b,f);
                    right[col]=Landscape.mix(c,d,f);
                }
            }
            for(;row<end;row++){
                double f=Landscape.smooth(dz++/(double)size);
                for(int i=0;i<16;i++)dst[row*16+i]=Landscape.mix(left[i],right[i],f);
            }
        }
    }

    // Warped coordinates usually stay in one cell. Outliers use the scalar sampler.
    static final class Field {
        private int x0,z0,size;
        private long salt;
        private double a,b,c,d;
        void init(Terrain t,int x,int z,int size,long salt){
            this.size=size;this.salt=salt;
            int gx=Math.floorDiv(x,size),gz=Math.floorDiv(z,size);
            x0=gx*size;z0=gz*size;
            a=Landscape.unit(t.hash(gx,gz,salt));b=Landscape.unit(t.hash(gx+1,gz,salt));
            c=Landscape.unit(t.hash(gx,gz+1,salt));d=Landscape.unit(t.hash(gx+1,gz+1,salt));
        }
        double sample(Terrain t,int x,int z){
            int dx=x-x0,dz=z-z0;
            if(dx<0||dx>=size||dz<0||dz>=size)return Landscape.value(t,x,z,size,salt);
            double fx=Landscape.smooth(dx/(double)size),fz=Landscape.smooth(dz/(double)size);
            return Landscape.mix(Landscape.mix(a,b,fx),Landscape.mix(c,d,fx),fz);
        }
    }
}
