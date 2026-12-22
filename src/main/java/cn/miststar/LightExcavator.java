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
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Ch. 1358/1372–81. A remotely controlled shell. Its light figure stays tethered. */
final class LightExcavator extends PathfinderMob {
    static final String ID="light_excavator",DROP="reconstructed_abyss_metal";
    static final float WIDTH=4.9375f,HEIGHT=4.9375f;
    static final int DURATION=4800,HOLD=12,READY=60,FADE=45;
    static DeferredHolder<EntityType<?>, EntityType<LightExcavator>> TYPE;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(LightExcavator.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(LightExcavator.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> HEADING=SynchedEntityData.defineId(LightExcavator.class,EntityDataSerializers.FLOAT);
    private UUID viewer;
    private int actor=-1,focus,remaining=DURATION,preview=-1,step;
    private Vec3 stride=Vec3.ZERO;

    static void register() {
        TYPE=Wildlife.animal(ID,LightExcavator::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,24).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,.07));
        Wildlife.item(DROP,Metal::new);
    }
    LightExcavator(EntityType<? extends LightExcavator> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,(byte)0);
        b.define(START,0L);
        b.define(HEADING,0f);
    }
    static boolean habitat(EntityType<LightExcavator> t,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r) {
        return CanopyFanbackGiant.allowed(why) && room(w,t.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    static boolean room(LevelReader w,AABB box,Entity exclude) {
        if(!ShimmerMoteColony.air(w,box,exclude)) return false;
        var a=BlockPos.containing(box.minX,box.minY-.01,box.minZ);
        var b=BlockPos.containing(Math.nextDown(box.maxX),box.minY-.01,Math.nextDown(box.maxZ));
        for(var q:BlockPos.betweenClosed(a,b)) if(!w.getBlockState(q).isFaceSturdy(w,q,Direction.UP)) return false;
        return true;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {return room(w,getBoundingBox(),this);}
    @Override public boolean isPushable() {return false;}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected void pushEntities() {}
    @Override public boolean removeWhenFarAway(double d) {return false;}
    @Override protected boolean shouldDropLoot() {return mode()!=3 && super.shouldDropLoot();}
    @Override public AABB getBoundingBoxForCulling() {return getBoundingBox().inflate(2.5*getScale());}
    // One heavy step away from a close visitor. Check the whole swept footprint before moving.
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if(mode()!=0 || step>0 || !onGround() || tickCount%120!=1)return;
        var p=level().getNearestPlayer(this,3.35);
        if(p==null || p.isSpectator())return;
        var dir=position().subtract(p.position()).multiply(1,0,1).normalize();
        var box=getBoundingBox().expandTowards(dir);
        if(dir.lengthSqr()<.9 || !room(level(),box,this)
                || !level().getEntities(this,box,e->e!=p && e.isAlive() && !e.isSpectator()).isEmpty())return;
        face(p);
        stride=dir.scale(.05);
        step=20;
    }
    @Override public void travel(Vec3 input) {
        if(!isEffectiveAi())return;
        var v=step>0 && mode()==0 && !isNoAi()?stride:Vec3.ZERO;
        if(step>0)step--;
        setDeltaMovement(v.x,getDeltaMovement().y,v.z);
        super.travel(Vec3.ZERO);
    }
    int mode() {return preview>=0?preview:entityData.get(MODE);}
    boolean study() {return preview>=0;}
    void preview(int index) {if(!isAddedToLevel())preview=Math.clamp(index,0,2);}
    float heading() {return entityData.get(HEADING);}
    long elapsed() {return study()?90:level().getGameTime()-entityData.get(START);}
    private void begin(int mode) {
        entityData.set(START,level().getGameTime());
        entityData.set(MODE,(byte)mode);
        focus=step=0;
        if(mode==0 || mode==3) {viewer=null;actor=-1;}
    }
    private void face(Player p) {
        var delta=p.position().subtract(position());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        setYRot(yaw);
        yBodyRot=yHeadRot=yaw;
        entityData.set(HEADING,yaw);
    }
    Vec3 image() {
        return position().add(new Vec3(1.65,3.08,3.18).scale(getScale()).yRot((float)-Math.toRadians(heading())));
    }
    private boolean close(Player p,double range) {
        return !isNoAi() && isAlive() && isAddedToLevel() && p.isAlive() && !p.isRemoved() && !p.isSpectator()
                && p.level()==level() && !isInvisibleTo(p) && p.distanceToSqr(this)<=range*range
                && CrystalSoul.clear(level(),p,getBoundingBox().getCenter());
    }
    private boolean window(Player p) {
        var point=image();
        var box=AABB.ofSize(point,1.55*getScale(),3.4*getScale(),1.55*getScale());
        return ShimmerMoteColony.air(level(),box,this) && CrystalSoul.clear(level(),p,point)
                && level().clip(new ClipContext(getEyePosition(),point,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this)).getType()==HitResult.Type.MISS;
    }
    private static void tell(Player p,String k) {
        p.displayClientMessage(Component.translatable("message.miststar.light_excavator."+k),true);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if(hand!=InteractionHand.MAIN_HAND || !p.getItemInHand(hand).isEmpty())return InteractionResult.PASS;
        if(!close(p,5.5))return InteractionResult.FAIL;
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(mode()==3) {tell(p,"end");return InteractionResult.CONSUME;}
        if(viewer!=null) {
            if(!viewer.equals(p.getUUID()) || actor!=p.getId())tell(p,"busy");
            else if(p.isShiftKeyDown()) {begin(0);tell(p,"cancel");}
            else if(mode()==2 && elapsed()>=READY) {
                p.setItemInHand(hand,new ItemStack(Wildlife.get(DROP)));
                begin(3);
                remaining=FADE;
                if(p instanceof ServerPlayer sp)Survey.inventory(sp);
                Wildlife.award(p,"second_light");
                tell(p,"gift");
            } else tell(p,mode()==1?"look":"wait");
            return InteractionResult.CONSUME;
        }
        if(p.isShiftKeyDown())return InteractionResult.PASS;
        if(!level().getEntitiesOfClass(LightExcavator.class,p.getBoundingBox().inflate(17),
                m->p.getUUID().equals(m.viewer)).isEmpty()) {tell(p,"busy");return InteractionResult.FAIL;}
        face(p);
        if(!window(p)) {tell(p,"blocked");return InteractionResult.FAIL;}
        viewer=p.getUUID();
        actor=p.getId();
        begin(1);
        playSound(SoundEvents.AMETHYST_BLOCK_RESONATE,.45f,.55f);
        tell(p,"look");
        return InteractionResult.CONSUME;
    }
    @Override public void tick() {
        super.tick();
        if(!(level() instanceof ServerLevel w) || !isAlive() || isNoAi())return;
        if(viewer!=null) {
            if(!(w.getEntity(viewer) instanceof ServerPlayer p) || actor!=p.getId() || !close(p,7.5))begin(0);
            else if(elapsed()>=320 || !p.getMainHandItem().isEmpty()) {begin(0);tell(p,"cancel");}
            else if(mode()==1 && elapsed()>=25) {
                if(p.getLookAngle().dot(image().subtract(p.getEyePosition()).normalize())<.981 || !window(p))focus=0;
                else if(++focus>=HOLD) {begin(2);playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.5f,.81f);tell(p,"wait");}
                if(mode()==1 && elapsed()%80==0)tell(p,"look");
            } else if(mode()==2 && elapsed()>=READY && (elapsed()-READY)%70==0) {
                if(elapsed()==READY)playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.5f,1.21f);
                tell(p,"take");
            }
        }
        if(--remaining<=0) {
            if(mode()==3)discard();
            else if(viewer==null)hurt(w.damageSources().genericKill(),Float.MAX_VALUE);
            else remaining=1;
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("VisitLeft",remaining);
        tag.putBoolean("Transferred",mode()==3);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        begin(tag.getBoolean("Transferred")?3:0);
        int limit=mode()==3?FADE:DURATION;
        remaining=tag.contains("VisitLeft")?Math.clamp(tag.getInt("VisitLeft"),1,limit):limit;
    }
    /** The plates are fitted cold, never melted. */
    static final class Metal extends Item {
        Metal() {super(new Item.Properties().fireResistant());}
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var p=ctx.getPlayer();
            var w=ctx.getLevel();
            var pos=ctx.getClickedPos();
            if(p==null || !p.isShiftKeyDown() || p.isSpectator())return InteractionResult.PASS;
            var old=w.getBlockState(pos);
            var next=old.is(Blocks.DAMAGED_ANVIL)?Blocks.CHIPPED_ANVIL:old.is(Blocks.CHIPPED_ANVIL)?Blocks.ANVIL:null;
            if(next==null)return InteractionResult.PASS;
            if(!w.mayInteract(p,pos) || !p.mayUseItemAt(pos,ctx.getClickedFace(),ctx.getItemInHand()))return InteractionResult.FAIL;
            if(!w.isClientSide) {
                var replacement=next.defaultBlockState().setValue(AnvilBlock.FACING,old.getValue(AnvilBlock.FACING));
                if(!w.setBlockAndUpdate(pos,replacement))return InteractionResult.FAIL;
                ctx.getItemInHand().consume(1,p);
                w.playSound(null,pos,SoundEvents.ANVIL_USE,SoundSource.BLOCKS,.55f,1.15f);
                tell(p,"mend");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
