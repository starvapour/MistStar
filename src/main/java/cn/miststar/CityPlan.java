package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

// 计划仅存长方体及少量交互点，按落入的区块索引，不保存整个城市的体素
final class CityPlan {
    record Box(int x0,int y0,int z0,int x1,int y1,int z1,BlockState state){}
    record Site(String id,BlockPos pos,int radius,boolean discoveryOnly){}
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
        selectChests();
        rewards.clear();
        CityResidents.populate(this);
    }
    // 每栋建筑共用上限。先给有合格落点的各层轮流选一处，余量再用于同层的侧室。
    private void selectChests(){
        int limit=CityLoot.limit(city.kind().id);
        if(limit==0 || rewards.isEmpty()) return;
        var reserved=new HashSet<BlockPos>(dens);
        for(var part:parts.values()) for(var pt:part.points) reserved.add(pt.pos);
        Collections.shuffle(rewards,new Random(seed^0x5c781e422af16d19L));
        var groups=new LinkedHashMap<Site,Map<Integer,ArrayDeque<Point>>>();
        for(var pt:rewards){
            if(reserved.contains(pt.pos) || BankBranch.contains(this,pt.pos) || !fitsChest(pt.pos)) continue;
            groups.computeIfAbsent(closest(pt.pos,false),k->new LinkedHashMap<>())
                    .computeIfAbsent(pt.pos.getY(),k->new ArrayDeque<>()).add(pt);
        }
        for(var floors:groups.values()){
            int left=limit;
            while(left>0 && !floors.isEmpty()){
                var it=floors.values().iterator();
                while(left>0 && it.hasNext()){
                    var slots=it.next();
                    var pt=slots.remove();
                    if(slots.isEmpty()) it.remove();
                    if(!reserved.add(pt.pos)) continue;
                    add(pt);
                    left--;
                    for(var side:Direction.Plane.HORIZONTAL) reserved.add(pt.pos.relative(side));
                }
            }
        }
    }
    // 在抽取之前检查最后覆盖的楼板和家具，生成时仍由 CityLoot 复核现场。
    private boolean fitsChest(BlockPos pos){
        var floor=planned(pos.below());
        if(floor==null?pos.getY()!=city.ground(pos.getX(),pos.getZ())+1
                :!floor.isFaceSturdy(EmptyBlockGetter.INSTANCE,pos.below(),Direction.UP)) return false;
        if(!room(pos) || !room(pos.above())) return false;
        for(var side:Direction.Plane.HORIZONTAL){
            var next=pos.relative(side);
            if(room(next) && room(next.above())) return true;
        }
        return false;
    }
    private boolean room(BlockPos pos){
        var state=planned(pos);
        return state==null?pos.getY()>city.ground(pos.getX(),pos.getZ()):state.isAir() || state.is(Blocks.WATER);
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
    void site(String id,int x,int y,int z,int r){sites.add(new Site(id,city.pos(x,y,z),r,false));}
    // 餐厅可在集市、客舍中独立发现，不拆分原建筑的宝箱配额
    void diner(String id,int x,int y,int z,int r){sites.add(new Site(id,city.pos(x,y,z),r,true));}
    Site closest(BlockPos pos,boolean within){
        double best=Double.POSITIVE_INFINITY;
        Site result=null;
        for(var site:sites){
            if(!within && site.discoveryOnly) continue;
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
        if(job.startsWith("chef_")){
            Direction front=switch(job){
                case "chef_hengguang" -> Direction.EAST;
                case "chef_xinyu" -> Direction.SOUTH;
                default -> Direction.NORTH;
            };
            return city.rotation().rotate(front).toYRot();
        }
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
