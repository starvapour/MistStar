package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** One sealed population. Light is the observable trace of many microscopic jumps. */
final class StringFlash extends Mob {
    static final String ID="string_flash_swarm",DROP="string_flash_individual_specimen_folio",CHART="string_flash_field_note";
    static final float WIDTH=1.5625f,HEIGHT=.9375f;
    static final int VEIL=1,THREAD=41,RELEASE=161,END=201;
    static DeferredHolder<EntityType<?>, EntityType<StringFlash>> TYPE;
    private static final EntityDataAccessor<Integer> STAGE=SynchedEntityData.defineId(StringFlash.class,EntityDataSerializers.INT);
    private boolean mapped;
    private int study=-1,elapsed;
    static void register() {
        TYPE=Wildlife.animal(ID,StringFlash::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,12).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,0));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(CHART,Chart::new);
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if(event.getEntity() instanceof StringFlash tube && (!CanopyFanbackGiant.allowed(event.getSpawnType())
                    || !room(tube.level(),tube.getBoundingBox(),tube))) event.setSpawnCancelled(true);
        });
    }
    StringFlash(EntityType<? extends StringFlash> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {super.defineSynchedData(b);b.define(STAGE,0);}
    @Override protected int decreaseAirSupply(int air){return air;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean isPushedByFluid(){return false;}
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f){return false;}
    @Override protected void pushEntities(){}
    @Override public boolean canBeCollidedWith(){return isAlive();}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean removeWhenFarAway(double d){return false;}
    @Override protected MovementEmission getMovementEmission(){return MovementEmission.NONE;}
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound(){return null;}
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource s){return null;}
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound(){return null;}
    static boolean room(LevelReader w,AABB box,Entity e) {
        if(!CanopyFanbackGiant.clear(w,box,e))return false;
        var low=BlockPos.containing(box.minX,box.minY-.01,box.minZ);
        var high=BlockPos.containing(Math.nextDown(box.maxX),box.minY-.01,Math.nextDown(box.maxZ));
        for(var p:BlockPos.betweenClosed(low,high))
            if(w.isOutsideBuildHeight(p) || !w.getBlockState(p).isFaceSturdy(w,p,net.minecraft.core.Direction.UP))return false;
        return !(w instanceof Level level) || level.getEntities(e,box,q->q.isAlive() && !q.isSpectator()).isEmpty();
    }
    static boolean habitat(EntityType<StringFlash> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rand){
        return CanopyFanbackGiant.allowed(why) && room(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){return room(w,getBoundingBox(),this);}
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);
        t.putInt("Flight",elapsed);
        t.putBoolean("Mapped",mapped);
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);
        elapsed=Math.clamp(t.getInt("Flight"),0,END);
        entityData.set(STAGE,elapsed);
        mapped=t.getBoolean("Mapped");
    }
    void preview(int i){if(!isAddedToLevel())study=i;}
    boolean individual(){return study==4;}
    int phase(){
        if(study>=0)return switch(study){case 1->22;case 2->91;case 3->181;default->0;};
        return level().isClientSide?entityData.get(STAGE):elapsed;
    }
    static Component say(String key,Object... args){return Component.translatable("message.miststar.string_flash."+key,args);}
    boolean local(Player p) {
        return isAlive() && isAddedToLevel() && p.level()==level() && p.isAlive() && !p.isSpectator() &&
                distanceToSqr(p)<36 && CanopyFanbackGiant.loaded(level(),new AABB(p.getEyePosition(),getBoundingBox().getCenter()))
                && p.hasLineOfSight(this);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand){
        if(hand!=InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty() || phase()!=0 || !local(p) || isNoAi())return InteractionResult.PASS;
        if(!level().isClientSide) {
            elapsed=VEIL;
            entityData.set(STAGE,elapsed);
            p.displayClientMessage(say("pulse"),true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    Component recordChart(ServerPlayer p) {
        if(!local(p) || !p.isHolding(Miststar.PDA.get()) || Survey.observed(p)!=this)return null;
        if(elapsed==0)return say("asleep");
        if(elapsed<THREAD)return say("dust");
        if(elapsed>=RELEASE)return say("gone");
        Wildlife.award(p,"a_thousand_paths");
        if(mapped)return say("logged");
        mapped=true;
        p.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(CHART)));
        p.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(DROP)));
        return say("captured");
    }
    void progress(){
        if(elapsed<=0 || !isAlive())return;
        if(++elapsed>=END){discard();return;}
        if(elapsed%4==0 || elapsed==THREAD || elapsed==RELEASE) entityData.set(STAGE,elapsed);
    }
    @Override public void tick(){super.tick();if(!level().isClientSide)progress();}

    static final class Chart extends Item {
        Chart(){super(new Item.Properties());}
        static int altitude(Orbits moon,double days,float sun) {
            return (int)Math.round(Math.toDegrees(Math.asin(Math.clamp(moon.at(days,sun).elevation(),-1,1))));
        }
        static String bearing(Orbits moon,double days,float sun) {
            var dir=Survey.orbit(moon.at(days,sun)).transformDirection(new org.joml.Vector3f(0,1,0));
            if(Math.hypot(dir.x(),dir.z())<1.e-6)return "—";
            int degrees=(int)Math.round(Math.toDegrees(Math.atan2(dir.x(),-dir.z())));
            return Math.floorMod(degrees,360)+"°";
        }
        static Component read(Level level,boolean bearings) {
            if(!BiomeCompass.active(level))return say("home");
            double days=level.getDayTime()/24000.;
            float sun=level.getSunAngle(0);
            if(bearings)return say("azimuth",bearing(Orbits.SHUANGLIN,days,sun),bearing(Orbits.GANGLI,days,sun),bearing(Orbits.QINGSHANG,days,sun));
            return say("altitude",altitude(Orbits.SHUANGLIN,days,sun),altitude(Orbits.GANGLI,days,sun),altitude(Orbits.QINGSHANG,days,sun));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            if(!w.isClientSide && !p.isSpectator()) p.displayClientMessage(read(w,hand==InteractionHand.MAIN_HAND && p.getOffhandItem().is(Wildlife.get(DROP))),true);
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),w.isClientSide);
        }
    }
}
