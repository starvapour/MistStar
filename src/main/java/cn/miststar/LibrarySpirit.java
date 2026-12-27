package cn.miststar;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Chapters 357 and 363. Living reader lights, independent of the librarian and the building. */
final class LibrarySpirit extends WaterAnimal {
    static final String ID="library_spirit",DROP=ID+"_lamp_strip";
    static final int WATER=0,GRIP=1,DRY=2;
    static final float WIDTH=14f/64,HEIGHT=9f/64,LIFT=4f/64;
    static DeferredHolder<EntityType<?>, EntityType<LibrarySpirit>> TYPE;
    private static final EntityDataAccessor<Integer> POSE_ID=SynchedEntityData.defineId(LibrarySpirit.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LOW=SynchedEntityData.defineId(LibrarySpirit.class,EntityDataSerializers.BOOLEAN);
    private static final Map<ServerLevel,Map<CityGrid.City,Long>> refills=new WeakHashMap<>();
    private BlockPos hook,station;
    private boolean visitors;
    private UUID reader;
    private Vec3 course=Vec3.ZERO;
    private int escort,fright;

    static void register() {
        TYPE=Wildlife.animal(ID,LibrarySpirit::new,WIDTH,HEIGHT,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    LibrarySpirit(EntityType<? extends LibrarySpirit> type,Level level) { super(type,level); }
    @Override protected void registerGoals() {}
    @Override protected void handleAirSupply(int air) { setAirSupply(getMaxAirSupply()); }
    @Override public boolean isPushable() { return mode()!=GRIP; }
    @Override public boolean isPushedByFluid() { return mode()!=GRIP; }
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f) { return mode()!=GRIP; }
    @Override public float getPickRadius() { return .12f; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(POSE_ID,WATER);
        builder.define(LOW,false);
    }
    int mode() { return entityData.get(POSE_ID); }
    boolean low() { return entityData.get(LOW); }
    boolean guiding() { return reader!=null; }
    void preview(int form) {
        if (!isAddedToLevel()) {
            entityData.set(POSE_ID,form==2?GRIP:WATER);
            entityData.set(LOW,form!=0);
        }
    }
    static boolean roof(LevelReader world,BlockPos p) {
        return world.hasChunkAt(p) && world.getBlockState(p).isFaceSturdy(world,p,Direction.DOWN);
    }
    static boolean habitat(EntityType<LibrarySpirit> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION || !w.hasChunkAt(p)
                || w.isOutsideBuildHeight(p) || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        return w.isWaterAt(p) || w.getFluidState(p).isEmpty() && roof(w,p.above());
    }
    static boolean roost(WorldGenLevel level,BlockPos p) {
        if (!level.getLevel().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !level.isWaterAt(p) || !level.getBlockState(p).getCollisionShape(level,p).isEmpty()) return false;
        var light=TYPE.get().create(level.getLevel());
        if (light==null) return false;
        light.moveTo(Vec3.atCenterOf(p),level.getRandom().nextFloat()*360,0);
        light.station=p.immutable();
        light.setPersistenceRequired();
        return level.addFreshEntity(light);
    }

    private static boolean ready(ServerLevel level,BlockPos pos) {
        if (!level.hasChunkAt(pos) || !level.isPositionEntityTicking(pos)) return false;
        // 巡游会跨过区块边界，等相邻水格中的实体读回后再判空
        for (int x=(pos.getX()-1)>>4;x<=(pos.getX()+1)>>4;x++)
            for (int z=(pos.getZ()-1)>>4;z<=(pos.getZ()+1)>>4;z++)
                if (!level.areEntitiesLoaded(ChunkPos.asLong(x,z))) return false;
        return level.isWaterAt(pos) && level.getBlockState(pos).getCollisionShape(level,pos).isEmpty();
    }

    private boolean occupies(BlockPos pos) {
        if (station!=null) return station.equals(pos);
        var d=position().subtract(Vec3.atCenterOf(pos));
        if (d.horizontalDistanceSqr()>3 || Math.abs(d.y)>3) return false;
        // 旧馆中已经吸顶的常驻灯沿用原位，读者带来的灯不绑定
        if (d.horizontalDistanceSqr()<.01 && mode()==GRIP && isPersistenceRequired()
                && !hasCustomName() && !guiding() && !low()) station=pos;
        return true;
    }

    static void populate(ServerLevel w,CityPlan plan,BlockPos near) {
        var city=plan.city;
        if (!SacredCity.insideLibrary(city,near) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        var timers=refills.computeIfAbsent(w,k->new WeakHashMap<>());
        long now=w.getGameTime();
        if (now<timers.getOrDefault(city,0L)) return;
        // 全馆共用上限与补充间隔，跟随读者离开本层的灯仍占原位
        var lights=w.getEntitiesOfClass(LibrarySpirit.class,new AABB(city.pos(0,0,-54)).inflate(40),Entity::isAlive);
        if (lights.size()>=SacredCity.LIBRARY_LIGHTS.size()) return;
        BlockPos vacant=null;
        double best=36*36;
        for (var local:SacredCity.LIBRARY_LIGHTS) {
            var pos=city.pos(local.getX(),local.getY(),local.getZ());
            double distance=pos.distSqr(near);
            if (distance>best || !ready(w,pos) || lights.stream().anyMatch(lamp->lamp.occupies(pos))
                    || !SacredCity.hasLampStand(w,city,local)) continue;
            vacant=pos;
            best=distance;
        }
        if (vacant!=null && roost(w,vacant)) timers.put(city,now+100);
    }
    private void release() {
        hook=null;
        setNoGravity(false);
        entityData.set(POSE_ID,isInWater()?WATER:DRY);
    }
    private Vec3 seat(BlockPos ceiling) {
        return Vec3.atBottomCenterOf(ceiling).add(0,-getBbHeight(),0);
    }
    private boolean latch(BlockPos ceiling) {
        Vec3 to=seat(ceiling);
        if (!roof(level(),ceiling) || !level().noCollision(this,getBoundingBox().move(to.subtract(position())))) return false;
        hook=ceiling.immutable();
        setPos(to.x,to.y,to.z);
        setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
        entityData.set(POSE_ID,GRIP);
        return true;
    }
    boolean placeForAdmin(BlockPos base) {
        moveTo(Vec3.atBottomCenterOf(base));
        if (level().isWaterAt(base)) return level().noCollision(this);
        if (!latch(base.above())) return false;
        entityData.set(LOW,true);
        return true;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("LowLamp",low());
        if (hook!=null) tag.putLong("CeilingHook",hook.asLong());
        if (station!=null) tag.putLong("LibraryStation",station.asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(LOW,tag.getBoolean("LowLamp"));
        station=tag.contains("LibraryStation")?BlockPos.of(tag.getLong("LibraryStation")):null;
        hook=tag.contains("CeilingHook")?BlockPos.of(tag.getLong("CeilingHook")):null;
        if (hook==null || distanceToSqr(seat(hook))>.0625) release();
        else entityData.set(POSE_ID,GRIP);
        reader=null;
        escort=0;
    }
    private static boolean book(ItemStack stack) {
        return stack.is(Items.BOOK) || stack.is(Items.WRITABLE_BOOK) || stack.is(Items.WRITTEN_BOOK);
    }
    private boolean wet() {
        return isInWater() && level().isWaterAt(BlockPos.containing(getBoundingBox().getCenter()));
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (!stack.isEmpty() && !book(stack)) return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            String feedback;
            if (stack.isEmpty()) {
                entityData.set(LOW,!low());
                feedback=low()?"dim":"bright";
            } else if (reader!=null && !reader.equals(player.getUUID())) feedback="busy";
            else if (reader!=null) {
                reader=null;
                feedback="stop";
            } else if (!wet() || !level().isWaterAt(player.blockPosition())) feedback="water";
            else {
                reader=player.getUUID();
                escort=600;
                release();
                feedback="follow";
            }
            player.displayClientMessage(Component.translatable("message.miststar.library_spirit_"+feedback),true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && !level().isClientSide && wet()) {
            reader=null;
            release();
            var origin=source.getSourcePosition();
            course=origin==null?getLookAngle().reverse():position().subtract(origin).normalize();
            fright=25;
        }
        return true;
    }
    private boolean canSwim(Vec3 delta) {
        var box=getBoundingBox().move(delta).deflate(.00001);
        for(var p:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
            if (!level().hasChunkAt(p) || !level().isWaterAt(p)) return false;
            // 邻区水体可能先于实体区段就绪，常驻灯此时不能游出当前活动区
            if (station!=null && level() instanceof ServerLevel w &&
                    (!w.isPositionEntityTicking(p) || !w.areEntitiesLoaded(ChunkPos.asLong(p)))) return false;
        }
        return level().noCollision(this,box);
    }
    private boolean swim(Vec3 delta) {
        if (!canSwim(delta)) {
            setDeltaMovement(Vec3.ZERO);
            return false;
        }
        move(MoverType.SELF,delta);
        setDeltaMovement(delta);
        if (delta.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        yHeadRot=yBodyRot=getYRot();
        return true;
    }
    private boolean follow(ServerLevel w) {
        if (reader==null) return false;
        var p=w.getPlayerByUUID(reader);
        if (p==null || !p.isAlive() || p.isSpectator() || distanceToSqr(p)>144 || !w.isWaterAt(p.blockPosition()) || --escort<=0) {
            reader=null;
            return false;
        }
        // The reader leads. No teleport, forced chunk load or automatic opening of doors.
        var aim=p.position().add(0,Math.min(.85,p.getBbHeight()*.5),0);
        var d=aim.subtract(position());
        if (d.lengthSqr()<.8 || !hasLineOfSight(p)) {
            setDeltaMovement(Vec3.ZERO);
            return true;
        }
        var v=d.normalize().scale(.11);
        if (swim(v) && escort<580 && distanceToSqr(p)<=9) Wildlife.award(p,"reading_light");
        return true;
    }
    private boolean moor() {
        var base=blockPosition();
        for(int i=1;i<=3;i++) {
            var q=base.above(i);
            if (!level().hasChunkAt(q)) return false;
            if (roof(level(),q)) {
                var delta=seat(q).subtract(position());
                if (delta.lengthSqr()<=.0036) return latch(q);
                return swim(delta.normalize().scale(.055));
            }
            if (!level().isWaterAt(q) || !level().getBlockState(q).getCollisionShape(level(),q).isEmpty()) return false;
        }
        return false;
    }
    private void patrol() {
        // 在分流口与书墙之间绕小圈，让微型灯经过读者视线，受阻时仍须逐格游回
        double angle=(tickCount+getId()*31L)*.045;
        var home=Vec3.atCenterOf(station).subtract(position());
        var d=home.add(.86*Math.cos(angle),.28*Math.sin(angle*2),.86*Math.sin(angle));
        if (!swim(d.lengthSqr()>.0025?d.normalize().scale(.05):d))
            swim(home.lengthSqr()>.0025?home.normalize().scale(.05):home);
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) { super.travel(input); return; }
        if (station!=null && (tickCount<=1 || (tickCount+getId())%20==0)) {
            if (!guiding() && station.distSqr(blockPosition())>64) station=null;
            visitors=w.getNearestPlayer(this,12)!=null;
        }
        if (station!=null && visitors && hook!=null && !low() && wet()) release();
        if (hook!=null) {
            if (!isPassenger() && distanceToSqr(seat(hook))<=.0625 && roof(w,hook)) {
                if (distanceToSqr(seat(hook))<1.e-10 && isNoGravity()) {
                    setDeltaMovement(Vec3.ZERO);
                    return;
                }
                if (latch(hook)) return;
            }
            release();
        }
        if (!wet() || isPassenger()) {
            reader=null;
            if (mode()==WATER && getDeltaMovement().y>0) setDeltaMovement(getDeltaMovement().multiply(1,0,1));
            entityData.set(POSE_ID,DRY);
            super.travel(input);
            return;
        }
        entityData.set(POSE_ID,WATER);
        if (fright==0) {
            if (follow(w) || (station==null || !visitors || low()) && moor()) return;
            if (station!=null) {
                patrol();
                return;
            }
        }
        boolean alarm=fright>0;
        if (alarm) fright--;
        if (course.lengthSqr()<.01 || !alarm && (tickCount+getId())%51==0)
            course=Vec3.directionFromRotation(random.nextFloat()*44-26,random.nextFloat()*360);
        if (!swim(course.scale(alarm?.12:.042))) course=Vec3.ZERO;
    }
}
