package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

final class Drifter extends FlyingMob {
    int quillTicks;
    private BlockPos tree;
    private int alarm;
    private boolean wild;
    boolean butterfly() { return getType()==Wildlife.BUTTERFLY.get(); }
    void home(BlockPos pos) { tree=pos.immutable(); wild=true; }
    static boolean moonlit(Level w) {
        if (!w.isNight()) return false;
        if (!PlanetEcology.nativeWorld(w)) return !w.isRaining() && w.getMoonBrightness()>=.75f;
        var moon=Orbits.SHUANGLIN.at(w.getDayTime()/24000.,w.getSunAngle(0));
        return moon.elevation()>.1 && Math.min(moon.phase(),16-moon.phase())<=2;
    }
    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("WildFlock",wild);
        if (leaking()) tag.putInt("Deflating",burst+1);
        if (tree!=null) tag.putLong("PhantomTree",tree.asLong());
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        wild=tag.getBoolean("WildFlock");
        if (jelly() && tag.contains("Deflating")) {
            entityData.set(LEAK,true);
            burst=tag.getInt("Deflating")-1;
            jet=new Vec3(0,-.3,0);
        }
        if (tag.contains("PhantomTree")) tree=BlockPos.of(tag.getLong("PhantomTree"));
    }

    static boolean moonlit(Level w,BlockPos p) {
        return moonlit(w) && (!(w instanceof net.minecraft.server.level.ServerLevel server)
                || !PlanetEcology.nativeWorld(w) || !LocalWeather.obscured(server,p));
    }

    void steer(Vec3 direction) {
        if (butterfly()) {
            if (alarm>0) return;
            alarm=16;
        } else flight=22;
        course=direction;
    }

    private void flutter() {
        if (!moonlit(level(),blockPosition())) {
            if (wild && !hasCustomName() && !isPersistenceRequired()) discard();
            course=new Vec3(0,-.04,0);
            return;
        }
        if (hurtTime==9) {
            for (var moth:level().getEntitiesOfClass(Drifter.class,getBoundingBox().inflate(6),Drifter::butterfly)) {
                moth.alarm=24;
                moth.course=new Vec3(random.nextGaussian()*.17,.07,random.nextGaussian()*.17);
            }
        }
        if (alarm>0) {
            alarm--;
            return;
        }
        if ((tickCount+getId())%40==0 && level() instanceof ServerLevel world) {
            var branch=Shore.block("starphantom_tree_whorl");
            if (tree==null || !world.hasChunkAt(tree) || !world.getBlockState(tree).is(branch))
                tree=AiSearch.nearest(world,blockPosition(),5,4,branch);
        }
        if (tree==null) {
            if (tickCount%15==0) course=new Vec3(random.nextGaussian()*.055,random.nextGaussian()*.04,random.nextGaussian()*.055);
            return;
        }
        double a=(tickCount+getId()*17)*.052;
        var target=Vec3.atCenterOf(tree).add(2.3*Math.cos(a),-1.3+.53*Math.sin(3*a),2.3*Math.sin(a));
        course=target.subtract(position()).normalize().scale(.135);
    }

    private Vec3 course=Vec3.ZERO;
    private AbstractFish prey;
    private int cooldown;
    private int flight;

    Drifter(EntityType<? extends Drifter> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }

    boolean jelly() { return getType()==Wildlife.JELLY.get(); }
    static boolean habitat(EntityType<Drifter> type,ServerLevelAccessor level,MobSpawnType reason,BlockPos pos,RandomSource rng) {
        if (!level.isEmptyBlock(pos)) return false;
        if (type==Wildlife.JELLY.get()) return level.getFluidState(pos.below()).is(FluidTags.WATER) && level.canSeeSky(pos);
        return level.getBlockState(pos.below()).isSolidRender(level,pos.below())
                || level.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.LEAVES);
    }

    @Override public void travel(Vec3 input) {
        if (level().isClientSide || !SeaFishing.busy(this)) super.travel(input);
    }

    @Override public void aiStep() {
        super.aiStep();
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (level().isClientSide || isNoAi() || !isAlive()) return;
        if (cooldown>0) cooldown--;
        if (quillTicks>0) {
            if (SpearBeast.falling(this,quillTicks)) {
                quillTicks--;
                course=getDeltaMovement();
                return;
            }
            quillTicks=0;
        }
        if (butterfly()) flutter();
        else if (jelly()) drift();
        else sing();
        if (course.horizontalDistanceSqr()>.0001) {
            setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
            setYHeadRot(getYRot());
            setYBodyRot(getYRot());
        }
        setDeltaMovement(course);
    }

    private void sing() {
        if (hurtTime>0 || isInWater()) {
            var threat=getLastHurtByMob();
            var away=threat==null?new Vec3(1,0,0):position().subtract(threat.position()).normalize();
            course=new Vec3(away.x*.21,.16,away.z*.21);
            flight=65;
        } else if (flight>0) {
            flight--;
            if (horizontalCollision || verticalCollision || flight%24==0)
                course=new Vec3(random.nextGaussian()*.071,onGround()?.13:.015,random.nextGaussian()*.071);
            if (flight%24==12) course=Vec3.ZERO;
        } else if (onGround()) {
            course=new Vec3(0,-.025,0);
            if (level().isDay() && random.nextInt(145)==0) {
                course=new Vec3(random.nextGaussian()*.11,.14,random.nextGaussian()*.11);
                flight=65+random.nextInt(55);
            } else if (level().isDay() && random.nextInt(180)==0) {
                for (Animal neighbour:level().getEntitiesOfClass(Animal.class,getBoundingBox().inflate(9))) {
                    var sound=switch (net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(neighbour.getType()).getPath()) {
                        case "sunback" -> WildSound.SUNBACK.sound();
                        case "leafback" -> WildSound.LEAFBACK.sound();
                        case "stonehide" -> WildSound.STONEHIDE.sound();
                        case "white_auk" -> WildSound.WHITE_AUK.sound();
                        case "chicken" -> SoundEvents.CHICKEN_AMBIENT;
                        case "pig" -> SoundEvents.PIG_AMBIENT;
                        case "cow" -> SoundEvents.COW_AMBIENT;
                        case "sheep" -> SoundEvents.SHEEP_AMBIENT;
                        default -> null;
                    };
                    if (sound!=null) {
                        playSound(sound,.32f,1.22f);
                        break;
                    }
                }
            }
        } else course=new Vec3(course.x*.95,-.085,course.z*.95);
    }

    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> LEAK=
            net.minecraft.network.syncher.SynchedEntityData.defineId(Drifter.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    private boolean shelter;
    private int waterline=Integer.MIN_VALUE;
    private int burst,escape;
    private boolean snatched;
    private Vec3 jet=Vec3.ZERO;
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LEAK,false);
    }
    boolean leaking() { return entityData.get(LEAK); }
    boolean stolen() { return snatched; }
    boolean canPierce() {
        return jelly() && isAlive() && !isRemoved() && !isInWater() && !leaking() && escape==0
                && !hasCustomName() && !isPersistenceRequired() && !isLeashed() && !isNoAi();
    }
    void pierce(net.minecraft.server.level.ServerLevel world,Vec3 impact) {
        prey=null;
        cooldown=220;
        burst=0;
        entityData.set(LEAK,true);
        jet=impact.multiply(1,0,1).normalize().scale(.14).add(0,.41,0);
        playSound(SoundEvents.FIRE_EXTINGUISH,.42f,1.84f);
        world.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,getX(),getY(),getZ(),5,.1,.1,.1,.025);
        for (var other:world.getEntitiesOfClass(Drifter.class,getBoundingBox().inflate(7),Drifter::canPierce)) {
            other.prey=null;
            other.escape=85;
        }
    }
    void consume() { discard(); }
    private void deflate() {
        burst++;
        if (isInWater()) {
            course=new Vec3(0,.012,0);
            if (burst>=170) {
                entityData.set(LEAK,false);
                escape=45;
            }
            return;
        }
        // 破囊后先上窜再下坠，飞过的白海雀可中途抢食
        if (burst%3==0 && jet.y<0) {
            for (var bird:level().getEntitiesOfClass(Wildlife.Auk.class,getBoundingBox().inflate(1.7),
                    a->a.isAlive() && !a.isBaby() && !a.onGround() && !a.isInWater() && a.hasLineOfSight(this))) {
                bird.heal(2);
                bird.playSound(SoundEvents.GENERIC_EAT,.5f,1.65f);
                snatched=true;
                consume();
                return;
            }
        }
        if (onGround() || burst>=170) {
            if (level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT))
                spawnAtLocation(Wildlife.get("air_sac_jellyfish_fragment"));
            discard();
            return;
        }
        course=jet;
        jet=jet.add(0,Math.max(-.052,-.68-jet.y),0);
    }

    private void drift() {
        if (leaking()) { deflate(); return; }
        if (tickCount==1 || tickCount%20==0) {
            int surface=level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,getBlockX(),getBlockZ());
            if (level().isWaterAt(blockPosition().atY(surface-1))) waterline=surface;
        }
        int sea=waterline==Integer.MIN_VALUE?level().getSeaLevel():waterline;
        if (tickCount%20==1 && level() instanceof net.minecraft.server.level.ServerLevel w)
            shelter=LocalWeather.at(w,blockPosition().atY(Math.max(sea,getBlockY()))).thunder();
        if (shelter) {
            prey=null;
            cooldown=40;
            course=new Vec3(course.x*.6,Math.clamp((sea+.42-getY())*.08,-.12,.06),course.z*.6);
            return;
        }
        if (escape>0) {
            escape--;
            course=new Vec3(course.x*.8,Math.clamp((sea+11-getY())*.13,-.04,.24),course.z*.8);
            return;
        }
        if (hurtTime>0 || prey!=null && (!prey.isAlive() || prey.getY()<sea-2 || cooldown==0)) {
            prey=null;
            cooldown=150;
        }
        if (cooldown==0 && tickCount%20==0 && level() instanceof ServerLevel world) {
            prey=AiSearch.first(world,AbstractFish.class,getBoundingBox().inflate(2,11,2),
                    f->!(f instanceof Ridgeback) && f.isAlive() && f.isInWater() && f.getY()>=sea-1.2 && f.getY()<=sea
                            && f.getType()!=Wildlife.CLEANER.get() && !f.fromBucket() && !f.hasCustomName());
            if (prey!=null) cooldown=45;
        }
        if (prey!=null) {
            var delta=prey.position().subtract(position());
            course=delta.normalize().scale(.48);
            if (getBoundingBox().inflate(.12).intersects(prey.getBoundingBox())) {
                prey.hurt(damageSources().mobAttack(this),6);
                prey=null;
                cooldown=240;
            }
            return;
        }
        double phase=(tickCount+getId()*19)*.024;
        double target=sea+7+1.6*Math.sin(phase*.38);
        course=new Vec3(.03*Math.cos(phase*.5),Math.clamp((target-getY())*.08,-.13,.19),.026*Math.sin(phase));
    }
}
