package cn.miststar;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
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

/** An anonymous vacuum organism on the far side of a rift. No local body or transfer of control. */
final class RingworldOrb extends FlyingMob {
    static final String ID="ringworld_orb", DROP="landing_glint";
    static final float WIDTH=1.875f, HEIGHT=1.9375f;
    static final int QUIET=0, BERTH=1, FLYBY=2, LAND=3, LIFE=3600;
    static DeferredHolder<EntityType<?>, EntityType<RingworldOrb>> TYPE;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(RingworldOrb.class,EntityDataSerializers.INT);
    private int remaining=LIFE, study=-1, timeout, stable;
    private BlockPos berth,landing;
    private UUID reader;
    private int flightFrame;
    int frame() {
        if(studying())return Math.floorMod(tickCount,OrbMotion.CYCLE);
        return mode()==FLYBY?flightFrame:Math.floorMod(tickCount,OrbMotion.CYCLE);
    }
    private boolean taken;
    static void register() {
        TYPE=Wildlife.animal(ID,RingworldOrb::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.01).add(Attributes.KNOCKBACK_RESISTANCE,1));
        Wildlife.item(DROP,LandingGlint::new);
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if (event.getEntity() instanceof RingworldOrb v && (!CanopyFanbackGiant.allowed(event.getSpawnType())
                    || !room(v.level(),v.getBoundingBox(),v))) event.setSpawnCancelled(true);
        });
    }
    RingworldOrb(EntityType<? extends RingworldOrb> type,Level w) {super(type,w);setNoGravity(true);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {super.defineSynchedData(b);b.define(MODE,QUIET);}
    static boolean room(LevelReader w,AABB bounds,Entity self) {
        return ShimmerMoteColony.air(w,bounds,self) && (!(w instanceof Level l) ||
                l.getEntities(self,bounds,e->e instanceof LivingEntity && e.isAlive() && !e.isSpectator()).isEmpty());
    }
    static boolean habitat(EntityType<RingworldOrb> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        return CanopyFanbackGiant.allowed(why) && room(w,type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {return super.checkSpawnObstruction(w) && room(w,getBoundingBox(),this);}
    @Override protected int decreaseAirSupply(int air){return air;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean isPushedByFluid(){return false;}
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType type){return false;}
    @Override protected void pushEntities(){}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean removeWhenFarAway(double d){return false;}
    @Override protected MovementEmission getMovementEmission(){return MovementEmission.NONE;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<48*48;}
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect){return false;}
    @Override protected boolean shouldDropLoot(){return !taken && super.shouldDropLoot();}
    @Override public void travel(Vec3 input){setDeltaMovement(Vec3.ZERO);}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("GlintTaken",taken);
        tag.putInt("ContactTime",remaining);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        taken=tag.getBoolean("GlintTaken");
        int max=taken?60:LIFE;
        remaining=tag.contains("ContactTime")?Math.clamp(tag.getInt("ContactTime"),1,max):max;
        release();
    }
    boolean recorded(){return taken;}
    int mode(){return study<0?entityData.get(MODE):study;}
    void preview(int form){if(!isAddedToLevel())study=Math.clamp(form,0,3);}
    boolean studying(){return study>=0;}
    private void release() {
        reader=null;
        timeout=stable=0;
        berth=landing=null;
        entityData.set(MODE,QUIET);
    }
    private static Component msg(String s,Object... args) {
        return Component.translatable("message.miststar.ringworld_orb."+s,args);
    }
    private boolean valid(Player p) {
        return p!=null && p.level()==level() && p.isAlive() && !p.isRemoved() && !p.isSpectator()
                && !p.isPassenger() && p.distanceToSqr(this)<=64 && p.hasLineOfSight(this);
    }
    private static boolean loaded(Level w,BlockPos q) {
        return !w.isOutsideBuildHeight(q) && w.getWorldBorder().isWithinBounds(q) && w.hasChunkAt(q);
    }
    static boolean clear(Player p,BlockPos feet) {
        var w=p.level();
        var box=p.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(feet));
        if(!loaded(w,feet.below()) || !loaded(w,feet.above())
                || !w.getBlockState(feet.below()).isFaceSturdy(w,feet.below(),Direction.UP)
                || !ShimmerMoteColony.air(w,box,p))return false;
        return w.getEntities(p,box,e->e instanceof LivingEntity && e.isAlive() && !e.isSpectator()).isEmpty();
    }
    // A local exercise on one continuous surface. Never tell a traveller to cross the sea.
    private boolean lane(ServerPlayer p,BlockPos start,Direction dir) {
        var w=p.serverLevel();
        for(int n=0;n<=3;n++) {
            var q=start.relative(dir,n);
            if(!clear(p,q) || w.dimension()==Cocoon.KEY && !Cocoon.island(q.getX(),q.getZ())
                    || !w.getBlockState(q.below()).is(w.getBlockState(start.below()).getBlock())
                    || !w.isEmptyBlock(q) || !w.isEmptyBlock(q.above()))return false;
        }
        return true;
    }
    BlockPos destination(){return landing;}
    private Direction direction;
    private boolean assign(ServerPlayer p) {
        var start=p.blockPosition();
        var d=p.getDirection();
        for(var side:new Direction[]{d.getClockWise(),d.getCounterClockWise(),d.getOpposite(),d}) {
            if(!lane(p,start,side))continue;
            direction=side;
            berth=start;
            landing=start.relative(side,3);
            return true;
        }
        return false;
    }
    private static final DustParticleOptions GREEN=new DustParticleOptions(new org.joml.Vector3f(.33f,.92f,.29f),.84f);
    private static final DustParticleOptions AMBER=new DustParticleOptions(new org.joml.Vector3f(.98f,.41f,.17f),.95f);
    private static void signal(ServerPlayer p,BlockPos q,boolean arrived) {
        var center=Vec3.atBottomCenterOf(q);
        for(int i=0;i<8;i++) {
            double angle=i*Math.PI/4;
            double radius=arrived?.43:(i%2==0?.64:.34);
            p.serverLevel().sendParticles(p,arrived?AMBER:GREEN,false,
                    center.x+radius*Math.cos(angle),center.y+.12+.08*(i%2),center.z+radius*Math.sin(angle),1,0,0,0,0);
        }
    }
    private void show(ServerPlayer p) {
        if(mode()==BERTH) {
            p.displayClientMessage(msg("berth"),true);
            signal(p,berth,false);
        } else if (mode()==LAND) {
            p.displayClientMessage(msg("land",landing.getX(),landing.getY(),landing.getZ()),true);
            signal(p,landing,true);
        }
    }
    @Override public void tick() {
        super.tick();
        if(level().isClientSide)flightFrame=mode()==FLYBY?Math.min(19,flightFrame+1):0;
        else if(isAlive() && !studying())advance();
    }
    void advance() {
        if(--remaining<=0){release();discard();return;}
        if(reader==null)return;
        if(!(level().getPlayerByUUID(reader) instanceof ServerPlayer p) || !valid(p) || --timeout<=0){release();return;}
        if(timeout%10==0 && !lane(p,berth,direction)) {
            p.displayClientMessage(msg("blocked"),true);release();return;
        }
        if(mode()==FLYBY) {
            if(++stable>=20){stable=0;entityData.set(MODE,LAND);show(p);}
            return;
        }
        var target=mode()==BERTH?berth:landing;
        if(timeout%20==0)show(p);
        boolean onPoint=p.onGround() && p.blockPosition().equals(target) && p.getDeltaMovement().horizontalDistanceSqr()<.0025;
        if(!onPoint){stable=0;return;}
        if(++stable<20)return;
        if(!lane(p,berth,direction)){p.displayClientMessage(msg("blocked"),true);release();return;}
        stable=0;
        if(mode()==BERTH) {
            entityData.set(MODE,FLYBY);
            p.displayClientMessage(msg("wait"),true);
        } else {
            if(!p.getMainHandItem().isEmpty()){p.displayClientMessage(msg("free"),true);return;}
            taken=true;
            release();
            remaining=60;
            Survey.inventory(p);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(DROP)));
            Survey.inventory(p);
            Wildlife.award(p,"follow_the_gas");
            p.displayClientMessage(msg("done"),true);
        }
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if(hand!=InteractionHand.MAIN_HAND || !isAlive() || !player.getMainHandItem().isEmpty()
                || !valid(player) || player.distanceToSqr(this)>16)return InteractionResult.PASS;
        if(!(player instanceof ServerPlayer p))return InteractionResult.SUCCESS;
        if(taken)p.displayClientMessage(msg("closed"),true);
        else if(reader!=null){
            if(reader.equals(p.getUUID()))p.displayClientMessage(msg("active"),true);
            else p.displayClientMessage(msg("busy"),true);
        } else if(remaining<100)p.displayClientMessage(msg("fading"),true);
        else if(!p.onGround() || !assign(p))p.displayClientMessage(msg("blocked"),true);
        else {
            reader=p.getUUID();
            timeout=600;
            entityData.set(MODE,BERTH);
            show(p);
        }
        return InteractionResult.CONSUME;
    }

    /** Pure geometry check on top of a visible block. Not a safety or damage prediction. */
    static final class LandingGlint extends Item {
        LandingGlint(){super(new Item.Properties().stacksTo(1));}
        static BlockPos aim(ServerPlayer p) {
            var eye=p.getEyePosition();
            var end=eye.add(p.getLookAngle().scale(12));
            var w=p.serverLevel();
            var lower=BlockPos.containing(Math.min(eye.x,end.x),Math.min(eye.y,end.y),Math.min(eye.z,end.z));
            var upper=BlockPos.containing(Math.max(eye.x,end.x),Math.max(eye.y,end.y),Math.max(eye.z,end.z));
            if(!w.hasChunksAt(lower,upper))return null;
            var hit=w.clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,p));
            return hit.getType()==HitResult.Type.BLOCK && hit.getDirection()==Direction.UP ?hit.getBlockPos().above():null;
        }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player user,InteractionHand hand) {
            if(user instanceof ServerPlayer p && !p.isSpectator() && !p.getCooldowns().isOnCooldown(this)) {
                var q=aim(p);
                if(q==null)p.displayClientMessage(msg("aim"),true);
                else if(clear(p,q)){
                    signal(p,q,true);
                    p.displayClientMessage(msg("open",q.getX(),q.getY(),q.getZ()),true);
                } else p.displayClientMessage(msg("tight"),true);
                p.getCooldowns().addCooldown(this,12);
            }
            return InteractionResultHolder.sidedSuccess(user.getItemInHand(hand),w.isClientSide);
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag){
            lines.add(msg("hint"));
        }
    }
}
