package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.ItemTags;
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
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** A gravity-adapted civilian from the homeworld. A single broad target changes hands. */
final class Trifocal extends PathfinderMob {
    static final String ID="trifocal_folk",DROP="trifocal_ruler";
    static final float WIDTH=1.625f,HEIGHT=1.9375f;
    static final int STILL=0,LEFT=1,RIGHT=2,GIFT=3,WALK=4,RETREAT=5,FOCUS=30;
    static DeferredHolder<EntityType<?>, EntityType<Trifocal>> TYPE;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(Trifocal.class,EntityDataSerializers.INT);
    private int study=-1,remaining,steady,retreat,gift;
    private UUID reader;
    private ItemStack targetBoard=ItemStack.EMPTY;
    private boolean second,taken;
    private Vec3 course=Vec3.ZERO;

    static void register() {
        TYPE=Wildlife.animal(ID,Trifocal::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,24).add(Attributes.MOVEMENT_SPEED,.11));
        Wildlife.item(DROP,Ruler::new);
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if(event.getEntity() instanceof Trifocal t && (!CanopyFanbackGiant.allowed(event.getSpawnType())
                    || !room(t.level(),t.getBoundingBox(),t))) event.setSpawnCancelled(true);
        });
    }
    Trifocal(EntityType<? extends Trifocal> type,Level w){super(type,w);setPersistenceRequired();}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(MODE,STILL);}
    static boolean room(LevelReader w,AABB box,Entity self) {
        if (!ShimmerMoteColony.air(w,box,self))return false;
        var low=BlockPos.containing(box.minX,box.minY-.04,box.minZ);
        var high=BlockPos.containing(Math.nextDown(box.maxX),box.minY-.04,Math.nextDown(box.maxZ));
        for(var b:BlockPos.betweenClosed(low,high)) {
            if (w instanceof Level l && l.dimension()==Cocoon.KEY && !Cocoon.island(b.getX(),b.getZ())) return false;
            if (w.isOutsideBuildHeight(b) || !w.getBlockState(b).isFaceSturdy(w,b,Direction.UP))return false;
        }
        return !(w instanceof Level l) || l.getEntities(self,box,e->e instanceof LivingEntity && e.isAlive() && !e.isSpectator()).isEmpty();
    }
    static boolean habitat(EntityType<Trifocal> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        return CanopyFanbackGiant.allowed(why) && room(w,type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){return super.checkSpawnObstruction(w) && room(w,getBoundingBox(),this);}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override protected boolean shouldDropLoot(){return !taken && super.shouldDropLoot();}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);tag.putBoolean("RulerTaken",taken);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        taken=tag.getBoolean("RulerTaken");cancel();retreat=gift=0;course=Vec3.ZERO;
    }
    int mode(){return study<0?entityData.get(MODE):study;}
    boolean recorded(){return taken;}
    boolean studying(){return study>=0;}
    void preview(int form){if (!isAddedToLevel())study=Math.clamp(form,0,5);}
    private static Component msg(String s,Object... args){return Component.translatable("message.miststar.trifocal_folk."+s,args);}
    private void cancel() {
        reader=null;targetBoard=ItemStack.EMPTY;second=false;remaining=steady=0;
        entityData.set(MODE,STILL);
    }
    private void face(Vec3 delta) {
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
    }
    private void hold(int state) {
        entityData.set(MODE,state);
        setDeltaMovement(0,getDeltaMovement().y,0);
    }
    private boolean near(Player p) {
        if(p==null || !p.isAlive() || p.isSpectator() || p.isRemoved() || p.level()!=level() || !isAlive()
                || !onGround() || isPassenger() || !p.hasLineOfSight(this) || distanceToSqr(p)>16)return false;
        var d=position().subtract(p.position()).multiply(1,0,1);
        return d.lengthSqr()>=1.21 && d.normalize().dot(p.getLookAngle())>.42;
    }
    private static int side(Player p,boolean off) {
        boolean right=p.getMainArm()==HumanoidArm.RIGHT;
        return right!=off?RIGHT:LEFT;
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if(hand!=InteractionHand.MAIN_HAND || !isAlive() || player.isSpectator() || player.level()!=level()
                || distanceToSqr(player)>16 || !player.hasLineOfSight(this))return InteractionResult.PASS;
        var board=player.getMainHandItem();
        if(!board.isEmpty() && !board.is(ItemTags.PLANKS))return super.mobInteract(player,hand);
        if(!(player instanceof ServerPlayer p))return InteractionResult.SUCCESS;
        String code;
        if(taken)code="finished";
        else if(reader!=null)code=reader.equals(p.getUUID())?(second?"swap":"hold"):"busy";
        else if(retreat>0 || !near(p))code="near";
        else if(board.isEmpty() || !p.getOffhandItem().isEmpty())code="board";
        else {
            targetBoard=board.copy();
            reader=p.getUUID();
            remaining=400;
            face(p.position().subtract(position()));
            hold(side(p,false));
            code="hold";
        }
        p.displayClientMessage(msg(code),true);
        return InteractionResult.CONSUME;
    }
    void track(Player viewer) {
        if(reader==null || !reader.equals(viewer.getUUID()))return;
        if(!(viewer instanceof ServerPlayer p) || !near(p) || --remaining<=0){cancel();return;}
        var main=p.getMainHandItem();
        var off=p.getOffhandItem();
        boolean before=off.isEmpty() && ItemStack.isSameItemSameComponents(main,targetBoard);
        boolean after=main.isEmpty() && ItemStack.isSameItemSameComponents(off,targetBoard);
        if(!(before||after)) {p.displayClientMessage(msg("lost"),true);cancel();return;}
        face(p.position().subtract(position()));
        hold(side(p,after));
        if(second!=after){
            steady=0;
            if(remaining%50==0)p.displayClientMessage(msg(second?"swap":"early"),true);
            return;
        }
        if(++steady<FOCUS)return;
        if(!second){
            second=true;
            steady=0;
            p.displayClientMessage(msg("swap"),true);
            return;
        }
        taken=true;
        cancel();
        gift=40;
        hold(GIFT);
        Survey.inventory(p);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(DROP)));
        Survey.inventory(p);
        Wildlife.award(p,"third_eye");
        p.displayClientMessage(msg("thanks"),true);
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if(!super.hurt(src,amount))return false;
        if(!level().isClientSide && isAlive()) {
            cancel();gift=0;retreat=60;
            Vec3 from=src.getSourcePosition();
            if(from!=null)course=position().subtract(from).multiply(1,0,1).normalize();
        }
        return true;
    }
    boolean clearStep(Vec3 v){return room(level(),getBoundingBox().expandTowards(v),this);}
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if(!onGround() || isPassenger()){cancel();gift=0;return;}
        if(gift>0){gift--;hold(GIFT);return;}
        if(reader!=null){
            var p=level().getPlayerByUUID(reader);
            if(p==null)cancel();else track(p);
            return;
        }
        if(course.horizontalDistanceSqr()<.001)course=Vec3.directionFromRotation(0,getYRot());
        boolean alarm=retreat>0;
        if(alarm)retreat--;
        else {
            if((tickCount+getId())%220>=82){hold(STILL);return;}
            if((tickCount+getId())%68==0)course=course.yRot(random.nextFloat()*1.8f-.9f);
        }
        double speed=alarm?.054:.023;
        if(!clearStep(course.scale(speed*3))) {
            course=course.yRot(2.23f);hold(STILL);return;
        }
        face(course);
        entityData.set(MODE,alarm?RETREAT:WALK);
        setDeltaMovement(course.scale(speed).add(0,getDeltaMovement().y,0));
    }

    /** Measure only continuous surface runs. Ignore orientation and other state differences. */
    static final class Ruler extends Item {
        Ruler(){super(new Item.Properties().stacksTo(1));}
        static int span(Level w,BlockPos pos,Direction front,Direction axis) {
            var block=w.getBlockState(pos).getBlock();
            int count=1;
            for(var step:new Direction[]{axis,axis.getOpposite()})for(int n=1;n<=8;n++){
                BlockPos q=pos.relative(step,n),outside=q.relative(front);
                if(w.isOutsideBuildHeight(q) || w.isOutsideBuildHeight(outside) || !w.hasChunkAt(q) || !w.hasChunkAt(outside)
                        || !w.getWorldBorder().isWithinBounds(q) || !w.getWorldBorder().isWithinBounds(outside)
                        || !w.getBlockState(q).is(block) || !w.isEmptyBlock(outside))break;
                count++;
            }
            return count;
        }
        @Override public InteractionResult useOn(UseOnContext c) {
            var w=c.getLevel();
            if(c.getPlayer() instanceof ServerPlayer p && !p.isSpectator() && !p.getCooldowns().isOnCooldown(this)) {
                var pos=c.getClickedPos();
                var side=c.getClickedFace();
                if(!w.hasChunkAt(pos) || !w.hasChunkAt(pos.relative(side)) || w.isEmptyBlock(pos)
                        || !w.isEmptyBlock(pos.relative(side)))p.displayClientMessage(msg("covered"),true);
                else {
                    boolean flat=side.getAxis()==Direction.Axis.Y;
                    var x=side.getAxis()==Direction.Axis.X?Direction.SOUTH:Direction.EAST;
                    var y=flat?Direction.SOUTH:Direction.UP;
                    p.displayClientMessage(msg(flat?"floor":"wall",w.getBlockState(pos).getBlock().getName(),
                            span(w,pos,side,x),span(w,pos,side,y)),true);
                }
                p.getCooldowns().addCooldown(this,5);
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag){
            lines.add(msg("hint"));
        }
    }
}
