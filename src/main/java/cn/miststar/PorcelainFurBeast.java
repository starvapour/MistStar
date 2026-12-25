package cn.miststar;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class PorcelainFurBeast extends PathfinderMob implements Specimen.Animated {
    static final String ID="porcelain_fur_beast",DROP=ID+"_observation";
    static final float WIDTH=2.5f,HEIGHT=3.5625f;
    static DeferredHolder<EntityType<?>, EntityType<PorcelainFurBeast>> TYPE;
    static final int DARK_LIMIT=72000;
    private static final EntityDataAccessor<Boolean> SUN=SynchedEntityData.defineId(PorcelainFurBeast.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CALM=SynchedEntityData.defineId(PorcelainFurBeast.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> WARY=SynchedEntityData.defineId(PorcelainFurBeast.class,EntityDataSerializers.BOOLEAN);
    private int exposure,alarm,care,seek;
    private UUID companion;
    private float sun,lastSun,calm,lastCalm,caution,lastCaution;

    static void register(){
        TYPE=Wildlife.animal(ID,PorcelainFurBeast::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,56).add(Attributes.ARMOR,5).add(Attributes.MOVEMENT_SPEED,.197)
                .add(Attributes.KNOCKBACK_RESISTANCE,.62).add(Attributes.STEP_HEIGHT,1.05));
        Wildlife.item(DROP,Crystal::new);
    }
    static final class Crystal extends Item {
        Crystal(){super(new Item.Properties());}
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand){
            if(w instanceof ServerLevel level){
                boolean bright=RainbowDrake.daylight(level,BlockPos.containing(p.getEyePosition()));
                p.displayClientMessage(Component.translatable("light.miststar.white_crystal."+(bright?"warm":"cool")),true);
            }
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),w.isClientSide);
        }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
            lines.add(Component.translatable("light.miststar.white_crystal.hint"));
        }
    }
    PorcelainFurBeast(EntityType<? extends PorcelainFurBeast> type,Level w){
        super(type,w);
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(SUN,false);b.define(CALM,false);b.define(WARY,false);
    }
    boolean basking(){return entityData.get(SUN);}
    boolean wary(){return entityData.get(WARY);}
    boolean trusts(Player p){return p.getUUID().equals(companion) && care>=40 && !wary();}
    int darkness(){return exposure;}
    float sunning(float partial){return Mth.lerp(partial,lastSun,sun);}
    float calm(float partial){return Mth.lerp(partial,lastCalm,calm);}
    float caution(float partial){return Mth.lerp(partial,lastCaution,caution);}
    void preview(int form){
        if(isAddedToLevel())return;
        entityData.set(SUN,form==1);
        sun=lastSun=form==1?1:0;calm=lastCalm=form==2?1:0;caution=lastCaution=form==3?1:0;
    }
    @Override public void previewTick(int tick){
        int form=(tick/72)%4;
        entityData.set(SUN,form==1);
        lastSun=sun;sun=Specimen.approach(sun,form==1?1:0,.12f);
        lastCalm=calm;calm=Specimen.approach(calm,form==2?1:0,.12f);
        lastCaution=caution;caution=Specimen.approach(caution,form==3?1:0,.12f);
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(2.36*getScale(),.04,2.36*getScale());}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.24){
            @Override public boolean canUse(){return wary() && super.canUse();}
            @Override public boolean canContinueToUse(){return wary() && super.canContinueToUse();}
        });
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.69,108){
            @Override public boolean canUse(){return free() && super.canUse();}
            @Override public boolean canContinueToUse(){return free() && super.canContinueToUse();}
        });
    }
    private boolean free(){return companion==null && !wary() && seek==0 && !basking();}
    static AABB room(Vec3 base,float yaw,float scale){
        var dir=Vec3.directionFromRotation(0,yaw);
        return EntityDimensions.scalable(WIDTH*scale,HEIGHT*scale).makeBoundingBox(base)
                .expandTowards(dir.scale(2.24*scale)).expandTowards(dir.scale(-.94*scale));
    }
    private static boolean clear(LevelReader w,AABB box,Entity self){
        var min=BlockPos.containing(box.minX,box.minY,box.minZ);
        var max=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        return w.hasChunksAt(min,max) && !w.isOutsideBuildHeight(min) && !w.isOutsideBuildHeight(max)
                && w.getWorldBorder().isWithinBounds(min) && w.getWorldBorder().isWithinBounds(max)
                && w.noCollision(self,box) && !w.containsAnyLiquid(box);
    }
    static boolean fits(LevelReader w,Vec3 base,float yaw){
        return clear(w,room(base,yaw,1),null);
    }
    static boolean footing(LevelReader w,BlockPos p,float yaw){
        var dir=Direction.fromYRot(yaw);
        for(var side:new Direction[]{dir.getClockWise(),dir.getCounterClockWise()}){
            for(int leg:new int[]{-1,1}){
                var q=p.relative(dir,leg).relative(side).below();
                if(!w.hasChunkAt(q) || !w.getBlockState(q).isFaceSturdy(w,q,Direction.UP))return false;
            }
        }
        return true;
    }
    static boolean habitat(EntityType<PorcelainFurBeast> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.hasChunkAt(p))return false;
        if((reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)
                && (!PlanetEcology.nativeWorld(w.getLevel())
                || !w.getEntitiesOfClass(PorcelainFurBeast.class,new AABB(p).inflate(72),Entity::isAlive).isEmpty()))return false;
        for(var d:Direction.Plane.HORIZONTAL)
            if(footing(w,p,d.toYRot()) && fits(w,Vec3.atBottomCenterOf(p),d.toYRot()))return true;
        return false;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        if(!super.checkSpawnObstruction(w))return false;
        for(var d:Direction.Plane.HORIZONTAL){
            var box=room(position(),d.toYRot(),getScale());
            if(!footing(w,blockPosition(),d.toYRot()) || !clear(w,box,this))continue;
            setYRot(d.toYRot());setYBodyRot(getYRot());setYHeadRot(getYRot());yBodyRotO=yBodyRot;
            return true;
        }
        return false;
    }
    @Override public void move(MoverType kind,Vec3 delta){
        if(kind==MoverType.SELF && level() instanceof ServerLevel w && onGround() && !isInWater() && delta.horizontalDistanceSqr()>.00001){
            var box=room(position().add(delta.x,0,delta.z),yBodyRot,getScale());
            if(!clear(w,box,this) && (w.noCollision(this,getBoundingBox().move(delta.x,0,delta.z)) || !clear(w,box.move(0,1,0),this))){
                getNavigation().stop();seek=0;delta=new Vec3(0,delta.y,0);
            }
        }
        super.move(kind,delta);
    }
    private void loseTrust(){
        companion=null;care=0;entityData.set(CALM,false);
    }
    private void warn(int ticks){
        if(!wary())getNavigation().stop();
        alarm=Math.max(alarm,ticks);seek=0;loseTrust();entityData.set(WARY,true);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(isAlive() && level() instanceof ServerLevel && source.getEntity() instanceof LivingEntity)warn(260);
        return true;
    }
    private boolean gentle(Player p){
        return p.isAlive() && !p.isSpectator() && p.isShiftKeyDown() && !p.isSprinting()
                && p.getMainHandItem().isEmpty() && p.getOffhandItem().isEmpty() && !p.isUsingItem()
                && distanceToSqr(p)<=25 && hasLineOfSight(p);
    }
    void sense(ServerLevel w){
        var near=getBoundingBox().inflate(6);
        for(var m:w.getEntitiesOfClass(Mob.class,near,e->e!=this && e.isAlive() && e.getTarget()==this)){
            if(hasLineOfSight(m)){warn(80);return;}
        }
        if(alarm!=0){loseTrust();return;}
        Player visitor=null;
        for(var p:w.getEntitiesOfClass(Player.class,near)){
            if(!p.isSpectator() && p.isUsingItem() && p.getUseItem().getItem() instanceof ProjectileWeaponItem && hasLineOfSight(p)
                    && p.getLookAngle().dot(getBoundingBox().getCenter().subtract(p.getEyePosition()).normalize())>.88){warn(80);return;}
            if(gentle(p) && (visitor==null || p.getUUID().equals(companion) || !visitor.getUUID().equals(companion) && distanceToSqr(p)<distanceToSqr(visitor)))visitor=p;
        }
        if(visitor==null){loseTrust();return;}
        getNavigation().stop();seek=0;
        if(!visitor.getUUID().equals(companion)){companion=visitor.getUUID();care=0;}
        care=Math.min(40,care+5);entityData.set(CALM,care>=40);
    }
    @Override public InteractionResult mobInteract(Player p,InteractionHand hand){
        if(p.getItemInHand(hand).isEmpty() && gentle(p) && (level().isClientSide?entityData.get(CALM):trusts(p))){
            if(p instanceof ServerPlayer player)Wildlife.award(player,"gentle_silence");
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(p,hand);
    }
    private BlockPos back(BlockPos site){return site.above(Mth.floor(3.1f*getScale()));}
    void sunlight(boolean direct,boolean screened){
        entityData.set(SUN,direct);
        if(direct){
            exposure=Math.max(0,exposure-160);
            if(exposure==0 && tickCount%200<20 && getHealth()<getMaxHealth())heal(1);
        }else if(screened){
            exposure=Math.min(DARK_LIMIT+200,exposure+20);
            if(exposure>=DARK_LIMIT+200){hurt(damageSources().starve(),1);exposure=DARK_LIMIT;}
        }
    }
    private void findSun(ServerLevel w){
        if(!w.isDay() || wary() || companion!=null || isInWater() || !onGround())return;
        if(basking()){seek=0;getNavigation().stop();return;}
        if(seek>0 || (tickCount+getId())%60>=20)return;
        int offset=random.nextInt(8);
        for(int i=0;i<8;i++){
            double theta=(i+offset)*Math.PI/4;
            var q=blockPosition().offset((int)Math.round(7*Math.cos(theta)),0,(int)Math.round(7*Math.sin(theta)));
            if(!w.hasChunkAt(q))continue;
            var candidate=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,q);
            if(Math.abs(candidate.getY()-getY())>2 || !RainbowDrake.daylight(w,back(candidate)))continue;
            var dest=Vec3.atBottomCenterOf(candidate);
            float yaw=(float)Math.toDegrees(Math.atan2(getX()-dest.x,dest.z-getZ()));
            if(!footing(w,candidate,yaw) || !clear(w,room(dest,yaw,getScale()),this))continue;
            if(getNavigation().moveTo(dest.x,dest.y,dest.z,.83)){seek=80;return;}
        }
    }
    @Override public void aiStep(){
        super.aiStep();
        if(!isAlive())return;
        if(level() instanceof ServerLevel w && !isNoAi()){
            if(alarm>0 && --alarm==0)entityData.set(WARY,false);
            if(seek>0)seek--;
            if((tickCount+getId())%5==0)sense(w);
            if((tickCount+getId())%20==0){
                var sample=back(blockPosition());
                sunlight(RainbowDrake.daylight(w,sample),!w.dimensionType().hasSkyLight() || !RainbowDrake.openAbove(w,sample));
                if(isAlive())findSun(w);
            }
        }
        lastSun=sun;lastCalm=calm;lastCaution=caution;
        sun=Mth.approach(sun,basking() && !wary() && !entityData.get(CALM)?1:0,.065f);
        calm=Mth.approach(calm,entityData.get(CALM)?1:0,.073f);
        caution=Mth.approach(caution,wary()?1:0,.13f);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putInt("TimeInShade",exposure);tag.putInt("Caution",alarm);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        exposure=Mth.clamp(tag.getInt("TimeInShade"),0,DARK_LIMIT+200);
        alarm=Mth.clamp(tag.getInt("Caution"),0,260);
        entityData.set(WARY,alarm>0);loseTrust();
    }
}
