package cn.miststar;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

import static net.minecraft.world.level.block.Blocks.*;

/** 第 601–610 章。每层先连通，再打通跨层石阶、暗门和八向神经树大厅。 */
final class LivingWall {
    private final CityPlan p;
    private final Random random;
    private final Block nerve=CityBlocks.nerve();
    private final Block wood=Shore.block(InvertedRoot.WOOD);
    private static final int[] SIDES={-1,1};
    private static final List<Ramp> RAMPS=List.of(
            new Ramp(0,0,120),new Ramp(-160,0,-120),new Ramp(120,0,0),
            new Ramp(0,-16,-160),new Ramp(-120,-16,-40),new Ramp(160,-16,80));

    private LivingWall(CityPlan plan){p=plan;random=p.random;}
    static void build(CityPlan plan){new LivingWall(plan).build();}

    private record Room(int x,int y,int z,String name,int radius) {
        int id(){return (z/40+4)*9+x/40+4;}
        boolean plain(){return name.isEmpty();}
    }
    private record Ramp(int x,int y,int z) {
        boolean reserved(Room a,Room b){
            return a.x==x && b.x==x && a.z==z && (a.y==y || a.y==y+16);
        }
    }
    private record Edge(Room a,Room b) {}
    private final Map<BlockPos,Room> rooms=new HashMap<>();
    private Room at(int x,int y,int z){return rooms.get(new BlockPos(x,y,z));}
    private void mark(int x,int y,int z,String id,int radius){
        rooms.put(new BlockPos(x,y,z),new Room(x,y,z,"wall_"+id,radius));
    }

    private void build(){
        mark(0,16,160,"crossing",7);
        mark(0,0,80,"artery",11);
        mark(-120,16,80,"camp",12);
        mark(120,-16,80,"serum",12);
        mark(-120,-16,-80,"karst",13);
        mark(120,16,-80,"roost",12);
        mark(-80,0,-120,"fracture",12);
        mark(80,0,120,"fibres",11);
        mark(-80,0,40,"postern",7);
        mark(-80,16,40,"postern",7);
        mark(80,0,-40,"synapse",9);
        mark(-80,16,-40,"synapse",9);
        mark(80,-16,40,"synapse",9);
        for(var ramp:RAMPS) {
            mark(ramp.x,ramp.y,ramp.z,"crossing",7);
            mark(ramp.x,ramp.y+16,ramp.z+40,"crossing",7);
        }
        for(int i:SIDES)for(int j:SIDES)
            rooms.put(new BlockPos(i*40,0,j*40),new Room(i*40,0,j*40,"",6));
        for(int y=-16;y<=16;y+=16){
            for(int x=-160;x<=160;x+=40) for(int z=-160;z<=160;z+=40){
                if(x==0 && z==0)continue;
                var room=rooms.computeIfAbsent(new BlockPos(x,y,z),
                        q->new Room(q.getX(),q.getY(),q.getZ(),"",4+random.nextInt(3)));
                room(room);
            }
            connect(y);
        }
        for(var ramp:RAMPS)stairs(ramp);
        postern();
        hall();
        entrance();
    }

