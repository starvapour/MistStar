package cn.miststar;

import java.util.UUID;
import cn.miststar.weather.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 第 329、333、334 章。望气者的一圈眼睛能同时看到各个方向。 */
final class Ringeye extends PathfinderMob {
    static final String ID="tianyuan_ringeye_folk",DROP=ID+"_reading";
    static final float WIDTH=1.5f,HEIGHT=1.9375f;
    static DeferredHolder<EntityType<?>, EntityType<Ringeye>> TYPE;
    private static final EntityDataAccessor<Byte> LOAD=SynchedEntityData.defineId(Ringeye.class,EntityDataSerializers.BYTE);
    private UUID recipient;
    private Vec3 origin,previous;
    private double sweep;
    private boolean awaitingRoom;
    private int remaining,shy;
    private boolean given;

    static void register() {
        TYPE=Wildlife.animal(ID,Ringeye::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,16).add(Attributes.MOVEMENT_SPEED,.24).add(Attributes.FOLLOW_RANGE,12));
        Wildlife.item(DROP,Observation::new);
    }
    Ringeye(EntityType<? extends Ringeye> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LOAD,(byte)0);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new FloatGoal(this));
        goalSelector.addGoal(2,new PanicGoal(this,1.1));
        goalSelector.addGoal(6,new RandomLookAroundGoal(this));
    }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    int load() { return entityData.get(LOAD); }
    private void pose(int n) { entityData.set(LOAD,(byte)n); }
    void preview(int form) { if (!isAddedToLevel()) pose(Math.clamp(form,0,2)); }
    static boolean habitat(EntityType<Ringeye> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r) {
        if (!CanopyFanbackGiant.allowed(why)) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!CanopyFanbackGiant.clear(w,box,null)) return false;
        for (var block:BlockPos.betweenClosed(BlockPos.containing(box.minX,p.getY()-1,box.minZ),
                BlockPos.containing(box.maxX,p.getY()-1,box.maxZ))) {
            if (!w.getBlockState(block).isFaceSturdy(w,block,Direction.UP)) return false;
        }
        return true;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,why,blockPosition(),random);
    }

    private static void tell(Player p,String key,Object... args) {
        p.displayClientMessage(Component.translatable("message.miststar.ringeye."+key,args),true);
    }
    private boolean clear(Player p,double reach) {
        if (!isAlive() || !p.isAlive() || p.isRemoved() || p.isSpectator() || p.level()!=level()) return false;
        var a=getEyePosition();
        var b=p.getEyePosition();
        return a.distanceToSqr(b)<=reach*reach && CanopyFanbackGiant.loaded(level(),new AABB(a,b))
                && level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this)).getType()==HitResult.Type.MISS;
    }
    private boolean supported() {
        var box=getBoundingBox();
        if (isPassenger() || !CanopyFanbackGiant.loaded(level(),box) || level().containsAnyLiquid(box)) return false;
        int y=blockPosition().getY()-1;
        if (Math.abs(getY()-y-1)>.05) return false;
        for (var p:BlockPos.betweenClosed(BlockPos.containing(box.minX,y,box.minZ),BlockPos.containing(box.maxX,y,box.maxZ))) {
            if (!level().getBlockState(p).isFaceSturdy(level(),p,Direction.UP)) return false;
        }
        return true;
    }
    private void finish() {
        recipient=null;
        origin=previous=null;
        sweep=remaining=0;
        awaitingRoom=false;
        pose(0);
    }
    private void cancel() {
        if (recipient!=null && level() instanceof ServerLevel w && w.getEntity(recipient) instanceof ServerPlayer p)
            tell(p,"cancel");
        finish();
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty()) return super.mobInteract(p,hand);
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!(p instanceof ServerPlayer) || !clear(p,3.5) || isNoAi()) return InteractionResult.PASS;
        if (given) tell(p,"given");
        else if (recipient!=null) tell(p,!recipient.equals(p.getUUID())?"busy":awaitingRoom?"full":"start");
        else if (shy>0) tell(p,"guard");
        else if (!supported()) tell(p,"support");
        else if (p.position().subtract(position()).horizontalDistanceSqr()<1.44) tell(p,"back");
        else {
            recipient=p.getUUID();
            origin=position();
            previous=p.position().subtract(origin);
            remaining=600;
            getNavigation().stop();
            pose(1);
            tell(p,"start");
        }
        return InteractionResult.CONSUME;
    }
    private void offer(ServerPlayer p) {
        var card=new ItemStack(Wildlife.get(DROP));
        var pack=p.getInventory();
        boolean room=pack.items.stream().anyMatch(s->s.isEmpty()
                || ItemStack.isSameItemSameComponents(s,card) && s.getCount()<s.getMaxStackSize());
        if (!room || !pack.add(card)) {
            if (!awaitingRoom) tell(p,"full");
            awaitingRoom=true;
            return;
        }
        given=true;
        finish();
        Survey.inventory(p);
        Wildlife.award(p,"sky_in_the_round");
        tell(p,"received");
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (shy>0 && --shy==0) pose(0);
        if (recipient==null || !(level() instanceof ServerLevel w)) return;
        if (--remaining<=0 || !(w.getEntity(recipient) instanceof ServerPlayer p) || !clear(p,6)
                || position().distanceToSqr(origin)>.04 || !supported()) {
            cancel();
            return;
        }
        getNavigation().stop();
        var point=p.position().subtract(origin);
        double turn=Math.atan2(previous.x*point.z-previous.z*point.x,previous.x*point.x+previous.z*point.z);
        if (point.horizontalDistanceSqr()<1.44 || point.distanceToSqr(previous)>2.25 || Math.abs(turn)>.85) {
            cancel();
            return;
        }
        previous=point;
        if (awaitingRoom) {
            if (remaining%5==0) offer(p);
            return;
        }
        int last=(int)(Math.abs(sweep)*2/Math.PI);
        sweep+=turn;
        int now=(int)(Math.abs(sweep)*2/Math.PI);
        // 累计有符号的夹角，来回折返不能代替绕行。末端留出一步的误差。
        if (Math.abs(sweep)>=Math.PI*2-.10) offer(p);
        else if (now!=last) tell(p,"quarter",now);
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (!level().isClientSide) {
            cancel();
            shy=80;
            pose(2);
        }
        return true;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("ReadingGiven",given);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        given=tag.getBoolean("ReadingGiven");
        shy=0;
        finish();
    }

    // 对应 WeatherView 的优先级，记录片只识别可见天象；专服不加载客户端。
    static WeatherKind visible(WeatherSample sample) {
        WeatherKind best=null;
        int priority=0;
        for (var k:WeatherSample.KINDS) {
            if (sample.get(k)<=0) continue;
            int rank=switch(k) {
                case RADIATION,WARMTH -> 0;
                case SEA_FOG,DAWN_FOG,CLOUD_RAIN,CANOPY_RAIN -> 1;
                case STAR_THUNDER -> 2;
                default -> 3;
            };
            if (rank>priority || rank==priority && best!=null && sample.get(k)>sample.get(best)) {
                priority=rank;
                best=k;
            }
        }
        return best;
    }
    static String sky(ServerLevel w,BlockPos pos) {
        if (!LocalWeather.outdoors(w,pos)) return "message.miststar.ringeye.cover";
        if (w.dimension()==Cocoon.KEY) return CocoonTide.get(w).current(w);
        var kind=visible(LocalWeather.at(w,pos));
        if (kind!=null) return "weather.miststar."+kind.key;
        if (Transit.lunar(w)) return "weather.miststar.calm";
        var wet=PlanetEcology.nativeWorld(w)?LocalWeather.precipitation(w,pos)
                :w.isRaining()?w.getBiome(pos).value().getPrecipitationAt(pos):Biome.Precipitation.NONE;
        return "weather.miststar."+switch(wet) {
            case RAIN -> w.isThundering()?"star_thunder":"rain";
            case SNOW -> "snow";
            default -> "clear";
        };
    }
    private static final class Observation extends Item {
        Observation() { super(new Item.Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            if (w instanceof ServerLevel level && p instanceof ServerPlayer player) {
                tell(p,"read",Component.translatable(sky(level,LocalWeather.observation(player))));
                p.getCooldowns().addCooldown(this,20);
            }
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),w.isClientSide);
        }
    }
}
