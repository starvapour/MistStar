package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.registries.DeferredHolder;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;

final class LifeEmbryo extends Block implements EntityBlock, SimpleWaterloggedBlock {
    static final String ID="life_embryo";
    static final int DURATION=200;
    private static final String FIRST="miststar:first_generation";
    private static final VoxelShape SHAPE=box(2,0,2,14,13,14);
    static final DeferredHolder<Block,LifeEmbryo> BLOCK=Miststar.BLOCKS.register(ID,LifeEmbryo::new);
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Hatch>> TYPE=Miststar.ANCHORS.register(ID,()->
            BlockEntityType.Builder.of(Hatch::new,BLOCK.get()).build(null));

    static void register() {
        Wildlife.item(ID,()->new BlockItem(BLOCK.get(),new Item.Properties()));
    }

    private LifeEmbryo() {
        super(Properties.of().strength(.35f).sound(SoundType.AMETHYST).lightLevel(s->8)
                .noCollission().noOcclusion().pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED,false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        b.add(WATERLOGGED);
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter w,BlockPos p,CollisionContext context) {
        return SHAPE;
    }
    @Override protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED)?Fluids.WATER.getSource(false):super.getFluidState(state);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var fluid=context.getLevel().getFluidState(context.getClickedPos());
        if (!fluid.isEmpty() && !fluid.is(FluidTags.WATER)) return null;
        return defaultBlockState().setValue(WATERLOGGED,fluid.is(FluidTags.WATER));
    }
    @Override protected boolean canSurvive(BlockState state,LevelReader w,BlockPos p) {
        return w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState state,Direction face,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        if (state.getValue(WATERLOGGED)) w.scheduleTick(p,Fluids.WATER,Fluids.WATER.getTickDelay(w));
        if (face==Direction.DOWN && !state.canSurvive(w,p)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state,face,other,w,p,q);
    }
    @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.miststar.life_embryo").withStyle(ChatFormatting.AQUA));
    }
    @Override public void setPlacedBy(Level w,BlockPos p,BlockState state,LivingEntity placer,ItemStack stack) {
        if (!w.isClientSide && placer instanceof Player player && w.getBlockEntity(p) instanceof Hatch hatch) {
            hatch.owner=player.getUUID();
            hatch.paid=!player.hasInfiniteMaterials();
            hatch.setChanged();
        }
    }
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState state) { return new Hatch(p,state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level w,BlockState state,BlockEntityType<T> type) {
        return type==TYPE.get()?(level,pos,s,be)->((Hatch)be).tick(level,pos):null;
    }

    static final class Hatch extends BlockEntity {
        private UUID owner;
        private boolean paid=true;
        private int elapsed;

        Hatch(BlockPos p,BlockState state) { super(TYPE.get(),p,state); }
        int elapsedTicks() { return elapsed; }

        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.saveAdditional(tag,lookup);
            tag.putInt("Elapsed",elapsed);
            if (owner!=null) tag.putUUID("Planter",owner);
            if (!paid) tag.putBoolean("Creative",true);
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
            super.loadAdditional(tag,lookup);
            elapsed=tag.getInt("Elapsed");
            owner=tag.hasUUID("Planter")?tag.getUUID("Planter"):null;
            paid=!tag.getBoolean("Creative");
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
            var tag=new CompoundTag();
            tag.putInt("Elapsed",elapsed);
            return tag;
        }
        private void tick(Level level,BlockPos pos) {
            if (elapsed>=DURATION) return;
            elapsed++;
            if (!(level instanceof ServerLevel w)) return;
            w.blockEntityChanged(pos);
            if (elapsed==1 || elapsed==60 || elapsed==160)
                w.playSound(null,pos,SoundEvents.AMETHYST_BLOCK_RESONATE,SoundSource.BLOCKS,.65f,.6f+.004f*elapsed);
            if (elapsed<DURATION) return;
            // 先收掉方块再检查落点，避免方块本身遮挡或与玩家挖掘重复结算
            if (w.getBlockEntity(pos)!=this || !w.removeBlock(pos,false)) return;
            Player player=owner==null?null:w.getPlayerByUUID(owner);
            if (owner!=null && player==null) player=w.getServer().getPlayerList().getPlayer(owner);
            if (!hatch(w,pos)) {
                if (paid) popResource(w,pos,new ItemStack(BLOCK.get()));
                if (player!=null) player.displayClientMessage(Component.translatable("message.miststar.life_embryo_space"),true);
                return;
            }
            w.playSound(null,pos,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,1f,1.35f);
            w.sendParticles(ParticleTypes.END_ROD,pos.getX()+.5,pos.getY()+.45,pos.getZ()+.5,42,.32,.32,.32,.075);
            if (player!=null) Wildlife.award(player,"first_generation");
        }
    }

    static boolean firstGeneration(LivingEntity mob) { return mob.getPersistentData().getBoolean(FIRST); }

    static void mark(Mob mob) {
        mob.getPersistentData().putBoolean(FIRST,true);
        mob.setCustomName(Component.translatable("entity.miststar.first_generation",mob.getName()));
        mob.setPersistenceRequired();
    }

    static List<String> candidates() {
        var ids=new ArrayList<>(CreativeCatalog.eggIds());
        ids.removeIf(Figurines.CHARACTERS::contains);
        return ids;
    }

    private static boolean hatch(ServerLevel w,BlockPos pos) {
        var ids=candidates();
        // 先等概率打乱物种再找落点，避免可选落点较多的物种获得额外权重
        Util.shuffle(ids,w.random);
        var sites=new Sites(w,pos);
        if (sites.ground.isEmpty() && sites.water.isEmpty() && sites.air.isEmpty()) return false;
        for (var id:ids) {
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(Cocoon.id(id)).orElse(null);
            if (type==null || !(type.create(w) instanceof Mob mob)) continue;
            if (!sites.place(mob)) continue;
            EventHooks.finalizeMobSpawn(mob,w,w.getCurrentDifficultyAt(mob.blockPosition()),MobSpawnType.SPAWN_EGG,null);
            if (mob.isSpawnCancelled() || !sites.fits(mob)) continue;
            mark(mob);
            if (w.addFreshEntity(mob) && mob.isAddedToLevel()) return true;
        }
        return false;
    }

    static final class Sites {
        private final ServerLevel level;
        private final List<BlockPos> ground=new ArrayList<>(), water=new ArrayList<>(), air=new ArrayList<>();

        Sites(ServerLevel w,BlockPos origin) {
            level=w;
            for (var q:BlockPos.withinManhattan(origin,2,1,2)) {
                if (q.distManhattan(origin)>2 || !w.isInWorldBounds(q)
                        || !w.hasChunksAt(BlockPos.min(origin,q),BlockPos.max(origin,q))) continue;
                var p=q.immutable();
                var state=w.getBlockState(p);
                if (!state.getCollisionShape(w,p).isEmpty()) continue;
                if (!p.equals(origin) && w.clip(new ClipContext(origin.getCenter(),p.getCenter(),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,CollisionContext.empty())).getType()!=HitResult.Type.MISS)
                    continue;
                var center=p.getBottomCenter();
                if (!w.getEntitiesOfClass(LivingEntity.class,AABB.ofSize(center.add(0,.01,0),.01,.01,.01),
                        e->e.isAlive() && !e.isSpectator()).isEmpty()) continue;
                if (state.getFluidState().is(FluidTags.WATER)) water.add(p);
                else if (state.getFluidState().isEmpty() && !(state.getBlock() instanceof BaseFireBlock)) {
                    if (w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) ground.add(p);
                    if (p.getY()>origin.getY()) air.add(p);
                }
            }
        }

        private static boolean aquatic(Mob mob) {
            return mob instanceof LanxingNpc npc ? npc.aquatic() : mob instanceof WaterAnimal
                    || SpawnPlacements.getPlacementType(mob.getType())==SpawnPlacementTypes.IN_WATER
                    || Wildlife.aquatic(EntityType.getKey(mob.getType()).getPath());
        }

        boolean place(Mob mob) {
            var sites=aquatic(mob)?water:mob instanceof FlyingMob?air:ground;
            float yaw=level.random.nextFloat()*360;
            for (var p:sites) {
                var feet=Vec3.atBottomCenterOf(p);
                if (mob instanceof NightmareDrake) feet=feet.add(0,NightmareDrake.BASE,0);
                if (mob instanceof MillenniumBi) feet=feet.add(0,MillenniumBi.BASE,0);
                mob.moveTo(feet,yaw,0);
                if (!fits(mob)) continue;
                mob.yBodyRot=yaw;
                mob.yHeadRot=yaw;
                return true;
            }
            return false;
        }

        boolean fits(Mob mob) {
            AABB box=mob.getBoundingBox().deflate(.001);
            var min=BlockPos.containing(box.minX,box.minY,box.minZ);
            var max=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
            if (!level.isInWorldBounds(min) || !level.isInWorldBounds(max)
                    || !level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(max)
                    || !level.hasChunksAt(min,max) || !level.noCollision(mob)
                    || !level.getEntitiesOfClass(LivingEntity.class,box,e->e.isAlive() && !e.isSpectator()).isEmpty()) return false;
            if (mob instanceof LanxingNpc npc) return CityResidents.suitable(level,npc);
            if (aquatic(mob)) {
                for (var q:BlockPos.betweenClosed(min,max)) if (!level.isWaterAt(q)) return false;
                return !(mob instanceof WaterAnimal) || mob.checkSpawnObstruction(level);
            }
            return !level.containsAnyLiquid(box) && mob.checkSpawnObstruction(level);
        }
    }
}
