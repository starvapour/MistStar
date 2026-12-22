package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
final class IcebergTurtle extends WaterAnimal {
    static final String ID="iceberg_turtle",DROP=ID+"_shell_sample";
    static final DeferredHolder<EntityType<?>, EntityType<IcebergTurtle>> TYPE=Wildlife.animal(ID,IcebergTurtle::new,2.1f,1.08f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,32).add(Attributes.ARMOR,12));
    private Vec3 shelter,course=Vec3.ZERO;
    private int flee,turn;

    private IcebergTurtle(EntityType<? extends IcebergTurtle> type,Level level) { super(type,level); }

    static void register() { Wildlife.item(DROP,()->new Item(new Item.Properties())); }

    @SubscribeEvent public static void placements(RegisterSpawnPlacementsEvent event) {
        event.register(TYPE.get(),SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                IcebergTurtle::habitat,RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    static boolean habitat(EntityType<IcebergTurtle> type,ServerLevelAccessor world,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!world.isWaterAt(p) || !world.isWaterAt(p.above()) || !world.isWaterAt(p.below())) return false;
        for (int i=2;i<=10;i++) {
            if (world.getBlockState(p.above(i)).is(BlockTags.ICE))
                return world.getEntitiesOfClass(IcebergTurtle.class,new AABB(p).inflate(18)).isEmpty();
        }
        return false;
    }

    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean canFreeze() { return false; }
    @Override public boolean isPushedByFluid() { return false; }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (source.getEntity()!=null) escape(source.getEntity());
        return true;
    }

    private void escape(Entity threat) {
        course=position().subtract(threat.position()).multiply(1,.35,1).normalize();
        flee=48;
        turn=0;
    }

    @Override public void travel(Vec3 input) {
        if (!isInWater()) {
            super.travel(input);
            return;
        }
        if (!isEffectiveAi()) return;
        if (shelter==null) shelter=position();
        if (flee>0) flee--;
        else if (tickCount%16==0) {
            var player=level().getNearestPlayer(getX(),getY(),getZ(),4,true);
            if (player!=null && hasLineOfSight(player)) escape(player);
        }
        // 在冰下栖点周围缓游，惊逃后折返，受阻时避开冰壁和水面
        if (!level().isWaterAt(blockPosition().above())) {
            course=new Vec3(course.x,-.45,course.z);
            turn=16;
        } else if (horizontalCollision || verticalCollision || !level().isWaterAt(BlockPos.containing(position().add(course).add(0,1,0)))) {
            course=course.reverse().yRot(random.nextFloat()-.5f);
            turn=16;
        } else if (flee==0 && --turn<=0) {
            var home=shelter.subtract(position());
            double angle=random.nextDouble()*Math.PI*2;
            course=home.lengthSqr()>64 ? home.normalize() : new Vec3(Math.cos(angle),random.nextDouble()*.4-.2,Math.sin(angle));
            turn=50+random.nextInt(50);
        }
        var delta=getDeltaMovement().lerp(course.scale(flee>0?.16:.047),.22);
        if (delta.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        yBodyRot=yHeadRot=getYRot();
        setDeltaMovement(delta);
        move(MoverType.SELF,delta);
    }
}
