package cn.miststar;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.level.NoteBlockEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class GlowEyeVulture extends FlyingMob {
    static final String ID="glow_eye_vulture", FEATHER=ID+"_feather";
    static final ResourceLocation CAVE=ResourceLocation.parse("miststar:deep_caverns");
    static final ResourceLocation FOREST=ResourceLocation.parse("miststar:moonlight_forest");
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(GlowEyeVulture.class,EntityDataSerializers.BYTE);
    static final byte PERCH=0,DISPLAY=1,FLEE=2,HUNT=3,FLY=4;
    private int scared,alert,search,peck,call,echoWait,quiet,turn;
    private UUID mouse,remains;
    private SoundEvent note;
    private float pitch;
    private Vec3 escape=Vec3.ZERO,drift=Vec3.ZERO;

    GlowEyeVulture(EntityType<? extends GlowEyeVulture> type,Level w) {
        super(type,w);
        setNoGravity(true);
        call=100+random.nextInt(150);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STATE,PERCH);
    }
    byte state() { return entityData.get(STATE); }
    boolean showing() { return state()==DISPLAY || state()==HUNT; }
    @Override public float getPickRadius() { return .14f; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(.4); }
    static boolean habitat(EntityType<GlowEyeVulture> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        var biome=w.getBiome(p);
        if (!w.isEmptyBlock(p) || !w.isEmptyBlock(p.above())
                || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return false;
        if (biome.is(CAVE)) return !w.canSeeSky(p) && w.getMaxLocalRawBrightness(p)<7;
        return biome.is(FOREST) && w.getLevel().isNight() && w.getMaxLocalRawBrightness(p)<8;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        if (reason==MobSpawnType.NATURAL && w instanceof ServerLevel level &&
                !level.getEntitiesOfClass(GlowEyeVulture.class,getBoundingBox().inflate(20),Entity::isAlive).isEmpty()) return false;
        return super.checkSpawnRules(w,reason);
    }

    // Keep at most one pending note per bird. Replaying the sound never triggers another block event.
    @SubscribeEvent
    public static void listen(NoteBlockEvent.Play event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel w)
                || !event.getInstrument().isTunable()) return;
        var pos=event.getPos();
        for (var bird:w.getEntitiesOfClass(GlowEyeVulture.class,new AABB(pos).inflate(12),
                e->e.isAlive() && e.quiet==0 && e.scared==0 && e.distanceToSqr(Vec3.atCenterOf(pos))<=144)) {
            bird.note=event.getInstrument().getSoundEvent().value();
            bird.pitch=(float)Math.pow(2,(event.getVanillaNoteId()-12)/12.);
            bird.echoWait=14+bird.random.nextInt(8);
            bird.quiet=120;
            break;
        }
    }
    boolean listening() { return note!=null; }
    private void startle(Vec3 pos) {
        scared=62;
        alert=150;
        mouse=null;
        note=null;
        escape=position().subtract(pos).multiply(1,0,1).normalize().scale(.22).add(0,.10,0);
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (!level().isClientSide && isAlive()) startle(src.getSourcePosition()==null?position():src.getSourcePosition());
        return true;
    }
    private boolean wild(GhostMouse e) {
        return e.isAlive() && !e.isRemoved() && !e.hasCustomName() && !e.isLeashed() && !e.isPassenger()
                && !e.isPersistenceRequired() && distanceToSqr(e)<12*12 && hasLineOfSight(e);
    }
    private boolean fresh(ItemEntity item) {
        return item.isAlive() && item.getOwner()==null && item.getItem().is(Wildlife.get(MirrorSnake.SAMPLE))
                && item.getPersistentData().getLong(MirrorSnake.FRESH)>level().getGameTime()
                && distanceToSqr(item)<64 && hasLineOfSight(item);
    }
    private void observe(ServerLevel w,boolean night) {
        search=12+random.nextInt(10);
        if (alert==0) {
            var player=w.getNearestPlayer(this,6);
            if (player!=null && !player.isSpectator() && !player.isShiftKeyDown() && hasLineOfSight(player)) {
                if (distanceToSqr(player)<2.25 || player.isSprinting()) {
                    startle(player.position());
                    return;
                }
                if (!night) face(player.position().subtract(position()));
            }
        }
        mouse=null;
        remains=null;
        for (var item:w.getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(8),this::fresh)) {
            remains=item.getUUID();
            return;
        }
        if (!night) return;
        double best=100;
        for (var prey:w.getEntitiesOfClass(GhostMouse.class,getBoundingBox().inflate(10),this::wild)) {
            if (distanceToSqr(prey)>=best) continue;
            best=distanceToSqr(prey);
            mouse=prey.getUUID();
        }
    }
    private void face(Vec3 v) {
        if (v.horizontalDistanceSqr()>.0001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yHeadRot=yBodyRot=getYRot();
    }
    private Vec3 roam(ServerLevel w) {
        if (--turn<=0 || horizontalCollision || verticalCollision) {
            turn=32+random.nextInt(22);
            drift=Vec3.directionFromRotation(random.nextFloat()*30-15,random.nextFloat()*360).scale(.095);
        }
        return drift.add(0,!w.isEmptyBlock(blockPosition().below())?.075:w.isEmptyBlock(blockPosition().below(4))?-.054:0,0);
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (alert>0) alert--;
        if (peck>0) peck--;
        if (quiet>0) quiet--;
        if (note!=null && --echoWait<=0) {
            playSound(note,.56f,pitch);
            note=null;
        }
        boolean night=w.isNight();
        if (scared==0 && --search<=0) observe(w,night);
        var prey=mouse==null?null:w.getEntity(mouse);
        Vec3 speed;
        byte mode;
        if (scared>0) {
            if (--scared>=38) {
                mode=DISPLAY;
                speed=Vec3.ZERO;
                face(escape.reverse());
            } else {
                mode=FLEE;
                if (horizontalCollision) escape=escape.yRot(1.8f);
                if (verticalCollision) escape=escape.multiply(1,-.45,1);
                speed=escape;
            }
        } else if (remains!=null && w.getEntity(remains) instanceof ItemEntity item && fresh(item)) {
            mode=FLY;
            var delta=item.position().subtract(position());
            speed=delta.normalize().scale(.24);
            if (delta.lengthSqr()<.54) {
                var stack=item.getItem().copy();
                stack.shrink(1);
                if (stack.isEmpty()) item.discard();
                else item.setItem(stack);
                heal(3);
                remains=null;
                playSound(SoundEvents.PARROT_EAT,.4f,1.3f);
                startle(item.position());
                scared=38;
            }
        } else if (night && prey instanceof GhostMouse e && wild(e)) {
            mode=HUNT;
            var delta=e.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter());
            speed=delta.normalize().scale(.21);
            if (peck==0 && delta.lengthSqr()<.7) {
                peck=22;
                if (e.hurt(damageSources().mobAttack(this),3) && !e.isAlive()) heal(3);
            }
        } else if (night) {
            mode=FLY;
            speed=roam(w);
            if (--call<=0 && quiet==0) {
                playSound(SoundEvents.PARROT_AMBIENT,.35f,.58f);
                call=165+random.nextInt(100);
            }
        } else {
            boolean perched=onGround() || !w.isEmptyBlock(blockPosition().below()) && getY()-blockPosition().getY()<.05;
            mode=perched?PERCH:FLY;
            speed=perched?Vec3.ZERO:new Vec3(0,-.10,0);
        }
        if (!w.hasChunkAt(BlockPos.containing(position().add(speed)))) speed=Vec3.ZERO;
        if (speed.horizontalDistanceSqr()>0) face(speed);
        if (mode==DISPLAY && state()!=DISPLAY) playSound(SoundEvents.PARROT_AMBIENT,.45f,1.66f);
        entityData.set(STATE,mode);
        setDeltaMovement(speed);
        move(MoverType.SELF,speed);
    }
}
