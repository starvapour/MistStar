package cn.miststar;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** The ordinary automated patrol. Only its detector is active here. No combat target, hacking or weapon AI. */
final class Eraser extends FlyingMob implements Specimen.Animated {
    static final String ID="eraser_construct_neutral",DROP=ID+"_folio";
    static final float SIZE=1.9375f;
    static final int PATROL=0,LOCK=1,NEAR=2,TIME=200;
    static DeferredHolder<EntityType<?>, EntityType<Eraser>> TYPE;
    private static final EntityDataAccessor<Integer> STATE=SynchedEntityData.defineId(Eraser.class,EntityDataSerializers.INT);
    private int remaining,study=-1;
    private float aperture,previousAperture;
    private UUID operator;
    private boolean copied;
    private Vec3 drift=Vec3.ZERO;
    private double altitude=Double.NaN;

    static void register() {
        TYPE=Wildlife.animal(ID,Eraser::new,SIZE,SIZE,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,28).add(Attributes.MOVEMENT_SPEED,.11).add(Attributes.KNOCKBACK_RESISTANCE,1));
        Wildlife.item(DROP,Record::new);
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if(event.getEntity() instanceof Eraser unit && (!CanopyFanbackGiant.allowed(event.getSpawnType())
                    || !room(unit.level(),unit.getBoundingBox(),unit)))event.setSpawnCancelled(true);
        });
    }
    Eraser(EntityType<? extends Eraser> type,Level w){super(type,w);setNoGravity(true);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(STATE,PATROL);}
    @Override protected int decreaseAirSupply(int air){return air;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean isPushedByFluid(){return false;}
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType type){return false;}
    @Override protected void pushEntities(){}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean removeWhenFarAway(double d){return false;}
    @Override protected MovementEmission getMovementEmission(){return MovementEmission.NONE;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<64*64;}
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect){return false;}
    @Override public boolean hurt(DamageSource src,float amount) {
        boolean hit=super.hurt(src,amount);
        if (hit && !level().isClientSide && operator!=null) reset();
        return hit;
    }
    static boolean room(LevelReader w,AABB box,Entity self) {
        return CanopyFanbackGiant.clear(w,box,self) && (!(w instanceof Level l)
                || l.getEntities(self,box,e->e.isAlive() && !e.isSpectator()).isEmpty());
    }
    static boolean habitat(EntityType<Eraser> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r) {
        return CanopyFanbackGiant.allowed(why) && room(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){return room(w,getBoundingBox(),this);}
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putBoolean("RecordCopied",copied);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        reset();
        copied=tag.getBoolean("RecordCopied");
    }
    void preview(int i){if(!isAddedToLevel())study=Math.clamp(i,0,2);}
    @Override public void previewTick(int tick){
        study=-1;
        entityData.set(STATE,LOCK);
        previousAperture=aperture;
        aperture=Specimen.approach(aperture,(tick/80)%2==1?1:0,.08f);
    }
    int mode(){return study>=0?study:entityData.get(STATE);}
    float aperture(float partial){
        return study>=0 ? (study==NEAR?1:0) : Mth.lerp(partial,previousAperture,aperture);
    }
    static Component text(String id,Object...args){return Component.translatable("message.miststar.eraser."+id,args);}
    private void reset(){operator=null;remaining=0;entityData.set(STATE,PATROL);}
    private boolean visible(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isRemoved() && p.level()==level() && isAlive() && isAddedToLevel()
                && distanceToSqr(p)<100 && CanopyFanbackGiant.loaded(level(),new AABB(getEyePosition(),p.getEyePosition()))
                && hasLineOfSight(p);
    }
    Component detect(ServerPlayer p) {
        if(isNoAi() || !p.isHolding(Miststar.PDA.get()) || !visible(p) || Survey.observed(p)!=this)return null;
        if(operator!=null)return operator.equals(p.getUUID()) ? text(mode()==LOCK?"stow":"away") : text("busy");
        if(distanceToSqr(p)>3.5*3.5)return text("closer");
        operator=p.getUUID();
        remaining=TIME;
        entityData.set(STATE,NEAR);
        return text("away");
    }
    void monitor(ServerLevel w) {
        if(operator==null)return;
        if(!isAlive() || isNoAi() || --remaining<=0 || !(w.getEntity(operator) instanceof ServerPlayer p) || !visible(p)){
            reset();return;
        }
        turn(p.position().subtract(position()));
        boolean holding=p.isHolding(Miststar.PDA.get());
        boolean far=distanceToSqr(p)>=4.5*4.5;
        if(!holding) {
            boolean success=far && mode()==LOCK;
            reset();
            if(success) {
                Wildlife.award(p,"outside_the_limit");
                if(!copied) {
                    copied=true;
                    p.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(DROP)));
                    p.displayClientMessage(text("record"),true);
                } else p.displayClientMessage(text("clear"),true);
            } else p.displayClientMessage(text("early"),true);
            return;
        }
        if(far && mode()!=LOCK) {
            entityData.set(STATE,LOCK);
            p.displayClientMessage(text("stow"),true);
        } else if(!far && mode()!=NEAR) {
            entityData.set(STATE,NEAR);
            p.displayClientMessage(text("away"),true);
        }
    }
    @Override public void tick(){
        super.tick();
        if(level() instanceof ServerLevel w)monitor(w);
        else {
            previousAperture=aperture;
            aperture=Mth.clamp(aperture+(mode()==NEAR?.1f:-.15f),0,1);
        }
    }
    private void turn(Vec3 v) {
        if(v.horizontalDistanceSqr()<.001)return;
        setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-v.x,v.z)),16));
        setYBodyRot(getYRot());setYHeadRot(getYRot());
    }
    boolean step(Vec3 v){
        if(!CanopyFanbackGiant.clear(level(),getBoundingBox().expandTowards(v),this))return false;
        move(MoverType.SELF,v);
        return true;
    }
    @Override public void travel(Vec3 input) {
        if(!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        setDeltaMovement(Vec3.ZERO);
        if(operator!=null)return;
        boolean island=w.dimension()==Cocoon.KEY;
        if(!Double.isFinite(altitude) || Math.abs(altitude-getY())>4)altitude=island?67.64:getY()+.38;
        if(drift.horizontalDistanceSqr()<.001)drift=Vec3.directionFromRotation(0,getYRot());
        if(tickCount%43==0)drift=drift.yRot(random.nextFloat()*1.3f-.65f);
        if(island && position().add(drift.scale(1.2)).horizontalDistanceSqr()>22*22)
            drift=new Vec3(-getX(),0,-getZ()).normalize().yRot(.69f);
        turn(drift);
        double up=Math.clamp(altitude+.18*Math.sin((tickCount+getId())*.07)-getY(),-.032,.032);
        var cruise=drift.scale(.045+.011*Math.sin((tickCount+getId())*Math.PI/24));
        if(!step(cruise.add(0,up,0)) && !step(cruise))drift=drift.yRot(2.13f);
    }

    static final class Record extends Item {
        Record(){super(new Item.Properties());}
        static int watch(ServerPlayer p) {
            var w=p.serverLevel();
            int count=0;
            for(var m:w.getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(16),
                    m->m.getTarget()==p && m.isAlive() && m.distanceToSqr(p)<=256 && !m.isInvisibleTo(p))) {
                if(CanopyFanbackGiant.loaded(w,new AABB(m.getEyePosition(),p.getEyePosition())) && m.hasLineOfSight(p))count++;
                if(count>=16)break;
            }
            return count;
        }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            if(!p.isSpectator() && p instanceof ServerPlayer s && !p.getCooldowns().isOnCooldown(this)){
                int count=watch(s);
                p.displayClientMessage(count==16?text("many"):text("watch",count),true);
                p.getCooldowns().addCooldown(this,20);
            }
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),w.isClientSide);
        }
    }
}
