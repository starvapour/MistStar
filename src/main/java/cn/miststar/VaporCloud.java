package cn.miststar;

import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class VaporCloud extends Block implements EntityBlock {
    static final BooleanProperty BOTTOM=BooleanProperty.create("bottom");
    static final int INTERVAL=12;
    static final int FLAGS=UPDATE_CLIENTS;
    private static final VoxelShape EXPOSED=Shapes.box(0,1d/9,0,1,1,1);
    final String material;
    final int color,celsius;
    private final Supplier<? extends Fluid> source;
    private final boolean hot;

    VaporCloud(String material) {
        this(material,()->MaterialPhases.vapor(material),MaterialPhases.color(material),
                MaterialPhases.celsius(material,true),MaterialPhases.light(material,true));
    }

    VaporCloud(String material,Supplier<? extends Fluid> source,int color,int celsius,int light) {
        super(Properties.of().noCollission().noOcclusion().dynamicShape().lightLevel(s->light).replaceable().noLootTable().pushReaction(PushReaction.DESTROY));
        this.material=material;
        this.source=source;
        this.color=color;
        this.celsius=celsius;
        this.hot=ThermalContact.damage(celsius,true)>0;
        var state=defaultBlockState().setValue(BOTTOM,true);
        for (var side:Direction.Plane.HORIZONTAL) state=state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side),false);
        registerDefaultState(state);
    }

    Fluid fluid() { return source.get(); }

    static VaporCloud[] all() {
        return Stream.concat(MaterialPhases.MATERIALS.stream().map(MaterialPhases::cloud),
                ReactorGases.ALL.stream().map(ReactorGases.Gas::cloud)).toArray(VaporCloud[]::new);
    }

    // 气团和对应气体共用注册名，收放时再核对原生流体身份
    static VaporCloud forFluid(Fluid fluid) {
        fluid=ReactorGases.canonical(fluid);
        if (!(fluid instanceof MaterialVapor)) return null;
        var block=BuiltInRegistries.BLOCK.get(BuiltInRegistries.FLUID.getKey(fluid));
        return block instanceof VaporCloud cloud && cloud.fluid()==fluid?cloud:null;
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(BOTTOM);
        for (var side:Direction.Plane.HORIZONTAL) builder.add(PipeBlock.PROPERTY_BY_DIRECTION.get(side));
    }

    @Override protected boolean skipRendering(BlockState state,BlockState other,Direction side) {
        return other.is(this);
    }

    // 坐标仍由方块持有，客户端和空罐射线共享同一段上升的起始刻
    static final class Flight extends BlockEntity {
        static Consumer<Flight> clientView;
        private long start=-1;

        Flight(BlockPos pos,BlockState state) { super(Miststar.VAPOR_LIFT.get(),pos,state); }

        @Override public void setLevel(Level level) {
            super.setLevel(level);
            if (start<0 && (level.isOutsideBuildHeight(worldPosition.above()) || open(level,worldPosition.above())))
                start=level.getGameTime();
            if (level.isClientSide && clientView!=null) clientView.accept(this);
        }

        float lift(float partial) {
            if (start<0) return 0;
            var above=worldPosition.above();
            if (!level.isOutsideBuildHeight(above) && !open(level,above)) return 0;
            return net.minecraft.util.Mth.clamp((level.getGameTime()-start+partial)/INTERVAL,0,1);
        }

        void reset(boolean clear) {
            long next=clear?level.getGameTime():-1;
            if (clear==(start>=0)) return;
            start=next;
            if (clear && !level.isClientSide) level.scheduleTick(worldPosition,getBlockState().getBlock(),INTERVAL);
            setChanged();
            if (!level.isClientSide) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),UPDATE_CLIENTS);
        }

        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.saveAdditional(tag,registries);
            tag.putLong("LiftStart",start);
        }

        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.loadAdditional(tag,registries);
            start=tag.getLong("LiftStart");
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new Flight(pos,state); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
        if (!hot || level.isClientSide || type!=Miststar.VAPOR_LIFT.get()) return null;
        return (world,pos,block,be)->{
            // 仍在原格的身体交给 entityInside，补算已经上浮到上一格的部分
            if (!(be instanceof Flight flight) || flight.start<0) return;
            float h=lift(world,pos,0);
            if (h<=0) return;
            double x=pos.getX(),y=pos.getY()+1,z=pos.getZ();
            var edge=new net.minecraft.world.phys.AABB(x,y,z,x+1,y+h,z+1);
            for (var target:world.getEntities((Entity)null,edge))
                ThermalContact.apply(target,celsius,true);
        };
    }

    static float lift(Level level,BlockPos pos,float partial) {
        return level.getBlockEntity(pos) instanceof Flight flight?flight.lift(partial):0;
    }

    // 射线经过上方空格时也检查下方正在移入的气体，命中坐标指回唯一的储存格
    static BlockHitResult clip(Level level,Player player,Vec3 eye,Vec3 end) {
        var ray=new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,player);
        return BlockGetter.traverseBlocks(eye,end,ray,(context,pos)->{
            var state=level.getBlockState(pos);
            var solid=context.getBlockShape(state,level,pos);
            var hit=level.clipWithInteractionOverride(eye,end,pos,solid,state);
            if (state.isAir() && level.getBlockState(pos.below()).getBlock() instanceof VaporCloud) {
                var below=pos.below();
                if (lift(level,below,0)>0)
                    hit=context.getBlockShape(level.getBlockState(below),level,below).clip(eye,end,below);
            }
            var fluid=context.getFluidShape(state.getFluidState(),level,pos).clip(eye,end,pos);
            return fluid!=null && (hit==null || eye.distanceToSqr(fluid.getLocation())<eye.distanceToSqr(hit.getLocation()))?fluid:hit;
        },context->{
            var d=eye.subtract(end);
            return BlockHitResult.miss(end,Direction.getNearest(d.x,d.y,d.z),BlockPos.containing(end));
        });
    }

    @Override protected void entityInside(BlockState state,Level level,BlockPos pos,Entity entity) {
        if (hot && entity.getBoundingBox().maxY>pos.getY()+lift(level,pos,0)+(state.getValue(BOTTOM)?1d/9:0))
            ThermalContact.apply(entity,celsius,true);
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        if (context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext entity
                && entity.getEntity() instanceof Player player && player.isHolding(PhaseTankItem::isGasTank))
            return (state.getValue(BOTTOM)?EXPOSED:Shapes.block()).move(0,level instanceof Level w?lift(w,pos,0):0,0);
        return Shapes.empty();
    }

    static boolean loaded(Level level,BlockPos pos) {
        return level instanceof ServerLevel server ? server.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null
                :level.hasChunkAt(pos);
    }

    static boolean open(Level level,BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos) || !loaded(level,pos)) return false;
        var state=level.getBlockState(pos);
        return state.isAir() && state.getFluidState().isEmpty();
    }

    // 同种气体合成一片，仅在两列的下缘错开时补齐露出的窄边
    BlockState connected(LevelAccessor world,BlockPos pos) {
        boolean bottom=!world.getBlockState(pos.below()).is(this);
        var state=defaultBlockState().setValue(BOTTOM,bottom);
        if (bottom) return state;
        for (var side:Direction.Plane.HORIZONTAL) {
            var neighbor=pos.relative(side);
            if (!world.hasChunkAt(neighbor)) continue;
            var other=world.getBlockState(neighbor);
            if (other.is(this) && other.getValue(BOTTOM)) state=state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side),true);
        }
        return state;
    }

    // 碰到顶板的气体不轮询，只有上格腾空才继续上升
    @Override protected BlockState updateShape(BlockState state,Direction side,BlockState other,
                                                LevelAccessor world,BlockPos pos,BlockPos neighbor) {
        if (side==Direction.UP) {
            if (world.getBlockEntity(pos) instanceof Flight flight) flight.reset(other.isAir());
            return state;
        }
        if (side==Direction.DOWN) return connected(world,pos);
        return state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side),
                !state.getValue(BOTTOM) && other.is(this) && other.getValue(BOTTOM));
    }

    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
        if (level.isClientSide || old.is(this)) return;
        var joined=connected(level,pos);
        if (state!=joined) level.setBlock(pos,joined,FLAGS);
        level.scheduleTick(pos,this,INTERVAL);
    }

    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        if (!loaded(level,pos) || level.getBlockState(pos)!=state) return;
        var top=pos.above();
        if (level.getBlockEntity(pos) instanceof Flight flight) {
            long left=flight.start+INTERVAL-level.getGameTime();
            if (flight.start>=0 && left>0) {
                level.scheduleTick(pos,this,(int)left);
                return;
            }
        }
        if (level.isOutsideBuildHeight(top)) {
            level.setBlock(pos,Blocks.AIR.defaultBlockState(),FLAGS);
            return;
        }
        if (!open(level,top)) return;
        // 先撤原格再移入正上方，不挤占相邻的气体、液体或建筑
        if (!level.setBlock(pos,Blocks.AIR.defaultBlockState(),FLAGS)) return;
        if (!open(level,top) || !level.setBlock(top,defaultBlockState(),FLAGS)) {
            if (open(level,pos)) level.setBlock(pos,connected(level,pos),FLAGS);
        }
    }
}
