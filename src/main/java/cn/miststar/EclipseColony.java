package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class EclipseColony extends FlyingMob {
    static final int WIDTH=48, HEIGHT=28;
    static final int MARGIN=WIDTH/2+2;
    private final ColonyDeck deck=new ColonyDeck(this);
    static final String ID="eclipse_colony", PLATE="eclipse_bee_sky_hive_plate";
    static final ResourceLocation ISLES=ResourceLocation.parse("miststar:star_isles");
    private boolean populated,awakened;
    private int cruise;
    private float bearing;
    private double altitude;

    EclipseColony(EntityType<? extends EclipseColony> type,Level w) {
        super(type,w);
        setNoGravity(true);
        bearing=random.nextFloat()*360;
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public void onAddedToLevel() {
        super.onAddedToLevel();
        deck.track(0);
    }
    @Override public void onRemovedFromLevel() {
        deck.forget();
        super.onRemovedFromLevel();
    }
    @Override public void tick() {
        super.tick();
        deck.tick(0);
    }
    void carry(LivingEntity walker,Vec3 old) { deck.carry(walker,old,0,0); }
    void alignDeck() { deck.align(0); }
    Vec3 contact(Vec3 from) { return deck.contact(from); }
    @Override public boolean canBeLeashed() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean removeWhenFarAway(double d) { return !isVehicle() && d>64*64; }
    @Override public boolean shouldRenderAtSqrDistance(double dist) { return dist<256*256; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(4); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Workers",populated);
        tag.putBoolean("Emerged",awakened);
        tag.putFloat("Course",bearing);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        populated=tag.getBoolean("Workers");
        awakened=tag.getBoolean("Emerged");
        bearing=tag.getFloat("Course");
    }
    @SubscribeEvent
    public static void migrate(PlayerTickEvent.Post event) {
        var p=event.getEntity();
        if (!(p.level() instanceof ServerLevel w) || p.isSpectator() || !p.isAlive()
                || p.tickCount%800!=0 || !PlanetEcology.nativeWorld(w) || w.random.nextInt(5)!=0) return;
        var q=p.blockPosition().offset(w.random.nextInt(81)-40,0,w.random.nextInt(81)-40);
        arrive(w,q);
    }
    static boolean arrive(ServerLevel w,BlockPos q) {
        if (!PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !loaded(w,q)) return false;
        var surface=w.getBiome(q.atY(192));
        if (!surface.is(ISLES) && !surface.is(PlanetEcology.NUCLEAR_WASTELAND)) return false;
        var ground=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,q);
        var base=ground.above(surface.is(ISLES)?36:14);
        if (w.isOutsideBuildHeight(base.above(HEIGHT+3))
                || !w.getEntitiesOfClass(EclipseColony.class,new AABB(base).inflate(192,160,192),Entity::isAlive).isEmpty()) return false;
        var hive=Wildlife.HIVE.get().create(w);
        hive.moveTo(Vec3.atBottomCenterOf(base));
        return w.noCollision(hive) && w.addFreshEntity(hive);
    }

    static boolean loaded(ServerLevel w,BlockPos p) {
        return w.hasChunksAt(p.offset(-MARGIN,0,-MARGIN),p.offset(MARGIN,0,MARGIN));
    }

    private void releaseWorkers(ServerLevel w) {
        populated=true;
        if (!w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        int slots=4-w.getEntitiesOfClass(EclipseBee.class,getBoundingBox().inflate(36),Entity::isAlive).size();
        for (int i=0;i<3 && slots>0;i++) {
            double a=i*Math.PI*2/3;
            var pos=position().add(18*Math.cos(a),5,18*Math.sin(a));
            if (!w.hasChunkAt(BlockPos.containing(pos))) continue;
            var swarm=Wildlife.ECLIPSE.get().create(w);
            swarm.moveTo(pos);
            swarm.bind(this,i);
            if (w.noCollision(swarm) && w.addFreshEntity(swarm)) slots--;
        }
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (level() instanceof ServerLevel w && src.getEntity() instanceof LivingEntity attacker)
            for (var worker:w.getEntitiesOfClass(EclipseBee.class,getBoundingBox().inflate(28)))
                if (worker.belongsTo(this)) worker.provoke(attacker);
        return true;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (stack.is(Items.AMETHYST_SHARD) && getHealth()<getMaxHealth()) {
            if (!level().isClientSide) {
                stack.consume(1,player);
                heal(8);
                playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.8f,.6f);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!stack.is(Wildlife.get("charged_mist")) || isVehicle() || !isAlive() || falling())
            return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            if (!player.startRiding(this)) return InteractionResult.FAIL;
            Wildlife.award(player,"cloud_passage");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override protected void removePassenger(Entity e) {
        super.removePassenger(e);
        if (e instanceof Player player && !level().isClientSide)
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,400,0,true,false,true));
    }
    boolean falling() { return getHealth()<=getMaxHealth()*.2f; }
    @Override protected Vec3 getPassengerAttachmentPoint(Entity rider,EntityDimensions size,float scale) {
        // 原版摆放乘客时会再减去乘客自身的坐姿挂点，补偿后脚底恰在巢冠上方
        return super.getPassengerAttachmentPoint(rider,size,scale).add(rider.getVehicleAttachmentPoint(this));
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (!populated) releaseWorkers(w);
        if (--cruise<=0) {
            cruise=40;
            var p=blockPosition();
            int floor=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
            boolean wasteland=w.getBiome(p.atY(192)).is(PlanetEcology.NUCLEAR_WASTELAND);
            altitude=Math.min(w.getMaxBuildHeight()-HEIGHT-3,Math.max(floor,w.getSeaLevel())+(wasteland?14:38));
            if (wasteland && !awakened && !falling() && getY()-floor<26
                    && w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING))
                awakened=TendrilButterfly.emerge(w,p.atY(floor))>0;
            if (horizontalCollision || random.nextInt(16)==0) bearing+=horizontalCollision?135:random.nextFloat()*32-16;
        }
        var course=Vec3.directionFromRotation(0,bearing);
        double speed=falling()?.025:.084;
        var step=course.scale(speed).add(0,falling()?-.29:Math.clamp((altitude-getY())*.035,-.13,.13),0);
        var next=BlockPos.containing(position().add(course.scale(2)));
        if (!loaded(w,next)) { bearing+=180; step=new Vec3(0,step.y,0); }
        setDeltaMovement(step);
        move(MoverType.SELF,step);
        if (falling() && (onGround() || isInWater() || verticalCollision)) {
            playSound(SoundEvents.GENERIC_EXPLODE.value(),1.3f,.6f);
            hurt(damageSources().generic(),getMaxHealth());
        }
    }
}
