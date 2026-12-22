package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Ch. 1510 and 1516. An unnamed crew member wearing a pressure suit. */
final class Ironspine extends PathfinderMob {
    static final String ID="ironspine",DROP="ironspine_report";
    static final float WIDTH=1.875f,HEIGHT=2.75f;
    static final int WATCH=0,TRANSLATE=1,SIGNAL=2,ALARM=3,RELEASED=4;
    static final int DELAY=60,WINDOW=220,STAY=4800,FAREWELL=50;
    static DeferredHolder<EntityType<?>, EntityType<Ironspine>> TYPE;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(Ironspine.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SIDE=SynchedEntityData.defineId(Ironspine.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> SINCE=SynchedEntityData.defineId(Ironspine.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> HEADING=SynchedEntityData.defineId(Ironspine.class,EntityDataSerializers.FLOAT);
    private UUID sender;
    private int ownerId=-1,remain=STAY,study=-1,stride;
    private Vec3 offset=Vec3.ZERO;
    private float from;
    Ironspine(EntityType<? extends Ironspine> type,Level level) {super(type,level);}
    static void register() {
        TYPE=Wildlife.animal(ID,Ironspine::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,34).add(Attributes.KNOCKBACK_RESISTANCE,.91).add(Attributes.MOVEMENT_SPEED,.075));
        Wildlife.item(DROP,Report::new);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,(byte)WATCH);
        b.define(SIDE,(byte)1);
        b.define(SINCE,0L);
        b.define(HEADING,0f);
    }
    static boolean habitat(EntityType<Ironspine> type,ServerLevelAccessor w,MobSpawnType cause,BlockPos pos,RandomSource random) {
        return CanopyFanbackGiant.allowed(cause) && LightExcavator.room(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(pos)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && LightExcavator.room(w,getBoundingBox(),this);
    }
    @Override public boolean canBeLeashed() {return false;}
    @Override public boolean isPushable() {return false;}
    @Override protected void pushEntities() {}
    @Override public boolean removeWhenFarAway(double d) {return false;}
    @Override protected boolean shouldDropLoot() {return mode()!=RELEASED && super.shouldDropLoot();}
    int mode() {return study>=0?study:entityData.get(MODE);}
    int side() {return entityData.get(SIDE);}
    boolean study() {return study>=0;}
    void preview(int form) {if(!isAddedToLevel())study=Math.clamp(form,0,3);}
    float bearing() {return entityData.get(HEADING);}
    long elapsed() {return study()?tickCount:Math.max(0,level().getGameTime()-entityData.get(SINCE));}
    private void begin(int phase) {
        stride=0;
        if(phase!=TRANSLATE && phase!=SIGNAL) {sender=null;ownerId=-1;}
        entityData.set(MODE,(byte)phase);
        entityData.set(SINCE,level().getGameTime());
    }
    private boolean canReply(Player p,double range) {
        return p.isAlive() && !p.isRemoved() && !p.isSpectator() && p.level()==level() && isAlive() && isAddedToLevel() && !isNoAi()
                && !isInvisibleTo(p) && p.distanceToSqr(this)<=range*range && CrystalSoul.clear(level(),p,getBoundingBox().getCenter());
    }
    // The model faces +Z. A positive local X rotates to (cos(yaw),0,sin(yaw)).
    Direction source() {return Direction.fromYRot(bearing()-90*side());}
    boolean addressed(Vec3 point) {
        var v=point.subtract(position());
        var d=source();
        return v.x*d.getStepX()+v.z*d.getStepZ()>=Math.max(.9,.62*v.horizontalDistance());
    }
    private boolean standingRoom(Direction side) {
        var a=position().add(2*side.getStepX(),0,2*side.getStepZ());
        return LightExcavator.room(level(),new AABB(a.x-.31,a.y,a.z-.31,a.x+.31,a.y+1.8,a.z+.31),this);
    }
    private static void tell(Player p,String key) {
        p.displayClientMessage(Component.translatable("message.miststar.ironspine."+key),true);
    }
    private void invite(Player p) {
        var side=Component.translatable("message.miststar.ironspine."+source().getName());
        p.displayClientMessage(Component.translatable("message.miststar.ironspine.reply",side),true);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if(hand!=InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty())return InteractionResult.PASS;
        if(!canReply(p,4.5))return InteractionResult.FAIL;
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(mode()==RELEASED)tell(p,"sent");
        else if(mode()==ALARM)tell(p,"alarm");
        else if(sender==null) {
            if(p.isShiftKeyDown())return InteractionResult.PASS;
            if(!level().getEntitiesOfClass(Ironspine.class,p.getBoundingBox().inflate(12),
                    other->p.getUUID().equals(other.sender)).isEmpty()) {
                tell(p,"busy");
                return InteractionResult.CONSUME;
            }
            var r=p.position().subtract(position());
            float yaw=90*Math.round((float)Math.toDegrees(Math.atan2(-r.x,r.z))/90f);
            entityData.set(HEADING,yaw);
            entityData.set(SIDE,(byte)(random.nextBoolean()?1:-1));
            if(!standingRoom(source()))entityData.set(SIDE,(byte)-side());
            if(!standingRoom(source())) {
                tell(p,"space");
                return InteractionResult.CONSUME;
            }
            from=getYRot();
            sender=p.getUUID();
            ownerId=p.getId();
            begin(TRANSLATE);
            playSound(SoundEvents.GRINDSTONE_USE,.25f,.51f);
            tell(p,"listen");
        } else if(!sender.equals(p.getUUID()) || ownerId!=p.getId())tell(p,"busy");
        else if(p.isShiftKeyDown() || mode()==SIGNAL && elapsed()>=WINDOW) {begin(WATCH);tell(p,"cancel");}
        else if(mode()==TRANSLATE)tell(p,"listen");
        else if(!addressed(p.position()))invite(p);
        else {
            p.setItemInHand(hand,new ItemStack(Wildlife.get(DROP)));
            begin(RELEASED);
            remain=FAREWELL;
            if(p instanceof ServerPlayer sp)Survey.inventory(sp);
            Wildlife.award(p,"a_slow_interview");
            playSound(SoundEvents.COPPER_BULB_TURN_ON,.55f,.75f);
            tell(p,"received");
        }
        return InteractionResult.CONSUME;
    }
    // A short measured shift in the current direction, only over a dry, supported footprint.
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if(mode()!=WATCH || stride!=0 || !onGround() || tickCount%180!=86)return;
        var step=Vec3.directionFromRotation(0,getYRot()).scale(random.nextBoolean()?.68:-.68);
        var path=getBoundingBox().expandTowards(step);
        if(!LightExcavator.room(level(),path,this) || !level().getEntities(this,path.inflate(.2),
                e->e.isAlive() && !e.isSpectator()).isEmpty())return;
        offset=step.scale(1./26);
        stride=26;
    }
    @Override public void travel(Vec3 input) {
        if(!isEffectiveAi())return;
        var d=stride>0 && mode()==WATCH && !isNoAi()?offset:Vec3.ZERO;
        if(stride>0)stride--;
        setDeltaMovement(d.x,getDeltaMovement().y,d.z);
        super.travel(Vec3.ZERO);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        boolean hit=super.hurt(source,amount);
        if(hit && !level().isClientSide && isAlive() && mode()!=RELEASED) {
            begin(ALARM);
            playSound(SoundEvents.CHAIN_HIT,.45f,.75f);
        }
        return hit;
    }
    @Override public void tick() {
        super.tick();
        if(!(level() instanceof ServerLevel w) || !isAlive() || isNoAi())return;
        if(mode()==ALARM) {
            if(elapsed()==7 || elapsed()==19)playSound(SoundEvents.CHAIN_HIT,.32f,.7f);
            if(elapsed()>=36)begin(WATCH);
        } else if(sender!=null) {
            if(!(w.getEntity(sender) instanceof ServerPlayer p) || ownerId!=p.getId() || !canReply(p,5.6))begin(WATCH);
            else if(mode()==TRANSLATE) {
                float yaw=Mth.rotLerp(Math.min(1,elapsed()/48f),from,bearing());
                setYRot(yaw);
                yBodyRot=yHeadRot=yaw;
                if(elapsed()==31)playSound(SoundEvents.GRINDSTONE_USE,.23f,.59f);
                if(elapsed()>=DELAY) {
                    begin(SIGNAL);
                    playSound(SoundEvents.NETHERITE_BLOCK_HIT,.36f,.67f);
                    invite(p);
                }
            } else if(elapsed()>=WINDOW) {begin(WATCH);tell(p,"cancel");}
            else if(elapsed()%65==0)invite(p);
        }
        if(--remain<=0) {
            if(sender==null)discard();
            else remain=1;
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Sent",mode()==RELEASED);
        tag.putInt("Stay",remain);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        begin(tag.getBoolean("Sent")?RELEASED:WATCH);
        entityData.set(HEADING,getYRot());
        int maximum=mode()==RELEASED?FAREWELL:STAY;
        remain=tag.contains("Stay")?Math.clamp(tag.getInt("Stay"),1,maximum):maximum;
    }
    /** All six inputs, including ties and weak power. Never edits the circuit. */
    static final class Report extends Item {
        Report() {super(new Item.Properties().stacksTo(1));}
        static int incoming(Level w,BlockPos pos,Direction side) {return w.getSignal(pos.relative(side),side);}
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var p=ctx.getPlayer();
            var w=ctx.getLevel();
            var q=ctx.getClickedPos();
            if(p==null || p.isSpectator() || !p.isAlive() || !w.mayInteract(p,q)
                    || !w.hasChunksAt(q.offset(-2,0,-2),q.offset(2,0,2)))return InteractionResult.FAIL;
            if(!p.isShiftKeyDown())return InteractionResult.PASS;
            if(!w.isClientSide)p.displayClientMessage(Component.translatable("message.miststar.ironspine.read",
                    incoming(w,q,Direction.EAST),incoming(w,q,Direction.WEST),incoming(w,q,Direction.SOUTH),
                    incoming(w,q,Direction.NORTH),incoming(w,q,Direction.UP),incoming(w,q,Direction.DOWN)),true);
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