    // 除进出主厅的南北线外，重新选择每层的分支和回路。避开斜坡的上下净空。
    private void connect(int y){
        List<Edge> edges=new ArrayList<>();
        int[] group=new int[81],degree=new int[81];
        for(int i=0;i<81;i++)group[i]=i;
        for(int x=-160;x<=160;x+=40) for(int z=-160;z<=160;z+=40){
            Room a=at(x,y,z);
            if(a==null)continue;
            Room b=at(x+40,y,z),c=at(x,y,z+40);
            if(b!=null)edges.add(new Edge(a,b));
            if(c!=null && RAMPS.stream().noneMatch(r->r.reserved(a,c)))edges.add(new Edge(a,c));
        }
        Collections.shuffle(edges,random);
        if(y==0)edges.sort(Comparator.comparingInt(e->e.a.x==0 && e.b.x==0?0:1));
        for(var e:edges) {
            int i=e.a.id(),j=e.b.id(),a=group[i],b=group[j];
            if(a==b && random.nextInt(5)!=0)continue;
            if(a!=b)for(int k=0;k<81;k++)if(group[k]==b)group[k]=a;
            corridor(e.a,e.b);
            degree[i]++;
            degree[j]++;
        }
        // 先选偏僻的尽头，再用普通岔口补齐。中央斜廊、坡道和专用房间另行布置。
        List<Room> ends=new ArrayList<>();
        for(int x=-160;x<=160;x+=40) for(int z=-160;z<=160;z+=40){
            Room a=at(x,y,z);
            if(a!=null && a.plain() && Math.max(Math.abs(x),Math.abs(z))>=80)ends.add(a);
        }
        Collections.shuffle(ends,random);
        ends.sort(Comparator.comparingInt(a->degree[a.id()]));
        int caches=7;
        for(var a:ends.subList(0,caches))
            p.chest(a.x+a.radius-2,y+1,a.z+a.radius-2,1+random.nextInt(y<0?4:3),false);
        // 与下方的墙面遗迹错开，优先走到底才找到的偏室。新增点不消耗迷宫随机序列。
        int depth=1-y/16;
        for(int i=0;i<3+2*depth;i++){
            var a=ends.get(caches+1+2*i);
            int tier=1+depth+(degree[a.id()]==1?1:0);
            p.chest(a.x-a.radius+2,y+1,a.z+a.radius-2,tier,false);
        }
        // 沿用已打乱的岔室顺序，略过奖励房、主轴和小室，每隔一间才布置遗迹
        int kind=y/16+1;
        for(int i=caches;i<ends.size();i+=2){
            var a=ends.get(i);
            if(a.radius<5 || a.x==0 || a.z==0)continue;
            var out=Direction.from2DDataValue((a.id()+i/2)&3);
            for(int j=0;j<4;j++,out=out.getClockWise()){
                var wall=new BlockPos(a.x,y,a.z).relative(out,a.radius);
                var state=p.planned(p.city.pos(wall.getX(),y+1,wall.getZ()));
                if(!state.is(y<0?DEEPSLATE:TUFF))continue;
                remnants(wall,out,kind++%5);
                break;
            }
        }
    }

