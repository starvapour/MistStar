package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class SpringDrake extends WaterAnimal implements HarvestAnimal.Target {
    @Override public int harvestRemaining(Vec3 hit) { return recovery; }

    static final String ID="spring_drake", DROP=ID+"_hide";
    static DeferredHolder<EntityType<?>, EntityType<SpringDrake>> TYPE;
    private static final ResourceLocation CAVERN=ResourceLocation.parse("miststar:deep_caverns");
    private BlockPos vent;
    private Vec3 heading=Vec3.ZERO;
    private Player visitor;
    private int recovery,shy,circle,rest,search;
    private double bearing;

    static void register() {
        TYPE=Wildlife.animal(ID,SpringDrake::new,.84f,.56f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,18));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    SpringDrake(EntityType<? extends SpringDrake> type,Level level) { super(type,level); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(2.7); }
    private static boolean magma(LevelAccessor w,BlockPos p) {
        return w.hasChunkAt(p) && w.getBlockState(p).is(Blocks.MAGMA_BLOCK) && w.isWaterAt(p.above()) && w.isWaterAt(p.above(2))
                && !w.getBiome(p.above()).is(DrapeWorm.ABYSS);
    }
    static boolean active(LevelAccessor w,BlockPos p) {
        return HydrothermalVent.active(w,p) || magma(w,p);
    }
    private static boolean connected(LevelAccessor w,BlockPos p,BlockPos q) {
        // 不把相邻密闭洞室中的热泉当成可达水路
        var from=Vec3.atCenterOf(p);
        var delta=Vec3.atCenterOf(q.above(2)).subtract(from);
        int steps=(int)Math.ceil(delta.length()*2);
        for (int i=1;i<steps;i++) {
            var sample=BlockPos.containing(from.add(delta.scale((double)i/steps)));
            if (!w.hasChunkAt(sample) || !w.isWaterAt(sample) || !w.getBlockState(sample).getCollisionShape(w,sample).isEmpty()) return false;
        }
        return true;
    }
    static BlockPos nearest(LevelAccessor w,BlockPos p,int radius) {
        if (!w.hasChunkAt(p)) return null;
        if (w.getBiome(p).is(DrapeWorm.ABYSS)) {
            // 开放水域每列至多有一个露出海床的泉口，无须逐层检查
            BlockPos best=null;
            int limit=Integer.MAX_VALUE;
            for (var column:BlockPos.withinManhattan(p,radius,0,radius)) {
                if (!HydrothermalVent.interior(column) || !w.hasChunkAt(column)) continue;
                var q=w.getHeightmapPos(HydrothermalVent.floor(w),column).below();
                int depth=p.getY()-q.getY();
                if (depth<1 || depth>5 || p.distManhattan(q)>=limit) continue;
                if (HydrothermalVent.active(w,q) && connected(w,p,q)) {
                    best=q;
                    limit=p.distManhattan(q);
                }
            }
            return best;
        }
        for (var q:BlockPos.withinManhattan(p,radius,5,radius))
            if (q.getY()<p.getY() && magma(w,q) && connected(w,p,q)) return q.immutable();
        return null;
    }
    static boolean habitat(EntityType<SpringDrake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p) || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        var biome=w.getBiome(p);
        if (!biome.is(DrapeWorm.ABYSS) && !(biome.is(CAVERN) && !w.canSeeSkyFromBelowWater(p))) return false;
        return nearest(w,p,4)!=null
                && w.getEntitiesOfClass(SpringDrake.class,new AABB(p).inflate(24),Entity::isAlive).isEmpty();
    }
    boolean circling() { return visitor!=null; }
    BlockPos homeVent() { return vent; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SampleRecovery",recovery);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        recovery=tag.getInt("SampleRecovery");
    }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && recovery>0) recovery--;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var tool=player.getItemInHand(hand);
        if (!tool.is(Items.SHEARS) || !isAlive()) return super.mobInteract(player,hand);
        if (recovery>0) {
            HarvestAnimal.waiting(player,recovery,"message.miststar.harvest.animal.spring");
            return super.mobInteract(player,hand);
        }
        if (!isInWater()) return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            recovery=HarvestAnimal.SPRING_SKIN.duration(random);
            spawnAtLocation(Wildlife.get(DROP));
            tool.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            playSound(SoundEvents.SHEEP_SHEAR,.45f,1.15f);
            Wildlife.award(player,"gentle_probe");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && !level().isClientSide) {
            visitor=null;
            shy=40;
            rest=180;
            var from=source.getSourcePosition();
            heading=from==null?getLookAngle().reverse():position().subtract(from).normalize();
        }
        return true;
    }
    private static boolean lamp(ItemStack stack) {
        return stack.getItem() instanceof BlockItem b && b.getBlock().defaultBlockState().getLightEmission()>=10;
    }
    private void inspect(ServerLevel w) {
        for (var p:w.players()) {
            if (p.isSpectator() || !p.isInWater() || distanceToSqr(p)>36 || !hasLineOfSight(p)) continue;
            if (!lamp(p.getMainHandItem()) && !lamp(p.getOffhandItem())) continue;
            visitor=p;
            bearing=Math.atan2(getZ()-p.getZ(),getX()-p.getX());
            circle=100;
            rest=300;
            break;
        }
    }
    private Vec3 goal(ServerLevel w) {
        if (vent!=null && (!active(w,vent) || vent.distSqr(blockPosition())>24*24)) {
            vent=null;
            search=0;
        }
        if (vent==null && --search<=0) {
            vent=nearest(w,blockPosition(),7);
            search=80;
        }
        if (visitor!=null && (!visitor.isAlive() || visitor.level()!=w || visitor.isSpectator() || !visitor.isInWater()
                || distanceToSqr(visitor)>100 || !hasLineOfSight(visitor) || circle<=0)) visitor=null;
        if (vent==null) { visitor=null; return null; }
        // 黑烟只从已加载的水下热泉上升，不给整个群系加雾
        if (tickCount%5==0) {
            for (int i=1;i<=4 && w.isWaterAt(vent.above(i));i++)
                w.sendParticles(ParticleTypes.SQUID_INK,vent.getX()+.5,vent.getY()+i+.32,vent.getZ()+.5,4,.11*i,.24,.11*i,.016);
        }
        if (visitor==null && rest==0 && tickCount%10==0) inspect(w);
        if (visitor!=null) {
            double a=bearing+(100-circle--)*Math.PI/50;
            return visitor.position().add(Math.cos(a)*1.85,.6,Math.sin(a)*1.85);
        }
        double angle=tickCount*.036;
        return Vec3.atCenterOf(vent.above(2)).add(.63*Math.cos(angle),.18*Math.cos(angle*2),.63*Math.sin(angle));
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        var w=(ServerLevel)level();
        if (rest>0) rest--;
        double speed=.075;
        if (shy>0) {
            shy--;
            speed=.18;
        } else {
            var target=goal(w);
            if (target!=null) {
                var delta=target.subtract(position());
                speed=Math.min(visitor==null?.105:.175,delta.length()*.28);
                heading=delta.normalize();
            } else if (tickCount%45==0 || heading.lengthSqr()<.001)
                heading=Vec3.directionFromRotation(random.nextFloat()*42-21,random.nextFloat()*360);
        }
        var ahead=BlockPos.containing(position().add(heading.scale(.85)));
        if (horizontalCollision || verticalCollision || !w.hasChunkAt(ahead) || !w.isWaterAt(ahead)
                || !w.getBlockState(ahead).getCollisionShape(w,ahead).isEmpty()) heading=heading.reverse();
        var v=getDeltaMovement().lerp(heading.scale(speed),.38);
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        if (v.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yHeadRot=yBodyRot=getYRot();
        setXRot((float)-Math.toDegrees(Math.atan2(v.y,v.horizontalDistance())));
    }
}
