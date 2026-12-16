package dev.bruz.terrain.core;

/** Stateless, world-coordinate geography. Versioned terrain formulas preserve geography in existing saves. */
public final class Terrain {
    public static final int MIN_Y=-64, MAX_Y=319, SEA=63;
    public enum Land { PLAINS, FOREST, DESERT, MOUNTAIN, OCEAN, RIVER, BEACH, VOLCANIC }
    public enum Province { FERRIC, COPPER, CARBON, PRECIOUS, GEM, VOLCANIC }
    public record Column(int height, Land land) {}
    private final long seed;
    private final int scale, version, geologyScale;
    public Terrain(long seed, int scale) { this(seed,scale,7); }
    public Terrain(long seed, int scale,int version) { this(seed,scale,version,scale); }
    public Terrain(long seed,int scale,int version,int geologyScale) {
        if(scale<512 || scale>8192) throw new IllegalArgumentException("region_scale must be 512..8192");
        if(version<1||version>7)throw new IllegalArgumentException("terrain_version must be 1..7");
        if(geologyScale<128||geologyScale>8192)throw new IllegalArgumentException("geology_scale must be 128..8192");
        this.seed=seed; this.scale=scale; this.version=version; this.geologyScale=geologyScale;
    }
    public long seed(){return seed;}
    public int scale(){return scale;}
    public int geologyScale(){return geologyScale;}
    public int version(){return version;}
    public static long mix(long v) {
        v=(v^(v>>>30))*0xbf58476d1ce4e5b9L;
        v=(v^(v>>>27))*0x94d049bb133111ebL;
        return v^(v>>>31);
    }
    public long hash(int x,int z,long salt) {
        return mix(seed ^ (x*0x9e3779b97f4a7c15L) ^ (z*0xd1b54a32d192ed03L) ^ salt);
    }
    public static int bounded(long bits,int bound) { return (int)Long.remainderUnsigned(bits,bound); }
    private static double unit(long n){return (n>>>11)*0x1.0p-53;}
    private static double smooth(double v){v=Math.max(0,Math.min(1,v));return v*v*(3-2*v);}
    private static double lerp(double a,double b,double t){return a+(b-a)*t;}
    private double noise(int x,int z,int step,long salt){
        int gx=Math.floorDiv(x,step), gz=Math.floorDiv(z,step);
        double fx=smooth(Math.floorMod(x,step)/(double)step), fz=smooth(Math.floorMod(z,step)/(double)step);
        return lerp(lerp(unit(hash(gx,gz,salt)),unit(hash(gx+1,gz,salt)),fx),
                lerp(unit(hash(gx,gz+1,salt)),unit(hash(gx+1,gz+1,salt)),fx),fz);
    }
    public Column column(int x,int z){
        if(version==1)return legacyColumn(x,z);
        if(version==3)return battlefieldColumn(x,z);
        if(version==4)return wallColumn(x,z);
        if(version>=5)return Landscape.sample(this,x,z);
        double d=Math.max(Math.abs((long)x),Math.abs((long)z));
        double spawn=smooth((d-192)/576.0);
        double continental=0.76*noise(x,z,scale*3,11)+0.24*noise(x,z,scale,17);
        double relief=noise(x,z,scale,23);
        double hills=noise(x,z,Math.max(96,scale/8),37);
        double detail=noise(x,z,Math.max(32,scale/32),43);
        double climate=noise(x,z,scale,41);
        double inland=smooth((continental-0.43)/0.13);
        double ocean=smooth((0.43-continental)/0.23);
        double range=smooth((relief-0.52)/0.43)*inland;
        double h=SEA+1+(continental-0.43)*30+inland*(20+(hills-0.5)*42+(detail-0.5)*16)-ocean*(72+8*hills);
        h+=range*(90+55*hills+18*detail);
        Land land=climate<0.30?Land.DESERT:climate>0.65?Land.FOREST:Land.PLAINS;
        if(range>0.25)land=climate<0.22?Land.VOLCANIC:Land.MOUNTAIN;
        double river=Math.abs(noise(x,z,Math.max(384,scale/2),53)-0.5);
        double cut=(1-smooth(river/0.032))*inland*(1-smooth((h-96)/42));
        h=lerp(h,SEA-9,cut);
        if(cut>0.35&&h<SEA)land=Land.RIVER;
        double start=68+smooth(d/96.0)*((hills-0.5)*12+(detail-0.5)*5+4);
        h=lerp(start,h,spawn);
        int height=Math.max(MIN_Y+8,Math.min(MAX_Y-16,(int)Math.floor(h)));
        if(height<SEA)land=land==Land.RIVER&&continental>=0.43?Land.RIVER:Land.OCEAN;
        else if(height<=SEA+2)land=Land.BEACH;
        else if(spawn<0.5||land==Land.RIVER)land=Land.PLAINS;
        return new Column(height,land);
    }
    /** Smooth military-sandbox geography: coast, wide valleys, grassy ridges and woodland patches. */
    private Column battlefieldColumn(int x,int z){
        int continentScale=scale*3;
        double c=0.78*noise(x,z,continentScale,101)+0.22*noise(x,z,scale,103);
        double origin=Math.hypot((double)x,z);
        double home=1-smooth(origin/(scale*1.8));
        c=lerp(c,0.70,home);
        double land=smooth((c-0.40)/0.16);
        double sea=smooth((0.40-c)/0.24);
        // Long ridges and rounded hills, with a broad valley floor between them.
        int warp=Math.max(256,scale/3);
        int wx=x+(int)((noise(x,z,warp,107)-0.5)*warp*0.7);
        int wz=z+(int)((noise(x,z,warp,109)-0.5)*warp*0.7);
        double ridge=1-Math.abs(2*noise(wx,wz,Math.max(320,scale/2),113)-1);
        double broad=noise(wx,wz,Math.max(240,scale/4),127);
        double hill=noise(x,z,Math.max(96,scale/12),131);
        double rough=noise(x,z,Math.max(32,scale/48),137);
        double climate=noise(x,z,scale*2,139);
        double upland=smooth((noise(x,z,scale,149)-0.47)/0.40);
        double relief=8+34*broad+26*hill+5*rough+upland*(30+78*ridge*ridge);
        relief=lerp(12+18*broad+16*hill,relief,smooth(origin/850.0));
        double h=SEA+1+(c-0.40)*22+land*relief-sea*(65+18*broad);
        double river=Math.abs(noise(wx,wz,Math.max(512,scale*3/4),151)-0.5);
        // Reserve broad, traversable floodplains; only the central channel is submerged.
        double valley=(1-smooth(river/0.12))*land*(1-0.95*(1-smooth(origin/256.0)));
        double channel=(1-smooth(river/0.015))*land*smooth(origin/256.0);
        h=lerp(h,SEA+5+5*hill,valley*0.90);
        h=lerp(h,SEA-5,channel);
        // A small spawn woodland clearing, not a flat platform or square transition.
        double forest=0.70*noise(wx,wz,Math.max(112,scale/10),157)+0.30*noise(x,z,Math.max(40,scale/35),163);
        int height=Math.max(MIN_Y+8,Math.min(MAX_Y-16,(int)Math.floor(h)));
        Land type=climate<0.19&&origin>850?Land.DESERT:forest>0.57&&origin>72?Land.FOREST:Land.PLAINS;
        if(height>145&&upland>0.68)type=climate<0.16?Land.VOLCANIC:Land.MOUNTAIN;
        if(height<SEA)type=channel>0.25&&c>0.44?Land.RIVER:Land.OCEAN;
        else if(height<=SEA+2)type=Land.BEACH;
        return new Column(height,type);
    }
    /** Compact inland seas, rolling lowlands and steep, continuous quadratic ridges. */
    private Column wallColumn(int x,int z){
        double origin2=(double)x*x+(double)z*z;
        double away=smooth((origin2-128.0*128)/(700.0*700-128.0*128));
        int warp=Math.max(256,scale/3);
        int wx=x+(int)((noise(x,z,warp,201)-0.5)*warp*0.85);
        int wz=z+(int)((noise(x,z,warp,203)-0.5)*warp*0.85);
        double broad=noise(wx,wz,Math.max(240,scale/4),207);
        double hill=noise(x,z,Math.max(96,scale/12),211);
        double detail=noise(x,z,Math.max(32,scale/48),213);
        double climate=noise(x,z,scale*2,217);
        double h=SEA+9+24*broad+26*hill+5*detail;
        // Narrow watercourses within broad valleys; mountain ridges are applied afterwards.
        double river=Math.abs(noise(wx,wz,Math.max(512,scale*3/4),219)-0.5);
        double valley=(1-smooth(river/0.11))*away;
        double channel=(1-smooth(river/0.012))*away;
        h=lerp(h,SEA+5+5*hill,0.9*valley);
        h=lerp(h,SEA-5,channel);
        // A warped contour network: quadratic cross-section, increasingly steep toward the crest.
        double axis=Math.abs(noise(wx,wz,Math.max(400,Math.min(1500,scale/2)),223)-0.5);
        double ridge=Math.max(0,1-axis/0.15);
        double crest=278+24*noise(x,z,Math.max(160,scale/5),227);
        h=lerp(h,crest,ridge*ridge*away);
        // One jittered, irregular basin per active cell. Every basin and its shoreline taper
        // fit inside the cell; the dry separator prevents adjoining seas from merging.
        final int cell=1600;
        int gx=Math.floorDiv(x,cell),gz=Math.floorDiv(z,cell);
        long bits=hash(gx,gz,229);
        double basin=Double.POSITIVE_INFINITY;
        if(bounded(bits,7)!=0){
            int bx=cell/2+bounded(mix(bits),129)-64;
            int bz=cell/2+bounded(mix(bits^31),129)-64;
            double rx=390+bounded(mix(bits^37),171),rz=390+bounded(mix(bits^41),171);
            double dx=(Math.floorMod(x,cell)-bx)/rx,dz=(Math.floorMod(z,cell)-bz)/rz;
            basin=dx*dx+dz*dz+(detail-0.5)*0.14;
            if(basin<1.45){
                if(basin<1)h=SEA-1-52*smooth((1-basin)/0.85);
                else h=lerp(SEA-1,h,smooth((basin-1)/0.45));
            }
        }
        int height=Math.max(MIN_Y+8,Math.min(MAX_Y-16,(int)Math.floor(h)));
        double forest=0.70*noise(wx,wz,Math.max(112,scale/10),233)+0.30*detail;
        Land type=climate<0.19&&origin2>850.0*850?Land.DESERT:forest>0.57&&origin2>72.0*72?Land.FOREST:Land.PLAINS;
        if(height>145&&ridge>0.35)type=climate<0.16?Land.VOLCANIC:Land.MOUNTAIN;
        if(height<SEA)type=basin<1.45?Land.OCEAN:Land.RIVER;
        else if(height<=SEA+2)type=Land.BEACH;
        return new Column(height,type);
    }
    private Column legacyColumn(int x,int z){
        double d=Math.max(Math.abs((long)x),Math.abs((long)z));
        double spawn=smooth((d-192)/384.0);
        if(spawn==0) return new Column(68,Land.PLAINS);
        double continental=noise(x,z,scale*2,11);
        double relief=noise(x,z,scale,23);
        double detail=noise(x,z,Math.max(64,scale/8),37);
        double climate=noise(x,z,scale,41);
        double river=Math.abs(noise(x,z,Math.max(256,scale/2),53)-0.5);
        double h=68+(relief-0.5)*8+(detail-0.5)*2;
        Land land=climate<0.30?Land.DESERT:climate>0.72?Land.FOREST:Land.PLAINS;
        h-=smooth((0.24-continental)/0.16)*48;
        double inland=smooth((continental-0.24)/0.12);
        double range=smooth((relief-0.61)/0.33)*inland;
        h+=range*(105+detail*50);
        if(range>0.22)land=climate<0.18?Land.VOLCANIC:Land.MOUNTAIN;
        double cut=(1-smooth(river/0.020))*inland*(1-smooth((h-85)/22));
        if(cut>0){h=lerp(h,SEA-7,cut);if(h<SEA)land=Land.RIVER;}
        h=lerp(68,h,spawn);
        int height=(int)Math.floor(h);
        if(height<SEA)land=land==Land.RIVER?Land.RIVER:Land.OCEAN;
        else if(height<=SEA+2 && land!=Land.RIVER)land=Land.BEACH;
        else if(land==Land.OCEAN||land==Land.RIVER)land=Land.PLAINS;
        if(spawn<0.5 && height>SEA+2)land=Land.PLAINS;
        return new Column(height,land);
    }
    /** Humid lowland forest patches; the spawn clearing and desert/sea geography remain intact. */
    public boolean jungle(int x,int z,Column c){
        if(version<7||c.land()!=Land.FOREST||c.height()>145||(double)x*x+(double)z*z<=850.0*850)return false;
        int size=Math.max(384,scale/2);
        int wx=x+(int)((noise(x,z,Math.max(128,size/3),411)-0.5)*size*0.55);
        int wz=z+(int)((noise(x,z,Math.max(128,size/3),413)-0.5)*size*0.55);
        return noise(wx,wz,size,419)>0.55;
    }
    /** Deep dark under inland uplands; includes the vanilla ancient-city anchor Y=-27. */
    public boolean deepDark(int x,int z,Column c){
        return version>=7&&c.height()>=115&&(c.land()==Land.MOUNTAIN||c.land()==Land.FOREST||c.land()==Land.PLAINS)
            &&(double)x*x+(double)z*z>850.0*850;
    }
    /** Nearest deterministic jittered geological cell, independent of surface climate. */
    public Province province(int x,int z){
        int scale=geologyScale;
        int gx=Math.floorDiv(x,scale),gz=Math.floorDiv(z,scale);
        long best=Long.MAX_VALUE; int bx=gx,bz=gz;
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            int cx=gx+dx,cz=gz+dz;
            long v=hash(cx,cz,71);
            long px=(long)cx*scale+scale/4+bounded(v,scale/2);
            long pz=(long)cz*scale+scale/4+bounded(mix(v),scale/2);
            long ax=px-x,az=pz-z,dist=ax*ax+az*az;
            if(dist<best){best=dist;bx=cx;bz=cz;}
        }
        return Province.values()[bounded(hash(bx,bz,89),Province.values().length)];
    }
    public void fillChunk(int chunkX,int chunkZ,int[] heights,Land[] lands){
        if(heights.length<256||lands.length<256)throw new IllegalArgumentException("256 columns required");
        ChunkNoise noise=version>=5?ChunkNoise.prepare(this,chunkX*16,chunkZ*16):null;
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            int wx=chunkX*16+x,wz=chunkZ*16+z;
            Column c=noise==null?column(wx,wz):Landscape.sample(this,wx,wz,noise);
            int i=z*16+x;heights[i]=c.height;lands[i]=c.land;
        }
    }
}
