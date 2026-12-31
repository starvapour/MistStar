package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Conduits {
    static final Direction[] SIDES=Direction.values();
    static final BooleanProperty[] LINKS={BlockStateProperties.DOWN,BlockStateProperties.UP,
            BlockStateProperties.NORTH,BlockStateProperties.SOUTH,BlockStateProperties.WEST,BlockStateProperties.EAST};
    static final BooleanProperty OPAQUE=BooleanProperty.create("opaque");
    private static final BlockItemStateProperties COVER=BlockItemStateProperties.EMPTY.with(OPAQUE,true);
    private static final VoxelShape[] SHAPES=shapes();
    private static final AtomicReferenceArray<VoxelShape> FITTED=new AtomicReferenceArray<>(1<<12);
    private static final VoxelShape[] STOPS={
            Block.box(5,2,5,11,4,11),Block.box(5,12,5,11,14,11),
            Block.box(5,5,2,11,11,4),Block.box(5,5,12,11,11,14),
            Block.box(2,5,5,4,11,11),Block.box(12,5,5,14,11,11)};
    static final boolean MEK=ModList.get().isLoaded("mekanism");
    enum Kind {
        ITEM, LIQUID, GAS, ENERGY, COMPUTE, BUNDLE;

        boolean signal() { return this==ENERGY || this==COMPUTE; }
        boolean cargo() { return this==ITEM || this==LIQUID || this==GAS; }
        Component label() { return Component.translatable("conduit.miststar.lane."+name().toLowerCase(Locale.ROOT)); }

        int maximumRate() { return this==ITEM?64:16_000_000; }
        int rate(int tier) { return MachineTuning.rate(this,tier); }

        Component reading(int rate) {
            return Component.translatable("conduit.miststar."+switch (this) {
                case ITEM -> rate==1?"single":"cargo";
                case ENERGY -> "power";
                case COMPUTE -> "compute";
                default -> "fluid";
            },rate);
        }

        int lastStep(int tier) {
            int step=0;
            while (step<4 && (rate(tier)>>step)>1) step++;
            return step;
        }
    }

    private static final List<DeferredHolder<Block,Pipe>> BLOCKS=new ArrayList<>();
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ConduitEntity>> TYPE=Miststar.ANCHORS.register("conduit",()->
            BlockEntityType.Builder.of(ConduitEntity::new,BLOCKS.stream().map(DeferredHolder::get)
                    .filter(Pipe::operational).toArray(Block[]::new)).build(null));

    static List<String> ids() {
        var result=new ArrayList<String>();
        for (Kind kind:Kind.values()) for (int i=0;i<=6;i++)
            result.add((i==6?"ice":MachineGuide.TIERS.get(i))+"_"+kind.name().toLowerCase(Locale.ROOT)+"_pipe");
        return List.copyOf(result);
    }

    static Pipe pipe(Kind kind,int tier) { return BLOCKS.get(7*kind.ordinal()+tier).get(); }

    static int toolTier(BlockState state) {
        return state.getBlock() instanceof Pipe pipe?(pipe.tier==6?2:pipe.tier):-1;
    }

    static boolean opaque(ItemStack stack) {
        var state=stack.get(DataComponents.BLOCK_STATE);
        return state!=null && Boolean.TRUE.equals(state.get(OPAQUE));
    }

    // 只带走管壁选择。六向连接在新位置重新计算，透明管仍可与新管叠放
    private static ItemStack shell(BlockState state) {
        var stack=new ItemStack(state.getBlock());
        if (state.getValue(OPAQUE)) stack.set(DataComponents.BLOCK_STATE,COVER);
        return stack;
    }

    static ItemStack pack(BlockState state,BlockEntity entity) {
        if (toolTier(state)<0) return ItemStack.EMPTY;
        var pipe=(Pipe)state.getBlock();
        if (!pipe.operational()) return shell(state);
        if (!(entity instanceof ConduitEntity e) || e.getBlockState()!=state || e.isRemoved() || e.getLevel()==null)
            return ItemStack.EMPTY;
        var stack=shell(state);
        e.recover(stack);
        return stack;
    }

    static boolean upgrade(ItemStack source,ItemStack result,HolderLookup.Provider lookup) {
        if (!(Block.byItem(source.getItem()) instanceof Pipe old) || !(Block.byItem(result.getItem()) instanceof Pipe next)
                || old.kind==Kind.BUNDLE || next.kind!=old.kind || next.tier!=old.tier+1 || next.tier>=6 || result.getCount()!=1) return false;
        var data=source.get(DataComponents.BLOCK_ENTITY_DATA);
        if (data!=null && (!old.operational() || !ConduitEntity.upgrade(old,data,result,lookup))) return false;
        if (opaque(source)) result.set(DataComponents.BLOCK_STATE,COVER);
        return true;
    }

    static void register(IEventBus bus) {
        int index=0;
        for (String id:ids()) {
            int tier=index%7;
            var kind=Kind.values()[index++/7];
            var block=Miststar.BLOCKS.register(id,()->kind==Kind.BUNDLE || kind.rate(tier)>0?new Line(kind,tier)
                    :kind.signal()?new DecorativeWire(kind,tier):new Pipe(kind,tier));
            BLOCKS.add(block);
            Wildlife.item(id,()->new BlockItem(block.get(),new Item.Properties()) {
                @Override public boolean canFitInsideContainerItems(ItemStack stack) {
                    return !ConduitEntity.carrying(stack) && super.canFitInsideContainerItems(stack);
                }

                @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
                    super.appendHoverText(stack,context,lines,flag);
                    var pipe=block.get();
                    if (kind==Kind.BUNDLE) {
                        int mask=BundleParts.mask(stack);
                        if (mask==0) lines.add(pipe.hint());
                        for (var lane:BundleParts.KINDS) if ((mask&(1<<lane.ordinal()))!=0) {
                            int rate=lane.rate(tier);
                            var capacity=rate==0?Component.translatable("conduit.miststar.dormant"):lane.reading(rate);
                            lines.add(Component.empty().append(lane.label()).append(" · ").append(capacity));
                        }
                    } else lines.add(pipe.hint());
                    if (opaque(stack)) lines.add(Component.translatable("wrench.miststar.covered"));
                    if (tier==0 && (BundleParts.mask(stack)&6)!=0)
                        lines.add(Component.translatable("conduit.miststar.cold"));
                    if (ConduitEntity.carrying(stack)) lines.add(Component.translatable("conduit.miststar.pending"));
                    if ((tier==4 || tier==5) && (BundleParts.mask(stack)&(1<<Kind.LIQUID.ordinal()))!=0) {
                        var data=stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA,CustomData.EMPTY).getUnsafe();
                        if (kind==Kind.BUNDLE) data=data.getCompound("Lane"+Kind.LIQUID.ordinal());
                        lines.add(ProcessFluids.insulation(tier,data.getBoolean("VacuumJacket")));
                    }
                }
            });
        }
        bus.addListener(ConduitPorts::register);
        if (MEK) bus.addListener(ConduitGas::register);
        bus.addListener(ConduitTrace::register);
        ConduitMenu.register(bus);
    }

    private static VoxelShape[] shapes() {
        var shapes=new VoxelShape[64];
        shapes[0]=Block.box(4,4,4,12,12,12);
        for (int n=1;n<64;n++) {
            var side=SIDES[Integer.numberOfTrailingZeros(n)];
            var branch=shapes[0].move(side.getStepX()*.25,side.getStepY()*.25,side.getStepZ()*.25);
            shapes[n]=Shapes.or(shapes[n&(n-1)],branch);
        }
        return shapes;
    }

    // 六向接臂保存在方块状态里。可输送的管线与需要保存通道组合的管壳才配方块实体。
    static class Pipe extends Block {
        final Kind kind;
        final int tier;
        Pipe(Kind kind,int tier) {
            super(Properties.of().strength(tier==6?.6f:1.5f).noOcclusion().noLootTable().dynamicShape()
                    .lightLevel(state->MachineLight.idle(tier))
                    .sound(tier==6?SoundType.GLASS:tier==0?SoundType.WOOD:tier==1?SoundType.STONE:SoundType.METAL));
            this.kind=kind;
            this.tier=tier;
            var state=defaultBlockState().setValue(OPAQUE,false);
            for (var link:LINKS) state=state.setValue(link,false);
            registerDefaultState(state);
        }

        int rate() { return kind.rate(tier); }
        boolean operational() { return kind==Kind.BUNDLE || rate()>0; }

        Component hint() {
            if (kind==Kind.BUNDLE) return Component.translatable("conduit.miststar.bundle");
            if (kind==Kind.COMPUTE && tier!=6) return operational()
                    ?Component.translatable("conduit.miststar.network",kind.reading(rate()))
                    :Component.translatable("conduit.miststar.dormant");
            if (!operational()) return Component.translatable(tier==6?"machine.miststar.ice_joke":"conduit.miststar.insulated");
            if (kind==Kind.ENERGY) return Component.translatable("conduit.miststar.wire",kind.reading(rate()));
            return Component.translatable("conduit.miststar."+(tier<2?"passive":tier==2?"iron":"active"),kind.reading(rate()));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            builder.add(LINKS).add(OPAQUE);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            var state=defaultBlockState().setValue(OPAQUE,opaque(context.getItemInHand()));
            if (operational() || kind.signal()) return state;
            Direction axis=context.getHorizontalDirection();
            return state.setValue(LINKS[axis.ordinal()],true).setValue(LINKS[axis.getOpposite().ordinal()],true);
        }

        // 管心、六向接臂、封口和驱动夹爪都不占方块的八个角
        @Override protected boolean isCollisionShapeFullBlock(BlockState state,BlockGetter level,BlockPos pos) {
            return false;
        }

        @Override protected boolean propagatesSkylightDown(BlockState state,BlockGetter level,BlockPos pos) {
            return state.getFluidState().isEmpty();
        }

        @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
            int mask=0;
            for (int i=0;i<6;i++) if (state.getValue(LINKS[i])) mask|=1<<i;
            if (!state.hasBlockEntity() || !(level.getBlockEntity(pos) instanceof ConduitEntity pipe)) return SHAPES[mask];
            int drivers=pipe.mounts==0?0:DriverGrip.drivers(pipe,mask);
            int sealed=pipe.disconnectedMask()&~mask;
            if ((drivers|sealed)==0) return SHAPES[mask];
            // 每面四种状态。接臂上的附加位表示夹爪，空面上的附加位表示封口
            int key=mask|((drivers|sealed)<<6);
            var shape=FITTED.get(key);
            if (shape!=null) return shape;
            shape=DriverGrip.shape(SHAPES[mask],mask,drivers,mask|sealed);
            for (int bits=sealed;bits!=0;bits&=bits-1) shape=Shapes.or(shape,STOPS[Integer.numberOfTrailingZeros(bits)]);
            return FITTED.compareAndSet(key,null,shape)?shape:FITTED.get(key);
        }

        @Override public ItemStack getCloneItemStack(LevelReader level,BlockPos pos,BlockState state) {
            var stack=shell(state);
            if (kind==Kind.BUNDLE && level.getBlockEntity(pos) instanceof ConduitEntity e)
                BundleParts.appearance(stack,e.mask());
            return stack;
        }

        @Override public ItemStack getCloneItemStack(BlockState state,HitResult hit,LevelReader level,BlockPos pos,Player player) {
            return getCloneItemStack(level,pos,state);
        }

        @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params) {
            var stack=shell(state);
            if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof ConduitEntity e) e.pack(stack);
            return List.of(stack);
        }

        @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player) {
            if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof ConduitEntity e && e.carrying()) {
                var stack=shell(state);
                e.pack(stack);
                popResource(level,pos,stack);
            }
            return super.playerWillDestroy(level,pos,state,player);
        }

        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
            if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
            if (!level.isClientSide) {
                if (tier>=2 && tier<6 && level.getBlockEntity(pos) instanceof ConduitEntity e && e.usableMask()!=0)
                    ConduitMenu.open(player,e);
                else if (tier==6) player.displayClientMessage(Component.translatable("machine.miststar.ice_joke"),true);
                else if (kind==Kind.BUNDLE && level.getBlockEntity(pos) instanceof ConduitEntity bundle && bundle.mask()!=0) {
                    var text=Component.empty();
                    boolean first=true;
                    for (var channel:BundleParts.KINDS) if (bundle.has(channel)) {
                        if (!first) text.append(" · ");
                        text.append(channel.label().copy().withColor(channel.rate(tier)>0?0xbbefff:0x808080));
                        first=false;
                    }
                    player.displayClientMessage(text,true);
                } else player.displayClientMessage(hint(),true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    static final class DecorativeWire extends Pipe {
        DecorativeWire(Kind kind,int tier) { super(kind,tier); }

        @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
            super.onPlace(state,level,pos,old,moving);
            if (!level.isClientSide && !old.is(this)) level.scheduleTick(pos,this,1);
        }

        @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moving) {
            if (!level.isClientSide) changed(level,pos);
        }

        void changed(Level level,BlockPos pos) {
            // 等相邻机身放置完毕并恢复物品上的端口。已排入外设轮询时，立即响应本地操作。
            if (level.getBlockTicks().hasScheduledTick(pos,this)) refresh(level,pos);
            else level.scheduleTick(pos,this,1);
        }

        @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
            refresh(level,pos);
        }

        private void refresh(Level level,BlockPos pos) {
            var before=level.getBlockState(pos);
            if (!before.is(this)) return;
            var state=before;
            boolean poll=false;
            for (var side:SIDES) {
                var next=pos.relative(side);
                if (!level.hasChunkAt(next)) {
                    poll=true;
                    continue;
                }
                var adjacent=level.getBlockState(next);
                boolean connected=false;
                if (adjacent.getBlock() instanceof Pipe pipe) {
                    connected=pipe instanceof DecorativeWire?pipe.kind==kind:
                            level.getBlockEntity(next) instanceof ConduitEntity line && line.visible(kind,side.getOpposite());
                } else if (!adjacent.isAir()) {
                    connected=kind==Kind.COMPUTE?ComputeNetwork.connects(level,next,side.getOpposite())
                            :ConduitPorts.energyFace(level,next,adjacent,side.getOpposite());
                    // 其他模组可能独立开关电口，不产生方块更新。纯装饰线和岚星机器靠本地事件刷新。
                    if (!(adjacent.getBlock() instanceof Machines.Housing) && (connected || adjacent.hasBlockEntity())) poll=true;
                }
                state=state.setValue(LINKS[side.ordinal()],connected);
            }
            if (state!=before && level.getBlockState(pos)==before) level.setBlock(pos,state,Block.UPDATE_CLIENTS);
            if (poll) level.scheduleTick(pos,this,20+Math.floorMod(pos.hashCode(),20));
        }
    }

    private static ConduitEntity liquidLane(Level level,BlockPos pos) {
        if (!VaporCloud.loaded(level,pos) || !(level.getBlockEntity(pos) instanceof ConduitEntity shell)
                || shell.pipe().tier!=4 || shell.isRemoved()) return null;
        return shell.lane(Kind.LIQUID);
    }

    // 只沿所点液路的直线段加装，转角和分支留给玩家单独处理
    static InteractionResult insulateRun(UseOnContext context) {
        var player=context.getPlayer();
        var stack=context.getItemInHand();
        var level=context.getLevel();
        var pos=context.getClickedPos();
        var first=liquidLane(level,pos);
        if (first==null || player==null) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        var face=context.getClickedFace();
        if (stack.isEmpty() || !player.mayBuild() || player.isSpectator() || !level.mayInteract(player,pos)
                || !player.mayUseItemAt(pos,face,stack)) return InteractionResult.FAIL;
        int limit=player.hasInfiniteMaterials()?16:Math.min(16,stack.getCount());
        if (first.needsRefresh()) first.refresh();
        int paths=first.links&~first.ends;
        int used=first.insulate()?1:0,visited=1;
        for (var side:SIDES) {
            int ahead=1<<side.ordinal(),back=1<<side.getOpposite().ordinal();
            if ((paths&ahead)==0 || (paths&~(ahead|back))!=0) continue;
            var at=pos;
            while (used<limit && visited<16) {
                at=at.relative(side);
                var next=liquidLane(level,at);
                if (next==null || !level.mayInteract(player,at) || !player.mayUseItemAt(at,face,stack)) break;
                if (next.needsRefresh()) next.refresh();
                int connected=next.links&~next.ends;
                if ((connected&back)==0 || (connected&~(ahead|back))!=0) break;
                visited++;
                if (next.insulate()) used++;
                if ((connected&ahead)==0) break;
            }
        }
        if (used>0) stack.consume(used,player);
        player.displayClientMessage(Component.translatable("hint.miststar.jacket_run",used),true);
        return InteractionResult.CONSUME;
    }

    private static final class Line extends Pipe implements EntityBlock {
        Line(Kind kind,int tier) { super(kind,tier); }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                            Player player,InteractionHand hand,BlockHitResult hit) {
            if (tier!=4 || !stack.is(Machines.item("vacuum_jacket")) || player.isSecondaryUseActive()
                    || !(level.getBlockEntity(pos) instanceof ConduitEntity e))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            var liquid=e.lane(Kind.LIQUID);
            if (liquid==null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (player.mayBuild() && !player.isSpectator() && level.mayInteract(player,pos)
                    && player.mayUseItemAt(pos,hit.getDirection(),stack) && liquid.insulate()) {
                stack.consume(1,player);
                player.displayClientMessage(ProcessFluids.insulation(tier,true),true);
            }
            return ItemInteractionResult.CONSUME;
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new ConduitEntity(pos,state); }

        @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moving) {
            if (level.isClientSide || !(level.getBlockEntity(pos) instanceof ConduitEntity e)) return;
            e.dirty=true;
            var side=Direction.fromDelta(from.getX()-pos.getX(),from.getY()-pos.getY(),from.getZ()-pos.getZ());
            if (block instanceof Pipe || side!=null && !state.getValue(LINKS[side.ordinal()])) e.invalidateRoutes();
        }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
            if (level.isClientSide || type!=TYPE.get()) return null;
            return (w,p,s,entity)->((ConduitEntity)entity).tick();
        }
    }
}
