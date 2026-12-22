package cn.miststar;

import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import cn.miststar.weather.WeatherSample;
import static cn.miststar.weather.WeatherKind.*;

final class SailRaft extends Boat {
    static final String ID="forgewire_arcbamboo_raft";
    static final DeferredHolder<EntityType<?>, EntityType<SailRaft>> TYPE=Miststar.ENTITIES.register(ID,
            ()->EntityType.Builder.<SailRaft>of(SailRaft::new,MobCategory.MISC)
                .sized(1.375f,.5625f).eyeHeight(.5625f).clientTrackingRange(10).build("miststar:"+ID));
    private static final EntityDataAccessor<Boolean> RAISED=SynchedEntityData.defineId(SailRaft.class,EntityDataSerializers.BOOLEAN);
    private boolean forward;
    private UUID helmsman;
    private Vec3 previous;
    private double run;
    private int notice=-1;
    static void register() {Wildlife.item(ID,Kit::new);}
    private SailRaft(EntityType<? extends SailRaft> type,Level level) {
        super(type,level);
        setVariant(Boat.Type.BAMBOO);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(RAISED,false);
    }
    @Override public void setVariant(Boat.Type variant) {super.setVariant(Boat.Type.BAMBOO);}
    @Override public Item getDropItem() {return Wildlife.get(ID);}
    @Override public ItemEntity spawnAtLocation(ItemLike item) {
        // Only the hard landing path drops planks. Normal recovery remains VehicleEntity.destroy.
        return super.spawnAtLocation(item==Boat.Type.BAMBOO.getPlanks()?Wildlife.get("arcbamboo"):item);
    }
    @Override public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1.1,.35,1.1).expandTowards(0,2.5,0);
    }
    @Override public void setInput(boolean left,boolean right,boolean up,boolean down) {
        super.setInput(left,right,up,down);
        forward=up && !down;
    }
    static boolean squall(WeatherSample s) {
        return s.get(OCEAN_STORM)>0 || s.get(TORNADO)>0 || s.get(VORTEX)>0 ||
                s.get(SANDSTORM)>0 || s.get(BLIZZARD)>0;
    }
    boolean open(ServerLevel w) {
        var mast=blockPosition().above();
        if(!isInWater() || isUnderWater() || Transit.lunar(w) || !w.dimensionType().hasSkyLight()
                || !LocalWeather.outdoors(w,mast) || !w.canSeeSky(mast))return false;
        // Radius encloses the upper leaf at any yaw, without counting the passengers as obstructions.
        var box=new AABB(getX()-1.1,getY()+.55,getZ()-1.1,getX()+1.1,getY()+2.94,getZ()+1.1);
        return w.hasChunksAt(blockPosition().offset(-2,0,-2),blockPosition().offset(2,3,2))
                && w.noBlockCollision(this,box) && !squall(LocalWeather.at(w,mast));
    }
    private boolean driving() {
        return getControllingPassenger() instanceof Player && getPaddleState(0) && getPaddleState(1);
    }
    int trim() {
        if(!entityData.get(RAISED))return -1;
        return driving() && SailTrim.gain(level().getGameTime(),getYRot())>0?1:0;
    }
    private static Vec3 heading(float yaw) {
        double a=Math.toRadians(yaw);
        return new Vec3(-Math.sin(a),0,Math.cos(a));
    }
    @Override public void tick() {
        super.tick();
        if(isRemoved())return;
        if(level() instanceof ServerLevel w) {
            // Static, unattended rafts refresh at a lower frequency. Never push them with the weather.
            if(isVehicle() || tickCount==1 || (tickCount+getId())%10==0)entityData.set(RAISED,open(w));
            observe(w);
        } else if(isControlledByLocalInstance() && forward && isInWater() && !isUnderWater() && trim()>0) {
            // Boat.controlBoat and the movement packet both belong to the steering client.
            var v=getDeltaMovement();
            double gain=SailTrim.gain(level().getGameTime(),getYRot());
            double extra=SailTrim.lift(gain,v.horizontalDistance(),forward);
            if(extra>0)setDeltaMovement(v.add(heading(getYRot()).scale(extra)));
        }
    }
    private void observe(ServerLevel w) {
        if(!(getControllingPassenger() instanceof ServerPlayer p)) {
            helmsman=null;
            run=0;previous=null;notice=-1;
            return;
        }
        if(!p.getUUID().equals(helmsman)) {
            helmsman=p.getUUID();
            run=0;previous=null;notice=-1;
        }
        int state=trim(),wind=state<0?4:SailTrim.course(w.getGameTime());
        if(wind!=notice) {
            String direction=switch(wind) {
                case 0 -> "east";case 1 -> "south";case 2 -> "west";case 3 -> "north";default -> "fold";
            };
            p.displayClientMessage(Component.translatable("message.miststar.sail_raft."+direction),true);
            notice=wind;
        }
        if(state<=0 || previous==null)run=0;
        else if(run<SailTrim.REQUIRED) {
            Vec3 d=position().subtract(previous);
            run=SailTrim.record(run,d.dot(heading(getYRot())),d.lengthSqr());
            if(run>=SailTrim.REQUIRED)Wildlife.award(p,"leaf_before_the_wind");
        }
        previous=position();
    }
    static final class Kit extends Item {
        Kit(){super(new Properties().stacksTo(1));}
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            var hit=getPlayerPOVHitResult(level,player,ClipContext.Fluid.ANY);
            if(hit.getType()!=HitResult.Type.BLOCK)return InteractionResultHolder.pass(stack);
            var reach=player.getBoundingBox().expandTowards(player.getViewVector(1).scale(5)).inflate(1);
            for(var e:level.getEntities(player,reach,EntitySelector.NO_SPECTATORS))
                if(e.isPickable() && e.getBoundingBox().inflate(e.getPickRadius()).contains(player.getEyePosition()))
                    return InteractionResultHolder.pass(stack);
            var raft=TYPE.get().create(level);
            if(raft==null)return InteractionResultHolder.fail(stack);
            raft.setPos(hit.getLocation());
            raft.setYRot(player.getYRot());
            if(level instanceof ServerLevel w)EntityType.<SailRaft>createDefaultStackConfig(w,stack,player).accept(raft);
            if(!level.noCollision(raft))return InteractionResultHolder.fail(stack);
            if(level instanceof ServerLevel w) {
                if(!w.addFreshEntity(raft))return InteractionResultHolder.fail(stack);
                w.gameEvent(player,GameEvent.ENTITY_PLACE,raft.position());
                stack.consume(1,player);
            }
            player.awardStat(Stats.ITEM_USED.get(this));
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
    }
}