    // 仅用封墙前的一排五格，最高两格，避开西北角结壳、拱肋和中央巢位
    private void remnants(BlockPos wall,Direction out,int kind){
        var inward=out.getOpposite();
        var along=out.getClockWise();
        var base=wall.relative(inward);
        class Bay {
            void row(int left,int right,int h,Block block){
                var a=base.relative(along,left).above(h);
                var b=base.relative(along,right).above(h);
                p.fill(a.getX(),a.getY(),a.getZ(),b.getX(),b.getY(),b.getZ(),block);
            }
            void put(int offset,int h,BlockState state){
                var pos=base.relative(along,offset).above(h);
                p.put(pos.getX(),pos.getY(),pos.getZ(),state);
            }
            void put(int offset,int h,Block block){put(offset,h,block.defaultBlockState());}
        }
        var bay=new Bay();
        switch(kind){
            case 0 -> {
                // 第 603 章通风痕迹，格栅后仍是封闭岩层
                var grate=IRON_BARS.defaultBlockState();
                grate=along.getAxis()==Direction.Axis.X
                        ?grate.setValue(BlockStateProperties.EAST,true).setValue(BlockStateProperties.WEST,true)
                        :grate.setValue(BlockStateProperties.NORTH,true).setValue(BlockStateProperties.SOUTH,true);
                bay.row(-2,2,1,DEEPSLATE_BRICKS);
                for(int s:SIDES)bay.put(s*2,2,CHISELED_TUFF);
                for(int t=-1;t<=1;t++)bay.put(t,2,grate);
            }
            case 1 -> {
                // 接水槽留少量积水，不向通路放流体
                for(int s:SIDES){
                    bay.put(s*2,1,CRACKED_STONE_BRICKS);
                    bay.put(s,1,STONE_BRICK_SLAB);
                }
                bay.put(0,1,WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON,1));
                bay.put(-2,2,DRIPSTONE_BLOCK);
            }
            case 2 -> {
                bay.put(-2,1,CHISELED_STONE_BRICKS);
                bay.row(1,2,1,POLISHED_TUFF);
                bay.put(2,2,TUFF_BRICK_SLAB);
                bay.put(-1,1,STONECUTTER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,inward));
                bay.put(0,1,GRINDSTONE.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,AttachFace.FLOOR)
                        .setValue(BlockStateProperties.HORIZONTAL_FACING,inward));
            }
            case 3 -> {
                // 倒树心材托架只剩零散石料
                bay.row(-1,1,1,Shore.block(InvertedRoot.BOARD));
                for(int s:SIDES)for(int h=1;h<=2;h++)bay.put(s*2,h,wood);
                bay.put(-1,2,CRACKED_DEEPSLATE_BRICKS);
                bay.put(1,2,POLISHED_TUFF_SLAB);
            }
            case 4 -> {
                bay.put(-2,1,wood);
                bay.put(-2,2,GRAY_WOOL);
                bay.put(-1,1,CARTOGRAPHY_TABLE);
                bay.put(0,1,CRAFTING_TABLE);
                bay.put(2,1,Shore.block(InvertedRoot.BOARD));
                bay.put(2,2,BLUE_CARPET);
            }
        }
    }

    private void room(Room a){
        int x=a.x,y=a.y,z=a.z,r=a.radius,h=r>=9?10:r==7?7:5;
        p.fill(x-r,y-3,z-r,x+r,y+h+1,z+r,y<0?DEEPSLATE:TUFF);
        p.fill(x-r,y,z-r,x+r,y,z+r,y<0?DEEPSLATE_BRICKS:STONE_BRICKS);
        p.air(x-r+1,y+1,z-r+1,x+r-1,y+h,z+r-1);
        if(!a.plain())p.site(a.name,x,y+1,z,r+2);
        var masonry=random.nextBoolean()?POLISHED_TUFF:CHISELED_STONE_BRICKS;
        for(int i:SIDES)for(int j:SIDES){
            int u=x+i*(r-1),v=z+j*(r-1);
            p.fill(u,y+1,v,u,y+h,v,masonry);
            p.put(u,y+2,v,random.nextInt(3)==0?CRACKED_STONE_BRICKS:nerve);
            p.put(u-i,y+h,v,TUFF_BRICKS);
            p.put(u,y+h,v-j,TUFF_BRICKS);
        }
        switch(a.name){
            case "wall_artery" -> artery(x,y,z);
            case "wall_synapse" -> synapse(x,y,z);
            case "wall_camp" -> camp(x,y,z);
            case "wall_karst" -> karst(x,y,z);
            case "wall_serum" -> serum(x,y,z);
            case "wall_roost" -> roost(x,y,z);
            case "wall_fracture" -> fracture(x,y,z);
            case "wall_fibres" -> fibres(x,y,z);
            case "wall_crossing" -> {
                p.fill(x-1,y,z-1,x+1,y,z+1,CHISELED_DEEPSLATE);
                p.put(x,y,z,nerve);
                for(int s:SIDES) {
                    p.fill(x+2*s,y,z,x+4*s,y,z,CALCITE);
                    p.fill(x,y,z+2*s,x,y,z+4*s,CALCITE);
                }
            }
            default -> alcove(x,y,z,r,h);
        }
        if(a.plain())den(x+2,y,z+1);
    }

    private void den(int x,int y,int z){
        if(!CityDungeon.danger(p.city,p.city.pos(x,y+1,z)))return;
        p.put(x,y,z,CHISELED_DEEPSLATE);
        p.special("den",x,y+1,z);
    }

    private void alcove(int x,int y,int z,int r,int h){
        // 支路以残拱、封池、结壳与下垂的纤维作路标。四壁中线始终留给连接通道
        int form=random.nextInt(4);
        switch(form){
            case 0 -> {
                for(int i:SIDES){
                    p.fill(x+i*(r-1),y+3,z-r+2,x+i*(r-1),y+h,z+r-2,CRACKED_DEEPSLATE_BRICKS);
                    p.fill(x+i*(r-2),y+4,z-r+2,x+i*(r-2),y+h,z+r-2,DEEPSLATE_BRICKS);
                    p.fill(x-1,y,z+i*(r-2),x+1,y,z+i*(r-2),CHISELED_STONE_BRICKS);
                }
                p.fill(x,y+h,z-r+1,x,y+h,z+r-1,tissue(204,0));
            }
            case 1 -> {
                p.fill(x-1,y-2,z-1,x+1,y-2,z+1,nerve);
                p.fill(x-1,y-1,z-1,x+1,y-1,z+1,WATER);
                p.fill(x-1,y,z-1,x+1,y,z+1,LIGHT_BLUE_STAINED_GLASS);
                for(int i:SIDES)for(int j:SIDES)p.put(x+2*i,y,z+2*j,CHISELED_TUFF);
            }
            case 2 -> {
                int u=x-r+2,v=z-r+2;
                p.fill(u-1,y+1,v-1,u,y+2,v,DRIPSTONE_BLOCK);
                p.fill(u-1,y+3,v-1,u-1,y+h,v-1,CALCITE);
                p.put(u,y+3,v,POINTED_DRIPSTONE);
                p.fill(x+1,y+h,z-1,x+r-1,y+h,z+1,DRIPSTONE_BLOCK);
                p.put(x+2,y+h-1,z,POINTED_DRIPSTONE.defaultBlockState()
                        .setValue(PointedDripstoneBlock.TIP_DIRECTION,Direction.DOWN));
            }
            default -> {
                p.fill(x-r+1,y+h,z,x+r-1,y+h,z,tissue(204,1));
                p.fill(x,y+h,z-r+1,x,y+h,z+r-1,tissue(204,1));
                for(int i:SIDES)p.fill(x+2*i,y+h-2,z,x+2*i,y+h,z,tissue(i>0?85:170,1));
            }
        }
    }

    private void corridor(Room a,Room b){
        boolean east=a.z==b.z;
        int lo=(east?a.x:a.z)+a.radius,hi=(east?b.x:b.z)-b.radius;
        int fixed=east?a.z:a.x,y=a.y;
        // t 顺路，v 横向，拱脚、排水槽和神经索均沿同一中心线
        class Run {
            void fill(int t,int v,int h,int end,int w,int top,BlockState s){
                if(east)p.fill(t,y+h,fixed+v,end,y+top,fixed+w,s);
                else p.fill(fixed+v,y+h,t,fixed+w,y+top,end,s);
            }
            void fill(int t,int v,int h,int end,int w,int top,Block block){
                fill(t,v,h,end,w,top,block.defaultBlockState());
            }
        }
        var run=new Run();
        run.fill(lo,-3,-1,hi,3,6,y<0?DEEPSLATE_TILES:STONE_BRICKS);
        run.fill(lo,-2,1,hi,2,5,AIR);
        var drain=STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP)
                .setValue(SlabBlock.WATERLOGGED,true);
        boolean main=y==0 && fixed==0;
        int side=random.nextBoolean()?1:-1;
        for(int sign:SIDES){
            run.fill(lo,2*sign,0,hi,2*sign,0,drain);
            run.fill(lo,2*sign,5,hi,2*sign,5,CHISELED_TUFF);
            if(main || side==sign)run.fill(lo,sign,5,hi,sign,5,tissue(204,1));
        }
        for(int t=lo+1;t<hi;t+=8){
            run.fill(t,-2,4,t,2,4,CRACKED_STONE_BRICKS);
            for(int sign:SIDES)run.fill(t,2*sign,1,t,2*sign,3,POLISHED_TUFF);
            if(main || random.nextBoolean())run.fill(t,0,4,t,0,4,nerve);
            if(main) {
                int towards=t<0?1:-1;
                run.fill(t,-1,0,t,-1,0,CALCITE);
                run.fill(t,1,0,t,1,0,CALCITE);
                run.fill(t+towards,0,0,t+towards,0,0,nerve);
            } else run.fill(t,-side,0,t,-side,0,CRACKED_DEEPSLATE_TILES);
        }
        if(!main && random.nextInt(5)==0){
            run.fill(lo+3,-3,2,lo+3,-3,2,REDSTONE_LAMP);
            run.fill(lo+3,-2,2,lo+3,-2,2,LEVER.defaultBlockState()
                    .setValue(LeverBlock.FACE,AttachFace.WALL).setValue(LeverBlock.FACING,east?Direction.SOUTH:Direction.EAST));
        }
        if(!main && lo+9<hi){
            int t=lo+9;
            den(east?t:fixed,y,east?fixed:t);
            run.fill(t,0,4,t,0,4,CRACKED_STONE_BRICKS);
        }
    }

    private void stairs(Ramp ramp){
        int x=ramp.x,z=ramp.z,y=ramp.y;
        var stair=STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.SOUTH);
        for(int t=7;t<=33;t++){
            int h=y+Math.clamp(t-11,0,16);
            p.fill(x-3,h-2,z+t,x+3,h+5,z+t,DEEPSLATE_BRICKS);
            p.air(x-2,h+1,z+t,x+2,h+4,z+t);
            if(t>=12 && t<=27)p.fill(x-2,h,z+t,x+2,h,z+t,stair);
            if(t%4==0)for(int s:SIDES)p.put(x+3*s,h+2,z+t,nerve);
        }
    }

    // 神经树使用八分格掩码，原版 BlockState.rotate 不会调整每格内部的形状
    private BlockState tissue(int mask,int life){
        int out=0;
        for(int b=0;b<8;b++)if((mask & (1<<b))!=0){
            int x=b&1,z=b>>2;
            for(int i=0;i<p.city.turn();i++){
                int oldX=x;
                x=1-z;
                z=oldX;
            }
            out|=1<<(x+(b&2)+4*z);
        }
        return NeuralTree.SHELL.get().defaultBlockState().setValue(NeuralTree.MASK,out)
                .setValue(NeuralTree.TISSUE,life);
    }
    private void tree(int x,int y,int z,NeuralTree.Plan plan){
        plan.cells().forEach((q,s)->p.put(x+q.getX(),y+q.getY(),z+q.getZ(),
                tissue(s.getValue(NeuralTree.MASK),s.getValue(NeuralTree.TISSUE))));
    }

    private void hall(){
        p.site("wall_helix",0,1,0,26);
        for(int z=-27;z<=27;z++){
            int r=Math.min(26,37-Math.abs(z));
            p.fill(-r-1,-2,z,r+1,34,z,DEEPSLATE);
            if(Math.abs(z)>26)continue;
            p.fill(-r,0,z,r,0,z,POLISHED_TUFF);
            p.air(-r,1,z,r,14,z);
            p.put(-r,0,z,nerve);
            p.put(r,0,z,nerve);
            for(int k=0;k<6;k++){
                int w=Math.min(24-2*k,34-3*k-Math.abs(z));
                if(Math.abs(z)>24-2*k || w<0)break;
                p.air(-w,15+3*k,z,w,17+3*k,z);
                p.put(-w,17+3*k,z,tissue(204,1));
                p.put(w,17+3*k,z,tissue(204,1));
            }
        }
        p.fill(-10,0,-10,10,0,10,CALCITE);
        p.fill(-10,33,-10,10,33,10,CALCITE);
        tree(0,1,0,NeuralTree.preview(1));
        var hub=new Room(0,0,0,"",27);
        corridor(at(-40,0,0),hub);
        corridor(at(0,0,-40),hub);
        corridor(hub,at(40,0,0));
        corridor(hub,at(0,0,40));
        for(int i:SIDES)for(int j:SIDES){
            for(int k=0;k<2;k++){
                int x=i*(k==0?24:9),z=j*(k==0?9:24);
                p.fill(x-1,1,z-1,x+1,2,z+1,CHISELED_DEEPSLATE);
                p.fill(x,3,z,x,15,z,CHISELED_TUFF_BRICKS);
                p.fill(x-1,13,z-1,x+1,14,z+1,TUFF_BRICKS);
                p.fill(x-i,2,z-j,x-i,14,z-j,nerve);
                if(k==0)p.fill(10*i,0,z,23*i,0,z,nerve);
                else p.fill(x,0,10*j,x,0,23*j,nerve);
            }
            // 斜向四口，头尾都埋入现有净空，末端绕开岔室角柱
            for(int d=17;d<=34;d++){
                int lo=d-4+Math.max(0,d-30),hi=Math.min(d+4,37),z=j*d;
                p.fill(i*(lo-2),-1,z,i*(hi+1),7,z,TUFF_BRICKS);
                p.fill(i*lo,0,z,i*hi,0,z,STONE_BRICKS);
                p.air(i*lo,1,z,i*hi,5,z);
                p.put(i*((lo+hi)/2),0,z,d%3==0?nerve:CALCITE);
                p.fill(i*(lo+1),6,z,i*(hi-1),6,z,tissue(204,1));
            }
        }
        p.special("changming",0,1,15);
        p.special("fire",-7,5,13);
        p.special("fire",7,6,13);
        p.chest(18,1,-10,5,false);
        p.chest(-12,1,19,2,false);
    }

    private void entrance(){
        int h=p.floor(-4,176)+1,top=h-6;
        p.site("wall_downroot",-4,h,176,13);
        p.fill(-12,15,167,3,top+4,174,STONE);
        p.fill(-11,16,168,2,16,173,STONE_BRICKS);
        p.air(-11,17,168,2,20,173);
        p.air(-1,17,167,1,20,168);
        // 两列双宽梯，每十级一平台。上段顺倒树根管，下段逐渐换成开裂石阶
        boolean west=true;
        for(int level=top;level>16;west=!west){
            int x=west?1:-11,z=west?171:168;
            p.fill(x,level,168,x+1,level,172,level>top-20?wood:CRACKED_STONE_BRICKS);
            p.air(x,level+1,168,x+1,level+4,172);
            p.put(west?3:-12,level+2,170,nerve);
            for(int i=0;i<10 && level>16;i++,level--){
                int u=west?-i:i-9;
                Block stairs=level>top-20?Shore.block(InvertedRoot.STAIRS):STONE_BRICK_STAIRS;
                p.fill(u,level,z,u,level,z+1,stairs.defaultBlockState()
                        .setValue(StairBlock.FACING,west?Direction.EAST:Direction.WEST));
                if(level>17 && level<=21)p.fill(u,17,z,u,level-1,z+1,STONE_BRICKS);
                p.air(u,level+1,z,u,level+4,z+1);
                if(i==4)p.put(u,level+2,west?173:167,nerve);
            }
        }
        RootGallery.structure(new BlockPos(-4,h,176),0,(q,s)->p.put(q.getX(),q.getY(),q.getZ(),s));
        p.air(-6,h+1,176,-4,h+5,177);
        p.air(5,h+1,176,7,h+5,177);
        p.fill(0,top,173,1,top,174,wood);
        p.air(0,top+1,173,1,top+3,175);
    }

    private void postern(){
        int x=-76,z=44;
        var timber=Timber.ALL.stream().filter(w->w.name.equals(InvertedRoot.ID)).findFirst().orElseThrow();
        p.fill(x-1,1,z-1,x+1,16,z+1,CHISELED_TUFF);
        p.fill(x-1,1,z-1,x-1,4,z+1,wood);
        var door=timber.block("door").defaultBlockState().setValue(DoorBlock.FACING,Direction.EAST);
        p.put(x-1,1,z,door.setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER));
        p.put(x-1,2,z,door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        p.put(x-1,3,z,nerve);
        p.fill(x,1,z,x,15,z,Shore.block(InvertedRoot.GRIP).defaultBlockState()
                .setValue(LadderBlock.FACING,Direction.NORTH));
        p.put(x,16,z,timber.block("trapdoor").defaultBlockState()
                .setValue(TrapDoorBlock.HALF,Half.TOP).setValue(TrapDoorBlock.FACING,Direction.NORTH));
        p.chest(x-2,17,z,4,false);
    }

    private void artery(int x,int y,int z){
        p.chest(x-6,y+1,z-8,2,false);
        // 两面高浮刻高过可能出现的横向出口，残月对面是带眼眶的网纹
        for(int i=-4;i<=4;i++)for(int j=-2;j<=2;j++){
            int d=i*i+3*j*j;
            p.put(x-10,y+7+j,z+i,d<=16 && (i-2)*(i-2)+3*j*j>8?RED_TERRACOTTA:DEEPSLATE_TILES);
            p.put(x+10,y+7+j,z+i,d>16?CHISELED_TUFF:d>8?CALCITE:d<=1?nerve:BLACK_TERRACOTTA);
        }
        for(int s:SIDES){
            p.fill(x+2*s,y,z-10,x+2*s,y,z+10,CHISELED_DEEPSLATE);
            p.fill(x+2*s,y+10,z-10,x+2*s,y+10,z+10,tissue(204,1));
            for(int i=-8;i<=8;i+=4){
                p.fill(x+9*s,y+9,z+i,x+9*s,y+10,z+i,CHISELED_DEEPSLATE);
                if(Math.abs(i)<6)continue;
                p.fill(x+8*s,y+1,z+i,x+8*s,y+10,z+i,CHISELED_TUFF);
                p.fill(x+7*s,y+2,z+i,x+7*s,y+9,z+i,tissue(s>0?170:85,1));
                p.fill(x+3*s,y+9,z+i,x+7*s,y+9,z+i,tissue(204,1));
                p.fill(x+4*s,y+5+random.nextInt(3),z+i,x+4*s,y+9,z+i,tissue(85,1));
            }
        }
        for(int v=-7;v<=8;v+=5){
            p.put(x-1,y,z+v,CALCITE);
            p.put(x+1,y,z+v,CALCITE);
            p.put(x,y,z+v-1,nerve);
        }
    }

    private void synapse(int x,int y,int z){
        p.fill(x-3,y,z-3,x+3,y,z+3,CALCITE);
        p.fill(x-3,y+11,z-3,x+3,y+11,z+3,CALCITE);
        tree(x,y+1,z,NeuralTree.compact(10));
        p.chest(x+5,y+1,z-3,3-y/16,false);
        for(int s:SIDES){
            p.fill(x+s*3,y,z,x+s*8,y,z,nerve);
            p.fill(x,y,z+s*3,x,y,z+s*8,nerve);
            for(int t:SIDES){
                p.fill(x+s*6,y+1,z+t*6,x+s*6,y+10,z+t*6,CHISELED_TUFF_BRICKS);
                p.fill(x+s*5,y+2,z+t*6,x+s*5,y+10,z+t*6,tissue(s>0?170:85,1));
            }
        }
    }

    private void fibres(int x,int y,int z){
        // 两股半格细束交替升降，从左右石柱伸向顶壁
        for(int i=-10;i<=10;i++){
            int phase=Math.floorMod(i,8);
            int height=Math.min(phase,8-phase);
            for(int s:SIDES){
                int u=x+s*(4+height/2);
                if(Math.abs(i)>2)p.fill(u,y+1,z+i,u,y+2+height,z+i,tissue(s>0?170:85,1));
                p.fill(x+s*2,y+5+height,z+i,x+s*2,y+6+height,z+i,tissue(s>0?170:85,1));
                if(phase==0){
                    p.fill(x+s*7,y+(i==0?5:1),z+i,x+s*7,y+10,z+i,CHISELED_TUFF);
                    p.fill(x+s*2,y+5,z+i,x+s*6,y+5,z+i,tissue(204,1));
                    if(i!=0)p.fill(x+s*6,y+2,z+i,x+s*6,y+5,z+i,nerve);
                }
            }
            p.fill(x,y+9-height,z+i,x,y+10-height,z+i,tissue(85,1));
        }
        p.chest(x+8,y+1,z+6,3,false);
        p.chest(x-9,y+1,z-7,2,false);
    }

    private void serum(int x,int y,int z){
        for(int s:SIDES)for(int t:SIDES){
            int u=x+6*s,v=z+6*t;
            p.fill(u-4,y-2,v-4,u+4,y,v+4,CALCITE);
            p.fill(u-3,y-1,v-3,u+3,y-1,v+3,WATER);
            p.fill(u-3,y,v-3,u+3,y,v+3,CYAN_STAINED_GLASS);
            p.fill(u-2,y-2,v,u+2,y-2,v,nerve);
            p.fill(u,y-2,v-2,u,y-2,v+2,nerve);
            p.fill(u+4*s,y+1,v+4*t,u+4*s,y+10,v+4*t,tissue(255,1));
            p.fill(u+4*s,y+1,v-3*t,u+4*s,y+1,v+3*t,tissue(51,1));
            p.fill(u-3*s,y+1,v+4*t,u+3*s,y+1,v+4*t,tissue(51,1));
            p.fill(u+3*s,y+8,v+3*t,u+3*s,y+10,v+3*t,tissue(85,1));
        }
        for(int i=-10;i<=10;i+=2)for(int s:SIDES){
            p.put(x+s,y,z+i,CHISELED_STONE_BRICKS);
            p.put(x+i,y,z+s,CHISELED_STONE_BRICKS);
        }
        p.fill(x-2,y+9,z-2,x+2,y+10,z+2,tissue(255,1));
        p.fill(x,y+5,z,x,y+8,z,tissue(85,1));
        p.chest(x-8,y+1,z-2,4,false);
        p.chest(x+2,y+1,z+8,3,false);
    }

    private void roost(int x,int y,int z){
        for(int s:SIDES)for(int t:SIDES){
            int u=x+s*6,v=z+t*6;
            for(int k=0;k<4;k++){
                int a=u+k*s,b=v+k*t;
                p.fill(a-2,y+1,b-2,a+2,y+k+1,b+2,k%2==0?LIGHT_BLUE_TERRACOTTA:CALCITE);
                p.put(a-2*s,y+k+1,b,nerve);
                p.put(a,y+k+1,b-2*t,nerve);
            }
            p.fill(u+s*4,y+5,v+t*4,u+s*4,y+10,v+t*4,BLUE_TERRACOTTA);
            p.fill(u+s*2,y+9,v+t*2,u+s*4,y+9,v+t*4,tissue(204,1));
            if(s<0 || t<0)p.special("fire",u,y+4,v);
        }
        p.chest(x+9,y+5,z+9,3,false);
        p.chest(x-9,y+5,z-8,3,false);
    }

    private void karst(int x,int y,int z){
        // 暗河穿过拱桥，水面低于两岸一格。支柱和下垂钟乳石离开干路中心
        for(int i=-12;i<=12;i++){
            int bend=(int)Math.round(Math.sin(i*.4)*2);
            int w=2+random.nextInt(2);
            p.fill(x+bend-w,y-2,z+i,x+bend+w,y-2,z+i,DRIPSTONE_BLOCK);
            p.fill(x+bend-w,y-1,z+i,x+bend+w,y-1,z+i,WATER);
            p.fill(x+bend-w,y,z+i,x+bend+w,y,z+i,Math.abs(i)<=1?STONE_BRICKS:AIR);
            for(int s:SIDES){
                int d=9+random.nextInt(3);
                p.fill(x+d*s,y+8-random.nextInt(3),z+i,x+s*12,y+10,z+i,DRIPSTONE_BLOCK);
                if(Math.abs(i)>=6){
                    p.fill(x+10*s,y+1,z+i,x+12*s,y+1+random.nextInt(3),z+i,ANDESITE);
                    p.fill(x+11*s,y+2,z+i,x+12*s,y+9,z+i,STONE);
                }
            }
        }
        for(int i=0;i<25;i++){
            int u=x+random.nextInt(17)-8,v=z+random.nextInt(19)-9;
            int drop=5+random.nextInt(5);
            p.fill(u,y+drop+1,v,u,y+10,v,DRIPSTONE_BLOCK);
            p.put(u,y+drop,v,POINTED_DRIPSTONE.defaultBlockState()
                    .setValue(PointedDripstoneBlock.TIP_DIRECTION,Direction.DOWN));
        }
        p.chest(x-8,y+1,z+6,4,false);
        p.chest(x+8,y+1,z-7,4,false);
    }

    private void fracture(int x,int y,int z){
        p.air(x-6,y-2,z-5,x+6,y,z+5);
        p.fill(x-6,y-3,z-5,x+6,y-3,z+5,CRACKED_DEEPSLATE_TILES);
        for(int s:SIDES){
            p.fill(x+3*s,y,z-1,x+6*s,y,z+1,CRACKED_STONE_BRICKS);
            p.fill(x+5*s,y-2,z,x+5*s,y-1,z,DEEPSLATE);
            p.fill(x+7*s,y+1,z-5,x+7*s,y+10,z-5,CHISELED_DEEPSLATE);
            p.fill(x+3*s,y+9,z-5,x+7*s,y+9,z-5,tissue(204,0));
            p.fill(x+3*s,y+6,z-5,x+3*s,y+9,z-5,tissue(85,0));
            for(int i=0;i<3;i++){
                p.fill(x-1,y-i,z+(5-i)*s,x+1,y-i,z+(5-i)*s,CRACKED_DEEPSLATE_BRICKS);
                p.put(x+(3+i)*s,y-2,z+3*s,tissue(51,0));
            }
        }
        p.chest(x+2,y-2,z-2,4,false);
        p.chest(x-9,y+1,z+4,2,false);
    }

    private void camp(int x,int y,int z){
        for(int s:SIDES){
            int u=x+s*7,v=z+s*6;
            p.fill(u-3,y,v-4,u+3,y,v+4,Shore.block(InvertedRoot.BOARD));
            for(int t:SIDES){
                p.fill(u,y+1,v+4*t,u,y+5,v+4*t,wood);
                p.fill(u+3*t,y+1,v-4,u+3*t,y+1,v+4,wood);
                p.put(u-t,y+1,v+3*t,LANTERN);
            }
            for(int i=-3;i<=3;i++){
                int top=y+5-Math.abs(i);
                p.fill(u+i,top,v-4,u+i,top+1,v+4,s>0?GRAY_WOOL:LIGHT_GRAY_WOOL);
            }
            p.fill(u-2,y+1,v-1,u-2,y+1,v+1,CRAFTING_TABLE);
            p.fill(u+1,y+1,v-2,u+1,y+1,v+1,BLUE_CARPET);
        }
        p.put(x+5,y+1,z-5,CARTOGRAPHY_TABLE);
        p.put(x+6,y+1,z-5,SMITHING_TABLE);
        p.put(x+7,y+1,z-5,wood);
        p.put(x+7,y+2,z-5,LANTERN);
        p.chest(x+5,y+1,z-6,2,false);
        p.chest(x-7,y+1,z+8,1,false);
    }
}
