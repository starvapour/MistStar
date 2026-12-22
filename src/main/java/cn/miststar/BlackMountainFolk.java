package cn.miststar;

import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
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

/** An adult from the evacuated settlements, not a named passenger or a feral individual. */
final class BlackMountainFolk extends PathfinderMob {
    static final String ID="black_mountain_folk", DROP="black_mountain_mask";
    static final float WIDTH=1.8125f, HEIGHT=2.375f;
    static final int REST=0, OPEN=1, FOLDED=2, SHY=3, MEAL=4, GIVEN=5;
    static final int WAIT=24, STILL=30, DEADLINE=240, VISIT=4800, BYE=58;
    static DeferredHolder<EntityType<?>, EntityType<BlackMountainFolk>> TYPE;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(BlackMountainFolk.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> SINCE=SynchedEntityData.defineId(BlackMountainFolk.class,EntityDataSerializers.LONG);
    private UUID visitor;
    private int partner=-1,quiet,study=-1,steps,stay=VISIT;
    private Vec3 stride=Vec3.ZERO,standing=Vec3.ZERO;
    private long first;
    private boolean ate;

    BlackMountainFolk(EntityType<? extends BlackMountainFolk> t,Level w) {super(t,w);}
    static void register() {
        TYPE=Wildlife.animal(ID,BlackMountainFolk::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,22).add(Attributes.KNOCKBACK_RESISTANCE,.45).add(Attributes.MOVEMENT_SPEED,.13));
        Wildlife.item(DROP,Mask::new);
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if(event.getEntity() instanceof BlackMountainFolk adult
                    && (!CanopyFanbackGiant.allowed(event.getSpawnType()) || !LightExcavator.room(adult.level(),adult.getBoundingBox(),adult)))
                event.setSpawnCancelled(true);
        });
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,(byte)REST);
        b.define(SINCE,0L);
    }
    static boolean habitat(EntityType<BlackMountainFolk> t,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource random) {
        return CanopyFanbackGiant.allowed(why) && LightExcavator.room(w,t.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor server && habitat(TYPE.get(),server,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && LightExcavator.room(w,getBoundingBox(),this);
    }
    @Override public boolean isPushable(){return false;}
    @Override protected void pushEntities(){}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override protected boolean shouldDropLoot(){return mode()!=GIVEN && super.shouldDropLoot();}
    void preview(int form){if(!isAddedToLevel())study=Math.clamp(form,0,4);}
    int mode(){return study>=0?study:entityData.get(MODE);}
    boolean study(){return study>=0;}
    long elapsed(){return Math.max(0,level().getGameTime()-entityData.get(SINCE));}
    private void begin(int phase) {
        steps=0;
        if(phase!=OPEN && phase!=FOLDED) {visitor=null;partner=-1;quiet=0;}
        entityData.set(MODE,(byte)phase);
        entityData.set(SINCE,level().getGameTime());
    }
    private static void tell(Player player,String key){
        player.displayClientMessage(Component.translatable("message.miststar.black_mountain_folk."+key),true);
    }
    private boolean near(Player p) {
        return p!=null && p.isAlive() && !p.isRemoved() && !p.isSpectator() && p.level()==level() && isAlive()
                && !isInvisibleTo(p) && distanceToSqr(p)<=16 && CrystalSoul.clear(level(),p,getBoundingBox().getCenter());
    }
    private void face(Player p) {
        var diff=p.position().subtract(position());
        float angle=(float)Math.toDegrees(Math.atan2(-diff.x,diff.z));
        setYRot(Mth.rotLerp(.38f,getYRot(),angle));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }
    // A first zero-velocity move can clear Entity.onGround even on solid ground.
    // Check the actual dry footprint both when opening and while holding the gesture.
    private boolean settled(){
        return !isPassenger() && Math.abs(getY()-Math.rint(getY()))<1e-4
                && LightExcavator.room(level(),getBoundingBox(),this);
    }
    private static boolean planted(Player p){
        return p.isShiftKeyDown() && !p.isPassenger() && !p.isInWater() && !p.getAbilities().flying
                && (p.onGround() || !p.level().noCollision(p,p.getBoundingBox().move(0,-.001,0)))
                && p.getMainHandItem().isEmpty() && p.getOffhandItem().isEmpty();
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if(hand!=InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty())return InteractionResult.PASS;
        if(isNoAi() || !near(p))return InteractionResult.FAIL;
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(mode()==GIVEN)tell(p,"parted");
        else if(mode()==SHY)tell(p,"shy");
        else if(mode()==MEAL)tell(p,"meal");
        else if(visitor!=null)tell(p,p.getId()==partner && visitor.equals(p.getUUID())?"still":"busy");
        else if(!p.getOffhandItem().isEmpty())tell(p,"empty");
        else if(!settled())tell(p,"ground");
        else if(!level().getEntitiesOfClass(BlackMountainFolk.class,p.getBoundingBox().inflate(10),
                m->p.getUUID().equals(m.visitor)).isEmpty())tell(p,"busy");
        else {
            visitor=p.getUUID();
            partner=p.getId();
            first=level().getGameTime();
            begin(OPEN);
            tell(p,"still");
        }
        return InteractionResult.CONSUME;
    }
    private void greet(ServerLevel w) {
        var p=w.getPlayerByUUID(visitor);
        if(!near(p) || p.getId()!=partner || w.getGameTime()-first>=DEADLINE || !settled()) {
            if(p!=null && p.getId()==partner)tell(p,"cancel");
            begin(REST);return;
        }
        face(p);
        if(mode()==OPEN && elapsed()<WAIT)return;
        if(!planted(p) || quiet>0 && p.position().distanceToSqr(standing)>.04) {
            if(quiet>0) {
                begin(OPEN);quiet=0;
                tell(p,"still");
            }
            return;
        }
        if(quiet==0) {standing=p.position();begin(FOLDED);}
        if(++quiet<STILL)return;
        begin(GIVEN);
        stay=BYE;
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(DROP)));
        if(p instanceof ServerPlayer sp)Survey.inventory(sp);
        Wildlife.award(p,"open_stance");
        playSound(SoundEvents.WOOL_PLACE,.53f,1.35f);
        tell(p,"gift");
    }
    private void moveSafe(Vec3 direction,int ticks) {
        var path=getBoundingBox().expandTowards(direction);
        if(!LightExcavator.room(level(),path,this) || !level().getEntities(this,path.inflate(.1),e->e.isAlive() && !e.isSpectator()).isEmpty())return;
        stride=direction.scale(1./ticks);
        steps=ticks;
    }
    @Override protected void customServerAiStep(){
        super.customServerAiStep();
        if(!onGround() || steps>0 || mode()!=REST)return;
        if(tickCount%137==47) {
            if(!ate && tickCount>300 && !isInWater() && level().dimension()!=Transit.MOONS.get("to_ice")) {ate=true;begin(MEAL);return;}
            var p=level().getNearestPlayer(this,5);
            if(p!=null && !p.isSpectator()){face(p);return;}
            float heading=getYRot()+random.nextFloat()*90-45;
            setYRot(heading);setYBodyRot(heading);setYHeadRot(heading);
            moveSafe(Vec3.directionFromRotation(0,heading).scale(.86),23);
        }
    }
    @Override public void travel(Vec3 input) {
        if(!isEffectiveAi())return;
        var delta=steps>0 && !isNoAi() && (mode()==REST || mode()==SHY)?stride:Vec3.ZERO;
        if(steps>0)steps--;
        if((delta.x!=0 || delta.z!=0) && !LightExcavator.room(level(),getBoundingBox().move(delta),this)) {
            steps=0;delta=Vec3.ZERO;
        }
        setDeltaMovement(delta.x,getDeltaMovement().y,delta.z);
        super.travel(Vec3.ZERO);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        boolean hit=super.hurt(source,amount);
        if(hit && !level().isClientSide && isAlive() && mode()!=GIVEN) {
            begin(SHY);
            if(onGround() && source.getEntity()!=null) {
                var dir=position().subtract(source.getEntity().position()).multiply(1,0,1);
                if(dir.horizontalDistanceSqr()>.01)moveSafe(dir.normalize().scale(.68),16);
            }
        }
        return hit;
    }
    @Override public void tick() {
        super.tick();
        if(!(level() instanceof ServerLevel w) || !isAlive() || isNoAi())return;
        if(visitor!=null)greet(w);
        else if(mode()==SHY && elapsed()>=84 || mode()==MEAL && (elapsed()>=72 || isInWater()))begin(REST);
        if(--stay<=0 && visitor==null)discard();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("OfferedMask",mode()==GIVEN);
        tag.putBoolean("FoodTaken",ate);
        tag.putInt("Stay",stay);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        begin(tag.getBoolean("OfferedMask")?GIVEN:REST);
        ate=tag.getBoolean("FoodTaken");
        int limit=mode()==GIVEN?BYE:VISIT;
        stay=tag.contains("Stay")?Math.clamp(tag.getInt("Stay"),1,limit):limit;
    }
    static final class Mask extends Item {
        Mask(){super(new Properties().durability(32));}
        @Override public void appendHoverText(ItemStack s,TooltipContext context,List<Component> text,TooltipFlag flags) {
            super.appendHoverText(s,context,text,flags);
            text.add(Component.translatable("message.miststar.black_mountain_folk.tip").withStyle(ChatFormatting.GRAY));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            var stack=p.getItemInHand(hand);
            if(p.isSpectator() || !p.isAlive() || p.getCooldowns().isOnCooldown(this))return InteractionResultHolder.fail(stack);
            if(w.dimension()==Transit.MOONS.get("to_ice") || p.isInWall() || !w.getFluidState(BlockPos.containing(p.getEyePosition())).isEmpty() || p.isUnderWater()) {
                if(!w.isClientSide)tell(p,"noair");
                return InteractionResultHolder.fail(stack);
            }
            if(p.getAirSupply()>=p.getMaxAirSupply()) {
                if(!w.isClientSide)tell(p,"full");
                return InteractionResultHolder.fail(stack);
            }
            if(!w.isClientSide) {
                p.setAirSupply(Math.min(p.getMaxAirSupply(),p.getAirSupply()+120));
                stack.hurtAndBreak(1,p,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
                p.getCooldowns().addCooldown(this,80);
                p.playSound(SoundEvents.PLAYER_BREATH,.5f,1.2f);
                tell(p,"air");
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
