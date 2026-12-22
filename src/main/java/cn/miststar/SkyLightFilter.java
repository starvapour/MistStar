package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;

// Ch. 574, 1338. An observable patch of the continuous layer, not a count of its constituent molecules.
@EventBusSubscriber(modid="miststar")
final class SkyLightFilter extends FlyingMob implements FlyingAnimal {
    static final String ID="sky_light_filter_volume",DROP="sky_light_filter_gas_disk",NOTE="sky_light_filter_field_note";
    static final int LIMIT=8,SPACING=112;
    static final float WIDTH=2.9375f,HEIGHT=1.875f;
    static DeferredHolder<EntityType<?>, EntityType<SkyLightFilter>> TYPE;
    private static final ResourceLocation VAULT=ResourceLocation.parse("miststar:cloud_vault");
    private static final Map<ServerLevel,Set<Integer>> ACTIVE=new WeakHashMap<>();
    private boolean wild;
    private int preview,idle;
    private Vec3 wind=Vec3.ZERO;
    static void register(){
        TYPE=Wildlife.animal(ID,SkyLightFilter::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,4).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,.028));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(NOTE,()->new Item(new Item.Properties()));
    }
    SkyLightFilter(EntityType<? extends SkyLightFilter> type,Level w){
        super(type,w);
        setNoGravity(true);
    }
    @Override public boolean isFlying(){return true;}
    @Override public boolean isPushable(){return false;}
    @Override protected void pushEntities(){}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean removeWhenFarAway(double d){return false;}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<280*280;}
    void preview(int form){if(!isAddedToLevel())preview=form;}
    int form(){return preview;}
    boolean sample(){return wild;}
    static int count(ServerLevel w){return ACTIVE.getOrDefault(w,Set.of()).size();}
    @Override public void onAddedToLevel(){
        super.onAddedToLevel();
        if(wild && level() instanceof ServerLevel w)ACTIVE.computeIfAbsent(w,k->new HashSet<>()).add(getId());
    }
    @Override public void onRemovedFromLevel(){
        if(level() instanceof ServerLevel w && ACTIVE.containsKey(w)){
            var ids=ACTIVE.get(w);
            ids.remove(getId());
            if(ids.isEmpty())ACTIVE.remove(w);
        }
        super.onRemovedFromLevel();
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);
        t.putBoolean("SkySample",wild);
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);
        wild=t.getBoolean("SkySample");
    }
    static boolean clear(LevelReader w,AABB box,Entity self){
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        return !w.isOutsideBuildHeight(lo) && !w.isOutsideBuildHeight(hi) && w.getWorldBorder().isWithinBounds(lo)
                && w.getWorldBorder().isWithinBounds(hi) && w.hasChunksAt(lo.offset(-1,0,-1),hi.offset(1,0,1))
                && w.noCollision(self,box) && !w.containsAnyLiquid(box);
    }
    static int floor(int ground){return Math.max(216,ground+120);}
    static boolean upper(Level w,BlockPos p){
        return PlanetEcology.nativeWorld(w) && p.getY()>=216 && p.getY()<w.getMaxBuildHeight()-3
                && w.hasChunkAt(p) && w.getBiome(p).is(VAULT)
                && p.getY()>=floor(w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ()));
    }
    static boolean habitat(EntityType<SkyLightFilter> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r){
        if(!clear(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null))return false;
        if(why!=MobSpawnType.NATURAL && why!=MobSpawnType.CHUNK_GENERATION)return true;
        if(!(w instanceof ServerLevel world) || !upper(world,p) || count(world)>=LIMIT)return false;
        return world.getEntitiesOfClass(SkyLightFilter.class,new AABB(p).inflate(SPACING,world.getHeight(),SPACING),Entity::isAlive).isEmpty();
    }
    // One attempt per active native world per interval. High observers get priority.
    @SubscribeEvent public static void drift(LevelTickEvent.Post event){
        if(!(event.getLevel() instanceof ServerLevel w) || w.getGameTime()%240!=0 || !PlanetEcology.nativeWorld(w)
                || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || w.players().isEmpty() || count(w)>=LIMIT)return;
        ServerPlayer high=null,low=null;
        int top=0,bottom=0;
        for(var p:w.players())if(p.isAlive() && !p.isSpectator()){
            if(p.getY()>=216){
                if(w.random.nextInt(++top)==0)high=p;
            }else if(p.getY()>=w.getSeaLevel()-2 && w.canSeeSky(p.blockPosition()) && w.random.nextInt(++bottom)==0)low=p;
        }
        var player=high!=null?high:low;
        if(player==null || high==null && w.random.nextInt(3)!=0)return;
        int dx=(w.random.nextBoolean()?1:-1)*(8+w.random.nextInt(13));
        trySpawn(w,player.blockPosition().offset(dx,0,w.random.nextInt(31)-15));
    }
    static SkyLightFilter trySpawn(ServerLevel w,BlockPos column){
        if(!PlanetEcology.nativeWorld(w) || !w.hasChunksAt(column.offset(-3,0,-3),column.offset(3,0,3)) || count(w)>=LIMIT)return null;
        if(w.getChunkAt(column).getFullStatus()!=net.minecraft.server.level.FullChunkStatus.ENTITY_TICKING)return null;
        int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING,column.getX(),column.getZ());
        int low=Math.max(floor(h)+4,Math.max(256,w.getMaxBuildHeight()-58));
        int y=Math.max(low,Math.min(column.getY()+4,w.getMaxBuildHeight()-9));
        if(y>=w.getMaxBuildHeight()-5)return null;
        var p=column.atY(y);
        if(!habitat(TYPE.get(),w,MobSpawnType.NATURAL,p,w.random))return null;
        var cloud=TYPE.get().create(w);
        if(cloud==null)return null;
        cloud.wild=true;
        cloud.moveTo(Vec3.atBottomCenterOf(p));
        return w.addFreshEntity(cloud)?cloud:null;
    }
    @Override public void travel(Vec3 input){
        if(!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        setDeltaMovement(Vec3.ZERO);
        if(wild && tickCount%80==0 && !hasCustomName() && !isPersistenceRequired()){
            var ids=ACTIVE.get(w);
            if(ids!=null && ids.size()>LIMIT && ids.stream().filter(i->i<getId()).count()>=LIMIT){discard();return;}
            if(!upper(w,blockPosition()) || w.getNearestPlayer(this,240)==null){
                if(++idle>=3){discard();return;}
            }else idle=0;
        }
        if(wind.lengthSqr()==0 || tickCount%180==0){
            double a=(getId()*.91+tickCount*.0028);
            wind=new Vec3(Math.cos(a)*.024,0,Math.sin(a)*.024);
        }
        var v=wind.add(0,.006*Math.sin((tickCount+getId())*.043),0);
        var q=BlockPos.containing(position().add(v));
        if(clear(w,getBoundingBox().expandTowards(v),this) && (!wild || blockPosition().equals(q) || upper(w,q)))
            move(MoverType.SELF,v);
        else wind=wind.yRot(1.78f);
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand){
        var held=player.getItemInHand(hand);
        if(player.level()!=level() || !held.is(Items.PAPER) || !isAlive() || !upper(level(),blockPosition()))return super.mobInteract(player,hand);
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer sp) || LocalWeather.obscured(sp.serverLevel(),blockPosition()))return InteractionResult.PASS;
        held.consume(1,player);
        player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(NOTE)));
        Wildlife.award(sp,"between_us_and_the_sun");
        return InteractionResult.CONSUME;
    }
}
