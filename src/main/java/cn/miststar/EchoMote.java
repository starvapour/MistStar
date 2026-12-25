package cn.miststar;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

final class EchoMote extends FlyingMob implements Specimen.Animated {
    static final String ID="stellar_echo_mote",DROP=ID+"_observation";
    static final int DELAY=20;
    static final float WIDTH=.625f,HEIGHT=.3125f;
    static DeferredHolder<EntityType<?>, EntityType<EchoMote>> TYPE;
    private static final DustParticleOptions MARK=new DustParticleOptions(new Vector3f(.31f,.8f,.69f),.52f);
    private static final EntityDataAccessor<Boolean> REPLYING=SynchedEntityData.defineId(EchoMote.class,EntityDataSerializers.BOOLEAN);
    private final ArrayList<Reply> replies=new ArrayList<>();
    private Vec3 drift=Vec3.ZERO;
    private int flinch,open,study=-1;
    private long waitUntil;
    private double cruise=Double.NaN;
    record Reply(UUID receiver,long start,long at,int code,Vec3 mote,Vec3 sender) {
        Vec3 point(double fraction) { return mote.lerp(sender,fraction); }
    }

    static void register() {
        TYPE=Wildlife.animal(ID,EchoMote::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.115));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    EchoMote(EntityType<? extends EchoMote> type,Level w) {super(type,w);setNoGravity(true);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {super.defineSynchedData(b);b.define(REPLYING,false);}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<80*80;}
    static boolean habitat(EntityType<EchoMote> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r) {
        if(why==MobSpawnType.NATURAL || why==MobSpawnType.CHUNK_GENERATION || !w.hasChunkAt(p)
                || w.isOutsideBuildHeight(p) || !w.getWorldBorder().isWithinBounds(p))return false;
        var b=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return w.noCollision(b) && !w.containsAnyLiquid(b);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,why,blockPosition(),random);
    }
    void preview(int form) {if(!isAddedToLevel())study=form;}
    @Override public void previewTick(int tick) {
        study=-1;
        int target=(tick/76)%2==1?8:0;
        open+=Integer.signum(target-open);
    }
    int opening() {return study>=0?(study==0?0:8):open;}
    static int code(int sender,int target,long sent) {
        return 1000+Math.floorMod(sent*17+sender*61L+target*43L,9000);
    }
    private boolean linked(ServerPlayer p) {
        if (!isAlive() || !isAddedToLevel() || p.level()!=level() || !p.isAlive() || p.isRemoved() || p.isSpectator()
                || !p.isHolding(Miststar.PDA.get()) || distanceToSqr(p)>256*256) return false;
        Vec3 from=getBoundingBox().getCenter(),to=p.getEyePosition();
        return CanopyFanbackGiant.loaded(level(),new AABB(from,to)) && level().clip(new ClipContext(from,to,
                ClipContext.Block.COLLIDER,level().dimension()==Cocoon.KEY?ClipContext.Fluid.ANY:ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
    }
    // Only a server-side terminal scan emits a code. Opening a page and collecting a sample never send one.
    void begin(ServerPlayer p,long start) {
        if (!linked(p))return;
        waitUntil=Math.max(waitUntil,start+Survey.DURATION+2);
        p.displayClientMessage(Component.translatable("message.miststar.echo_out",code(p.getId(),getId(),start)),true);
    }
    boolean respond(ServerPlayer p,long start) {
        long now=level().getGameTime();
        if (now-start<Survey.DURATION || !linked(p) || replies.size()>=64) return false;
        for(var r:replies) if(r.receiver.equals(p.getUUID()) && r.start==start)return false;
        var from=getBoundingBox().getCenter();
        var to=p.getEyePosition();
        replies.add(new Reply(p.getUUID(),start,now,code(p.getId(),getId(),start),from,to));
        entityData.set(REPLYING,true);
        return true;
    }
    Reply response(UUID sender) {
        for(var r:replies) if(r.receiver.equals(sender))return r;
        return null;
    }
    static Component message(ServerPlayer p,Reply r) {
        if (p.getOffhandItem().is(Wildlife.get(DROP)))
            return Component.translatable("message.miststar.echo_range",r.code,Math.round(r.mote.distanceTo(r.sender)));
        return Component.translatable("message.miststar.echo_back",r.code);
    }
    private void transmit(ServerLevel w) {
        long now=w.getGameTime();
        for(var it=replies.iterator();it.hasNext();) {
            var r=it.next();
            long t=now-r.at;
            if (t<0 || t>DELAY || !(w.getEntity(r.receiver) instanceof ServerPlayer p) || !linked(p)
                    || p.getEyePosition().distanceToSqr(r.sender)>2.5*2.5 || getBoundingBox().getCenter().distanceToSqr(r.mote)>1) {
                it.remove();
                continue;
            }
            if (t<DELAY) {
                if(t>=6 && t%2==0) {
                    var point=r.point((t-6)/14.);
                    w.sendParticles(p,MARK,true,point.x,point.y,point.z,1,0,0,0,0);
                }
                continue;
            }
            p.displayClientMessage(message(p,r),Survey.canShowEcho(p));
            Wildlife.award(p,"mirror_hoax");
            it.remove();
        }
        entityData.set(REPLYING,!replies.isEmpty());
    }
    @Override public void tick() {
        super.tick();
        if (level() instanceof ServerLevel w && !replies.isEmpty())transmit(w);
        open=Math.clamp(open+(entityData.get(REPLYING)?1:-1),0,8);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount))return false;
        if(!level().isClientSide) {
            var p=source.getSourcePosition();
            if (p!=null)drift=position().subtract(p).multiply(1,0,1).normalize();
            flinch=25;
            replies.clear();
            entityData.set(REPLYING,false);
        }
        return true;
    }
    boolean step(Vec3 v) {
        var box=getBoundingBox().expandTowards(v);
        if (!CanopyFanbackGiant.clear(level(),box,this))return false;
        move(MoverType.SELF,v);
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        setDeltaMovement(Vec3.ZERO);
        if (flinch==0 && (!replies.isEmpty() || waitUntil>w.getGameTime())) {
            if (!replies.isEmpty()) {
                var to=replies.getFirst().sender.subtract(position());
                setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-to.x,to.z)),21));
                setYHeadRot(getYRot());setYBodyRot(getYRot());
            }
            return;
        }
        boolean island=w.dimension()==Cocoon.KEY;
        if(!Double.isFinite(cruise) || Math.abs(cruise-getY())>3)cruise=island?68.25:getY()+.85;
        if(drift.horizontalDistanceSqr()<.001)drift=Vec3.directionFromRotation(0,getYRot());
        if (flinch==0 && tickCount%31==0)drift=drift.yRot(random.nextFloat()*1.32f-.66f);
        double speed=flinch>0?.18:.039;
        if(flinch>0)flinch--;
        if (island && position().add(drift.scale(1.25)).horizontalDistanceSqr()>26*26)
            drift=new Vec3(-getX(),0,-getZ()).normalize().yRot(.85f);
        setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-drift.x,drift.z)),12));
        setYBodyRot(getYRot());setYHeadRot(getYRot());
        double rise=Math.clamp(cruise+.24*Math.sin((tickCount+getId())*.045)-getY(),-.047,.047);
        if(!step(drift.scale(speed).add(0,rise,0))) {
            if(!step(drift.scale(speed)))drift=drift.yRot(2.29f);
        }
    }
}
