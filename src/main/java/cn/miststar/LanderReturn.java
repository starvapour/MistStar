package cn.miststar;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class LanderReturn {
    private LanderReturn() {}

    static ResourceKey<Level> world(CompoundTag data) {
        return data.getBoolean("Overworld")?Level.OVERWORLD:Transit.STAR;
    }

    private static boolean waiting(ServerPlayer member,BlockPos pos) {
        return Spaceflight.active(member) && member.getVehicle() instanceof Spaceflight.Seat seat
                && seat.returning() && seat.descent()<0 && seat.center().equals(pos) && seat.returnTime()<Spaceflight.IGNITION;
    }

    static InteractionResult board(Level level,BlockPos hit,Player player,RocketCore core) {
        if (!core.hasReturnFuel() || !Transit.lunar(level) || player.isShiftKeyDown()) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        if (!Spaceflight.ready(p) || core.getLevel()!=level || core.isRemoved() || !p.canInteractWithBlock(hit,0)
                || !level.mayInteract(p,hit) || p.containerMenu!=p.inventoryMenu) return InteractionResult.FAIL;
        var pos=core.getBlockPos();
        var aboard=p.serverLevel().players().stream().filter(other->waiting(other,pos)).toList();
        var pilot=aboard.stream().filter(other->Spaceflight.record(other).getBoolean("Pilot")).findFirst().orElse(null);
        if (pilot==null && !core.returnReady(p)) return InteractionResult.PASS;
        if (pilot!=null && (!core.returnReady(pilot) || Spaceflight.record(pilot).getInt("Time")!=-2 || aboard.size()>=4))
            return InteractionResult.FAIL;
        var data=new CompoundTag();
        Transit.capture(p,data);
        data.putLong("Center",pos.asLong());
        data.putLong("Destination",core.returnCenter().asLong());
        data.putBoolean("Overworld",core.returnWorld()==Level.OVERWORLD);
        data.putBoolean("Return",true);
        data.putBoolean("Boarding",true);
        data.putBoolean("Pilot",pilot==null);
        data.putUUID("Trip",pilot==null?UUID.randomUUID():Spaceflight.record(pilot).getUUID("Trip"));
        data.putInt("Time",-2);
        return Spaceflight.boardReturn(p,data)?InteractionResult.CONSUME:InteractionResult.FAIL;
    }

    // 成员共享航次号，只有驾驶员的持久记录保存折叠舱
    private static List<ServerPlayer> crew(ServerPlayer p,CompoundTag data) {
        var trip=data.getUUID("Trip");
        return p.server.getPlayerList().getPlayers().stream().filter(other->{
            var flight=Spaceflight.record(other);
            return flight.getBoolean("Boarding") && flight.getBoolean("Return")
                    && flight.hasUUID("Trip") && flight.getUUID("Trip").equals(trip);
        }).toList();
    }

    static boolean ignite(ServerPlayer p,Spaceflight.Seat seat) {
        var data=Spaceflight.record(p);
        if (!waiting(p,seat.center()) || !data.getBoolean("Pilot") || data.getInt("Time")!=-2
                || !(p.level().getBlockEntity(seat.center()) instanceof RocketCore core) || !core.returnReady(p)) return false;
        if (!Lander.clearAbove(p.serverLevel(),seat.center()) || p.server.getLevel(world(data))==null) {
            p.displayClientMessage(Rocket.text("return_blocked"),true);
            return false;
        }
        for (var member:crew(p,data)) {
            var flight=Spaceflight.record(member);
            flight.putInt("Time",0);
            if (member.getVehicle() instanceof Spaceflight.Seat s) s.move(flight);
        }
        return true;
    }

    static void cancel(ServerPlayer p,CompoundTag data) {
        var members=data.getBoolean("Pilot")?crew(p,data):List.of(p);
        for (var member:members) {
            var own=Spaceflight.record(member);
            var point=Lander.exitPoint(member.serverLevel(),BlockPos.of(own.getLong("Center")));
            Spaceflight.finish(member);
            if (point==null) point=new Vec3(own.getDouble("x"),own.getDouble("y"),own.getDouble("z"));
            if (!member.isRemoved()) member.connection.teleport(point.x,point.y,point.z,180,0);
            member.resetFallDistance();
            member.displayClientMessage(Rocket.text("abort"),true);
        }
    }

    static ItemStack consume(ServerPlayer p,CompoundTag data) {
        if (!data.contains("Folded")) return ItemStack.EMPTY;
        var item=ItemStack.parseOptional(p.registryAccess(),data.getCompound("Folded"));
        data.remove("Folded");
        return item;
    }

    static void sound(ServerPlayer p,boolean open) {
        var event=open?SoundEvents.WOOL_PLACE:SoundEvents.FIREWORK_ROCKET_LAUNCH;
        if (p.level().dimension()!=Transit.MOONS.get("to_ice"))
            p.level().playSound(null,p.blockPosition(),event,SoundSource.BLOCKS,open?2.5f:.9f,open?.6f:.52f);
        else p.playNotifySound(event,SoundSource.BLOCKS,.38f,.52f);
    }

    static void tick(ServerPlayer p,CompoundTag data) {
        var pos=BlockPos.of(data.getLong("Center"));
        var world=p.serverLevel();
        int time=data.getInt("Time");
        if (!world.dimension().location().toString().equals(data.getString("world"))) {
            Spaceflight.finish(p);
            var cargo=consume(p,data);
            if (!cargo.isEmpty()) LanderRecovery.deliver(p,cargo);
            return;
        }
        if (data.getBoolean("Boarding")) {
            if (!waiting(p,pos) || !(world.getBlockEntity(pos) instanceof RocketCore core)
                    || !core.hasReturnFuel() || !Transit.lunar(world)) {
                cancel(p,data);
                return;
            }
            if (!data.getBoolean("Pilot")) {
                if (crew(p,data).stream().noneMatch(other->Spaceflight.record(other).getBoolean("Pilot"))) cancel(p,data);
                return;
            }
            if (!core.returnReady(p)) {
                cancel(p,data);
                return;
            }
            if (time<0) return;
            time++;
            var members=crew(p,data);
            if (time==Spaceflight.IGNITION) {
                var folded=Lander.fold(p,core);
                if (folded.isEmpty()) {
                    cancel(p,data);
                    p.displayClientMessage(Rocket.text("return_blocked"),false);
                    return;
                }
                data.put("Folded",folded.save(p.registryAccess()));
                for (var member:members) {
                    var flight=Spaceflight.record(member);
                    flight.remove("Boarding");
                    flight.putLong("Ignited",world.getGameTime());
                }
            }
            for (var member:members) {
                var flight=Spaceflight.record(member);
                flight.putInt("Time",time);
                if (member.getVehicle() instanceof Spaceflight.Seat s) {
                    s.move(flight);
                    s.positionRider(member);
                }
                if (time%20==0) member.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(),SoundSource.BLOCKS,.55f,1.1f);
            }
        } else {
            if (data.getLong("Ignited")==world.getGameTime()) return;
            if (time>=Spaceflight.LANDING || time>=Spaceflight.ORBIT && p.isShiftKeyDown()) {
                Spaceflight.arrive(p,data);
                return;
            }
            data.putInt("Time",++time);
            if (!(p.getVehicle() instanceof Spaceflight.Seat) && !Spaceflight.seat(p,data,null)) return;
            var seat=(Spaceflight.Seat)p.getVehicle();
            seat.move(data);
            seat.positionRider(p);
        }
        if (data.getBoolean("Pilot") && time>=Spaceflight.EXHAUST && time<Spaceflight.ORBIT && time%8==0) sound(p,false);
    }
}
