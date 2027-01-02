package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

// The core tracks the midpoint, not the skull. Never load chunks on behalf of a distant segment.
@EventBusSubscriber(modid="miststar")
final class CanopyFanbackGiant extends FlyingMob implements FlyingAnimal {
    static final String ID="canopy_fanback_giant",DROP=ID+"_wing_membrane";
    static final float RADIUS=6.2f,HEIGHT=7.5f,HALF=29.5625f;
    static DeferredHolder<EntityType<?>, EntityType<CanopyFanbackGiant>> TYPE;
    private static final EntityDataAccessor<Byte> MOTION=SynchedEntityData.defineId(CanopyFanbackGiant.class,EntityDataSerializers.BYTE);
    private static final ResourceLocation WOODS=ResourceLocation.parse("miststar:moonlight_forest");
    private static final ResourceLocation ANCESTRAL=ResourceLocation.parse("miststar:qiyue_ancestral_land");
    private static final ResourceLocation RAINFOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    private float tuck,oldTuck,jaw,oldJaw,stride,oldStride;
    private float viewAge,viewFlight,viewFeed,viewWalk;
    private int viewTick=-1;
    private int alarm,chew,lift,glide,obstruction=-1;
    private boolean wild;
    int focus;
    // 独立包装对象避免 Entity.equals 按实体 ID 合并单人模式下客户端与服务端的注册项
    private final BodySurface surface=new BodySurface(){
        @Override public LivingEntity entity(){return CanopyFanbackGiant.this;}
        @Override public AABB extent(){return getBoundingBoxForCulling();}
        @Override public Vec3 clip(Vec3 from,Vec3 to,float padding){return CanopyFanbackGiantMesh.clip(CanopyFanbackGiant.this,from,to,padding);}
        @Override public boolean inReach(Player player,double range){return CanopyFanbackGiantMesh.inReach(CanopyFanbackGiant.this,player.getEyePosition(),range);}
    };
    static void register(){
        TYPE=Wildlife.animal(ID,CanopyFanbackGiant::new,2.625f,4.0f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,220).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,.1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if(event.getEntity() instanceof CanopyFanbackGiant giant){
                var why=event.getSpawnType();
                boolean ok=allowed(why) || why==MobSpawnType.NATURAL || why==MobSpawnType.CHUNK_GENERATION;
                var spot=ok ? findRoom(giant.level(),giant.position(),giant) : null;
                if(spot==null)event.setSpawnCancelled(true);
                else if(!spot.equals(giant.position()))giant.moveTo(spot,giant.getYRot(),0);
            }
        });
    }
    CanopyFanbackGiant(EntityType<? extends CanopyFanbackGiant> type,Level w){
        super(type,w);
        setNoGravity(true);
    }
    @Override public void onAddedToLevel(){
        super.onAddedToLevel();
        SkyHits.register(surface);
    }
    @Override public void onRemovedFromLevel(){
        SkyHits.unregister(surface);
        super.onRemovedFromLevel();
    }
    // 以世界刻同步扇翼相位，避免晚进入视野的客户端与服务端受击位置错位
    float animAge(float partial){return isAddedToLevel()?(float)(level().getGameTime()&0xFFFFL)+partial:tickCount+partial;}
    void syncView(float age,float flight,float feed,float walk){
        viewAge=age;viewFlight=flight;viewFeed=feed;viewWalk=walk;viewTick=tickCount;
    }
    boolean viewReady(){return level().isClientSide && viewTick>=0 && Math.abs(tickCount-viewTick)<=2;}
    float hitAge(){return viewReady()?viewAge:animAge(0);}
    float hitFlight(){return viewReady()?viewFlight:fold(0);}
    float hitFeed(){return viewReady()?viewFeed:bite(0);}
    float hitWalk(){return viewReady()?viewWalk:step(0);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(MOTION,(byte)0);}
    @Override public boolean isPushedByFluid(){return false;}
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType fluid){return false;}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean removeWhenFarAway(double distance){return wild && distance>180*180;}
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        if(wild)tag.putBoolean("Wild",true);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        wild=tag.getBoolean("Wild");
    }
    @Override public boolean isFlying(){return (entityData.get(MOTION)&1)!=0;}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<196*196;}
    @Override public AABB getBoundingBoxForCulling(){return volume(position()).inflate(12,6,4);}
    static AABB volume(Vec3 base){
        return new AABB(base.x-RADIUS,base.y,base.z-HALF,base.x+RADIUS,base.y+HEIGHT,base.z+HALF);
    }
    static boolean loaded(LevelReader w,AABB box){
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        if(w.isOutsideBuildHeight(lo) || w.isOutsideBuildHeight(hi)
                || !w.getWorldBorder().isWithinBounds(lo) || !w.getWorldBorder().isWithinBounds(hi))return false;
        double midZ=(box.minZ+box.maxZ)*.5;
        var coreLo=BlockPos.containing(box.minX-1,box.minY,Math.max(box.minZ,midZ-32));
        var coreHi=BlockPos.containing(box.maxX+1,box.maxY,Math.min(box.maxZ,midZ+32));
        return w.hasChunksAt(coreLo,coreHi);
    }
    // 必须覆盖原版碰撞游标的外扩边界，否则邻格伸入的形状也可能挡路。
    private static boolean emptySections(ServerLevel w,AABB box) {
        int minY=Mth.floor(box.minY-1e-7)-1,maxY=Mth.floor(box.maxY+1e-7)+1;
        if (w.isOutsideBuildHeight(minY) || w.isOutsideBuildHeight(maxY)) return false;
        int from=w.getSectionIndex(minY),to=w.getSectionIndex(maxY);
        int minX=(Mth.floor(box.minX-1e-7)-1)>>4,maxX=(Mth.floor(box.maxX+1e-7)+1)>>4;
        int minZ=(Mth.floor(box.minZ-1e-7)-1)>>4,maxZ=(Mth.floor(box.maxZ+1e-7)+1)>>4;
        for (int x=minX;x<=maxX;x++) for (int z=minZ;z<=maxZ;z++) {
            var chunk=w.getChunkSource().getChunkNow(x,z);
            if (chunk==null || chunk.getClass()!=LevelChunk.class) return false;
            for (int i=from;i<=to;i++) {
                var section=chunk.getSection(i);
                if (section.getClass()!=LevelChunkSection.class || !section.hasOnlyAir()) return false;
            }
        }
        return true;
    }

    static boolean clear(LevelReader w,AABB box,Entity self){
        if(!loaded(w,box))return false;
        // 仅对已加载的区块段做碰撞与液体检查，绝不为远端体节强载区块，常规视距下也能正常生成与飞行
        for(double z=box.minZ;z<box.maxZ;z+=16){
            double z1=Math.min(box.maxZ,z+16);
            var lo=BlockPos.containing(box.minX,box.minY,z);
            var hi=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(z1));
            if(!w.hasChunksAt(lo,hi))continue;
            var slice=new AABB(box.minX,box.minY,z,box.maxX,box.maxY,z1);
            if (w instanceof ServerLevel level && level.getClass()==ServerLevel.class && !level.isDebug()
                    && level.getServer().isSameThread() && emptySections(level,slice)) {
                if (!level.getEntityCollisions(self,slice).isEmpty()) return false;
                if (self!=null) {
                    var border=level.getWorldBorder();
                    if (border.isInsideCloseToBorder(self,slice)
                            && Shapes.joinIsNotEmpty(border.getCollisionShape(),Shapes.create(slice),BooleanOp.AND)) return false;
                }
                // 实体碰撞判定可能触发第三方回调，仍以回调后的流体为准。
                if (!emptySections(level,slice) && level.containsAnyLiquid(slice)) return false;
            } else if (!w.noCollision(self,slice) || w.containsAnyLiquid(slice)) return false;
        }
        return true;
    }
    static Vec3 findRoom(LevelReader w,Vec3 base,Entity self){
        for(int dy:new int[]{0,4,8,12,16,20,24,30,36,44,52}){
            var pos=dy==0 ? base : base.add(0,dy,0);
            if(room(w,pos,self))return pos;
        }
        return null;
    }
    static boolean room(LevelReader w,Vec3 base,Entity self){
        var box=volume(base);
        return clear(w,box,self) && w instanceof Level world && world.getEntitiesOfClass(CanopyFanbackGiant.class,box.inflate(RADIUS,HEIGHT,HALF),
                e->e!=self && e.isAlive() && volume(e.position()).intersects(box)).isEmpty();
    }
    static boolean allowed(MobSpawnType why){
        return why==MobSpawnType.COMMAND || why==MobSpawnType.SPAWN_EGG || why==MobSpawnType.DISPENSER;
    }
    private static boolean home(Holder<net.minecraft.world.level.biome.Biome> b){
        return b.is(WOODS) || b.is(ANCESTRAL) || b.is(RAINFOREST);
    }
    static boolean habitat(EntityType<CanopyFanbackGiant> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r){
        if(!room(w,Vec3.atBottomCenterOf(p),null))return false;
        if(allowed(why))return true;
        return (why==MobSpawnType.NATURAL || why==MobSpawnType.CHUNK_GENERATION)
                && PlanetEcology.nativeWorld(w.getLevel()) && home(w.getBiome(p))
                && w.getEntitiesOfClass(CanopyFanbackGiant.class,new AABB(p).inflate(220),Entity::isAlive).isEmpty();
    }
    @SubscribeEvent public static void migrate(PlayerTickEvent.Post event){
        var p=event.getEntity();
        if(!(p.level() instanceof ServerLevel w) || p.isSpectator() || p.tickCount%720!=0
                || !PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !home(w.getBiome(p.blockPosition())) || w.random.nextInt(5)!=0)return;
        if(!w.getEntitiesOfClass(CanopyFanbackGiant.class,p.getBoundingBox().inflate(220),Entity::isAlive).isEmpty())return;
        var spot=p.blockPosition().offset(w.random.nextInt(49)-24,0,w.random.nextInt(33)-16);
        if(!w.hasChunkAt(spot))return;
        int ground=w.getHeight(Heightmap.Types.MOTION_BLOCKING,spot.getX(),spot.getZ());
        for(int liftY:new int[]{24,38,52}){
            var at=spot.atY(ground+liftY);
            if(!habitat(TYPE.get(),w,MobSpawnType.NATURAL,at,w.random))continue;
            var giant=TYPE.get().create(w);
            if(giant==null)return;
            giant.moveTo(Vec3.atBottomCenterOf(at),w.random.nextBoolean()?0:180,0);
            giant.wild=true;
            w.addFreshEntity(giant);
            return;
        }
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){return room(w,position(),this);}
    void preview(int form){
        if(!isAddedToLevel()){
            focus=form;
            if(form==2)oldTuck=tuck=1;
        }
    }
    float fold(float f){return Mth.lerp(f,oldTuck,tuck);}
    float bite(float f){return focus==1?.5f+.5f*Mth.sin((tickCount+f)*.12f):Mth.lerp(f,oldJaw,jaw);}
    float step(float f){return Mth.lerp(f,oldStride,stride);}
    @Override public void tick(){
        super.tick();
        oldTuck=tuck;oldJaw=jaw;oldStride=stride;
        tuck=Mth.approach(tuck,isFlying()?1:0,.1f);
        jaw=Mth.approach(jaw,(entityData.get(MOTION)&2)!=0?1:0,.08f);
        stride=Mth.approach(stride,(entityData.get(MOTION)&4)!=0?1:0,.15f);
    }
    @Override public boolean hurt(DamageSource damage,float amount){
        if(!super.hurt(damage,amount))return false;
        alarm=70;
        chew=0;
        return true;
    }
    // Only the newly swept slab needs voxel checks. Keep a staggered recheck of the interior.
    static AABB slab(AABB box,double dy,double dz){
        if(dy>0)return new AABB(box.minX,box.maxY,box.minZ,box.maxX,box.maxY+dy,box.maxZ);
        if(dy<0)return new AABB(box.minX,box.minY+dy,box.minZ,box.maxX,box.minY,box.maxZ);
        return new AABB(box.minX,box.minY,box.minZ+dz,box.maxX,box.maxY,box.minZ);
    }
    boolean advance(double dy,double dz){
        var old=volume(position());
        if(!loaded(level(),old.move(0,dy,dz)) || !clear(level(),slab(old,dy,dz),this))return false;
        move(MoverType.SELF,new Vec3(0,dy,dz));
        return true;
    }
    private boolean browse(ServerLevel w){
        var p=blockPosition().north(30).above(2);
        for(int y=-2;y<=2;y++){
            var q=p.above(y);
            if(w.hasChunkAt(q) && w.getBlockState(q).is(BlockTags.LEAVES))return true;
        }
        return false;
    }
    private void wind(ServerLevel w){
        for(int i=0;i<3;i++){
            double pz=getZ()-23.3+((tickCount/4+3*i)%10)*5.4;
            var pos=BlockPos.containing(getX(),getY()+1.42,pz);
            if(w.hasChunkAt(pos))
                w.sendParticles(ParticleTypes.CLOUD,getX()+(i%2==0?-2.4:2.4),getY()+1.42,pz,3,.4,.12,.45,.045);
        }
    }
    @Override public void travel(Vec3 input){
        if(!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        setDeltaMovement(Vec3.ZERO);
        if(tickCount%4!=0)return;
        var box=volume(position());
        if(!loaded(w,box)){entityData.set(MOTION,(byte)(isFlying()?1:0));return;}
        boolean flying=isFlying();
        int slice=obstruction>=0?obstruction:(tickCount/4)%6;
        double start=box.minZ+slice*10;
        if(!clear(w,new AABB(box.minX,box.minY,start,box.maxX,box.maxY,slice==5?box.maxZ:Math.min(box.maxZ,start+10)),this)){
            obstruction=slice;
            entityData.set(MOTION,(byte)(flying?1:0));
            return;
        }
        obstruction=-1;
        if(tickCount%20==0 || tickCount==4){
            flying=clear(w,slab(box,-.0625,0),this);
            if(!flying && chew==0 && alarm==0 && browse(w))chew=28;
            if(!flying && chew==0 && (alarm>0 || tickCount%720==0)){
                lift=12;glide=24;
            }
        }
        if(alarm>0)alarm=Math.max(0,alarm-4);
        if(chew>0)chew=Math.max(0,chew-4);
        boolean moved=false;
        if(lift>0){
            if(advance(.25,0)){lift--;flying=true;}else{lift=glide=0;}
        }else if(flying && glide==0){
            if(advance(-.25,0)){if(tickCount%12==0)wind(w);}
            else {
                flying=false;
                double hx=getX(),hy=getY()+.91,hz=getZ()-27.6;
                if(w.hasChunkAt(BlockPos.containing(hx,hy,hz)))w.playSound(null,hx,hy,hz,
                        SoundEvents.RAVAGER_ROAR,SoundSource.NEUTRAL,1.25f,.68f);
            }
        }else if(chew==0){
            if(glide>0)glide--;
            moved=advance(0,alarm>0?-.56:flying?-.48:-.23);
        }
        entityData.set(MOTION,(byte)((flying?1:0)|(chew>0?2:0)|(moved&&!flying?4:0)));
    }
}
