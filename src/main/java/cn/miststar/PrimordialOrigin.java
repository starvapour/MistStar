package cn.miststar;

import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Ch. 343–347. One tangible echo of the first carbon-based Tianyuan. Only its record can leave. */
final class PrimordialOrigin extends PathfinderMob {
    static final String ID="primordial_origin",DROP="primordial_trace";
    static final float WIDTH=1.875f, HEIGHT=1.375f;
    static final int REST=0, EYES=1, LINK=2, RECORDED=3, SHY=4, FOCUS=30, TOUCH=50, WINDOW=260;
    static DeferredHolder<EntityType<?>, EntityType<PrimordialOrigin>> TYPE;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(PrimordialOrigin.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> SINCE=SynchedEntityData.defineId(PrimordialOrigin.class,EntityDataSerializers.LONG);
    private int preview=-1,partner=-1,stay=3600;
    private UUID observer;
    private long deadline;
    PrimordialOrigin(EntityType<? extends PrimordialOrigin> type,Level world){super(type,world);}
    static void register() {
        TYPE=Wildlife.animal(ID,PrimordialOrigin::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,16).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,.12));
        Wildlife.item(DROP,Trace::new);
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if(event.getEntity() instanceof PrimordialOrigin m && (!CanopyFanbackGiant.allowed(event.getSpawnType())
                    || !LightExcavator.room(m.level(),m.getBoundingBox(),m)
                    || !(m.level() instanceof ServerLevel server) || !alone(server,m.blockPosition()))) event.setSpawnCancelled(true);
        });
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,(byte)REST);
        b.define(SINCE,0L);
    }
    static boolean alone(ServerLevelAccessor w,BlockPos pos) {
        return w.getEntitiesOfClass(PrimordialOrigin.class,new AABB(pos).inflate(64),Entity::isAlive).isEmpty();
    }
    static boolean habitat(EntityType<PrimordialOrigin> t,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource random) {
        return CanopyFanbackGiant.allowed(why) && LightExcavator.room(w,t.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null)
                && alone(w,p);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor server && habitat(TYPE.get(),server,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {return LightExcavator.room(w,getBoundingBox(),this);}
    @Override public boolean isPushable(){return false;}
    @Override protected void pushEntities(){}
    @Override public boolean canBeLeashed(){return false;}
    @Override protected boolean canRide(Entity e){return false;}
    @Override protected boolean canAddPassenger(Entity e){return false;}
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override protected boolean shouldDropLoot(){return mode()!=RECORDED && super.shouldDropLoot();}
    void preview(int n){if(!isAddedToLevel())preview=Math.clamp(n,0,2);}
    int mode(){return preview>=0?preview:entityData.get(MODE);}
    long elapsed(){return preview>=0?76:Math.max(0,level().getGameTime()-entityData.get(SINCE));}
    private void begin(int next) {
        if(next!=EYES && next!=LINK){observer=null;partner=-1;}
        entityData.set(MODE,(byte)next);
        entityData.set(SINCE,level().getGameTime());
    }
    private boolean near(Player p) {
        return p!=null && p.isAlive() && !p.isRemoved() && !p.isSpectator() && p.level()==level()
                && !isInvisibleTo(p) && distanceToSqr(p)<=16 && CrystalSoul.clear(level(),p,getBoundingBox().getCenter());
    }
    private static net.minecraft.network.chat.MutableComponent note(String key,Object... args) {
        return Component.translatable("message.miststar.primordial_origin."+key,args);
    }
    private void face(Player p) {
        var diff=p.position().subtract(position());
        float angle=(float)Math.toDegrees(Math.atan2(-diff.x,diff.z));
        setYRot(Mth.rotLerp(.2f,getYRot(),angle));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }
    private String answer(ServerPlayer p) {
        if(mode()==RECORDED)return "done";
        if(mode()==SHY)return "shy";
        if(observer!=null && (!observer.equals(p.getUUID()) || partner!=p.getId()))return "busy";
        if(!p.getOffhandItem().isEmpty())return "empty";
        if(!LightExcavator.room(level(),getBoundingBox(),this))return "ground";
        if(mode()==REST) {
            observer=p.getUUID();partner=p.getId();deadline=level().getGameTime()+WINDOW;
            begin(EYES);return "focus";
        }
        if(level().getGameTime()>=deadline){begin(REST);return "cancel";}
        if(mode()==EYES) {
            if(!p.isShiftKeyDown() || elapsed()<FOCUS)return "focus";
            begin(LINK);return "link";
        }
        if(mode()!=LINK || elapsed()<TOUCH || p.isShiftKeyDown())return "link";
        begin(RECORDED);
        stay=66;
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(DROP)));
        Survey.inventory(p);
        Wildlife.award(p,"remembered_forms");
        p.playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.42f,1.18f);
        return "gift";
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if(hand!=InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty())return InteractionResult.PASS;
        if(!isAlive() || isNoAi() || !near(p))return InteractionResult.FAIL;
        if(p instanceof ServerPlayer sp)p.displayClientMessage(note(answer(sp)),true);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        boolean hit=super.hurt(src,amount);
        if(hit && !level().isClientSide && isAlive() && mode()!=RECORDED)begin(SHY);
        return hit;
    }
    @Override public void tick() {
        super.tick();
        if(!(level() instanceof ServerLevel w) || !isAlive() || isNoAi())return;
        if(tickCount%20==1 && !w.getEntitiesOfClass(PrimordialOrigin.class,getBoundingBox().inflate(64),
                e->e.isAlive() && e.getId()<getId()).isEmpty()){discard();return;}
        if(observer!=null) {
            var p=w.getPlayerByUUID(observer);
            if(!near(p) || p.getId()!=partner || w.getGameTime()>=deadline || !LightExcavator.room(w,getBoundingBox(),this)){
                if(p!=null && p.getId()==partner)p.displayClientMessage(note("cancel"),true);
                begin(REST);
            }else face(p);
        }else if(mode()==SHY && elapsed()>=60)begin(REST);
        else if(mode()==REST && tickCount%3==0){
            var p=w.getNearestPlayer(this,4);
            if(near(p))face(p);
        }
        if(--stay<=0 && observer==null)discard();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("TraceTaken",mode()==RECORDED);
        tag.putInt("RemainingEcho",stay);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        begin(tag.getBoolean("TraceTaken")?RECORDED:REST);
        int limit=mode()==RECORDED?66:3600;
        stay=tag.contains("RemainingEcho")?Math.clamp(tag.getInt("RemainingEcho"),1,limit):limit;
    }
    static final class Trace extends Item {
        Trace(){super(new Properties().stacksTo(1));}
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> list,TooltipFlag flags) {
            super.appendHoverText(stack,context,list,flags);
            list.add(note("tip").withStyle(ChatFormatting.GRAY));
        }
        static Component read(Level w,BlockPos face) {
            return note("read",w.getBrightness(LightLayer.SKY,face),w.getBrightness(LightLayer.BLOCK,face));
        }
        @Override public InteractionResult useOn(UseOnContext c) {
            var p=c.getPlayer();
            var w=c.getLevel();
            var at=c.getClickedPos();
            var face=at.relative(c.getClickedFace());
            if(p==null || p.isSpectator() || !p.canInteractWithBlock(at,0) || !w.mayInteract(p,at)
                    || w.isOutsideBuildHeight(face) || !w.hasChunkAt(face) || !w.getWorldBorder().isWithinBounds(face))return InteractionResult.FAIL;
            if(!w.isClientSide)p.displayClientMessage(read(w,face),true);
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
