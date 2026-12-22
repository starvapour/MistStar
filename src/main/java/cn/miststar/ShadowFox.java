package cn.miststar;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
final class ShadowFox extends PathfinderMob {
    static final String ID="shadow_fox",DROP=ID+"_fur";
    static final DeferredHolder<EntityType<?>, EntityType<ShadowFox>> TYPE=Wildlife.animal(ID,ShadowFox::new,.52f,.53f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8).add(Attributes.MOVEMENT_SPEED,.31));
    static final TagKey<Item> FEATHERS=TagKey.create(Registries.ITEM,ResourceLocation.parse("c:feathers"));

    private ShadowFox(EntityType<? extends ShadowFox> type,Level level) { super(type,level); }

    static void register() { Wildlife.item(DROP,()->new Item(new Item.Properties())); }

    @SubscribeEvent public static void placements(RegisterSpawnPlacementsEvent event) {
        event.register(TYPE.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                ShadowFox::habitat,RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    static boolean habitat(EntityType<ShadowFox> type,ServerLevelAccessor world,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return world.getBiome(p).is(SaltFlat.DESERT) && world.canSeeSky(p)
                && (world.getBlockState(p.below()).is(BlockTags.SAND) || SaltFlat.salt(world,p.below()))
                && world.getEntitiesOfClass(ShadowFox.class,new AABB(p).inflate(36),Entity::isAlive).isEmpty();
    }

    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(1.5); }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.65));
        goalSelector.addGoal(2,new GatherFeather());
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.85));
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
    }

    private final class GatherFeather extends Goal {
        private ItemEntity feather;
        private int search,until;

        GatherFeather() { setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK)); }

        private boolean gathering() {
            return getMainHandItem().isEmpty() && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
        }

        private boolean loose(ItemEntity item) {
            return item.isAlive() && item.onGround() && item.getOwner()==null && !item.hasPickUpDelay()
                    && item.getItem().is(FEATHERS) && hasLineOfSight(item);
        }

        @Override public boolean canUse() {
            if (tickCount<search || !gathering()) return false;
            search=tickCount+24;
            feather=level().getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(8,2,8),this::loose)
                    .stream().min(Comparator.comparingDouble(ShadowFox.this::distanceToSqr)).orElse(null);
            return feather!=null;
        }

        @Override public void start() {
            until=tickCount+80;
            getNavigation().moveTo(feather,1.12);
        }

        @Override public boolean canContinueToUse() {
            return tickCount<until && gathering() && loose(feather) && distanceToSqr(feather)<100;
        }

        @Override public void tick() {
            getLookControl().setLookAt(feather);
            if (distanceToSqr(feather)>.85 || !gathering() || !loose(feather)) return;
            // 只叼走一根，沿用装备槽保存物品组件和死亡返还概率
            var stack=feather.getItem().copy();
            setItemSlot(EquipmentSlot.MAINHAND,stack.split(1));
            setDropChance(EquipmentSlot.MAINHAND,2f);
            setPersistenceRequired();
            take(feather,1);
            if (stack.isEmpty()) feather.discard();
            else feather.setItem(stack);
        }

        @Override public void stop() {
            getNavigation().stop();
            feather=null;
        }
    }
}
