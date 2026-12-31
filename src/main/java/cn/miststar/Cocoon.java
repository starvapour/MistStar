package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.registries.*;

public final class Cocoon {
    static final String ID="past_cocoon", LATTICE="space_lattice", ENZYME="space_dissociation_enzyme";
    public static final ResourceKey<Level> KEY=ResourceKey.create(Registries.DIMENSION,id(ID));
    static final ResourceKey<DamageType> DISSOCIATION=ResourceKey.create(Registries.DAMAGE_TYPE,id("space_dissociation"));
    private static DamageSource dissociation(ServerLevel w) {
        return new DamageSource(w.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DISSOCIATION));
    }
    static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath("miststar",name); }
    private static final DeferredRegister<FluidType> TYPES=DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES,"miststar");
    private static final DeferredRegister<Fluid> FLUIDS=DeferredRegister.create(Registries.FLUID,"miststar");
    static final DeferredHolder<FluidType, FluidType> TYPE=TYPES.register(ENZYME,()->new FluidType(FluidType.Properties.create()
            .canSwim(true).canDrown(true).supportsBoating(true).canPushEntity(true).canConvertToSource(true)) {
        // 星海由维度生成器铺设，容器没有可放置的酶液状态
        @Override public FluidState getStateForPlacement(BlockAndTintGetter level,BlockPos pos,FluidStack stack) {
            return Fluids.EMPTY.defaultFluidState();
        }
    });
    static final DeferredHolder<Fluid, BaseFlowingFluid.Source> SOURCE=FLUIDS.register(ENZYME,()->new BaseFlowingFluid.Source(properties()));
    static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOW=FLUIDS.register("flowing_"+ENZYME,()->new BaseFlowingFluid.Flowing(properties()));
    static final DeferredHolder<Block, LiquidBlock> LIQUID=Miststar.BLOCKS.register(ENZYME,()->
            new LiquidBlock(SOURCE.get(),BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).noLootTable()) {
                @Override public ItemStack pickupBlock(Player player,LevelAccessor level,BlockPos pos,BlockState state) {
                    return ItemStack.EMPTY;
                }
            });

    static final DeferredHolder<Block, Block> ROCK=Miststar.BLOCKS.register(LATTICE,()->new TransparentBlock(
            BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).strength(-1,3600000).pushReaction(PushReaction.BLOCK)
                    .noLootTable().sound(SoundType.CALCITE)) {
        @Override protected boolean skipRendering(net.minecraft.world.level.block.state.BlockState state,
                net.minecraft.world.level.block.state.BlockState neighbor,net.minecraft.core.Direction side) {
            return !neighbor.isAir();
        }
    });
    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(TYPE,SOURCE,FLOW).block(LIQUID).explosionResistance(100);
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        FLUIDS.register(bus);
        var generators=DeferredRegister.create(Registries.CHUNK_GENERATOR,"miststar");
        generators.register(ID,()->CocoonGenerator.CODEC);
        generators.register(bus);
        Wildlife.item(LATTICE,()->new BlockItem(ROCK.get(),new Item.Properties()));
        Wildlife.item("starlight_stem",()->new Item(new Item.Properties()));
        Wildlife.item("stellar_migrant_feather",()->new Item(new Item.Properties()));
        CocoonFish.register();
        CocoonTide.register();
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event)->{
            if (event.getLevel() instanceof ServerLevel w && w.dimension()==KEY && !event.loadedFromDisk()
                    && !island(event.getEntity().getBlockX(),event.getEntity().getBlockZ())) arrivals.add(event.getEntity());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event)->arrivals.clear());
        NeoForge.EVENT_BUS.addListener(Cocoon::tick);
    }

    // 只在岸边计算起伏，远海区块直接返回
    static boolean island(int x,int z) {
        if (x< -42 || z< -42 || x>42 || z>42) return false;
        if (x*x+z*z<=900) return true;
        double a=Math.atan2(z,x),r=36+2.1*Math.sin(3*a)+1.52*Math.cos(5*a)+1.29*Math.sin(8*a);
        return x*x+z*z<=r*r;
    }
    static int surface(int x,int z) {
        if (!island(x,z)) return 64;
        if (x*x+z*z<=784) return 67;
        for (int i=1;i<=2;i++)
            if (!island(x+i,z) || !island(x-i,z) || !island(x,z+i) || !island(x,z-i)) return 63+i;
        return 66;
    }

    static boolean sea(Level w,BlockPos p) {
        return w.getFluidState(p).getFluidType()==TYPE.get();
    }

    static Vec3 spawn(ServerLevel level) {
        var p=new BlockPos(0,67,0);
        level.getChunkAt(p);
        // 中心被挖穿时只补一格立足点，优先使用周围的安全位置
        for (var q:BlockPos.spiralAround(p,7,net.minecraft.core.Direction.EAST,net.minecraft.core.Direction.SOUTH))
            if (level.getBlockState(q.below()).isFaceSturdy(level,q.below(),net.minecraft.core.Direction.UP)
                    && level.isEmptyBlock(q) && level.isEmptyBlock(q.above())) return Vec3.atBottomCenterOf(q);
        var top=level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p);
        if (top.getY()<67) {
            level.setBlockAndUpdate(p.below(),ROCK.get().defaultBlockState());
            return Vec3.atBottomCenterOf(p);
        }
        return Vec3.atBottomCenterOf(top);
    }

    // 新实体在区块正式转入可见列表以前也可能已经越过海岸
    private static final java.util.Set<Entity> arrivals=new java.util.HashSet<>();

    // 等成对方块、容器数据及放置事务全部提交，同刻按位置结算一次
    private static final java.util.Map<ServerLevel,java.util.Set<BlockPos>> pending=new java.util.WeakHashMap<>();

    private static boolean foreign(BlockState state) {
        return !state.isAir() && !state.is(ROCK.get()) && !state.is(LIQUID.get());
    }

    public static void unstable(ServerLevel level,BlockPos p,BlockState state) {
        if (foreign(state)) pending.computeIfAbsent(level,k->new java.util.LinkedHashSet<>()).add(p.immutable());
    }

    private static void dissolve(ServerLevel w) {
        var positions=pending.remove(w);
        if (positions==null) return;
        for (var p:positions) {
            if (!w.hasChunkAt(p)) continue;
            var state=w.getBlockState(p);
            if (!foreign(state)) continue;
            if (state.getBlock() instanceof LiquidBlock) {
                w.setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());
                continue;
            }
            var tool=new ItemStack(state.is(BlockTags.MINEABLE_WITH_AXE)?Items.NETHERITE_AXE:
                    state.is(BlockTags.MINEABLE_WITH_SHOVEL)?Items.NETHERITE_SHOVEL:
                    state.is(BlockTags.MINEABLE_WITH_HOE)?Items.NETHERITE_HOE:Items.NETHERITE_PICKAXE);
            var data=w.getBlockEntity(p);
            if (w.destroyBlock(p,false) && (!state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state)))
                Block.dropResources(state,w,p,data,null,tool);
        }
    }

    private static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel w) || w.dimension()!=KEY) return;
        dissolve(w);
        XinglanHome.tick(w);
        // 不遍历海面或加载远处区块，先收集越界者，避免死亡掉落使实体迭代失效
        var victims=new java.util.HashSet<Entity>();
        for (var e:arrivals)
            if (e.isAlive() && e.level()==w && !CocoonFish.protectedFromSea(e)
                    && !island(e.getBlockX(),e.getBlockZ())) victims.add(e);
        arrivals.clear();
        for (var e:w.getAllEntities()) {
            if (!e.isAlive() || CocoonFish.protectedFromSea(e)) continue;
            var p=e.blockPosition();
            if (!island(p.getX(),p.getZ()) || sea(w,p) || (p.getY()<=64 && sea(w,p.atY(63)))) victims.add(e);
        }
        for (var e:victims) if (e.isAlive()) {
            if (e instanceof Xinglan avatar) {
                avatar.rescue(w);
                continue;
            }
            if (!(e instanceof ItemEntity) && !(e instanceof ExperienceOrb)) shatter(w,e);
            if (e instanceof LivingEntity living) living.hurt(dissociation(w),Float.MAX_VALUE);
            else e.kill();
            if (e.isAlive() && !(e instanceof net.minecraft.world.entity.player.Player)) e.discard();
        }
    }

    private static void shatter(ServerLevel w,Entity e) {
        CocoonFracture.shatter(w,e);
    }
}
