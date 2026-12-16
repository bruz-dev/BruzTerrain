package dev.bruz.terrain.core;

import java.util.Random;

/** Regression coverage for long axis-aligned deserts, spawn and legacy terrain. */
public final class DesertRegionTest {
    private static void require(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
    private static boolean dry(Terrain t,int x,int z){
        return t.column(x,z).land()==Terrain.Land.DESERT;
    }
    public static void main(String[] args){
        int maxRun=0,deserts=0;
        for(long seed:new long[]{783219401L,99L,1L,-100L,42L}){
            for(int scale:new int[]{512,2048,8192}){
                Terrain old=new Terrain(seed,scale,5),next=new Terrain(seed,scale,6);
                int cell=Landscape.desertCellSize(scale);
                Random r=new Random(seed^scale);
                for(int i=0;i<4000;i++){
                    int x=r.nextInt(24001)-12000,z=r.nextInt(24001)-12000;
                    var a=old.column(x,z);var b=next.column(x,z);
                    require(a.height()==b.height(),"V6 changed elevation");
                    if(a.land()!=b.land()){
                        require(a.land()==Terrain.Land.DESERT||b.land()==Terrain.Land.DESERT,
                            "V6 changed non-desert classification");
                        require(a.land()==Terrain.Land.PLAINS||a.land()==Terrain.Land.FOREST||a.land()==Terrain.Land.DESERT,
                            "V6 changed water/mountain classification");
                        require(b.land()==Terrain.Land.PLAINS||b.land()==Terrain.Land.FOREST||b.land()==Terrain.Land.DESERT,
                            "V6 changed water/mountain classification");
                    }
                    if(b.land()==Terrain.Land.DESERT)deserts++;
                    if((long)x*x+(long)z*z<=850L*850)require(!dry(next,x,z),"desert at spawn");
                }
                for(int axis=0;axis<2;axis++){
                    for(int offset:new int[]{-512,-64,-4,0,4,64,512,-cell/2,cell/2}){
                        int run=0;
                        for(int p=-12000;p<=12000;p+=8){
                            int x=axis==0?p:offset,z=axis==0?offset:p;
                            if(dry(next,x,z)){
                                run+=8;maxRun=Math.max(maxRun,run);
                                require(run<=cell*0.75+8,"unbounded desert transect "+seed+"/"+scale+"/"+axis+"/"+offset);
                                require((long)x*x+(long)z*z>850L*850,"desert inside spawn buffer");
                            }else run=0;
                        }
                    }
                }
                // Directly check negative and positive cell boundaries.
                for(int edge=-2;edge<=2;edge++)for(int p=-2*cell;p<=2*cell;p+=32){
                    require(!dry(next,edge*cell,p)&&!dry(next,p,edge*cell),"desert crossed cell edge");
                }
            }
        }
        require(deserts>0,"deserts disappeared entirely");
        System.out.printf("PASS V6 bounded deserts: %,d sampled desert columns; longest sampled axial run %d blocks%n",deserts,maxRun);
    }
}
