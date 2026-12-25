package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class ShimmerMoteColony extends FlyingMob implements Specimen.Animated {
    static final String ID="shimmer_mote_colony",DROP=ID+"_observation";
    static final float WIDTH=.8125f,HEIGHT=.6875f;
    static final int LOOSE=0,RING=1,DOWN=2;
    private static final String OWNER="miststar:shimmer_colony",RETURN="miststar:shimmer_return";
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(ShimmerMoteColony.class,EntityDataSerializers.INT);
    private static final List<ResourceLocation> RANGE=List.of("prairie","northern_plains","moonlight_forest","indigo_glade","tianhuang_barrens")
            .stream().map(s->ResourceLocation.fromNamespaceAndPath("miststar",s)).toList();
    static DeferredHolder<EntityType<?>, EntityType<ShimmerMoteColony>> TYPE;
    private UUID host;
    private int scatter,search,missing,loose,blocked;
    private Vec3 drift=Vec3.ZERO;
    private boolean wild;
    private float open=1,lastOpen=1;

    static void register(){
        TYPE=Wildlife.animal(ID,ShimmerMoteColony::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.2));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    ShimmerMoteColony(EntityType<? extends ShimmerMoteColony> type,Level level){
        super(type,level);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);
        b.define(MODE,LOOSE);
    }
    int mode(){return entityData.get(MODE);}
    boolean with(Wildlife.Bellhart deer){return deer.getUUID().equals(host);}
    @Override public boolean isPickable(){return mode()!=DOWN && super.isPickable();}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean isPushable(){return false;}
    @Override protected void pushEntities(){}
    @Override public boolean removeWhenFarAway(double d){return host==null;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<48*48;}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        if(host!=null)tag.putUUID("Bellhart",host);
        tag.putBoolean("FromDown",wild);
        tag.putInt("Scatter",scatter);
        tag.putInt("LooseTicks",loose);
        tag.putInt("Formation",mode());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        host=tag.hasUUID("Bellhart")?tag.getUUID("Bellhart"):null;
        wild=tag.getBoolean("FromDown");
        scatter=tag.getInt("Scatter");
        loose=tag.getInt("LooseTicks");
        entityData.set(MODE,tag.getInt("Formation"));
        lastOpen=open=mode()==LOOSE?1:0;
    }
    @Override public void tick(){
        super.tick();
        lastOpen=open;
        open=mode()==LOOSE?Math.min(1,open+.09f):Math.max(0,open-.07f);
    }
    float spread(float partial){return lastOpen+(open-lastOpen)*partial;}
    void preview(int form){
        if(isAddedToLevel())return;
        entityData.set(MODE,form==0?RING:LOOSE);
        lastOpen=open=form==0?0:1;
    }
    @Override public void previewTick(int tick){
        int form=(tick/72)%2;
        entityData.set(MODE,form==0?RING:LOOSE);
        lastOpen=open;open=Specimen.approach(open,form==0?0:1,.09f);
    }
    static boolean range(Holder<Biome> b){return RANGE.stream().anyMatch(b::is);}
    private static boolean down(Wildlife.Bellhart deer){
        return deer.isAlive() && !deer.isBaby() && !deer.isSheared();
    }
    static boolean air(LevelReader w,AABB box,Entity entity){
        var low=BlockPos.containing(box.minX,box.minY,box.minZ);
        var high=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        return w.hasChunksAt(low,high) && !w.isOutsideBuildHeight(low) && !w.isOutsideBuildHeight(high)
                && w.getWorldBorder().isWithinBounds(low) && w.getWorldBorder().isWithinBounds(high)
                && !w.containsAnyLiquid(box) && w.noCollision(entity,box);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){
        return super.checkSpawnObstruction(w) && air(w,getBoundingBox(),this);
    }
    static boolean habitat(EntityType<ShimmerMoteColony> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos pos,RandomSource rng){
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                && air(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(pos)),null);
    }
    // 鹿与虫群互记 UUID，离群后允许原鹿再接纳活群，但不会立即补生第二群
    private static boolean vacant(ServerLevel w,Wildlife.Bellhart deer){
        var data=deer.getPersistentData();
        if(!data.hasUUID(OWNER))return true;
        return w.getGameTime()>=data.getLong(RETURN)
                && !(w.getEntity(data.getUUID(OWNER)) instanceof ShimmerMoteColony other && other.isAlive() && other.with(deer));
    }
    boolean settle(ServerLevel w,Wildlife.Bellhart deer){
        if(host!=null || !down(deer) || !vacant(w,deer) || distanceToSqr(deer)>100 || !hasLineOfSight(deer))return false;
        host=deer.getUUID();
        var data=deer.getPersistentData();
        data.putUUID(OWNER,getUUID());
        data.putLong(RETURN,w.getGameTime()+24000);
        missing=loose=blocked=scatter=0;
        return true;
    }
    private static Vec3 orbit(Wildlife.Bellhart deer,double a){
        double size=deer.getScale();
        return deer.position().add(size*1.17*Math.cos(a),size*(1.04+.23*Math.sin(a*2.1)),size*1.27*Math.sin(a));
    }
    private double phase(){return tickCount*.034+(getId()&63)*2.4;}
    // 仅由附近的鹿错峰调用，避免全局查找或独立生物群系刷新
    static void dusk(ServerLevel w,Wildlife.Bellhart deer){
        if(!w.isNight() || !down(deer) || deer.getPersistentData().getLong(RETURN)>w.getGameTime()
                || !PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !range(w.getBiome(deer.blockPosition())) || w.getNearestPlayer(deer,48)==null)return;
        emerge(w,deer);
    }
    static boolean emerge(ServerLevel w,Wildlife.Bellhart deer){
        if(!down(deer) || deer.getPersistentData().getLong(RETURN)>w.getGameTime() || !vacant(w,deer)
                || w.getEntitiesOfClass(ShimmerMoteColony.class,deer.getBoundingBox().inflate(24),Entity::isAlive).size()>=3)return false;
        var colony=TYPE.get().create(w);
        if(colony==null)return false;
        colony.moveTo(orbit(deer,colony.phase()));
        if(!colony.checkSpawnObstruction(w) || !colony.hasLineOfSight(deer))return false;
        colony.wild=true;
        if(!w.addFreshEntity(colony))return false;
        if(!colony.settle(w,deer)){colony.discard();return false;}
        colony.entityData.set(MODE,RING);
        return true;
    }
    private void leave(ServerLevel w,Vec3 source){
        if(host!=null && w.getEntity(host) instanceof Wildlife.Bellhart deer){
            var data=deer.getPersistentData();
            if(data.hasUUID(OWNER) && getUUID().equals(data.getUUID(OWNER))){
                data.remove(OWNER);
                data.putLong(RETURN,w.getGameTime()+24000);
            }
        }
        host=null;
        entityData.set(MODE,LOOSE);
        scatter=28;
        search=missing=blocked=0;
        var away=position().subtract(source).multiply(1,0,1);
        if(away.lengthSqr()<.04)away=Vec3.directionFromRotation(0,random.nextFloat()*360);
        drift=away.normalize().scale(.105).add(0,.025,0);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(level() instanceof ServerLevel w)leave(w,source.getSourcePosition()==null?position():source.getSourcePosition());
        return true;
    }
    private Wildlife.Bellhart resolve(ServerLevel w){
        if(host==null)return null;
        if(!(w.getEntity(host) instanceof Wildlife.Bellhart deer)){
            if(++missing>=40)leave(w,position());
            return null;
        }
        missing=0;
        var data=deer.getPersistentData();
        if(down(deer) && distanceToSqr(deer)<=144 && data.hasUUID(OWNER) && getUUID().equals(data.getUUID(OWNER)))return deer;
        leave(w,deer.position());
        return null;
    }
    boolean circling(){
        return mode()==RING && host!=null && level() instanceof ServerLevel w && w.isNight()
                && w.getEntity(host) instanceof Wildlife.Bellhart deer && down(deer) && !deer.isInvisible() && distanceToSqr(deer)<6.25*deer.getScale()*deer.getScale();
    }
    private void seek(ServerLevel w){
        search=20;
        Wildlife.Bellhart nearest=null;
        double best=100;
        for(var deer:w.getEntitiesOfClass(Wildlife.Bellhart.class,getBoundingBox().inflate(10),ShimmerMoteColony::down)){
            double d=distanceToSqr(deer);
            if(d<best && vacant(w,deer) && hasLineOfSight(deer)){nearest=deer;best=d;}
        }
        if(nearest!=null)settle(w,nearest);
    }
    @Override public void travel(Vec3 input){
        setDeltaMovement(Vec3.ZERO);
        if(!isEffectiveAi())return;
        var w=(ServerLevel)level();
        if(scatter>0)scatter--;
        if(host==null && scatter==0 && (wild || w.isNight()) && --search<=0)seek(w);
        var deer=resolve(w);
        if(deer==null && host!=null)return;
        Vec3 step;
        if(deer!=null){
            // 日间藏入厚绒，不保留可点选的空壳
            boolean night=w.isNight() && !deer.isInvisible();
            Vec3 goal=night?orbit(deer,phase()):deer.position().add(0,.90*deer.getScale(),0);
            var delta=goal.subtract(position());
            int state=night && delta.lengthSqr()<1?RING:!night && delta.lengthSqr()<.12?DOWN:LOOSE;
            entityData.set(MODE,state);
            step=delta.scale(Math.min(.38,.30/Math.max(.01,delta.length())));
        }else{
            loose++;
            if(wild && loose>600 && !hasCustomName()){discard();return;}
            if(drift.lengthSqr()==0 || scatter==0 && loose%40==0)drift=Vec3.directionFromRotation(random.nextFloat()*18-9,random.nextFloat()*360).scale(.04);
            step=drift;
        }
        if(step.lengthSqr()<.00001)return;
        if(!air(w,getBoundingBox().expandTowards(step),this)){
            if(deer!=null && ++blocked>40)leave(w,deer.position());
            drift=Vec3.directionFromRotation(-8,random.nextFloat()*360).scale(.055);
            return;
        }
        blocked=0;
        move(MoverType.SELF,step);
    }
}
