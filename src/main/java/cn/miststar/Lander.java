package cn.miststar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

import static cn.miststar.LanderShape.*;
import static cn.miststar.Machines.FACING;

final class Lander {
    private static final IntegerProperty PART=IntegerProperty.create("part",1,CELLS.size()-1);
    private static final DeferredHolder<Block,Shell> SHELL=Miststar.BLOCKS.register("rocket_lander_shell",Shell::new);
    private static final int[] FEET={-RADIUS,RADIUS};

    private Lander() {}

    static void register() {
        // 潜行时副手持有终端也应能打开货仓。手持方块、扳手和受到保护的操作保留原有优先级。
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,(PlayerInteractEvent.RightClickBlock event)->{
            if (event.getHand()!=InteractionHand.MAIN_HAND || !event.getEntity().isShiftKeyDown()
                    || event.getUseBlock()!=TriState.DEFAULT || event.getUseItem()==TriState.FALSE
                    || event.getItemStack().getItem() instanceof BlockItem || event.getItemStack().getItem() instanceof MachineWrench
                    || !event.getLevel().hasChunkAt(event.getPos())) return;
            var state=event.getLevel().getBlockState(event.getPos());
            if (state.is(SHELL.get()) || state.is(Rocket.block(Rocket.LANDER))) event.setUseBlock(TriState.TRUE);
        });
    }

    private static final class Terrain {
        static final Set<Block> GROUND=new HashSet<>();
        static {
            for (String key:MoonRocks.ids()) GROUND.add(MoonRocks.block(key));
            GROUND.add(LunarMaterials.block("flow_crust"));
            GROUND.add(LunarMaterials.block("comet_ice"));
            GROUND.add(LunarMaterials.block("vent_tuff"));
            GROUND.addAll(Set.of(Blocks.PACKED_ICE,Blocks.BLUE_ICE,Blocks.TUFF,Blocks.BASALT,Blocks.SMOOTH_BASALT,
                    Blocks.STONE,Blocks.ANDESITE,Blocks.DEEPSLATE));
        }
    }

    // 让南侧舱门尽量正对原有入口，入口上方的廊顶、平台与其他舱不会被当成月壤。
    static BlockPos touchdown(ServerLevel level,Vec3 near) {
        if (near==null) return null;
        return site(level,BlockPos.containing(near).north(RADIUS+1),true,null);
    }

    static BlockPos returnSite(ServerLevel level,BlockPos launchCenter) {
        if (launchCenter==null || !level.getWorldBorder().isWithinBounds(launchCenter)) return null;
        return site(level,launchCenter.above(),false,assembly(level,launchCenter,true));
    }

    // 下降中的舱还没有放下方块，在接受组装指令时核对发射通道及两侧支脚
    static boolean arriving(RocketCore pad) {
        var level=(ServerLevel)pad.getLevel();
        var center=pad.center();
        for (int x:FEET) for (int z:FEET)
            if (Spaceflight.occupied(level,center.offset(x,0,z))) return true;
        return false;
    }

    // 第一段尚未固定、旧存档中断在半途时，也要避开整箭和助推器的上升通道
    private static AABB assembly(ServerLevel level,BlockPos center,boolean loadPad) {
        if (!level.getBlockState(center).is(Rocket.block("rocket_deflector"))) return null;
        var core=RocketPorts.controller(level,center);
        if (core==null) {
            // 返程可能先于该区块首次结构扫描，按四种朝向核对前沿主控。
            for (var front:Direction.Plane.HORIZONTAL) {
                var head=center.relative(front,8).above();
                if (level.getWorldBorder().isWithinBounds(head) && (loadPad || level.hasChunkAt(head))
                        && level.getBlockEntity(head) instanceof RocketCore pad
                        && pad.pad && pad.center().equals(center)) {
                    core=pad;
                    break;
                }
            }
        }
        if (core==null || !core.pad || !core.center().equals(center)
                || !core.assembling() && core.stages()==0 && core.progress()<=0) return null;
        boolean alongZ=core.facing().getAxis()==Direction.Axis.Z;
        int x=alongZ?5:3,z=alongZ?3:5;
        return AABB.encapsulatingFullBlocks(center.offset(-x,1,-z),center.offset(x,41,z));
    }

    private static AABB approach(ServerLevel level,BlockPos pos) {
        return AABB.encapsulatingFullBlocks(pos.offset(-RADIUS,0,-RADIUS),
                new BlockPos(pos.getX()+RADIUS,level.getMaxBuildHeight()-1,pos.getZ()+RADIUS));
    }

    private static boolean overlaps(AABB assembly,BlockPos pos,AABB approach) {
        return assembly!=null && (assembly.intersects(approach)
                || assembly.contains(pos.south(RADIUS+1).getBottomCenter()));
    }

    private static BlockPos site(ServerLevel level,BlockPos start,boolean moon,AABB assembly) {
        var border=level.getWorldBorder();
        BlockPos fallback=null;
        // 跨维前目标区块可能还没有玩家。按需读取候选地面及南侧出口，不维持常加载区块。
        for (var column:BlockPos.spiralAround(start,11,Direction.WEST,Direction.NORTH)) {
            var min=column.offset(-RADIUS,0,-RADIUS);
            var max=column.offset(RADIUS,0,RADIUS+1);
            if (!border.isWithinBounds(min) || !border.isWithinBounds(max)) continue;
            // 另一枚火箭已占台时优先让开整个发射通道。仅有悬空平台时保留避开箭体的角落
            boolean onPad=assembly!=null && Math.abs(column.getX()-start.getX())<=5+RADIUS
                    && Math.abs(column.getZ()-start.getZ())<=5+RADIUS;
            if (fallback!=null && (onPad || !level.hasChunksAt(min,max))) continue;
            if (!level.hasChunkAt(column)) level.getChunkAt(column);
            int y=level.getHeight(Heightmap.Types.WORLD_SURFACE,column.getX(),column.getZ());
            if (Math.abs(y-start.getY())>5) continue;
            var pos=new BlockPos(column.getX(),y,column.getZ());
            if (!level.hasChunksAt(min,max)) {
                level.getChunkAt(min);
                level.getChunkAt(max);
                level.getChunkAt(min.south(2*RADIUS+1));
                level.getChunkAt(max.north(2*RADIUS+1));
            }
            if (!surface(level,pos,moon)) continue;
            var airspace=approach(level,pos);
            if (overlaps(assembly,pos,airspace)) continue;
            if (Spaceflight.occupied(level,pos) || !level.getEntities((Entity)null,airspace).isEmpty()) continue;
            if (!onPad) return pos;
            fallback=pos;
        }
        return fallback;
    }

    // 每列最高非空气方块必须正好是承载面。同时检查从高空下降到触地的整条通道。
    private static boolean surface(ServerLevel level,BlockPos pos,boolean moon) {
        var min=pos.offset(-RADIUS,-1,-RADIUS);
        var max=pos.offset(RADIUS,HEIGHT-1,RADIUS);
        var edge=max.south();
        if (level.isOutsideBuildHeight(min) || level.isOutsideBuildHeight(max) || !level.hasChunksAt(min,edge)
                || !level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(edge)) return false;
        for (var floor:BlockPos.betweenClosed(min,max.below(HEIGHT))) {
            if (level.getHeight(Heightmap.Types.WORLD_SURFACE,floor.getX(),floor.getZ())!=pos.getY()) return false;
            var block=level.getBlockState(floor);
            if (block.is(SHELL.get()) || block.is(Rocket.block(Rocket.LANDER))
                    || !block.isFaceSturdy(level,floor,Direction.UP) || !block.getFluidState().isEmpty()
                    || block.is(Blocks.MAGMA_BLOCK) || block.is(Blocks.CAMPFIRE) || block.is(Blocks.SOUL_CAMPFIRE)
                    || moon && !Terrain.GROUND.contains(block.getBlock())) return false;
        }
        return exitPoint(level,pos)!=null;
    }

    static Vec3 exitPoint(ServerLevel level,BlockPos pos) {
        if (pos==null) return null;
        var feet=pos.south(RADIUS+1);
        if (!level.hasChunkAt(feet) || level.isOutsideBuildHeight(feet.below())
                || !level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above())) return null;
        var point=feet.getBottomCenter();
        return Transit.safe(level,point)?point:null;
    }

    static boolean clearAbove(ServerLevel level,BlockPos pos) {
        if (pos==null) return false;
        var min=pos.offset(-RADIUS,HEIGHT,-RADIUS);
        var max=pos.offset(RADIUS,HEIGHT,RADIUS);
        if (level.isOutsideBuildHeight(min) || !level.hasChunksAt(min,max)
                || !level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(max)) return false;
        for (var column:BlockPos.betweenClosed(min,max))
            if (level.getHeight(Heightmap.Types.WORLD_SURFACE,column.getX(),column.getZ())>min.getY()) return false;
        return true;
    }

    // 着陆时重新检查，不在下降途中被占用后改落别处。
    static boolean land(ServerPlayer player,BlockPos pos) {
        var level=player.serverLevel();
        if (pos!=null && surface(level,pos,true) && clear(level,pos,player,null,true)
                && unfold(player,pos,Direction.SOUTH,null)) return true;
        pack(player);
        return false;
    }

    private static boolean unfold(ServerPlayer player,BlockPos pos,Direction front,ItemStack folded) {
        var level=player.serverLevel();
        var state=Rocket.block(Rocket.LANDER).defaultBlockState().setValue(FACING,front);
        if (!deploy(level,pos,state,player)) return false;
        var core=(RocketCore)level.getBlockEntity(pos);
        if (folded==null) LanderRecovery.bind(player,core,Transit.lunarOrigin(player));
        else restore(core,folded.get(DataComponents.CONTAINER));
        player.displayClientMessage(Rocket.text("landed",pos.getX(),pos.getY(),pos.getZ()),false);
        return true;
    }

    // 舱内九格按原版容器组件折叠，不携带驾驶员、回收凭证或返航资格。
    static ItemStack fold(ServerPlayer player,RocketCore core) {
        var level=player.serverLevel();
        var pos=core.getBlockPos();
        if (core.getLevel()!=level || !core.lander || core.isRemoved() || !player.isAlive()
                || !core.returnReady(player) || !clearAbove(level,pos) || !mayRemove(player,core)
                || level.getBlockEntity(pos)!=core || CommonHooks.fireBlockBreak(level,player.gameMode.getGameModeForPlayer(),
                        player,pos,core.getBlockState()).isCanceled()
                || core.isRemoved() || level.getBlockEntity(pos)!=core || !core.returnReady(player)
                || !clearAbove(level,pos)) return ItemStack.EMPTY;
        var cargo=NonNullList.withSize(core.cargo.getContainerSize(),ItemStack.EMPTY);
        for (int i=0;i<cargo.size();i++) cargo.set(i,core.cargo.removeItemNoUpdate(i));
        if (!level.removeBlock(pos,false)) {
            for (int i=0;i<cargo.size();i++) core.cargo.setItem(i,cargo.get(i));
            return ItemStack.EMPTY;
        }
        var folded=new ItemStack(Rocket.get(Rocket.LANDER));
        var contents=ItemContainerContents.fromItems(cargo);
        if (contents.getSlots()>0) {
            folded.set(DataComponents.CONTAINER,contents);
            folded.set(DataComponents.MAX_STACK_SIZE,1);
        }
        return folded;
    }

    static void restore(RocketCore core,ItemContainerContents contents) {
        if (contents==null || !core.lander) return;
        var cargo=NonNullList.withSize(core.cargo.getContainerSize(),ItemStack.EMPTY);
        contents.copyInto(cargo);
        for (int i=0;i<cargo.size();i++) core.cargo.setItem(i,cargo.get(i));
    }

    static boolean landBack(ServerPlayer player,BlockPos pos,ItemStack folded) {
        if (!folded.is(Rocket.get(Rocket.LANDER)) || folded.getCount()!=1) return false;
        var level=player.serverLevel();
        boolean landed=pos!=null && acceptable(folded) && surface(level,pos,false) && freeOfRocket(level,pos)
                && clear(level,pos,player,null,true)
                && unfold(player,pos,Direction.SOUTH,folded);
        if (!landed) {
            LanderRecovery.deliver(player,folded.copy());
            player.displayClientMessage(Rocket.text("packed"),false);
        }
        folded.shrink(1);
        return landed;
    }

    private static boolean freeOfRocket(ServerLevel level,BlockPos pos) {
        var pad=RocketPorts.controller(level,pos.below());
        var center=pad!=null && pad.pad?pad.center():pos.below();
        return !overlaps(assembly(level,center,false),pos,approach(level,pos));
    }

    private static boolean acceptable(ItemStack folded) {
        var cargo=folded.get(DataComponents.CONTAINER);
        return cargo==null || cargo.getSlots()<=9;
    }

    private static void pack(ServerPlayer player) {
        LanderRecovery.deliver(player,new ItemStack(Rocket.get(Rocket.LANDER)));
        player.displayClientMessage(Rocket.text("packed"),false);
    }

    // 从乘员身边向外找最近的露天地面，不把屋顶当作月壤，也不强载邻区。
    static void place(ServerPlayer player) {
        var level=player.serverLevel();
        var start=player.blockPosition();
        for (var near:BlockPos.spiralAround(start,12,Direction.EAST,Direction.SOUTH)) {
            if (near.distSqr(start)<16 || !level.hasChunkAt(near)) continue;
            int y=level.getHeight(Heightmap.Types.WORLD_SURFACE,near.getX(),near.getZ());
            if (Math.abs(y-start.getY())>5) continue;
            var pos=new BlockPos(near.getX(),y,near.getZ());
            if (!clear(level,pos,player,null)) continue;
            var front=Direction.getNearest(start.getX()-pos.getX(),0,start.getZ()-pos.getZ());
            if (unfold(player,pos,front,null)) return;
            break;
        }
        pack(player);
    }

    static boolean clear(Level level,BlockPos pos,Player player,BlockPlaceContext manual) {
        return clear(level,pos,player,manual,false);
    }

    private static boolean clear(Level level,BlockPos pos,Player player,BlockPlaceContext manual,boolean landing) {
        var min=pos.offset(-RADIUS,0,-RADIUS);
        var max=pos.offset(RADIUS,HEIGHT-1,RADIUS);
        if (player==null || player.level()!=level || !player.isAlive() || !player.mayBuild() || player.isSpectator()
                || level.isOutsideBuildHeight(min.below()) || level.isOutsideBuildHeight(max) || !level.hasChunksAt(min,max)
                || !level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(max)) return false;
        if (manual!=null && level instanceof ServerLevel world && !freeOfRocket(world,pos)) return false;
        for (int x:FEET) for (int z:FEET) {
            var foot=pos.offset(x,-1,z);
            var ground=level.getBlockState(foot);
            if (!ground.isFaceSturdy(level,foot,Direction.UP) || ground.is(Blocks.MAGMA_BLOCK)
                    || manual==null && !landing && !Terrain.GROUND.contains(ground.getBlock())) return false;
        }
        for (var part:BlockPos.betweenClosed(min,max)) {
            if (!level.isEmptyBlock(part) || !level.mayInteract(player,part)
                    || manual!=null && !player.mayUseItemAt(part,manual.getClickedFace(),manual.getItemInHand())) return false;
        }
        var volume=AABB.encapsulatingFullBlocks(min,max);
        if (!landing) return level.getEntities((Entity)null,volume).isEmpty();
        return level.getEntities((Entity)null,volume,e->{
            var vehicle=e instanceof Spaceflight.Seat?e:e.getVehicle();
            return !e.isSpectator() && !(vehicle instanceof Spaceflight.Seat seat && seat.descent()>=0 && seat.center().equals(pos));
        }).isEmpty();
    }

    private static BlockState shell(Direction front,int i) {
        return SHELL.get().defaultBlockState().setValue(FACING,front).setValue(PART,i);
    }

    // 手放由 NeoForge 统一检查多格放置事件，自动着陆补同一事件。失败只撤回本次放下的部件。
    private static boolean deploy(Level level,BlockPos pos,BlockState state,ServerPlayer pilot) {
        var front=state.getValue(FACING);
        var snapshots=pilot==null?null:new ArrayList<BlockSnapshot>(CELLS.size());
        for (int i=0;i<CELLS.size();i++) {
            var p=pos.offset(CELLS.get(i).offset(front));
            if (snapshots!=null) snapshots.add(BlockSnapshot.create(level.dimension(),level,p));
            var piece=i==0?state:shell(front,i);
            if (!level.isEmptyBlock(p) || !level.setBlock(p,piece,Block.UPDATE_CLIENTS)) {
                if (i>0 && level.getBlockState(pos)==state) level.removeBlock(pos,false);
                return false;
            }
        }
        if (snapshots!=null && EventHooks.onMultiBlockPlace(pilot,snapshots,Direction.UP)) {
            if (level.getBlockState(pos)==state) level.removeBlock(pos,false);
            return false;
        }
        return level.getBlockState(pos)==state && level.getBlockEntity(pos) instanceof RocketCore core && core.lander;
    }

    static final class Placer extends BlockItem {
        Placer(Block block) { super(block,new Properties()); }

        @Override public InteractionResult place(BlockPlaceContext ctx) {
            var player=ctx.getPlayer();
            if (!acceptable(ctx.getItemInHand())) return InteractionResult.FAIL;
            if (clear(ctx.getLevel(),ctx.getClickedPos(),player,ctx)) return super.place(ctx);
            if (player instanceof ServerPlayer p) p.displayClientMessage(Rocket.text("lander_space"),true);
            return InteractionResult.FAIL;
        }

        @Override protected boolean placeBlock(BlockPlaceContext ctx,BlockState state) {
            // 方块物品里的预设朝向也要先用于展开，否则原版随后只会转动中心格。
            state=ctx.getItemInHand().getOrDefault(DataComponents.BLOCK_STATE,BlockItemStateProperties.EMPTY).apply(state);
            return ctx.getLevel().isClientSide?super.placeBlock(ctx,state):deploy(ctx.getLevel(),ctx.getClickedPos(),state,null);
        }

        @Override protected boolean updateCustomBlockEntityTag(BlockPos pos,Level level,Player player,ItemStack stack,BlockState state) {
            boolean changed=super.updateCustomBlockEntityTag(pos,level,player,stack,state);
            if (changed && level.getBlockEntity(pos) instanceof RocketCore core) LanderRecovery.unbind(core);
            return changed;
        }
    }

    static boolean mayRemove(Player player,RocketCore core) {
        var level=core.getLevel();
        if (level==null || !player.mayBuild() || player.isSpectator() || level!=player.level()) return false;
        for (var cell:CELLS)
            if (!level.mayInteract(player,core.getBlockPos().offset(cell.offset(core.facing())))) return false;
        return true;
    }

    static void removeShell(Level level,BlockPos pos,Direction front) {
        for (int i=1;i<CELLS.size();i++) {
            var p=pos.offset(CELLS.get(i).offset(front));
            if (level.getBlockState(p)==shell(front,i)) level.removeBlock(p,false);
        }
    }

    // 支脚与舱壁都可开舱。按玩家真正点击的格子判距离，仍验证舱底权限与唯一库存。
    private static boolean reachable(Player player,RocketCore core,BlockPos hit) {
        var level=core.getLevel();
        return level!=null && player.level()==level && !core.isRemoved() && player.isAlive() && !player.isSpectator()
                && player.canInteractWithBlock(hit,0) && level.mayInteract(player,hit) && level.mayInteract(player,core.getBlockPos())
                && level.hasChunkAt(core.getBlockPos()) && level.getBlockEntity(core.getBlockPos())==core
                && owner(level,hit,level.getBlockState(hit))==core;
    }

    static InteractionResult open(Level level,BlockPos hit,Player player) {
        var core=owner(level,hit,level.getBlockState(hit));
        if (core==null || !reachable(player,core,hit)) return InteractionResult.FAIL;
        if (!player.isShiftKeyDown()) {
            var action=LanderReturn.board(level,hit,player,core);
            if (action!=InteractionResult.PASS) return action;
        }
        if (player instanceof ServerPlayer p) {
            p.openMenu(new SimpleMenuProvider((i,inv,opener)->new ChestMenu(MenuType.GENERIC_9x1,i,inv,core.cargo,1) {
                @Override public boolean stillValid(Player viewer) { return viewer==opener && reachable(viewer,core,hit); }
            },Rocket.block(Rocket.LANDER).getName()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    static RocketCore owner(Level level,BlockPos pos,BlockState state) {
        if (!state.is(SHELL.get()) && !state.is(Rocket.block(Rocket.LANDER))) return null;
        var front=state.getValue(FACING);
        var root=state.is(SHELL.get())?pos.subtract(CELLS.get(state.getValue(PART)).offset(front)):pos;
        return level.hasChunkAt(root) && level.getBlockEntity(root) instanceof RocketCore core && !core.isRemoved()
                && core.lander && core.facing()==front?core:null;
    }

    static final class Shell extends Block {
        Shell() {
            super(Properties.of().strength(4f,8f).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.BLOCK)
                    .isSuffocating((state,world,pos)->false).isViewBlocking((state,world,pos)->false)
                    .lootFrom(()->Rocket.block(Rocket.LANDER)));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACING,PART); }
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }
        @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
            return CELLS.get(state.getValue(PART)).shape(state.getValue(FACING));
        }
        @Override public ItemStack getCloneItemStack(BlockState state,HitResult target,LevelReader level,BlockPos pos,Player player) {
            return new ItemStack(Rocket.get(Rocket.LANDER));
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                           Player player,InteractionHand hand,BlockHitResult hit) {
            return stack.getItem() instanceof BlockItem?ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                    :ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            return open(level,pos,player);
        }
        @Override public boolean onDestroyedByPlayer(BlockState state,Level level,BlockPos pos,Player player,
                                                      boolean harvest,FluidState fluid) {
            if (player instanceof ServerPlayer p) {
                var core=owner(level,pos,state);
                if (core==null || !mayRemove(player,core) || CommonHooks.fireBlockBreak(level,p.gameMode.getGameModeForPlayer(),
                        p,core.getBlockPos(),core.getBlockState()).isCanceled() || owner(level,pos,state)!=core) return false;
            }
            return super.onDestroyedByPlayer(state,level,pos,player,harvest,fluid);
        }
        @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
            super.onRemove(state,level,pos,next,moving);
            if (level.isClientSide || next.is(this)) return;
            var front=state.getValue(FACING);
            var root=pos.subtract(CELLS.get(state.getValue(PART)).offset(front));
            var base=level.getBlockState(root);
            if (base.is(Rocket.block(Rocket.LANDER)) && base.getValue(FACING)==front) level.removeBlock(root,false);
        }
    }
}
