package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/** The far side of this contact stays inside the cold enclosure. */
final class OceanStarFolk extends FlyingMob {
    static final String ID="ocean_star_folk",DROP="ocean_star_gesture_sheet";
    static final float WIDTH=1.9375f,HEIGHT=1.8125f;
    static final int LIFETIME=3600,FAREWELL=64;
    static DeferredHolder<EntityType<?>, EntityType<OceanStarFolk>> TYPE;
    private static final EntityDataAccessor<Integer> VIEW=SynchedEntityData.defineId(OceanStarFolk.class,EntityDataSerializers.INT);
    static final int PAUSE=10,SHOW=68,LIFT=1,DENY=2;
    private int remaining=LIFETIME,study=-1,bearing,elapsed,first,round;
    private java.util.UUID watcher;
    static void register() {
        TYPE=Wildlife.animal(ID,OceanStarFolk::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.01));
        Wildlife.item(DROP,GestureSheet::new);
    }
    OceanStarFolk(EntityType<? extends OceanStarFolk> type,Level w) {
        super(type,w);
        setNoGravity(true);
        setSilent(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(VIEW,0);
    }
    static boolean habitat(EntityType<OceanStarFolk> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,box,null)
                && w.getEntitiesOfClass(LivingEntity.class,box,Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override protected boolean canRide(Entity other) { return false; }
    @Override protected boolean canAddPassenger(Entity other) { return false; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean dampensVibrations() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override protected boolean shouldDropLoot() { return !recorded() && super.shouldDropLoot(); }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<64*64; }
    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("OceanStarVisit",remaining);
        tag.putBoolean("OceanStarGift",recorded());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        boolean given=tag.getBoolean("OceanStarGift");
        int limit=given?FAREWELL:LIFETIME;
        remaining=tag.contains("OceanStarVisit")?Math.clamp(tag.getInt("OceanStarVisit"),1,limit):limit;
        cancel();
        sync(given);
    }

    boolean recorded(){return (entityData.get(VIEW)&1)!=0;}
    boolean tracking(){return watcher!=null;}
    int sector(){return study<0?(entityData.get(VIEW)>>1)&31:0;}
    int phase(){return study<0?(entityData.get(VIEW)>>6)&15:study;}
    int beat(){
        if(phase()==6)return study<0?(entityData.get(VIEW)>>10)&15:Math.floorMod(tickCount/3,12);
        return Math.floorMod(tickCount/5,12);
    }
    void preview(int form){if(!isAddedToLevel())study=form==4?5:form==5?6:form;}
    private int next(){return round==0?first:3-first;}
    private int pose(boolean done){
        if(done)return remaining>32?3:remaining>28?4:remaining>24?5:6;
        if(!tracking() || elapsed<PAUSE)return 0;
        if(elapsed<PAUSE+8)return (next()==LIFT?7:9)+(elapsed-PAUSE)/4;
        return next();
    }
    private void sync(boolean done){
        int frame=done && remaining<=24?(24-remaining)/2:0;
        entityData.set(VIEW,(frame<<10)|(pose(done)<<6)|(bearing<<1)|(done?1:0));
    }
    private void cancel(){watcher=null;round=elapsed=0;}
    private boolean visible(Player p){
        return p.isAlive() && !p.isSpectator() && p.level()==level() && distanceToSqr(p)<=12.25
                && Math.abs(p.getY()-getY())<=1.95 && p.hasLineOfSight(this)
                && !p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)
                && !p.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS);
    }
    private void face(Player p){
        bearing=Math.floorMod((int)Math.round(Math.atan2(p.getX()-getX(),p.getZ()-getZ())*16/Math.PI),32);
    }
    private static Component text(String key){return Component.translatable("message.miststar.ocean_star_folk."+key);}
    private void finishRound(ServerPlayer p){
        if(++round==1){
            elapsed=0;
            sync(false);
            p.displayClientMessage(text("other"),true);
            return;
        }
        cancel();
        remaining=FAREWELL;
        sync(true);
        Survey.inventory(p);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(DROP)));
        Survey.inventory(p);
        Wildlife.award(p,"silent_answer");
        p.displayClientMessage(text("gift"),true);
    }
    @Override public void tick(){
        super.tick();
        if(isAlive() && level() instanceof ServerLevel w)advance(w);
    }
    void advance(ServerLevel w){
        if(--remaining<=0){discard();return;}
        if(tracking()){
            if(!(w.getPlayerByUUID(watcher) instanceof ServerPlayer p) || !visible(p) || !p.getMainHandItem().isEmpty()){
                cancel();
            }else{
                face(p);
                if(++elapsed>=PAUSE+SHOW){
                    if(next()==DENY)finishRound(p);
                    else {
                        p.displayClientMessage(text("miss"),true);
                        cancel();
                    }
                }
            }
        } else if(!recorded() && tickCount%16==0){
            var p=w.getNearestPlayer(getX(),getY(),getZ(),3.5,false);
            if(p!=null && visible(p))face(p);
        }
        sync(recorded());
    }
    @Override public InteractionResult mobInteract(Player who,InteractionHand hand){
        if(hand!=InteractionHand.MAIN_HAND || !isAlive() || recorded() || !visible(who))return InteractionResult.PASS;
        if(!who.getItemInHand(hand).isEmpty())return super.mobInteract(who,hand);
        if(!(who instanceof ServerPlayer p))return InteractionResult.SUCCESS;
        if(!tracking()){
            if(remaining<2*(PAUSE+SHOW)+1)p.displayClientMessage(text("leaving"),true);
            else{
                watcher=p.getUUID();
                first=random.nextBoolean()?LIFT:DENY;
                elapsed=round=0;
                face(p);
                sync(false);
                p.displayClientMessage(text("begin"),true);
            }
        }else if(!watcher.equals(p.getUUID()))p.displayClientMessage(text("busy"),true);
        else if(elapsed>=PAUSE+8){
            if(next()==LIFT)finishRound(p);
            else{
                p.displayClientMessage(text("refused"),true);
                cancel();
                sync(false);
            }
        }
        return InteractionResult.CONSUME;
    }

    // A single, short-lived hand sign above the holder. Visible shapes differ even without colour.
    static final class GestureSheet extends Item {
        GestureSheet(){super(new Item.Properties().stacksTo(1));}
        @Override public void appendHoverText(ItemStack s,TooltipContext c,java.util.List<Component> lines,TooltipFlag f){
            lines.add(text("hint"));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand){
            var stack=p.getItemInHand(hand);
            if(p.isSpectator() || p.isInvisible() || !p.isAlive() || p.getCooldowns().isOnCooldown(this))
                return InteractionResultHolder.pass(stack);
            if(level instanceof ServerLevel w){
                boolean no=p.isShiftKeyDown();
                var color=no?new org.joml.Vector3f(1f,.56f,.2f):new org.joml.Vector3f(.21f,.91f,.93f);
                var dust=new net.minecraft.core.particles.DustParticleOptions(color,.79f);
                var axis=Vec3.directionFromRotation(0,p.getYRot()-90);
                var center=p.position().add(0,p.getBbHeight()+.54,0);
                for(int j=-5;j<=5;j++){
                    var point=center.add(axis.scale(j*.081));
                    double y=no?.071*j:.09*(Math.abs(j+2)-3);
                    w.sendParticles(dust,point.x,point.y+y,point.z,1,0,0,0,0);
                    if(no && j!=0)w.sendParticles(dust,point.x,point.y-y,point.z,1,0,0,0,0);
                }
                p.getCooldowns().addCooldown(this,24);
            }
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
    }
}
