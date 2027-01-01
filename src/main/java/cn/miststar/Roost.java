package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Roost extends WaterAnimal implements HarvestAnimal.Target {
    static final int WIDTH=54, HEIGHT=8, DRAFT=6;
    static final float UNIT=.75f, RISE=.5f;
    static final double PAD=.16*RISE;
    private static final EntityDataAccessor<Integer> FLAGS =
            SynchedEntityData.defineId(Roost.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FLOWERS=SynchedEntityData.defineId(Roost.class,EntityDataSerializers.INT);
    static final java.util.List<Vec3> BLOOMS=java.util.List.of(new Vec3(-3.3,0,2.85),new Vec3(.6,0,-3.9),new Vec3(4.5,0,2.85));
    private static final int FULL=(1<<BLOOMS.size())-1;
    private final int[] regrow=new int[BLOOMS.size()];
    private boolean stormNearby;
    private int sounding, gulp, station;
    private double course;
    private int turn;
    private boolean colony, wildColony;
    private int driftWait=100, driftTicks;
    private double driftStep;

    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("RootedBlooms",entityData.get(FLOWERS)>>BLOOMS.size());
        tag.putIntArray("BloomTimers",regrow.clone());
        if (colony) tag.putBoolean("PendingColony",true);
        if (wildColony) tag.putBoolean("WildColony",true);
        tag.putDouble("RoostCourse",course);
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var timers=tag.getIntArray("BloomTimers");
        int mask=0;
        for (int i=0;i<regrow.length;i++) {
            regrow[i]=i<timers.length ? timers[i] : tag.getInt("BloomRegrow");
            if (regrow[i]<=0) mask|=1<<i;
        }
        entityData.set(FLOWERS,mask|((tag.getInt("RootedBlooms")&FULL&~mask)<<BLOOMS.size()));
        colony=tag.getBoolean("PendingColony");
        wildColony=tag.getBoolean("WildColony");
        if (tag.contains("RoostCourse")) course=tag.getDouble("RoostCourse");
    }

    Roost(EntityType<? extends Roost> type, Level level) {
        super(type,level);
        setNoGravity(true);
        course=random.nextDouble()*Math.PI*2;
    }

    private final RoostSurface.Back back=new RoostSurface.Back(this);

    @Override public void onAddedToLevel() {
        super.onAddedToLevel();
        back.track(yBodyRot);
    }

    @Override public void onRemovedFromLevel() {
        back.forget();
        super.onRemovedFromLevel();
    }


    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && entityData.get(FLOWERS)!=FULL) wakeBlooms();
        // 客户端的生物身体控制器会额外平滑转向，背部要和同步的航向一致
        yBodyRot=getYRot();
        back.tick(yBodyRot);
    }

    void carry(LivingEntity walker,Vec3 old,float heading) {
        back.carry(walker,old,heading,yBodyRot);
    }

    void alignDeck() { back.align(yBodyRot); }

    @Override public AABB getBoundingBoxForCulling() {
        return back.extent();
    }

    @Override protected void pushEntities() {}

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH,260).add(Attributes.MOVEMENT_SPEED,.04)
                .add(Attributes.KNOCKBACK_RESISTANCE,1);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FLOWERS,FULL);
        builder.define(FLAGS,0);
    }
    boolean resting() { return (entityData.get(FLAGS)&1)!=0; }
    boolean calling() { return (entityData.get(FLAGS)&2)!=0; }
    boolean supplying() { return (entityData.get(FLAGS)&4)!=0; }
    boolean feeding() { return (entityData.get(FLAGS)&8)!=0; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override protected void handleAirSupply(int air) { setAirSupply(getMaxAirSupply()); }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean removeWhenFarAway(double distance) { return distance>16384; }

    // 背面高出水面两格，仅采样已加载的完整水柱和边界
    static boolean openSea(LevelAccessor level, BlockPos base) {
        if (!level.hasChunksAt(base.offset(-32,0,-32),base.offset(32,0,32))) return false;
        for (int x=-24;x<=24;x+=8) for (int z=-32;z<=32;z+=8) {
            if (Math.abs(z)>=24 && Math.abs(x)>16 || Math.abs(z)==32 && Math.abs(x)>8) continue;
            var p=base.offset(x,0,z);
            if (!level.hasChunkAt(p) || !level.isWaterAt(p) || !level.isWaterAt(p.below(3))
                    || !level.isWaterAt(p.above(DRAFT-1)) || !level.isEmptyBlock(p.above(DRAFT))) return false;
        }
        return true;
    }

    static boolean natural(ServerLevelAccessor world,BlockPos pos) {
        return pos.getY()==world.getSeaLevel()-DRAFT && openSea(world,pos)
                && world.getEntitiesOfClass(Roost.class,new AABB(pos).inflate(96)).isEmpty();
    }

    static boolean summon(ServerPlayer player, BlockPos water) {
        ServerLevel world=player.serverLevel();
        if (!world.isWaterAt(water)) return false;
        var forward=Vec3.directionFromRotation(0,player.getYRot());
        var p=BlockPos.containing(Vec3.atCenterOf(water).add(forward.scale(36)));
        if (!world.hasChunkAt(p)) return false;
        var base=world.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,p).below(DRAFT);
        if (!world.mayInteract(player,base) || !openSea(world,base)) return false;
        var mob=Wildlife.ROOST.get().create(world);
        mob.moveTo(base,0,0);
        if (!world.noCollision(mob) || !world.getEntitiesOfClass(Roost.class,mob.getBoundingBox()).isEmpty()) return false;
        mob.colony=true;
        return world.addFreshEntity(mob);
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor world, DifficultyInstance difficulty,
            MobSpawnType reason,SpawnGroupData data) {
        var result=super.finalizeSpawn(world,difficulty,reason,data);
        if (reason==MobSpawnType.SPAWN_EGG || reason==MobSpawnType.DISPENSER) {
            var base=world.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,blockPosition()).below(DRAFT);
            if (openSea(world,base)) setPos(getX(),base.getY(),getZ());
        }
        wildColony=reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION;
        colony=wildColony || reason==MobSpawnType.SPAWN_EGG;
        return result;
    }

    int bloomTone(int index) { return Math.floorMod(getUUID().hashCode()+5L*index,Shore.Bloom.COLORS); }
    boolean blooms(int index) { return (entityData.get(FLOWERS)&(1<<index))!=0; }

    private Vec3 flowerCenter(int index) {
        return deck().add(0,RoostGeometry.bob(this,0),0).add(BLOOMS.get(index).yRot((float)Math.toRadians(-getYRot())));
    }

    // 剪过的花位射线落在下方背甲。只认命中的这一丛，不借用相邻花位的计时。
    @Override public int harvestRemaining(Vec3 hit) {
        if (hit==null) return 0;
        for (int i=0;i<regrow.length;i++) {
            if (regrow[i]<=0) continue;
            var center=flowerCenter(i);
            if (Math.abs(hit.x-center.x)<=.75 && Math.abs(hit.z-center.z)<=.75
                    && Math.abs(hit.y-center.y)<=1.25) return regrow[i];
        }
        return 0;
    }

    boolean rooted(int index) { return (entityData.get(FLOWERS)&(1<<(index+BLOOMS.size())))!=0; }

    private void root(int index,int delay) {
        regrow[index]=delay;
        int flag=1<<index;
        entityData.set(FLOWERS,(entityData.get(FLOWERS)&~flag)|(flag<<BLOOMS.size()));
    }

    // 低位是花，高位是同槽附背的休眠颗粒，剪掉的空花位仍按原时间恢复
    void wakeBlooms() {
        for (int i=0;i<regrow.length;i++) {
            if (regrow[i]<=0) continue;
            if (rooted(i)) {
                var p=BlockPos.containing(flowerCenter(i).add(0,.06,0));
                if (!level().hasChunkAt(p) || level().isWaterAt(p)) continue;
            }
            if (--regrow[i]==0) {
                int flag=1<<i;
                entityData.set(FLOWERS,(entityData.get(FLOWERS)&~(flag<<BLOOMS.size()))|flag);
            }
        }
    }

    private void bloomWait(Player player,int index,BlockPos at,String key) {
        if (!(level() instanceof ServerLevel world) || !world.hasChunkAt(at) || !world.mayInteract(player,at)) return;
        if (rooted(index) && world.isWaterAt(at)) key="message.miststar.harvest.bloom_water";
        HarvestAnimal.waiting(player,regrow[index],key);
    }

    private net.minecraft.world.InteractionResult collectSeed(Player player,
            net.minecraft.world.item.ItemStack tool,boolean plant) {
        var pass=net.minecraft.world.InteractionResult.PASS;
        if (!player.mayBuild() || player.isSpectator()) return pass;
        int index=aimedBloom(player);
        if (index<0 || plant && blooms(index)) return pass;
        var center=flowerCenter(index);
        var at=BlockPos.containing(center.add(0,.06,0));
        if (!level().hasChunkAt(at) || !level().mayInteract(player,at)) return pass;
        if (plant ? rooted(index) : !blooms(index)) {
            bloomWait(player,index,at,plant?"message.miststar.harvest.bloom_rooted":"message.miststar.harvest.bloom_seed");
            return pass;
        }
        if (level() instanceof ServerLevel world) {
            if (plant) {
                root(index,(regrow[index]+1)/2);
                tool.consume(1,player);
            } else {
                if (world.isWaterAt(at)) {
                    HarvestAnimal.notice(player,"message.miststar.harvest.bloom_water");
                    return pass;
                }
                if (!BloomSeed.release(world,center)) return pass;
                root(index,HarvestTempo.Cycle.SOFT.duration(world)/2);
                player.getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(Wildlife.get(BloomSeed.SHELL)));
            }
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
    }

    private int aimedBloom(Player player) {
        var eye=player.getEyePosition();
        var end=eye.add(player.getLookAngle().scale(player.entityInteractionRange()));
        int selected=-1;
        double nearest=Double.MAX_VALUE;
        // 已剪过的花位也挡住准星，避免再次点击时误剪后方的花
        for (int i=0;i<BLOOMS.size();i++) {
            var center=flowerCenter(i);
            var box=new AABB(center.add(-.5,0,-.5),center.add(.5,1,.5));
            var hit=box.clip(eye,end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get())<nearest) {
                nearest=eye.distanceToSqr(hit.get());
                selected=i;
            }
        }
        return selected;
    }

    @Override public net.minecraft.world.InteractionResult mobInteract(Player player,net.minecraft.world.InteractionHand hand) {
        var tool=player.getItemInHand(hand);
        if (tool.is(Wildlife.get(BloomSeed.SHELL))) return collectSeed(player,tool,true);
        if (hand==net.minecraft.world.InteractionHand.MAIN_HAND && tool.isEmpty() && player.getOffhandItem().isEmpty())
            return collectSeed(player,tool,false);
        int flower=tool.is(net.minecraft.world.item.Items.SHEARS) ? aimedBloom(player) : -1;
        if (flower>=0 && !blooms(flower) && player.mayBuild() && !player.isSpectator())
            bloomWait(player,flower,BlockPos.containing(flowerCenter(flower).add(0,.06,0)),"message.miststar.harvest.bloom_shears");
        if (flower<0 || !blooms(flower))
            return super.mobInteract(player,hand);
        if (level() instanceof ServerLevel world) {
            regrow[flower]=HarvestTempo.Cycle.SOFT.duration(world)/2;
            entityData.set(FLOWERS,entityData.get(FLOWERS)&~(1<<flower));
            tool.hurtAndBreak(1,player,hand==net.minecraft.world.InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.getInventory().placeItemBackInInventory(Shore.Bloom.flower(bloomTone(flower)));
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
    }

    Vec3 deck() { return position().add(0,HEIGHT,0); }

    void supply(SeaCrow bird) {
        if (bird.position().distanceToSqr(deck())>.36 || !bird.isAlive()) return;
        station=12;
        if (bird.refuel(this)) {
            bird.playSound(WildSound.REFILL.sound(),.55f,1.18f);
            if (level() instanceof ServerLevel world)
                for (var player:world.players()) if (player.distanceToSqr(bird)<24*24 && player.hasLineOfSight(bird))
                    Wildlife.award(player,"ocean_stopover");
        }
    }

    void supply(Wildlife.Auk bird) {
        if (bird.position().distanceToSqr(deck())>4 || bird.isBaby()) return;
        station=12;
        if (bird.replenish()) {
            bird.playSound(WildSound.REFILL.sound(),.65F,1);
            if (level() instanceof ServerLevel world) {
                world.sendParticles(ParticleTypes.CLOUD,bird.getX(),bird.getY()+.1,bird.getZ(),4,.16,.1,.16,.015);
                for (var player : world.players()) if (player.distanceToSqr(bird)<32*32)
                    Wildlife.award(player,"harbour");
            }
        }
    }

    @Override public void travel(Vec3 ignored) {
        if (!isEffectiveAi()) return;
        move(MoverType.SELF,getDeltaMovement());
    }

    private void feed(ServerLevel world,Vec3 forward) {
        var mouth=position().add(-forward.z*26,2.7,forward.x*26);
        var nearby=world.getEntitiesOfClass(AbstractFish.class,AABB.ofSize(mouth,9,5,9),
                fish -> fish.isAlive() && fish.getType()!=Wildlife.CLEANER.get() && !fish.fromBucket() && !fish.hasCustomName() && hasLineOfSight(fish));
        if (gulp==0 && nearby.size()>=4) gulp=35;
        if (gulp<=0) return;
        world.sendParticles(ParticleTypes.BUBBLE,mouth.x,mouth.y,mouth.z,10,1.1,.42,1.1,.04);
        for (var fish : nearby) {
            var delta=mouth.subtract(fish.position());
            if (delta.lengthSqr()<1.4) {
                fish.discard();
                heal(1);
            } else fish.setDeltaMovement(delta.normalize().scale(.28));
        }
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (!(level() instanceof ServerLevel world)) return;
        boolean cranes=colony;
        if (colony) {
            colony=false;
            CrookedTubeGnat.colony(this,world);
            int adults=wildColony ? 3 : 2;
            for (int i=0;i<=adults;i++) {
                var bird=Wildlife.AUK.get().create(world);
                boolean airborne=wildColony && i<adults;
                if (i==adults) bird.setBaby(true);
                for (int attempt=0;attempt<4;attempt++) {
                    double angle=course+i*Math.PI*2/adults+attempt*.35;
                    var site=airborne ? deck().add(23*Math.cos(angle),7+i*.6+attempt,23*Math.sin(angle))
                            : deck().add(i-1,PAD,1+attempt);
                    if (!world.hasChunkAt(BlockPos.containing(site))) continue;
                    bird.moveTo(site.x,site.y,site.z,(float)Math.toDegrees(angle),0);
                    if (!world.noCollision(bird)) continue;
                    if (airborne) bird.circle(this,angle,i);
                    world.addFreshEntity(bird);
                    break;
                }
            }
            wildColony=false;
        }
        if (sounding>0) sounding--;
        if (station>0) station--;
        if (gulp>0) gulp--;
        if (!world.isWaterAt(blockPosition())) {
            setDeltaMovement(0,-.15,0);
            entityData.set(FLAGS,0);
            return;
        }
        if (tickCount==20 || tickCount%1100==0) {
            sounding=50;
            playSound(WildSound.ROOST.sound(),2.4F,.95F+random.nextFloat()*.1F);
        }
        if (tickCount%20==1) stormNearby=LocalWeather.at(world,blockPosition().atY(Math.max(world.getSeaLevel(),getBlockY()+1))).thunder();
        boolean rest=!stormNearby && world.isDay() && !world.isThundering() && !world.isRaining() && hurtTime==0;
        if (rest && turn==0) {
            if (driftTicks>0) {
                course+=driftStep*Math.sin(Math.PI*driftTicks/100);
                driftTicks--;
            } else if (--driftWait<=0) {
                driftTicks=100;
                driftStep=(random.nextBoolean() ? 1 : -1)*(.002+random.nextDouble()*.0015);
                driftWait=260+random.nextInt(300);
            }
        }
        if (!rest && tickCount%20==1) {
            var ahead=blockPosition().offset((int)Math.round(Math.sin(course)*34),0,(int)Math.round(Math.cos(course)*34));
            if (turn==0 && (horizontalCollision || !world.hasChunkAt(ahead) || !world.isWaterAt(ahead.below(3))))
                turn=240;
        }
        if (turn>0) { turn--; course+=.013; rest=false; }
        var forward=new Vec3(Math.sin(course),0,Math.cos(course));
        setYRot((float)(-Math.toDegrees(course)));
        setYBodyRot(getYRot());
        if (cranes) GreyRingCrane.family(world,this);
        setYHeadRot(getYRot());
        double speed=rest || turn>0 ? 0 : .042;
        double vertical=world.isWaterAt(blockPosition().above(DRAFT)) ? .04 :
                !world.isWaterAt(blockPosition().above(DRAFT-1)) ? -.04 : 0;
        var motion=forward.scale(speed).add(0,vertical,0);
        setDeltaMovement(motion);
        if (speed>0 && tickCount%6==0) {
            var wake=position().subtract(forward.scale(32));
            world.sendParticles(ParticleTypes.SPLASH,wake.x,getY()+DRAFT,wake.z,12,1.4,.15,1.4,.055);
        }
        if (tickCount%100==0 || gulp>0 && tickCount%3==0) feed(world,forward);
        entityData.set(FLAGS,(rest ? 1 : 0) | (sounding>0 ? 2 : 0) | (station>0 ? 4 : 0) | (gulp>0 ? 8 : 0));
    }
}
