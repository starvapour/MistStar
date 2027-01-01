package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;

final class TramVine extends Block implements HarvestTempo.Growth {
    static final String ID="tram_vine",TUFT=ID+"_pappus";
    private static final ResourceLocation RIFT=ResourceLocation.parse("miststar:xundi_rift"),
            MOUNTAIN=ResourceLocation.parse("miststar:xiankong_mountain");
    static final IntegerProperty PART=IntegerProperty.create("part",0,8);
    static final BooleanProperty Z=JawreedArch.ALONG_Z,RIPE=JawreedArch.RIPE;
    private static final VoxelShape ROOT=box(1,0,1,15,8,15);

    TramVine() {
        super(Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion().strength(.8f));
        registerDefaultState(defaultBlockState().setValue(PART,0).setValue(Z,false).setValue(RIPE,true));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        b.add(PART,Z,RIPE);
    }

    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        int edge=Math.min(s.getValue(PART),8-s.getValue(PART));
        if (edge==0) return ROOT;
        int top=14-edge;
        return s.getValue(Z)?box(5,top-6,0,11,top,16):box(0,top-6,5,16,top,11);
    }

    @Override public ItemStack getCloneItemStack(LevelReader w,BlockPos p,BlockState s) {
        return new ItemStack(Wildlife.get(TUFT));
    }

    private static boolean bank(BlockGetter w,BlockPos p) {
        var s=w.getBlockState(p);
        return (s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND)
                || s.is(BlockTags.TERRACOTTA)) && s.isFaceSturdy(w,p,Direction.UP);
    }

    static boolean wild(WorldGenLevel w,BlockPos soil) {
        var map=net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG;
        // 仅限制选址，允许两岸跨入相邻群系。
        int radius=spacing(w.getBiome(soil.above()));
        if (radius==0) return false;
        // 只读写装饰阶段允许的三乘三区块，先比较峡谷的两个方向
        int length=0;
        BlockPos start=null;
        Direction axis=null;
        for (var dir:new Direction[]{Direction.EAST,Direction.SOUTH}) {
            int center=16+((dir==Direction.EAST?soil.getX():soil.getZ())&15);
            int[] heights=new int[48];
            for (int i=0;i<heights.length;i++) {
                var pos=soil.relative(dir,i-center);
                heights[i]=w.getHeight(map,pos.getX(),pos.getZ());
            }
            var span=TramSpan.find(heights,center);
            if (span==null || span.right()-span.left()<=length) continue;
            var a=soil.relative(dir,span.left()-center).atY(span.y());
            var b=soil.relative(dir,span.right()-center).atY(span.y());
            if (w.isOutsideBuildHeight(a.above(2))) continue;
            if (!bank(w,a.below()) && (span.left()==0 || !bank(w,a.relative(dir.getOpposite())))) continue;
            if (!bank(w,b.below()) && (span.right()==heights.length-1 || !bank(w,b.relative(dir)))) continue;
            int distance=span.right()-span.left();
            if (!clear(w,a,dir,distance) || nearby(w,soil,a,b,radius)) continue;
            start=a;
            length=distance;
            axis=dir;
        }
        if (start==null) return false;
        place(w,start.below(),axis,length);
        return true;
    }

    static int spacing(Holder<Biome> home) {
        if (home.is(RIFT)) return 9;
        if (home.is(MOUNTAIN)) return 6;
        return 0;
    }

    private static boolean clear(WorldGenLevel w,BlockPos start,Direction axis,int length) {
        for (int i=0;i<=length;i++) {
            var p=start.relative(axis,i);
            if (!w.ensureCanWrite(p)) return false;
            for (int d=0;d<=2;d++) if (!w.isEmptyBlock(p.above(d))) return false;
        }
        return true;
    }

    // 沿整跨查三维近邻，先用区段调色板跳过无藤区段，避免漏掉树冠下的藤或排掉远处的上下层
    static boolean nearby(WorldGenLevel w,BlockPos soil,BlockPos a,BlockPos b,int radius) {
        var vine=Shore.block(ID);
        int x0=Math.max((soil.getX()&~15)-16,a.getX()-radius),x1=Math.min((soil.getX()&~15)+31,b.getX()+radius);
        int z0=Math.max((soil.getZ()&~15)-16,a.getZ()-radius),z1=Math.min((soil.getZ()&~15)+31,b.getZ()+radius);
        int y0=Math.max(w.getMinBuildHeight(),a.getY()-radius),y1=Math.min(w.getMaxBuildHeight()-1,a.getY()+radius);
        for (int cx=x0>>4;cx<=x1>>4;cx++) for (int cz=z0>>4;cz<=z1>>4;cz++) {
            var chunk=w.getChunk(cx,cz);
            for (int cy=y0>>4;cy<=y1>>4;cy++) {
                var section=chunk.getSection(w.getSectionIndexFromSectionY(cy));
                if (!section.maybeHas(s->s.is(vine))) continue;
                for (int x=Math.max(x0,cx*16);x<=Math.min(x1,cx*16+15);x++)
                    for (int z=Math.max(z0,cz*16);z<=Math.min(z1,cz*16+15);z++)
                        for (int y=Math.max(y0,cy*16);y<=Math.min(y1,cy*16+15);y++)
                            if (section.getBlockState(x&15,y&15,z&15).is(vine)) return true;
            }
        }
        return false;
    }

    private static boolean anchored(BlockGetter w,BlockPos p,Direction outward) {
        return bank(w,p.below()) || bank(w,p.relative(outward));
    }

    static boolean grow(LevelAccessor w,BlockPos soil,ServerPlayer player) {
        return attempt(w,soil,player)==null;
    }

    // 优先解释能找到同高对岸的方向，避免侧边相邻地块掩盖真正的障碍
    static String attempt(LevelAccessor w,BlockPos soil,ServerPlayer player) {
        if (!bank(w,soil)) return "tram_bank";
        if (w.isOutsideBuildHeight(soil.above(3))) return "tram_clearance";
        String reason="tram_span";
        int priority=0;
        for (var dir:Direction.Plane.HORIZONTAL) {
            boolean blocked=false;
            for (int i=0;i<=TramSpan.MAX;i++) {
                var p=soil.relative(dir,i);
                if (!w.hasChunkAt(p) || !player.serverLevel().mayInteract(player,p.above())) {
                    if (i>=8 && priority<1) {
                        priority=1;
                        reason="tram_access";
                    }
                    break;
                }
                for (int j=1;j<=3;j++) if (!w.isEmptyBlock(p.above(j))) blocked=true;
                if (i==0) continue;
                if (i>=8 && bank(w,p)) {
                    if (!blocked) {
                        place(w,soil,dir,i);
                        return null;
                    }
                    priority=3;
                    reason="tram_clearance";
                    break;
                }
                if (i>=8 && priority<2 && (bank(w,p.above()) || bank(w,p.below()))) {
                    priority=2;
                    reason="tram_level";
                }
                if (bank(w,p)) break;
                if (!w.isEmptyBlock(p) || !w.isEmptyBlock(p.below())) blocked=true;
            }
        }
        return reason;
    }

    private static void place(LevelAccessor w,BlockPos soil,Direction dir,int length) {
        boolean z=dir.getAxis()==Direction.Axis.Z;
        var axis=z?Direction.SOUTH:Direction.EAST;
        var base=(axis==dir?soil:soil.relative(dir,length)).above();
        var s=Shore.block(ID).defaultBlockState().setValue(Z,z);
        for (int i=0;i<=length;i++) w.setBlock(base.relative(axis,i),s.setValue(PART,TramSpan.part(i,length)),2);
    }

    @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        if (!w.isClientSide() && (side==Direction.DOWN || side.getAxis()==(s.getValue(Z)?Direction.Axis.Z:Direction.Axis.X)))
            w.scheduleTick(p,this,1);
        return s;
    }

    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        var axis=s.getValue(Z)?Direction.SOUTH:Direction.EAST;
        // 沿同轴藤段查到两根，跨区块时等待另一端加载
        int left=0,right=0;
        for (int sign:new int[]{-1,1}) {
            int root=sign<0?0:8;
            for (int i=0;;i++) {
                var q=p.relative(axis,i*sign);
                if (!w.hasChunkAt(q)) {
                    w.scheduleTick(p,this,40);
                    return;
                }
                var next=w.getBlockState(q);
                if (i>TramSpan.MAX || !next.is(this) || next.getValue(Z)!=s.getValue(Z)
                        || i>0 && next.getValue(PART)==8-root) {
                    w.removeBlock(p,false);
                    return;
                }
                if (next.getValue(PART)!=root) continue;
                if (!w.hasChunkAt(q.relative(axis,sign))) {
                    w.scheduleTick(p,this,40);
                    return;
                }
                if (!anchored(w,q,sign<0?axis.getOpposite():axis)) {
                    w.removeBlock(p,false);
                    return;
                }
                if (sign<0) left=i;
                else right=i;
                break;
            }
        }
        if (left+right>TramSpan.MAX || TramSpan.part(left,left+right)!=s.getValue(PART)) w.removeBlock(p,false);
    }

    @Override public boolean isRandomlyTicking(BlockState s) { return false; }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        if (stage==2) w.setBlockAndUpdate(p,s.setValue(RIPE,true));
        return true;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,
                                                         InteractionHand hand,BlockHitResult hit) {
        if (!stack.is(Items.SHEARS) || s.getValue(PART)%8!=0)
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!s.getValue(RIPE)) {
            HarvestTempo.waiting(w,p,this,player,"message.miststar.harvest.plant.tuft");
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!w.mayInteract(player,p) || !player.mayBuild() || player.isSpectator()) return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel server) {
            if (w.getBlockState(p)!=s || !w.setBlockAndUpdate(p,s.setValue(RIPE,false))) return ItemInteractionResult.FAIL;
            HarvestTempo.start(server,p,HarvestTempo.Cycle.SOFT);
            stack.hurtAndBreak(1,player,net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(TUFT)));
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }

    static final class Tuft extends Item {
        Tuft() { super(new Item.Properties()); }

        @Override public InteractionResult useOn(UseOnContext ctx) {
            if (ctx.getLevel().isClientSide) return InteractionResult.SUCCESS;
            if (!(ctx.getPlayer() instanceof ServerPlayer player) || !player.mayBuild() || player.isSpectator())
                return InteractionResult.FAIL;
            String failure=ctx.getClickedFace()==Direction.UP?attempt(ctx.getLevel(),ctx.getClickedPos(),player):"tram_bank";
            if (failure!=null) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.miststar."+failure),true);
                return InteractionResult.FAIL;
            }
            ctx.getItemInHand().consume(1,player);
            Wildlife.award(player,"span_rift");
            return InteractionResult.CONSUME;
        }
    }
}
