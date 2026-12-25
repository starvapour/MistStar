package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** One of the greeters aboard the fleet in chapter 1449 */
final class Endseer extends PathfinderMob {
    static final String ID="endseer",DROP="endseer_chimes";
    static final float WIDTH=.875f,HEIGHT=.6875f;
    static DeferredHolder<EntityType<?>, EntityType<Endseer>> TYPE;
    private static final EntityDataAccessor<Integer> GESTURE=SynchedEntityData.defineId(Endseer.class,EntityDataSerializers.INT);
    private UUID guest;
    private int rest,retreat,wait,answer,side,thanks,study=-1;
    private Vec3 away=Vec3.ZERO,line=Vec3.ZERO,previous=Vec3.ZERO;
    private int steady;

    static void register() {
        TYPE=Wildlife.animal(ID,Endseer::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,10).add(Attributes.MOVEMENT_SPEED,.095));
        Wildlife.item(DROP,Chimes::new);
    }
    Endseer(EntityType<? extends Endseer> type,Level level) {
        super(type,level);
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(GESTURE,0);
    }
    static boolean habitat(EntityType<Endseer> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return CanopyFanbackGiant.allowed(reason) && ShimmerMoteColony.air(w,box,null)
                && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                && w.getEntitiesOfClass(LivingEntity.class,box,Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    @Override public boolean canBeLeashed(){return false;}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("EndseerRest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rest=Math.clamp(tag.getInt("EndseerRest"),0,1200);
        finish();
        thanks=retreat=0;
        entityData.set(GESTURE,0);
    }
    void preview(int form){if(!isAddedToLevel()) study=form;}
    int phase(){return study>=0?study:entityData.get(GESTURE);}
    int beat(float partial) {
        if(study>=0)return Math.floorMod(tickCount/(phase()==0?4:2),12);
        return phase()==4?Math.floorMod(Math.round(walkAnimation.position(partial)*6),12):(tickCount/(phase()==0?4:2))%12;
    }
    boolean invited(Player p){return p.getUUID().equals(guest);}
    int raised(){return guest!=null && wait<=108?side:0;}
    private void finish(){guest=null;answer=wait=side=steady=0;}
    private static Component text(String k){return Component.translatable("message.miststar.endseer."+k);}
    private static void tell(Player p,String k){p.displayClientMessage(text(k),true);}
    private boolean clear(Player p) {
        return p.isAlive() && !p.isSpectator() && !p.isRemoved() && p.level()==level() && !isNoAi()
                && isAlive() && !isRemoved() && onGround() && !isPassenger()
                && distanceToSqr(p)<=25 && p.hasLineOfSight(this);
    }
    private void face(Vec3 d) {
        setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }
    private void pause(int mode) {
        setDeltaMovement(0,getDeltaMovement().y,0);
        entityData.set(GESTURE,mode);
    }
    // Measure side steps against the original meeting line, never against the turning camera
    static int lane(Vec3 origin,Vec3 now) {
        double radius=origin.horizontalDistance();
        if(radius<1.3)return 9;
        double dx=(now.x*origin.z-now.z*origin.x)/radius;
        double dz=(now.x*origin.x+now.z*origin.z)/radius;
        if(dz<1 || Math.abs(dz-radius)>1 || Math.abs(dx)>2.15)return 9;
        return Math.abs(dx)<.34?0:dx<=-.78?-1:dx>=.78?1:9;
    }
    private void signal(ServerPlayer p,int next) {
        side=next;
        wait=120;
        steady=0;
        pause(0);
        tell(p,next==0?"center":answer==0?"begin":"other");
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if(hand!=InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty())
            return super.mobInteract(player,hand);
        if(!(player instanceof ServerPlayer p))return InteractionResult.SUCCESS;
        if(!clear(p))return InteractionResult.PASS;
        if(retreat>0 || guest!=null && !invited(p))tell(p,"busy");
        else if(rest>0)tell(p,"rest");
        else if(guest!=null)tell(p,side==0?"center":side<0?"left":"right");
        else {
            Vec3 d=p.position().subtract(position());
            if(d.horizontalDistance()<1.3 || d.horizontalDistance()>3.5 || Math.abs(d.y)>1)tell(p,"space");
            else {
                line=d;
                previous=p.position();
                face(line);
                guest=p.getUUID();
                signal(p,random.nextBoolean()?1:-1);
            }
        }
        return InteractionResult.CONSUME;
    }
    private boolean greet(ServerLevel w) {
        if(guest==null)return false;
        if(!(w.getPlayerByUUID(guest) instanceof ServerPlayer p) || !clear(p) || !p.getMainHandItem().isEmpty()
                || previous.distanceToSqr(p.position())>1.44 || --wait<=0) {
            if(w.getPlayerByUUID(guest) instanceof ServerPlayer visitor)tell(visitor,"gone");
            finish();
            return false;
        }
        face(line);
        int base=side<0?6:8;
        pause(side==0?5:wait>116?0:wait>112?base:wait>108?base+1:side<0?1:2);
        if(side!=0 && (wait==108 || wait==48)) {
            if(w.dimension()!=Transit.MOONS.get("to_ice"))playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.42f,side<0?.84f:1.33f);
            tell(p,side<0?"left":"right");
        }
        var d=p.position().subtract(position());
        if(wait<=108 && Math.abs(d.y)<=1 && lane(line,d)==side && previous.distanceToSqr(p.position())<.01)steady++;
        else steady=0;
        previous=p.position();
        if(steady<6)return true;
        if(++answer<=2)signal(p,answer==1?-side:0);
        else {
            finish();
            rest=1200;
            thanks=38;
            pause(3);
            Survey.inventory(p);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(DROP)));
            Survey.inventory(p);
            Wildlife.award(p,"answer_the_chimes");
            tell(p,"gift");
        }
        return true;
    }

    boolean clearStep(Vec3 delta) {
        var box=getBoundingBox().expandTowards(delta);
        if(!ShimmerMoteColony.air(level(),box,this) || !level().getEntitiesOfClass(LivingEntity.class,box,
                e->e!=this && e.isAlive() && !e.isSpectator()).isEmpty())return false;
        for(var q:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY-.05,box.minZ),
                BlockPos.containing(Math.nextDown(box.maxX),box.minY-.05,Math.nextDown(box.maxZ)))) {
            if(level().dimension()==Cocoon.KEY && !Cocoon.island(q.getX(),q.getZ()))return false;
            if(!level().getBlockState(q).isFaceSturdy(level(),q,Direction.UP))return false;
        }
        return true;
    }
    private void step(Vec3 d,double speed,int stop) {
        if(d.horizontalDistanceSqr()<.00001) {pause(stop);return;}
        var v=d.multiply(1,0,1).normalize();
        face(v);
        if(!clearStep(v.scale(speed*3))) {pause(stop);return;}
        setDeltaMovement(v.scale(speed).add(0,getDeltaMovement().y,0));
        entityData.set(GESTURE,4);
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if(rest>0)rest--;
        var w=(ServerLevel)level();
        if(!onGround() || isPassenger()) {
            finish();
            entityData.set(GESTURE,0);
            return;
        }
        if(retreat>0) {
            if(--retreat>=17) step(away,.063,5);
            else pause(5);
            return;
        }
        if(thanks>0) {thanks--;pause(3);return;}
        if(greet(w))return;
        if((tickCount+getId())%60>=22){pause(0);return;}
        var p=w.getNearestPlayer(getX(),getY(),getZ(),5.5,false);
        if(p==null || !hasLineOfSight(p)) {pause(0);return;}
        var d=p.position().subtract(position());
        if(d.horizontalDistanceSqr()>5.3 && rest<=0)step(d,.028,0);
        else {face(d);pause(0);}
    }
    @Override public boolean hurt(DamageSource cause,float amount) {
        if(!super.hurt(cause,amount))return false;
        if(isAlive() && !level().isClientSide) {
            finish();
            thanks=0;
            retreat=40;
            Vec3 from=cause.getSourcePosition();
            away=from==null?getLookAngle().scale(-1):position().subtract(from);
            pause(5);
        }
        return true;
    }
    static final class Chimes extends Item {
        Chimes(){super(new Item.Properties().stacksTo(1));}
        @Override public void appendHoverText(ItemStack s,TooltipContext c,java.util.List<Component> lines,TooltipFlag flag){
            lines.add(text("hint"));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand) {
            var s=p.getItemInHand(hand);
            if(p.isSpectator())return InteractionResultHolder.pass(s);
            p.startUsingItem(hand);
            return InteractionResultHolder.consume(s);
        }
        @Override public int getUseDuration(ItemStack stack,LivingEntity user){return 600;}
        static int pulse(int age,boolean triple){return age%10==0?(age/10)%(triple?3:2):-1;}
        @Override public void onUseTick(Level level,LivingEntity user,ItemStack stack,int left) {
            if(!(level instanceof ServerLevel w) || !(user instanceof ServerPlayer p) || !p.isUsingItem() || !p.isAlive()
                    || p.isSpectator() || p.getItemInHand(p.getUsedItemHand())!=stack || w.dimension()==Transit.MOONS.get("to_ice"))return;
            int beat=pulse(600-left,p.isShiftKeyDown());
            if(beat>=0)w.playSound(null,p.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,
                    beat==0?.51f:.31f,beat==0?.84f:beat==1?1.33f:1.12f);
        }
    }
}
