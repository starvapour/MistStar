package cn.miststar;

import net.neoforged.neoforge.common.util.TriState;
import net.minecraft.core.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

@EventBusSubscriber(modid="miststar")
public final class GlowdanceInsect extends FlyingMob implements HarvestAnimal.Target {
    static final String ID="glowdance_insect", DROP="glowdance_resin_fragment", LAMP="glowdance_resin_lamp";
    static DeferredHolder<EntityType<?>, EntityType<GlowdanceInsect>> TYPE;
    static final int REBUILD=9*HarvestTempo.MINUTE;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:moonlight_forest");
    private static final ResourceLocation SNOW=ResourceLocation.parse("miststar:snow_grove");
    private BlockPos home;
    private Vec3 aim;
    private int build=REBUILD, flee, steer;

    static void register() {
        TYPE=Wildlife.animal(ID,GlowdanceInsect::new,.46f,.36f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.18));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(LAMP,Lamp::new);
    }
    GlowdanceInsect(EntityType<? extends GlowdanceInsect> type,Level world) {
        super(type,world);
        setNoGravity(true);
    }
    @Override public float getPickRadius() { return .08f; }
    @Override public int getMaxSpawnClusterSize() { return 2; }
    @Override public boolean removeWhenFarAway(double distance) { return home==null; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (home!=null) tag.putLong("Longlight",home.asLong());
        tag.putInt("ResinTicks",build);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        home=tag.contains("Longlight")?BlockPos.of(tag.getLong("Longlight")):null;
        build=tag.contains("ResinTicks")?Math.clamp(tag.getInt("ResinTicks"),0,REBUILD):REBUILD;
    }
    private static boolean region(LevelReader w,BlockPos p) {
        var biome=w.getBiome(p);
        return biome.is(FOREST) || biome.is(SNOW);
    }
    private static boolean wood(LevelReader w,BlockPos p) {
        return w.hasChunkAt(p) && w.getBlockState(p).is(Shore.block(Grove.LIGHT+"_log"));
    }

    // 三种长明树都保留至少六段直干，树冠可向东偏移一格
    static boolean host(LevelReader w,BlockPos foot) {
        if (!wood(w,foot) || !w.getBlockState(foot.below()).is(BlockTags.DIRT)) return false;
        for (int y=1;y<=5;y++) if (!wood(w,foot.above(y))) return false;
        for (int y=7;y<=11;y++) {
            var p=foot.above(y);
            if (w.getBlockState(p).is(Shore.block(Grove.LIGHT+"_leaves"))) return true;
        }
        return false;
    }
    static BlockPos find(LevelReader w,BlockPos p) {
        for (var q:BlockPos.withinManhattan(p,3,1,3)) {
            if (!wood(w,q)) continue;
            var root=q.immutable();
            for (int i=0;i<5 && wood(w,root.below());i++) root=root.below();
            if (host(w,root)) return root;
        }
        return null;
    }
    private static boolean room(ServerLevelAccessor w,BlockPos foot) {
        return w.getEntitiesOfClass(GlowdanceInsect.class,new AABB(foot).inflate(12),Entity::isAlive).size()<4;
    }
    static boolean habitat(EntityType<GlowdanceInsect> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isEmptyBlock(p)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        if (!region(w,p)) return false;
        var root=find(w,p);
        return root!=null && room(w,root);
    }
    private void bind(ServerLevelAccessor w,BlockPos foot,boolean mature) {
        home=foot;
        build=mature && foot!=null?0:REBUILD;
        if (foot==null) return;
        for (var other:w.getEntitiesOfClass(GlowdanceInsect.class,new AABB(foot).inflate(9),
                i->i!=this && i.isAlive() && foot.equals(i.home))) {
            build=other.build;
            break;
        }
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(w,difficulty,reason,group);
        bind(w,find(w,blockPosition()),reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION);
        return result;
    }

    // 仅由玩家栽种的树成功长成时调用一次，不轮询世界中的所有长明树
    static boolean colonize(ServerLevel w,BlockPos foot) {
        if (!PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !w.hasChunksAt(foot.offset(-1,0,-1),foot.offset(1,11,1)) || !region(w,foot)
                || w.random.nextInt(8)!=0 || !host(w,foot) || !room(w,foot)) return false;
        for (var side:Direction.Plane.HORIZONTAL) {
            var p=foot.above(2).relative(side);
            if (!w.isEmptyBlock(p)) continue;
            var insect=TYPE.get().create(w);
            insect.moveTo(Vec3.atCenterOf(p));
            insect.bind(w,foot,false);
            if (w.noCollision(insect) && w.isUnobstructed(insect)) return w.addFreshEntity(insect);
        }
        return false;
    }
    private static BlockPos trunk(ServerLevel w,BlockPos log) {
        if (!wood(w,log)) return null;
        var root=log;
        for (int i=0;i<3 && wood(w,root.below());i++) root=root.below();
        return host(w,root)?root:null;
    }
    private static java.util.List<GlowdanceInsect> swarm(ServerLevel w,BlockPos root) {
        return w.getEntitiesOfClass(GlowdanceInsect.class,new AABB(root).inflate(10),
                i->i.isAlive() && root.equals(i.home));
    }
    private static int nextLamp(java.util.List<GlowdanceInsect> residents) {
        if (residents.isEmpty()) return 0;
        int ticks=REBUILD;
        for (var insect:residents) ticks=Math.min(ticks,insect.build);
        return ticks;
    }
    static int resinRemaining(ServerLevel w,BlockPos log) {
        var root=trunk(w,log);
        return root==null?0:nextLamp(swarm(w,root));
    }
    @Override public int harvestRemaining(Vec3 hit) {
        return home!=null && level() instanceof ServerLevel w?resinRemaining(w,home):0;
    }
    static boolean harvest(ServerLevel w,Player player,BlockPos log) {
        if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || !player.mayBuild() || player.isSpectator()
                || !wood(w,log) || !w.mayInteract(player,log)) return false;
        var root=trunk(w,log);
        if (root==null) {
            HarvestAnimal.notice(player,"message.miststar.harvest.glow_tree");
            return false;
        }
        var residents=swarm(w,root);
        if (residents.isEmpty()) {
            HarvestAnimal.notice(player,"message.miststar.harvest.glow_swarm");
            return false;
        }
        int ticks=nextLamp(residents);
        if (ticks>0) {
            HarvestAnimal.waiting(player,ticks,"message.miststar.harvest.glow_lamp");
            return false;
        }
        for (var insect:residents) insect.build=REBUILD;
        var lamp=new ItemStack(Wildlife.get(LAMP));
        if (!player.addItem(lamp)) player.drop(lamp,false);
        w.playSound(null,log,SoundEvents.BEEHIVE_SHEAR,SoundSource.BLOCKS,.55f,.87f);
        return true;
    }
    @SubscribeEvent(priority=EventPriority.LOW)
    public static void take(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand()!=InteractionHand.MAIN_HAND || event.getUseBlock()==TriState.FALSE
                || !(event.getLevel() instanceof ServerLevel w)) return;
        if (harvest(w,event.getEntity(),event.getPos())) {
            event.setCancellationResult(InteractionResult.CONSUME);
            event.setCanceled(true);
        }
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        flee=28;
        steer=0;
        return true;
    }
    boolean dark() { return level().getMaxLocalRawBrightness(blockPosition())<=7; }
    float pulse(float partial) {
        if (!dark() || !isAlive()) return 0;
        float a=(Math.floorMod(tickCount+getUUID().hashCode(),48)+partial)*Mth.TWO_PI/48;
        float wave=Math.max(0,Mth.sin(a));
        return wave*wave;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (home!=null && tickCount%40==0 && (distanceToSqr(home.getCenter())>81
                || level().hasChunkAt(home) && !host(level(),home))) {
            home=null;
            build=REBUILD;
            steer=0;
        }
        if (home==null && tickCount%100==0 && level() instanceof ServerLevel w) {
            var foot=find(w,blockPosition());
            if (foot!=null) bind(w,foot,false);
        }
        if (home!=null && build>0 && level().hasChunkAt(home)) build--;
        if (flee>0) flee--;
        if (--steer>0 && !horizontalCollision && !verticalCollision) return;
        steer=20+random.nextInt(24);
        Vec3 start=position();
        var origin=home==null?start:home.getCenter();
        double range=home==null?2.4:flee>0?4.0:dark()?2.8:1.2;
        for (int i=0;i<6;i++) {
            double a=random.nextDouble()*2*Math.PI;
            double y=home==null?random.nextDouble()*2-1:1.1+random.nextDouble()*2.9;
            var goal=origin.add(Math.cos(a)*range,y,Math.sin(a)*range);
            var pos=BlockPos.containing(goal);
            if (!level().hasChunkAt(pos) || !level().isEmptyBlock(pos)) continue;
            if (level().clip(new ClipContext(start,goal,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS) {
                aim=goal;
                return;
            }
        }
        aim=null;
    }
    void gather(Vec3 light) {
        if (flee>0) return;
        aim=light;
        steer=21;
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || isInWater()) { super.travel(input); return; }
        var desired=aim==null?Vec3.ZERO:aim.subtract(position());
        double speed=flee>0?.19:dark()?.10:.055;
        if (desired.lengthSqr()>speed*speed) desired=desired.normalize().scale(speed);
        var v=getDeltaMovement().lerp(desired,.24);
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        if (v.horizontalDistanceSqr()>.00001) {
            setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
            yHeadRot=yBodyRot=getYRot();
        }
    }

    private static final class Lamp extends Item {
        private static final DustParticleOptions GLOW=new DustParticleOptions(new Vector3f(1,.70f,.28f),.42f);
        Lamp() { super(new Properties().durability(14400)); }
        @Override public void inventoryTick(ItemStack stack,Level w,Entity owner,int slot,boolean selected) {
            if (!(owner instanceof Player player)) return;
            boolean main=player.getMainHandItem()==stack;
            if (!main && player.getOffhandItem()!=stack) return;
            if (w.isClientSide) {
                if (w.getGameTime()%4!=0) return;
                var at=player.getEyePosition().add(player.getLookAngle().scale(.57)).add(0,-.26,0);
                var side=Vec3.directionFromRotation(0,player.getYRot()+90).scale((main==(player.getMainArm()==HumanoidArm.RIGHT))?.22:-.22);
                at=at.add(side);
                w.addParticle(GLOW,at.x,at.y,at.z,0,0,0);
            } else if (!player.isCreative() && w.getGameTime()%120==0) {
                stack.hurtAndBreak(1,player,main?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            }
        }
    }
}
