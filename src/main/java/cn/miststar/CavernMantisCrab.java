package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.food.Foods;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class CavernMantisCrab extends WaterAnimal {
    static final String ID="cavern_mantis_crab", DROP=ID+"_shell";
    static final String RAW=ID+"_meat", COOKED="cooked_"+ID;
    static final EntityDimensions DOMESTIC_SIZE=EntityDimensions.scalable(8.5f,6.25f);
    private static final EntityDataAccessor<Boolean> DOMESTIC=SynchedEntityData.defineId(CavernMantisCrab.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BOW=SynchedEntityData.defineId(CavernMantisCrab.class,EntityDataSerializers.BOOLEAN);
    private int pause;
    private float tilt,oldTilt;
    static final float WIDTH=12.9375f, HEIGHT=9.9375f;
    // NaturalSpawner calls EntityType.getSpawnAABB before creating the animal. The type keeps
    // adult dimensions, the scaled broad phase covers the same 3 x 3 x 2 cells as SMALL.
    static final EntityDimensions SMALL=EntityDimensions.scalable(2.9375f,1.5f);
    static final EntityDimensions WILD=EntityDimensions.scalable(WIDTH,HEIGHT);
    private static final EntityDataAccessor<Boolean> YOUNG=SynchedEntityData.defineId(CavernMantisCrab.class,EntityDataSerializers.BOOLEAN);
    private int maturation,flight;
    @Override public boolean isBaby() { return entityData.get(YOUNG); }
    // MC suppresses all baby loot by default. The table keeps the juvenile shell only.
    @Override protected boolean shouldDropLoot() { return isBaby() || super.shouldDropLoot(); }
    void juvenile(int ticks) {
        if(domestic() || ticks<=0) return;
        maturation=ticks;
        entityData.set(YOUNG,true);
        if(!level().isClientSide) {
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(24);
            getAttribute(Attributes.ARMOR).setBaseValue(4);
            getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(.2);
            if(getHealth()>getMaxHealth()) setHealth(getMaxHealth());
        }
    }
    boolean grow(ServerLevel w) {
        if(!isBaby() || isPassenger() || isVehicle()) return false;
        var box=WILD.scale(getScale()).makeBoundingBox(position());
        var a=BlockPos.containing(box.minX,box.minY,box.minZ);
        var b=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        if(!w.hasChunksAt(a,b) || (!w.getWorldBorder().isWithinBounds(a) || !w.getWorldBorder().isWithinBounds(b)) || !w.noCollision(this,box)
                || !w.getEntities(this,box,e->e instanceof LivingEntity && !e.isSpectator() && e.isAlive()).isEmpty()) return false;
        for(var q:BlockPos.betweenClosed(a,b)) if(!w.isWaterAt(q)) return false;
        float health=getHealth()/getMaxHealth();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(130);
        getAttribute(Attributes.ARMOR).setBaseValue(15);
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(.9);
        setHealth(health*getMaxHealth());
        entityData.set(YOUNG,false);
        setTarget(null);
        maturation=flight=delay=0;
        entityData.set(STROKE,0);
        return true;
    }
    static boolean nursery(LevelReader w,BlockPos p) {
        if(!w.hasChunksAt(p.offset(-2,-1,-2),p.offset(2,6,2))) return false;
        boolean cover=false;
        for(int i=2;i<=6;i++) {
            var q=p.above(i);
            if(w.getBlockState(q).isFaceSturdy(w,q,Direction.DOWN)) {cover=true;break;}
            if(!w.isWaterAt(q)) return false;
        }
        if(!cover) return false;
        var floor=p.below();
        boolean grip=w.getBlockState(floor).isFaceSturdy(w,floor,Direction.UP);
        if(!grip) for(var d:Direction.Plane.HORIZONTAL) {
            var wall=p.relative(d,2);
            if(w.getBlockState(wall).isFaceSturdy(w,wall,d.getOpposite())) {grip=true;break;}
        }
        return grip && clearWater(w,p,1,1);
    }
    private static boolean natural(MobSpawnType reason) {
        return reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        if(!super.checkSpawnRules(w,reason)) return false;
        if(!natural(reason)) return true;
        if(nursery(w,blockPosition())) juvenile(24000);
        return isBaby() || clear(w,blockPosition());
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,net.minecraft.world.DifficultyInstance difficulty,
                                                 MobSpawnType reason,SpawnGroupData group) {
        if(natural(reason) && !isBaby() && nursery(w,blockPosition())) juvenile(24000);
        return super.finalizeSpawn(w,difficulty,reason,group);
    }
    private void retreat(LivingEntity e) {
        course=position().subtract(e.position()).multiply(1,0,1).normalize();
        if(course.lengthSqr()<.01) course=new Vec3(0,0,-1);
        flight=40;
        entityData.set(STROKE,0);
        setTarget(null);
    }
    private void burrowStep(ServerLevel w) {
        if(--maturation<=0) {
            if(grow(w)) return;
            maturation=200;
        }
        if(flight>0) { flight--; return; }
        boolean forage=w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
        var fish=getTarget();
        if(fish!=null && (!forage || !wild(fish) || !eligible(fish) || distanceToSqr(fish)>25 || !hasLineOfSight(fish))) {
            setTarget(null);
            fish=null;
        }
        if(fish==null && rest<=0 && tickCount%60==1) {
            if(forage) for(var live:w.getEntitiesOfClass(Baitfish.class,getBoundingBox().inflate(3),this::wild)) {
                if(eligible(live) && distanceToSqr(live)<=25 && hasLineOfSight(live)) {
                    setTarget(fish=live);
                    break;
                }
            }
            var floor=w.getBlockState(blockPosition().below());
            if(fish==null && onGround() && (floor.is(net.minecraft.tags.BlockTags.SAND)
                    || floor.is(net.minecraft.world.level.block.Blocks.GRAVEL)
                    || floor.is(net.minecraft.world.level.block.Blocks.CLAY))) {
                course=Vec3.ZERO;
                entityData.set(STROKE,14);
                turn=18;
                rest=300;
                heal(1);
                return;
            }
        }
        if(fish!=null) {
            course=fish.position().subtract(position()).multiply(1,0,1).normalize();
            if(getBoundingBox().inflate(.28).intersects(fish.getBoundingBox())) {
                if(delay==0) {delay=40;entityData.set(STROKE,14);}
                else if(stroke()==7) {
                    fish.hurt(damageSources().mobAttack(this),3);
                    if(!fish.isAlive()) {rest=600;heal(2);setTarget(null);}
                }
            }
        } else if(--turn<=0 || horizontalCollision && tickCount%20==0) {
            turn=25+random.nextInt(45);
            course=new Vec3(random.nextDouble()-.5,0,random.nextDouble()-.5).normalize();
        }
    }

    static DeferredHolder<EntityType<?>, EntityType<CavernMantisCrab>> TYPE;
    private static final ResourceLocation CAVES=ResourceLocation.parse("miststar:deep_caverns");
    private static final EntityDataAccessor<Integer> STROKE=SynchedEntityData.defineId(CavernMantisCrab.class,EntityDataSerializers.INT);
    private int defense,delay,rest,turn;
    private Vec3 course=Vec3.ZERO;
    private ItemEntity meat;

    static void register() {
        TYPE=Wildlife.animal(ID,CavernMantisCrab::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,130).add(Attributes.ARMOR,15).add(Attributes.KNOCKBACK_RESISTANCE,.9));
        Wildlife.item(RAW,()->new Item(new Item.Properties().food(Foods.BEEF)));
        Wildlife.item(COOKED,()->new Item(new Item.Properties().food(Foods.COOKED_BEEF)));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    CavernMantisCrab(EntityType<? extends CavernMantisCrab> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(YOUNG,false);
        b.define(STROKE,0);
        b.define(DOMESTIC,false);
        b.define(BOW,false);
    }
    boolean domestic() { return entityData.get(DOMESTIC); }
    void domesticForm() {
        if(isBaby()) return;
        entityData.set(DOMESTIC,true);
        setPersistenceRequired();
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?SMALL:domestic()?DOMESTIC_SIZE:super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(key==DOMESTIC || key==YOUNG) refreshDimensions();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if(isBaby()) tag.putInt("BurrowTicks",maturation);
        tag.putBoolean("Domestic",domestic());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if(tag.getBoolean("Domestic")) domesticForm();
        else juvenile(tag.getInt("BurrowTicks"));
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if(!domestic() || getTarget()!=null || !isAlive()) return super.mobInteract(p,hand);
        var held=p.getItemInHand(hand);
        boolean feed=held.is(Wildlife.get("baitfish_raw")) && getHealth()<getMaxHealth();
        if(!held.isEmpty() && !feed) return super.mobInteract(p,hand);
        if(!level().isClientSide) {
            if(feed) {
                heal(6);
                held.consume(1,p);
                playSound(SoundEvents.GENERIC_EAT,1,.6f);
            }
            pause=65;
            entityData.set(BOW,true);
            course=Vec3.ZERO;
            turn=0;
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    float bow(float partial) {
        if(!isAddedToLevel()) return (float)(.5-.5*Math.cos((tickCount+partial)*.09));
        return Mth.lerp(partial,oldTilt,tilt);
    }
    @Override public void aiStep() {
        super.aiStep();
        oldTilt=tilt;
        tilt=Mth.clamp(tilt+(entityData.get(BOW)?.08f:-.07f),0,1);
    }
    @Override public AABB getBoundingBoxForCulling() {
        return domestic() || isBaby()?getBoundingBox():getBoundingBox().inflate(3.3,.12,3.3);
    }
    int stroke() { return entityData.get(STROKE); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    static boolean clear(LevelReader w,BlockPos p) {
        return clear(w,p,false);
    }
    static boolean clear(LevelReader w,BlockPos p,boolean domestic) {
        return clearWater(w,p,domestic?4:6,domestic?6:9);
    }
    static boolean clearWater(LevelReader w,BlockPos p,int r,int top) {
        var min=p.offset(-r,0,-r);
        var max=p.offset(r,top,r);
        if (!w.hasChunksAt(min,max)) return false;
        for(var q:BlockPos.betweenClosed(min,max))
            if (!w.isWaterAt(q) || !w.getBlockState(q).getCollisionShape(w,q).isEmpty()) return false;
        return true;
    }
    static boolean habitat(EntityType<CavernMantisCrab> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!natural(reason)) return clear(w,p);
        var biome=w.getBiome(p);
        if (p.getY()>w.getSeaLevel()-12 || !(biome.is(DrapeWorm.ABYSS) || biome.is(CAVES)
                && w.getBiome(new BlockPos(p.getX(),w.getSeaLevel(),p.getZ())).is(DrapeWorm.ABYSS))) return false;
        if(nursery(w,p))
            return w.getEntitiesOfClass(CavernMantisCrab.class,new AABB(p).inflate(48),Entity::isAlive).isEmpty();
        boolean anchor=false;
        for(var d:Direction.Plane.HORIZONTAL) {
            var q=p.relative(d,7);
            if (!w.hasChunkAt(q)) return false;
            if(w.getBlockState(q).isFaceSturdy(w,q,d.getOpposite())) { anchor=true;break; }
        }
        if (!anchor) for(int i=1;i<=5;i++) {
            var q=p.below(i);
            if(w.getBlockState(q).isFaceSturdy(w,q,Direction.UP)) {anchor=true;break;}
        }
        return anchor && clear(w,p) && w.getEntitiesOfClass(CavernMantisCrab.class,new AABB(p).inflate(48),Entity::isAlive).isEmpty();
    }
    private boolean eligible(LivingEntity e) {
        return e!=null && e.isAlive() && e.level()==level() && !e.isSpectator() && !(e instanceof CavernMantisCrab)
                && !isAlliedTo(e) && (!(e instanceof Player p) || !p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL)
                && distanceToSqr(e)<24*24;
    }
    private boolean wild(LivingEntity e) {
        return e instanceof Baitfish fish && !fish.hasCustomName() && !fish.isPersistenceRequired()
                && !fish.isLeashed() && !fish.isPassenger() && fish.isInWater() && !fish.fromBucket();
    }
    void defend(LivingEntity attacker) {
        if (eligible(attacker)) {
            if(isBaby()) { retreat(attacker);return; }
            pause=0;
            entityData.set(BOW,false);
            setTarget(attacker);
            defense=160;
            meat=null;
            playSound(SoundEvents.SPIDER_AMBIENT,1,.58f);
        }
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive() && source.getEntity() instanceof LivingEntity e) defend(e);
        return true;
    }
    @Override public void die(DamageSource source) {
        if (!dead && !domestic() && !level().isClientSide && source.getEntity() instanceof LivingEntity e && eligible(e))
            for(var ally:level().getEntitiesOfClass(CavernMantisCrab.class,getBoundingBox().inflate(16),
                    a->a!=this && !a.domestic() && a.isAlive() && a.getTarget()==null && a.hasLineOfSight(e))) ally.defend(e);
        super.die(source);
    }
    private static boolean fresh(ItemEntity e) {
        return e!=null && e.isAlive() && e.getAge()<600 && e.getOwner()==null &&
                (e.getItem().is(Wildlife.get("sunback")) || e.getItem().is(Wildlife.get("leafback")));
    }
    private void forage(ServerLevel w) {
        if (!w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {meat=null;return;}
        if (!fresh(meat) || !meat.isInWater() || meat.level()!=w || distanceToSqr(meat)>18*18) meat=null;
        if (meat!=null && meat.isInWater() && getBoundingBox().inflate(1).intersects(meat.getBoundingBox()) && hasLineOfSight(meat)) {
            var stack=meat.getItem().copy();
            stack.shrink(1);
            if (stack.isEmpty()) meat.discard(); else meat.setItem(stack);
            meat=null;
            rest=800;
            heal(4);
        }
        if (meat!=null || rest>0 || tickCount%60!=1) return;
        for(var item:w.getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(6),
                e->fresh(e) && e.isInWater() && hasLineOfSight(e))) {
            meat=item;
            playSound(SoundEvents.SPIDER_AMBIENT,1,.58f);
            return;
        }
        for(var fish:w.getEntitiesOfClass(Baitfish.class,getBoundingBox().inflate(6),e->wild(e) && hasLineOfSight(e))) {
            setTarget(fish);
            return;
        }
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var w=(ServerLevel)level();
        if(delay>0) delay--;
        if(rest>0) rest--;
        if(stroke()>0) entityData.set(STROKE,stroke()-1);
        var e=getTarget();
        if(e!=null && (!eligible(e) || defense==0 && (!wild(e) || !w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)))) {
            setTarget(null);defense=0;
        }
        if(!isInWater()) {setTarget(null);defense=0;meat=null;return;}
        if(isBaby()) { burrowStep(w);return; }
        if(pause>0) {
            if(--pause==0) entityData.set(BOW,false);
            return;
        }
        if(getTarget()==null && !domestic()) forage(w);
        e=getTarget();
        if(e!=null && hasLineOfSight(e) && getBoundingBox().inflate(1.2).intersects(e.getBoundingBox())) {
            if(delay==0) { delay=42;entityData.set(STROKE,14); }
            else if(stroke()==7) {
                e.hurt(damageSources().mobAttack(this),12);
                if(!e.isAlive() && defense==0) {heal(4);rest=1000;}
            }
        }
        if(defense>0) defense--;
        Entity goal=e!=null?e:meat;
        if(goal!=null) course=goal.position().subtract(position()).multiply(1,0,1).normalize();
        else if(--turn<=0 || horizontalCollision && tickCount%30==0) {
            turn=80+random.nextInt(80);
            course=new Vec3(random.nextDouble()-.5,0,random.nextDouble()-.5).normalize();
        }
    }
    @Override public void travel(Vec3 input) {
        if(!isInWater()) {super.travel(input);return;}
        if(!isEffectiveAi()) return;
        double speed=isBaby()?(flight>0?.11:getTarget()!=null?.075:.026):getTarget()!=null?.14:meat!=null?.1:.045;
        var dir=course.scale(speed);
        boolean rise=horizontalCollision && level().isWaterAt(blockPosition().above(isBaby()?2:domestic()?7:10));
        var v=dir.add(0,rise?(isBaby()?.085:.16):-.09,0);
        if(isBaby() && dir.horizontalDistanceSqr()>.0001) {
            var edge=BlockPos.containing(position().add(course.scale(1.6)));
            if(!level().hasChunkAt(edge) || !level().isWaterAt(edge) && !rise) {v=new Vec3(0,-.09,0);turn=0;}
        }
        if(!level().hasChunkAt(BlockPos.containing(position().add(course.scale(isBaby()?2:domestic()?5:7))))) v=Vec3.ZERO;
        if(dir.horizontalDistanceSqr()>.0001) {
            setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-dir.x,dir.z)),8));
            yHeadRot=yBodyRot=getYRot();
        }
        setDeltaMovement(v);
        move(MoverType.SELF,v);
    }
}
