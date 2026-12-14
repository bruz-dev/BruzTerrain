package dev.bruz.terrain.core;

public final class EconomyTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args){
        int checks=0;
        for(var ore:Deposits.Ore.values())for(var province:Terrain.Province.values()){
            boolean home=province==ore.preferred;
            var old=Deposits.frequency(ore,province,4,1);
            double previous=ore==Deposits.Ore.DEBRIS||ore==Deposits.Ore.LAVA?1.0/(home?3:48):ore.base+(home?4:0);
            check(Math.abs(old.expected()-previous)<1e-9,"legacy rate");checks++;
            var f=Deposits.frequency(ore,province,4,2);
            check(f.chance()>0&&f.chance()<=1&&f.expected()>0,"valid nonzero rate");checks++;
            double mean=0;int hit=0;
            for(int i=0;i<20000;i++){
                int n=f.attempts(Terrain.mix(i+ore.ordinal()*1234567L));
                mean+=n;if(n>0)hit++;
            }
            check(Math.abs(mean/20000-f.expected())<0.025,"expected attempt count");checks++;
            check(Math.abs(hit/20000.0-f.chance())<0.025,"reported probability");checks++;
            if(!home&&ore!=Deposits.Ore.LAVA){
                var primary=Deposits.frequency(ore,ore.preferred,4,2);
                check(primary.expected()/f.expected()>=2.7,"regional specialization");checks++;
                check(primary.radius()==f.radius(),"comparable deposit size");checks++;
            }
        }
        for(long seed:new long[]{783219401L,99L,-100L,42L}){
            Terrain legacy=new Terrain(seed,2048,5),compact=new Terrain(seed,2048,5,512);
            Terrain equivalent=new Terrain(seed,512,5),explicitLegacy=new Terrain(seed,2048,5,2048);
            var types=java.util.EnumSet.noneOf(Terrain.Province.class);
            int changed=0;
            for(int z=-2048;z<2048;z+=64)for(int x=-2048;x<2048;x+=64){
                check(legacy.column(x,z).equals(compact.column(x,z)),"geology does not affect terrain");checks++;
                check(legacy.province(x,z)==explicitLegacy.province(x,z),"legacy province assignment");checks++;
                check(compact.province(x,z)==equivalent.province(x,z),"compact province uses independent scale");checks++;
                types.add(compact.province(x,z));if(compact.province(x,z)!=legacy.province(x,z))changed++;
            }
            check(types.size()==6&&changed>2048,"compact province diversity");checks++;
        }
        System.out.println("PASS economy "+checks+" assertions; 2,040,000 deterministic attempt samples");
    }
}
