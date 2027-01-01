package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;

final class DarkLantern extends PathfinderMob {
    static final String ID="dark_lantern", DROP="dark_lantern_gel";
    // 第883、890章，受力的是有沟壑的胶体，呼吸形成的弥漫雾可以吹散
    static final float WIDTH=.875f, HEIGHT=.8125f;
    static DeferredHolder<EntityType<?>, EntityType<DarkLantern>> TYPE;
    private Vec3 heading=Vec3.ZERO;
    private int course;
    private double hoverY=Double.NaN;

    static void register(IEventBus bus) {
        TYPE=Wildlife.animal(ID,DarkLantern::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,16).add(Attributes.ARMOR,3)
                .add(Attributes.KNOCKBACK_RESISTANCE,.25).add(Attributes.MOVEMENT_SPEED,.08));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        bus.addListener((RegisterSpawnPlacementsEvent event)->event.register(TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,DarkLantern::habitat,RegisterSpawnPlacementsEvent.Operation.REPLACE));
    }

    DarkLantern(EntityType<? extends DarkLantern> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }

    static boolean habitat(EntityType<DarkLantern> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r) {
        if (!CanopyFanbackGiant.allowed(why)) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return ShimmerMoteColony.air(w,box,null) && w.getEntitiesOfClass(LivingEntity.class,box,Entity::isAlive).isEmpty();
    }

    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,why,blockPosition(),random);
    }

    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && ShimmerMoteColony.air(w,getBoundingBox(),this);
    }

    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }

    // 第873章，同场冥灯逐渐同调，借世界时钟保持群体信号一致，图鉴使用自己的预览时钟
    float age(float partial) { return (isAddedToLevel()?level().getGameTime()%180:tickCount%180)+partial; }
    float breath(float partial) { return breathAt(age(partial)); }
    float flash(float partial) { return flashAt(age(partial)); }
    static float breathAt(float age) { return .5f+.5f*Mth.cos(age*Mth.TWO_PI/90); }
    static float flashAt(float age) {
        float t=age%180-12;
        if (t<0 || t>=20 || t%8>=4) return 0;
        return .5f-.5f*Mth.cos((t%8)*Mth.HALF_PI);
    }

    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && isEffectiveAi()) {
            var from=hit.getSourcePosition();
            var away=from==null?Vec3.ZERO:position().subtract(from).multiply(1,0,1);
            heading=(away.lengthSqr()>.01?away.normalize():Vec3.directionFromRotation(0,getYRot()+180)).scale(.102);
            course=42;
        }
        return true;
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        boolean island=level().dimension()==Cocoon.KEY;
        if (--course<=0 || horizontalCollision) {
            heading=Vec3.directionFromRotation(0,random.nextFloat()*360).scale(.033);
            course=75+random.nextInt(70);
        }
        // 提前转向，保留击退和接触星海时的正常伤害
        var ahead=BlockPos.containing(position().add(heading.scale(48)));
        if (island && !Cocoon.island(ahead.getX(),ahead.getZ())) {
            heading=new Vec3(-getX(),0,-getZ()).normalize().scale(.033);
            course=100;
        }
        if (island) hoverY=Cocoon.surface(getBlockX(),getBlockZ())+1.05;
        else if (Double.isNaN(hoverY)) hoverY=getY()+(level().isEmptyBlock(blockPosition().below())?0:1);
        double lift=Mth.clamp((hoverY-getY())*.12+(breath(0)-.5)*.044,-.065,.065);
        var velocity=getDeltaMovement().lerp(heading.add(0,lift,0),.2);
        if (!level().hasChunkAt(BlockPos.containing(position().add(velocity)))) velocity=Vec3.ZERO;
        setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-heading.x,heading.z)),5));
        yBodyRot=yHeadRot=getYRot();
        setDeltaMovement(velocity);
        move(MoverType.SELF,velocity);
    }
}
