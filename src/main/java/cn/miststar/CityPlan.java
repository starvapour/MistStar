package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

// 计划仅存长方体及少量交互点，按落入的区块索引，不保存整个城市的体素
final class CityPlan {
    record Box(int x0,int y0,int z0,int x1,int y1,int z1,BlockState state){}
    record Site(String id,BlockPos pos,int radius){}
    record Point(BlockPos pos,String action,NpcRole role,String key,String other,int tier,boolean owned){}
    static final class Part {
        final List<Box> blocks=new ArrayList<>();
        final List<Point> points=new ArrayList<>();
    }
    final int[] route=new int[81];
    final CityGrid.City city;
    final long seed;
    final int radius,base;
    final Random random;
    final Map<Long,Part> parts=new HashMap<>();
    final List<Site> sites=new ArrayList<>();
    final List<BlockPos> dens=new ArrayList<>();
    final List<BlockPos> docks=new ArrayList<>();
    final List<BankBranch> branches=new ArrayList<>();
    private final List<Point> rewards=new ArrayList<>();
    CityPlan(CityGrid.City c) {
        city=c; seed=c.seed(); base=c.kind().base; radius=c.kind().radius;
        random=new Random(seed);
        switch(c.kind()) {
            case SEA -> SacredCity.build(this);
            case TREE -> AncestralCity.build(this);
            case WALL -> LivingWall.build(this);
            case PORT -> XunCity.build(this);
        }
        Collections.shuffle(rewards,random);
        var groups=new HashMap<Site,Integer>();
        for(var pt:rewards){
            var site=closest(pt.pos,false);
            if(groups.merge(site,1,Integer::sum)<=CityLoot.limit(c.kind().id)) add(pt);
        }
        rewards.clear();
        CityResidents.populate(this);
    }
    // 与区块写入同样的覆盖顺序，反向找到最终一层。未规划位置返回空值。
    BlockState planned(BlockPos pos){
        var part=parts.get(new ChunkPos(pos).toLong());
        if(part==null)return null;
        int x=pos.getX(),y=pos.getY(),z=pos.getZ();
        for(int i=part.blocks.size()-1;i>=0;i--){
            var b=part.blocks.get(i);
            if(x>=b.x0() && x<=b.x1() && y>=b.y0() && y<=b.y1() && z>=b.z0() && z<=b.z1())
                return b.state();
        }
        return null;
    }
    int floor(int x,int z){return city.kind()==CityGrid.Kind.WALL?74-base:0;}
    private Part part(int cx,int cz){return parts.computeIfAbsent(ChunkPos.asLong(cx,cz),k->new Part());}
    void fill(int x,int y,int z,int u,int h,int v,Block block){fill(x,y,z,u,h,v,block.defaultBlockState());}
    void air(int x,int y,int z,int u,int h,int v){fill(x,y,z,u,h,v,Blocks.AIR);}
    void put(int x,int y,int z,Block b){put(x,y,z,b.defaultBlockState());}
    void put(int x,int y,int z,BlockState b){fill(x,y,z,x,y,z,b);}
    void fill(int x,int y,int z,int u,int h,int v,BlockState state){
        var a=city.pos(x,y,z);
        var b=city.pos(u,h,v);
        if(city.turn()!=0) state=state.rotate(city.rotation());
        if(city.kind()==CityGrid.Kind.SEA && state.hasProperty(BlockStateProperties.WATERLOGGED))
            state=state.setValue(BlockStateProperties.WATERLOGGED,true);
        int loX=Math.max(city.x()-radius,Math.min(a.getX(),b.getX())),hiX=Math.min(city.x()+radius-1,Math.max(a.getX(),b.getX()));
        int loZ=Math.max(city.z()-radius,Math.min(a.getZ(),b.getZ())),hiZ=Math.min(city.z()+radius-1,Math.max(a.getZ(),b.getZ()));
        var box=new Box(loX,base+Math.min(y,h),loZ,hiX,base+Math.max(y,h),hiZ,state);
        for(int cx=loX>>4;cx<=hiX>>4;cx++) for(int cz=loZ>>4;cz<=hiZ>>4;cz++) part(cx,cz).blocks.add(box);
    }
    void site(String id,int x,int y,int z,int r){sites.add(new Site(id,city.pos(x,y,z),r));}
    Site closest(BlockPos pos,boolean within){
        double best=Double.POSITIVE_INFINITY;
        Site result=null;
        for(var site:sites){
            double d=site.pos.distSqr(pos);
            if(d<best && (!within || d<=site.radius*site.radius)){best=d;result=site;}
        }
        return result;
    }
    private void add(Point p){part(p.pos.getX()>>4,p.pos.getZ()>>4).points.add(p);}
    void npc(NpcRole role,int x,int y,int z){add(new Point(city.pos(x,y,z),"person",role,"","",0,false));}
    void job(String id,int x,int y,int z){add(new Point(city.pos(x,y,z),"person",null,id,"",0,false));}
    void chest(int x,int y,int z,int tier,boolean owned){rewards.add(new Point(city.pos(x,y,z),"loot",null,"","",tier,owned));}
    void special(String id,int x,int y,int z){
        var pos=city.pos(x,y,z);
        if(id.equals("den")){dens.add(pos); return;}
        if(id.equals("ferry")) docks.add(pos);
        add(new Point(pos,id,null,"","",0,false));
    }
    void bank(String profession,int x,int z,Direction facing){
        var branch=new BankBranch(this,profession,x,z,facing);
        branches.add(branch);
        branch.build();
    }
    float jobYaw(String job){
        for(var branch:branches)
            if(branch.profession().equals(job)) return city.rotation().rotate(branch.facing()).toYRot();
        return 0;
    }
    void sign(int x,int y,int z,Direction facing,String zh,String en){
        sign(x,y,z,facing,"sign",zh,en);
    }
    void bankSign(int x,int y,int z,Direction facing){
        sign(x,y,z,facing,"bank_sign",Bank.SIGN_ZH,Bank.SIGN_EN);
    }
    private void sign(int x,int y,int z,Direction facing,String action,String top,String bottom){
        put(x,y,z,Timber.STRIPE.block("wall_sign").defaultBlockState().setValue(WallSignBlock.FACING,facing));
        add(new Point(city.pos(x,y,z),action,null,top,bottom,0,false));
    }
}
