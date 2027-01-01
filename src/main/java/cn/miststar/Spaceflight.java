package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Spaceflight {
    private static final String KEY="miststar:moon_flight";
    private static final int IGNITION=100,ORBIT=300,LANDING=900;

    record Phase(int tick,String route) implements CustomPacketPayload {
        static final Type<Phase> TYPE=MiststarPayloads.type("rocket_flight");
        @Override public Type<Phase> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(Phase.TYPE,StreamCodec.ofMember(
                (s,b)->{b.writeVarInt(s.tick());b.writeUtf(s.route());},
                b->new Phase(b.readVarInt(),b.readUtf())),(s,ctx)->RocketVisuals.flight(s.tick(),s.route()));
    }

    static void register() {
        Seat.register();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event)->{
            for (var player:event.getServer().getPlayerList().getPlayers()) if (active(player)) tick(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event)->{
            if (event.getEntity() instanceof ServerPlayer player && player.getVehicle() instanceof Seat seat) {
                player.stopRiding();
                seat.discard();
            }
        });
        // 原版在离座后会清空潜行标志，此时先记录跳过请求，维度切换留到服务端刻末
        NeoForge.EVENT_BUS.addListener((EntityMountEvent event)->{
            if (!event.isDismounting() || !(event.getEntityBeingMounted() instanceof Seat)
                    || !(event.getEntityMounting() instanceof ServerPlayer p) || !p.isShiftKeyDown() || !active(p)) return;
            var data=p.getPersistentData().getCompound(KEY);
            if (data.getInt("Time")>=ORBIT) data.putInt("Time",LANDING);
        });
    }

    static boolean active(ServerPlayer player) { return player.getPersistentData().contains(KEY); }

    static boolean ready(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && !player.isSleeping() && !player.isSpectator()
                && !player.isPassenger() && !StarReset.queued(player.server) && !Transit.active(player);
    }

    // 飞行记录跟随乘员独立保存。发射台和座椅都不保存第二份载荷，重登无需加载原发射场
    static boolean launch(ServerPlayer player,RocketCore pad,String route,boolean pilot) {
        if (!ready(player) || !Transit.MOONS.containsKey(route) || player.server.getLevel(Transit.MOONS.get(route))==null) return false;
        var record=new CompoundTag();
        var center=RocketPlan.at(pad.getBlockPos(),pad.facing(),0,0,8);
        Transit.capture(player,record);
        record.putBoolean("FromPad",true);
        record.putLong("Center",center.asLong());
        record.putString("Route",route);
        record.putInt("Time",IGNITION);
        record.putBoolean("Pilot",pilot);
        if (player.containerMenu!=player.inventoryMenu) player.closeContainer();
        if (!seat(player,record)) return false;
        player.getPersistentData().put(KEY,record);
        if (pilot) {
            var level=player.serverLevel();
            level.playSound(null,center,SoundEvents.GENERIC_EXPLODE.value(),SoundSource.BLOCKS,3f,.55f);
            level.sendParticles(ParticleTypes.CLOUD,center.getX()+.5,center.getY()+1.6,center.getZ()+.5,110,3,.3,3,.18);
        }
        Wildlife.award(player,"rocket_launch");
        return true;
    }

    private static Vec3 origin(CompoundTag record) {
        return new Vec3(record.getDouble("x"),record.getDouble("y"),record.getDouble("z"));
    }

    private static boolean seat(ServerPlayer player,CompoundTag record) {
        var level=player.serverLevel();
        var seat=new Seat(Seat.TYPE.get(),level);
        seat.home=origin(record);
        seat.move(record);
        seat.setOldPosAndRot();
        seat.setYRot(player.getYRot());
        if (!level.addFreshEntity(seat) || !player.startRiding(seat,true)) {
            seat.discard();
            return false;
        }
        PacketDistributor.sendToPlayer(player,new Phase(record.getInt("Time"),record.getString("Route")));
        return true;
    }

    private static void tick(ServerPlayer player) {
        var data=player.getPersistentData().getCompound(KEY);
        int time=data.getInt("Time");
        String route=data.getString("Route");
        if (!player.isAlive() || player.isRemoved() || player.isSpectator() || !Transit.MOONS.containsKey(route)
                || !player.level().dimension().location().toString().equals(data.getString("world"))) {
            finish(player);
            return;
        }
        player.resetFallDistance();
        if (time>=LANDING || time>=ORBIT && player.isShiftKeyDown()) {
            arrive(player,data);
            return;
        }
        if (player.getVehicle() instanceof Seat seat) seat.move(data);
        else if (!seat(player,data)) {
            arrive(player,data);
            return;
        }
        if (data.getBoolean("Pilot") && time<240 && time%4==0) {
            var level=player.serverLevel();
            var pos=player.getVehicle().position().add(0,-30,0);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,pos.x,pos.y,pos.z,8,1.2,.2,1.2,.035);
            if (time%20==0) level.playSound(null,BlockPos.containing(pos),SoundEvents.FIREWORK_ROCKET_LAUNCH,
                    SoundSource.BLOCKS,2,.5f);
        }
        data.putInt("Time",time+1);
    }

    private static void finish(ServerPlayer player) {
        player.getPersistentData().remove(KEY);
        if (player.getVehicle() instanceof Seat seat) {
            player.stopRiding();
            seat.discard();
        }
        if (!player.isRemoved()) PacketDistributor.sendToPlayer(player,new Phase(-1,""));
    }

    private static void arrive(ServerPlayer player,CompoundTag record) {
        finish(player);
        if (!Transit.visit(player,record.getString("Route"),record)) {
            var point=origin(record);
            if (!Transit.safe(player.serverLevel(),point)) point=Transit.arrival(player,player.serverLevel());
            if (point!=null) player.connection.teleport(point.x,point.y,point.z,player.getYRot(),player.getXRot());
            player.displayClientMessage(Rocket.text("divert"),false);
            return;
        }
        if (record.getBoolean("Pilot")) placeLander(player);
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("towel.miststar.return"),false);
    }

    // 只在空旷岩地软着陆，不替换遗址或玩家建筑。地面拥挤时把折叠登月舱交回驾驶员
    private static void placeLander(ServerPlayer player) {
        var world=player.serverLevel();
        var start=player.blockPosition();
        for (var near:BlockPos.spiralAround(start,8,Direction.EAST,Direction.SOUTH)) {
            if (near.distSqr(start)<16) continue;
            for (int dy=1;dy>=-2;dy--) {
                var pos=near.above(dy).immutable();
                if (!world.hasChunkAt(pos) || !world.mayInteract(player,pos) || !world.getWorldBorder().isWithinBounds(pos)
                        || !world.getBlockState(pos.below()).isFaceSturdy(world,pos.below(),Direction.UP)
                        || !world.isEmptyBlock(pos) || !clear(world,pos)) continue;
                var front=Direction.getNearest(start.getX()-pos.getX(),0,start.getZ()-pos.getZ());
                var state=Rocket.block(Rocket.LANDER).defaultBlockState().setValue(Machines.FACING,front);
                if (world.setBlock(pos,state,Block.UPDATE_ALL)) {
                    player.displayClientMessage(Rocket.text("landed",pos.getX(),pos.getY(),pos.getZ()),false);
                    return;
                }
            }
        }
        player.getInventory().placeItemBackInInventory(new ItemStack(Rocket.get(Rocket.LANDER)));
        player.displayClientMessage(Rocket.text("packed"),false);
    }

    private static boolean clear(ServerLevel level,BlockPos pos) {
        var min=pos.offset(-1,0,-1);
        var max=pos.offset(1,2,1);
        if (!level.hasChunksAt(min,max) || !level.getEntities((Entity)null,AABB.encapsulatingFullBlocks(min,max)).isEmpty()) return false;
        for (var part:BlockPos.betweenClosed(min,max)) if (!level.isEmptyBlock(part)) return false;
        return true;
    }

    static final class Seat extends Entity {
        static final DeferredHolder<EntityType<?>,EntityType<Seat>> TYPE=Miststar.ENTITIES.register("rocket_seat",()->
                EntityType.Builder.<Seat>of(Seat::new,MobCategory.MISC).sized(.5f,.35f).noSave().noSummon()
                        .clientTrackingRange(8).updateInterval(1).build("miststar:rocket_seat"));
        private Vec3 home=Vec3.ZERO;

        static void register() {}

        private Seat(EntityType<? extends Seat> type,Level level) {
            super(type,level);
            setNoGravity(true);
        }

        @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
        @Override protected void addAdditionalSaveData(CompoundTag tag) {}
        @Override protected void readAdditionalSaveData(CompoundTag tag) {}
        @Override public boolean canUsePortal(boolean passengers) { return false; }
        @Override protected boolean canAddPassenger(Entity passenger) { return !isVehicle() && passenger instanceof Player; }
        @Override public Vec3 getPassengerRidingPosition(Entity passenger) { return position(); }
        @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
            return level().isClientSide?position():home;
        }

        private void move(CompoundTag record) {
            var center=BlockPos.of(record.getLong("Center"));
            double q=Math.clamp((record.getInt("Time")-IGNITION)/200d,0,1);
            double y=Math.min(level().getMaxBuildHeight()-2,center.getY()+32+140*q*q);
            setPos(center.getX()+.5,y,center.getZ()+.5);
        }

        @Override public void tick() {
            super.tick();
            if (!level().isClientSide && !(getFirstPassenger() instanceof ServerPlayer p && active(p))) discard();
        }
    }
}
