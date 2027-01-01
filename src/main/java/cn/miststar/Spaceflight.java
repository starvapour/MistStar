package cn.miststar;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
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
    static final int EXHAUST=160,IGNITION=200,ORBIT=400,LANDING=840,DESCENT=300;
    static final int SEAT_HEIGHT=2;

    record Phase(int tick,String route) implements CustomPacketPayload {
        static final Type<Phase> TYPE=MiststarPayloads.type("rocket_flight");
        @Override public Type<Phase> type() { return TYPE; }
    }

    private record Ignite(int seat) implements CustomPacketPayload {
        static final Type<Ignite> TYPE=MiststarPayloads.type("rocket_ignite");
        @Override public Type<Ignite> type() { return TYPE; }
    }

    private record Exit(int seat) implements CustomPacketPayload {
        static final Type<Exit> TYPE=MiststarPayloads.type("lander_exit");
        @Override public Type<Exit> type() { return TYPE; }
    }

    static void exit(Seat seat) { PacketDistributor.sendToServer(new Exit(seat.getId())); }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(Phase.TYPE,StreamCodec.ofMember(
                (s,b)->{b.writeVarInt(s.tick());b.writeUtf(s.route());},
                b->new Phase(b.readVarInt(),b.readUtf())),(s,ctx)->RocketVisuals.flight(s.tick(),s.route()));
        registrar.playToServer(Exit.TYPE,StreamCodec.ofMember(
                (s,b)->b.writeVarInt(s.seat()),b->new Exit(b.readVarInt())),
                (s,ctx)->{if (ctx.player() instanceof ServerPlayer p) exit(p,s.seat());});
        registrar.playToServer(Ignite.TYPE,StreamCodec.ofMember(
                (s,b)->b.writeVarInt(s.seat()),b->new Ignite(b.readVarInt())),
                (s,ctx)->{if (ctx.player() instanceof ServerPlayer p) ignite(p,s.seat());});
    }

    static void ignite(Seat seat) { PacketDistributor.sendToServer(new Ignite(seat.getId())); }

    // 请求只带本次登舱的座椅编号，不接受客户端指定的发射台、身份或倒计时时长。
    static boolean ignite(ServerPlayer player,int id) {
        return player.getVehicle() instanceof Seat seat && seat.getId()==id && seat.tickCount>=5
                && seat.pilot() && seat.waiting() && (seat.returning()?LanderReturn.ignite(player,seat):
                seat.pad!=null && aboard(player,seat.pad) && seat.pad.ignite(player));
    }

    static void register() {
        Seat.register();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event)->{
            for (var player:event.getServer().getPlayerList().getPlayers()) {
                if (active(player)) tick(player);
                if (player.tickCount%20==0) LanderRecovery.retry(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event)->{
            if (!(event.getEntity() instanceof ServerPlayer player) || !active(player)) return;
            if (record(player).getBoolean("Boarding")) {
                if (record(player).getBoolean("Return")) LanderReturn.cancel(player,record(player));
                else leave(player);
            }
            else if (player.getVehicle() instanceof Seat seat) {
                player.setShiftKeyDown(false);
                player.stopRiding();
                seat.discard();
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event)->{
            if (!(event.getOriginal() instanceof ServerPlayer old) || !(event.getEntity() instanceof ServerPlayer player)
                    || !active(old)) return;
            var data=record(old);
            old.getPersistentData().remove(KEY);
            abandon(player,data);
        });
        NeoForge.EVENT_BUS.addListener((EntityMountEvent event)->{
            if (!event.isDismounting() || !(event.getEntityBeingMounted() instanceof Seat seat) || seat.hatch()
                    || !(event.getEntityMounting() instanceof ServerPlayer p) || !p.isShiftKeyDown() || !active(p)) return;
            var data=record(p);
            // 离地后不允许在高空下车。进入星际航段后，潜行只跳过余下演出。
            if (data.getBoolean("Boarding")) return;
            if (!data.contains("Descent") && data.getInt("Time")>=ORBIT)
                data.putInt("Time",LANDING);
            event.setCanceled(true);
        });
    }

    static boolean boardReturn(ServerPlayer player,CompoundTag data) {
        if (!ready(player) || !seat(player,data,null)) return false;
        player.getPersistentData().put(KEY,data);
        return true;
    }

    static boolean active(ServerPlayer player) { return player.getPersistentData().contains(KEY); }
    static CompoundTag record(ServerPlayer player) { return player.getPersistentData().getCompound(KEY); }

    static boolean ready(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && !player.isSleeping() && !player.isSpectator()
                && !player.isPassenger() && !StarReset.queued(player.server) && !Transit.active(player);
    }

    // 取自一级、二级、整流罩和两侧助推器外廓，尺寸单位为原版像素。仅开放登舱期间可命中。
    private record Hull(int offset,int bottom,int width,int height) {}
    private static final List<Hull> HULL=List.of(new Hull(0,46,76,198),new Hull(0,244,66,320),
            new Hull(0,564,48,64),new Hull(-61,49,34,153),new Hull(61,49,34,153));

    static boolean open(RocketCore pad,List<Seat> hatches) {
        var level=(ServerLevel)pad.getLevel();
        var center=pad.center();
        if (center.getY()+41>level.getMaxBuildHeight()) return false;
        var side=pad.facing().getCounterClockWise();
        for (var hull:HULL) {
            int bottom=center.getY()*16+hull.bottom,top=bottom+hull.height;
            // 原版实体索引只向下多查四格。在区段边界切开长箭体，确保站在塔上也能点中上段。
            while (bottom<top) {
                int end=Math.min(top,(Math.floorDiv(bottom,256)+1)*256);
                var entry=new Seat(Seat.TYPE.get(),level);
                entry.pad=pad;
                entry.getEntityData().set(Seat.SIZE,hull.width<<16 | (end-bottom));
                entry.setPos(center.getX()+.5+side.getStepX()*hull.offset/16d,bottom/16d,
                        center.getZ()+.5+side.getStepZ()*hull.offset/16d);
                if (!level.addFreshEntity(entry)) {
                    hatches.forEach(Seat::discard);
                    hatches.clear();
                    return false;
                }
                hatches.add(entry);
                bottom=end;
            }
        }
        return true;
    }

    static boolean board(ServerPlayer player,RocketCore pad,String route,boolean pilot) {
        if (pad.getLevel()!=player.level() || !Transit.rocketRoute(player.level(),route)) return false;
        var data=new CompoundTag();
        Transit.capture(player,data);
        data.putBoolean("FromPad",true);
        data.putLong("Center",pad.center().asLong());
        data.putInt("Front",pad.facing().get3DDataValue());
        data.putString("Route",route);
        data.putInt("Time",-2);
        data.putBoolean("Pilot",pilot);
        data.putBoolean("Boarding",true);
        if (player.containerMenu!=player.inventoryMenu) player.closeContainer();
        if (!seat(player,data,pad)) return false;
        player.getPersistentData().put(KEY,data);
        return true;
    }

    static boolean aboard(ServerPlayer p,RocketCore pad) {
        return p.level()==pad.getLevel() && p.isAlive() && !p.isRemoved() && !p.isSpectator() && !p.isSleeping()
                && !StarReset.queued(p.server) && p.getVehicle() instanceof Seat seat && !seat.isRemoved()
                && seat.pad==pad && !seat.hatch() && record(p).getBoolean("Boarding");
    }

    static void countdown(ServerPlayer p) {
        var seat=(Seat)p.getVehicle();
        seat.getEntityData().set(Seat.WAITING,false);
        var data=record(p);
        data.putInt("Time",0);
        PacketDistributor.sendToPlayer(p,new Phase(0,data.getString("Route")));
    }

    // 点火这一刻才转移载荷。起飞后凭证只归驾驶员，重登时不要求发射台仍然加载。
    static boolean launch(ServerPlayer player,RocketCore pad,String route,boolean pilot) {
        if (!aboard(player,pad) || !Transit.rocketRoute(player.level(),route)
                || player.server.getLevel(Transit.MOONS.get(route))==null) return false;
        var data=record(player);
        data.remove("Boarding");
        data.putInt("Time",IGNITION);
        data.putUUID("Trip",java.util.UUID.nameUUIDFromBytes((data.getString("world")+":"+data.getLong("Center")
                +":"+player.level().getGameTime()).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        ((Seat)player.getVehicle()).pad=null;
        if (pilot) RocketRecovery.capture(pad,data);
        PacketDistributor.sendToPlayer(player,new Phase(IGNITION,route));
        Wildlife.award(player,"rocket_launch");
        return true;
    }

    static void cancel(ServerPlayer player,RocketCore pad) {
        if (active(player) && record(player).getBoolean("Boarding")
                && player.getVehicle() instanceof Seat seat && seat.pad==pad) leave(player);
    }

    private static void leave(ServerPlayer player) {
        var data=record(player);
        finish(player);
        if (player.isRemoved() || !player.isAlive() || !player.level().dimension().location().toString().equals(data.getString("world"))) return;
        var point=origin(data);
        var level=player.serverLevel();
        if (level.hasChunkAt(BlockPos.containing(point)) && !Transit.safe(level,point)) {
            var center=BlockPos.of(data.getLong("Center"));
            for (var side:Direction.Plane.HORIZONTAL) {
                var candidate=center.relative(side,5).above().getBottomCenter();
                if (level.hasChunkAt(BlockPos.containing(candidate)) && Transit.safe(level,candidate)) {
                    point=candidate;
                    break;
                }
            }
        }
        player.connection.teleport(point.x,point.y,point.z,player.getYRot(),player.getXRot());
        player.resetFallDistance();
        player.displayClientMessage(Rocket.text(data.getBoolean("Pilot")?"abort":"left"),true);
    }

    private static Vec3 origin(CompoundTag data) {
        return new Vec3(data.getDouble("x"),data.getDouble("y"),data.getDouble("z"));
    }

    static boolean seat(ServerPlayer player,CompoundTag data,RocketCore pad) {
        var level=player.serverLevel();
        var seat=new Seat(Seat.TYPE.get(),level);
        seat.pad=pad;
        seat.home=origin(data);
        boolean land=data.contains("Descent");
        boolean back=data.getBoolean("Return");
        seat.getEntityData().set(Seat.CENTER,BlockPos.of(data.getLong(land?"Site":"Center")));
        seat.getEntityData().set(Seat.FRONT,land||back?Direction.SOUTH:Direction.from3DDataValue(data.getInt("Front")));
        seat.getEntityData().set(Seat.PILOT,data.getBoolean("Pilot"));
        seat.getEntityData().set(Seat.WAITING,!land && (back?data.getInt("Time")==-2:pad!=null));
        seat.move(data);
        seat.setOldPosAndRot();
        seat.setYRot(player.getYRot());
        if (!level.addFreshEntity(seat) || !player.startRiding(seat,true)) {
            seat.discard();
            return false;
        }
        seat.positionRider(player);
        if (!land && !back) PacketDistributor.sendToPlayer(player,new Phase(data.getInt("Time"),data.getString("Route")));
        return true;
    }

    static double lift(double tick,int baseY,int maxBuildHeight) {
        double q=Math.clamp((tick-IGNITION)/(ORBIT-IGNITION),0,1);
        return Math.max(0,maxBuildHeight-2-baseY-32)*q*q;
    }

    private static void tick(ServerPlayer player) {
        var data=record(player);
        if (data.contains("Descent") || data.getBoolean("Return")) {
            if (!player.isAlive() || player.isRemoved() || player.isSpectator()) {
                finish(player);
                abandon(player,data);
                return;
            }
            player.resetFallDistance();
            if (data.contains("Descent")) descend(player,data);
            else LanderReturn.tick(player,data);
            return;
        }
        if (data.getBoolean("Boarding")) {
            if (!(player.getVehicle() instanceof Seat seat) || seat.pad==null || seat.pad.isRemoved()
                    || !aboard(player,seat.pad) || !seat.pad.formed()
                    || !seat.pad.prepared() && seat.pad.flightTime()<0) leave(player);
            else player.resetFallDistance();
            return;
        }
        int time=data.getInt("Time");
        String route=data.getString("Route");
        if (!player.isAlive() || player.isRemoved() || player.isSpectator() || !Transit.MOONS.containsKey(route)
                || !player.level().dimension().location().toString().equals(data.getString("world"))) {
            finish(player);
            if (data.getBoolean("Pilot")) RocketRecovery.diverted(player,data);
            return;
        }
        player.resetFallDistance();
        if (time>=LANDING || time>=ORBIT && player.isShiftKeyDown()) {
            arrive(player,data);
            return;
        }
        if (player.getVehicle() instanceof Seat seat) seat.move(data);
        else if (!seat(player,data,null)) {
            arrive(player,data);
            return;
        }
        if (time==ORBIT) PacketDistributor.sendToPlayer(player,new Phase(ORBIT,route));
        data.putInt("Time",time+1);
    }

    static void finish(ServerPlayer player) {
        player.getPersistentData().remove(KEY);
        if (player.getVehicle() instanceof Seat seat) {
            player.stopRiding();
            seat.discard();
        }
        if (!player.isRemoved()) PacketDistributor.sendToPlayer(player,new Phase(-1,""));
    }

    static boolean occupied(ServerLevel world,BlockPos pos) {
        for (var p:world.getServer().getPlayerList().getPlayers()) {
            if (p.level()!=world || !active(p)) continue;
            var data=record(p);
            if (!data.contains("Site")) continue;
            var other=BlockPos.of(data.getLong("Site"));
            if (Math.abs(pos.getX()-other.getX())<6 && Math.abs(pos.getZ()-other.getZ())<6) return true;
        }
        return false;
    }

    static Vec3 entry(ServerLevel level,CompoundTag data) {
        var pos=BlockPos.of(data.getLong("Site"));
        return new Vec3(pos.getX()+.5,level.getMaxBuildHeight()-20+SEAT_HEIGHT,pos.getZ()+.5);
    }

    private static float ramp(float t,float lo,float hi) {
        float v=Math.clamp((t-lo)/(hi-lo),0,1);
        return v*v*(3-2*v);
    }

    static float chute(int tick,float partial) {
        float t=tick+partial;
        return ramp(t,23,65)*(1-ramp(t,214,245));
    }

    static float brake(int tick,float partial) {
        float t=tick+partial;
        return ramp(t,204,237)*(1-ramp(t,284,DESCENT));
    }

    // 以连续速度积分下降。真空保持弹道加速至反推点，有大气时先减到伞降速度
    static double altitude(int tick,int from,int to,boolean air) {
        double t=Math.clamp(tick,0,DESCENT);
        double brake=215,span=DESCENT-brake;
        double v=air?.66:1.48;
        double distance;
        if (air) {
            // 前 65 刻由高速过渡到稳定伞降
            double u=Math.min(t,65)/65;
            distance=65*(1.7*u-(1.7-v)*u*u*.5)+v*Math.max(0,Math.min(t,brake)-65);
        } else {
            double u=Math.min(t,brake)/brake;
            distance=brake*(.65*u+(v-.65)*u*u*.5);
        }
        double b=Math.max(0,t-brake)/span;
        distance+=span*v*(b-b*b*.5);
        double total=(air?65*(1.7+v)*.5+v*(brake-65):brake*(.65+v)*.5)+span*v*.5;
        return to+(from-to)*Math.max(0,1-distance/total);
    }

    static boolean exit(ServerPlayer p,int id) {
        if (!(p.getVehicle() instanceof Seat seat) || seat.getId()!=id || !active(p)
                || seat.descent()!=DESCENT || record(p).getInt("Descent")!=DESCENT) return false;
        var world=p.serverLevel();
        var point=Lander.exitPoint(world,seat.center());
        if (point==null) for (var d:Direction.Plane.HORIZONTAL) {
            var option=seat.center().relative(d,3).getBottomCenter();
            if (Transit.safe(world,option)) { point=option; break; }
        }
        if (point==null) point=Transit.landing(world);
        if (point==null) {
            p.displayClientMessage(Rocket.text("no_exit"),true);
            return false;
        }
        seat.home=point;
        // 乘坐时的潜行输入不会在离座后自动清除，避免下一次登舱误开货仓。
        p.setShiftKeyDown(false);
        finish(p);
        p.connection.teleport(point.x,point.y,point.z,180,0);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        return true;
    }

    // 同一次起飞的乘员共享落点，不同航次各自寻找无占用的下降通道
    private static BlockPos approach(ServerLevel target,CompoundTag data) {
        if (data.hasUUID("Trip")) for (var member:target.getServer().getPlayerList().getPlayers()) {
            if (member.level()!=target || !active(member)) continue;
            var other=record(member);
            if (other.contains("Site") && other.hasUUID("Trip") && data.getUUID("Trip").equals(other.getUUID("Trip")))
                return BlockPos.of(other.getLong("Site"));
        }
        if (data.getBoolean("Return")) return Lander.returnSite(target,BlockPos.of(data.getLong("Destination")));
        var near=Transit.landing(target);
        return near==null?null:Lander.touchdown(target,near);
    }

    static void arrive(ServerPlayer player,CompoundTag data) {
        boolean back=data.getBoolean("Return");
        var target=player.server.getLevel(back?LanderReturn.world(data):Transit.MOONS.get(data.getString("Route")));
        var site=target==null?null:approach(target,data);
        player.setShiftKeyDown(false);
        finish(player);
        if (site!=null) {
            data.putLong("Site",site.asLong());
            data.putInt("Descent",0);
            if (back) {
                var point=entry(target,data);
                player.teleportTo(target,point.x,point.y,point.z,180,0);
                if (player.level()==target) Transit.clearLunarOrigin(player);
            } else Transit.visit(player,data.getString("Route"),data);
            if (player.level()==target) {
                player.setDeltaMovement(Vec3.ZERO);
                player.resetFallDistance();
                player.getPersistentData().put(KEY,data);
                seat(player,data,null);
                return;
            }
        }
        abandon(player,data);
        var point=origin(data);
        if (!Transit.safe(player.serverLevel(),point)) point=Transit.arrival(player,player.serverLevel());
        if (point!=null) player.connection.teleport(point.x,point.y,point.z,player.getYRot(),player.getXRot());
        player.displayClientMessage(Rocket.text("divert"),false);
    }

    private static void abandon(ServerPlayer p,CompoundTag data) {
        if (!data.getBoolean("Pilot") || data.getBoolean("Boarding") || data.getInt("Descent")>=DESCENT) return;
        if (data.getBoolean("Return")) {
            var cargo=LanderReturn.consume(p,data);
            if (!cargo.isEmpty()) LanderRecovery.deliver(p,cargo);
        } else RocketRecovery.diverted(p,data);
    }

    private static void descend(ServerPlayer p,CompoundTag data) {
        var world=p.serverLevel();
        boolean back=data.getBoolean("Return");
        if (p.level().dimension()!=(back?LanderReturn.world(data):Transit.MOONS.get(data.getString("Route")))) {
            finish(p);
            abandon(p,data);
            return;
        }
        if (!(p.getVehicle() instanceof Seat) && !seat(p,data,null)) return;
        var seat=(Seat)p.getVehicle();
        int time=data.getInt("Descent");
        if (time>=DESCENT) return;
        data.putInt("Descent",++time);
        seat.move(data);
        seat.positionRider(p);
        if (data.getBoolean("Pilot") && (time==30 && world.dimension()!=Transit.MOONS.get("to_ice")
                || time>207 && time<295 && time%8==0)) LanderReturn.sound(p,time==30);
        if (time!=DESCENT) return;
        if (data.getBoolean("Pilot")) {
            if (back) Lander.landBack(p,seat.center(),LanderReturn.consume(p,data));
            else {
                boolean overflow=RocketRecovery.arrived(p,data);
                if (Lander.land(p,seat.center()) && world.getBlockEntity(seat.center()) instanceof RocketCore core) {
                    var home=Transit.lunarOrigin(p);
                    var dim=home.getString("world");
                    if (home.contains("Center") && (dim.equals(Transit.STAR.location().toString())
                            || dim.equals(Level.OVERWORLD.location().toString()))) {
                        core.armReturn(p,dim.equals(Level.OVERWORLD.location().toString())?Level.OVERWORLD:Transit.STAR,
                                BlockPos.of(home.getLong("Center")));
                    } else {
                        var star=p.server.getLevel(Transit.STAR);
                        var base=star==null?null:Transit.landing(star);
                        if (base!=null) core.armReturn(p,Transit.STAR,BlockPos.containing(base).below());
                    }
                }
                StarMail.rocketLanded(p,overflow);
            }
        }
        p.displayClientMessage(Rocket.text(back?"home":"arrived"),false);
    }

    private static AABB deck(BlockPos center) {
        return new AABB(center.offset(-8,1,-8).getBottomCenter().add(-.5,0,-.5),
                center.offset(8,7,8).getBottomCenter().add(.5,0,.5));
    }

    private static void sound(RocketCore pad,BlockPos pos,SoundEvent event,float volume,float pitch) {
        var level=(ServerLevel)pad.getLevel();
        if (level.dimension()!=Transit.MOONS.get("to_ice")) {
            level.playSound(null,pos,event,SoundSource.BLOCKS,volume,pitch);
            return;
        }
        // 冰月真空中只有本箭乘员听见舱内提示和沿箭体传导的振动。
        var center=pad.center();
        for (var p:level.players()) {
            if (p.getVehicle() instanceof Seat seat && seat.center().equals(center)
                    && active(p) && record(p).getInt("Time")<ORBIT)
                p.playNotifySound(event,SoundSource.BLOCKS,volume,pitch);
        }
    }

    static void chime(RocketCore pad) {
        sound(pad,pad.center().above(32),SoundEvents.NOTE_BLOCK_PLING.value(),1,1.2f);
    }

    static void warning(RocketCore pad) {
        var level=(ServerLevel)pad.getLevel();
        var center=pad.center();
        chime(pad);
        for (var p:level.getEntitiesOfClass(ServerPlayer.class,deck(center))) {
            if (!(p.getVehicle() instanceof Seat)) p.displayClientMessage(Rocket.text("clear_pad"),true);
        }
    }

    // 由发射台每刻执行一次，不随乘员人数叠加。预热排汽、点燃和离台共用箭体的高度曲线。
    static void exhaust(RocketCore pad,int tick) {
        if (tick<0 || tick>=ORBIT) return;
        var level=(ServerLevel)pad.getLevel();
        var center=pad.center();
        double rise=lift(tick,center.getY(),level.getMaxBuildHeight());
        boolean lit=tick>=EXHAUST;
        var pos=center.getBottomCenter().add(0,1.55+rise,0);
        if (tick%4==0) {
            level.sendParticles(ParticleTypes.CLOUD,pos.x,pos.y,pos.z,lit?38:4+tick/20,1.55,.24,1.55,lit?.17:.055);
            if (lit) {
                level.sendParticles(ParticleTypes.FLAME,pos.x,pos.y,pos.z,10+Math.min(40,tick-EXHAUST),1.8,.17,1.8,.10);
                level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,pos.x,pos.y,pos.z,9,1.3,.18,1.3,.05);
            }
        }
        if (tick%(lit?8:20)==0) {
            float volume=lit?3.4f:1.2f+tick*.009f;
            sound(pad,BlockPos.containing(pos),SoundEvents.FIREWORK_ROCKET_LAUNCH,volume,.55f);
        }
        if (lit && tick%10==0) {
            sound(pad,BlockPos.containing(pos),SoundEvents.GENERIC_EXPLODE.value(),
                    tick==IGNITION?5:2.4f+.9f*Math.clamp((tick-EXHAUST)/40f,0,1),.5f);
            if (rise>=12) return;
            var deck=deck(center);
            for (var mob:level.getEntitiesOfClass(LivingEntity.class,deck)) {
                if (!mob.isAlive() || !deck.contains(mob.position()) || mob.isSpectator() || mob.fireImmune()
                        || mob.hasEffect(MobEffects.FIRE_RESISTANCE) || mob.getVehicle() instanceof Seat
                        || mob instanceof Player p && p.getAbilities().invulnerable) continue;
                mob.igniteForSeconds(4);
                mob.hurt(level.damageSources().inFire(),4);
            }
        }
    }

    static final class Seat extends Entity {
        static final DeferredHolder<EntityType<?>,EntityType<Seat>> TYPE=Miststar.ENTITIES.register("rocket_seat",()->
                EntityType.Builder.<Seat>of(Seat::new,MobCategory.MISC).sized(.5f,.35f).noSave().noSummon()
                        .clientTrackingRange(8).updateInterval(1).build("miststar:rocket_seat"));
        // 零值为座椅。可点击舱段的高、低 16 位分别存宽和高（像素）。
        private static final EntityDataAccessor<Integer> SIZE=SynchedEntityData.defineId(Seat.class,EntityDataSerializers.INT);
        private static final EntityDataAccessor<Boolean> PILOT=SynchedEntityData.defineId(Seat.class,EntityDataSerializers.BOOLEAN);
        private static final EntityDataAccessor<Boolean> WAITING=SynchedEntityData.defineId(Seat.class,EntityDataSerializers.BOOLEAN);
        private static final EntityDataAccessor<BlockPos> CENTER=SynchedEntityData.defineId(Seat.class,EntityDataSerializers.BLOCK_POS);
        private static final EntityDataAccessor<Direction> FRONT=SynchedEntityData.defineId(Seat.class,EntityDataSerializers.DIRECTION);
        private static final EntityDataAccessor<Integer> DOWN=SynchedEntityData.defineId(Seat.class,EntityDataSerializers.INT);
        private static final EntityDataAccessor<Integer> BACK=SynchedEntityData.defineId(Seat.class,EntityDataSerializers.INT);
        private Vec3 home=Vec3.ZERO;
        private RocketCore pad;

        static void register() {}

        private Seat(EntityType<? extends Seat> type,Level level) {
            super(type,level);
            noPhysics=true;
            setNoGravity(true);
        }

        int descent() { return entityData.get(DOWN); }
        int returnTime() { return entityData.get(BACK); }
        boolean returning() { return returnTime()!=-3; }
        boolean pilot() { return entityData.get(PILOT); }
        boolean waiting() { return entityData.get(WAITING); }
        boolean hatch() { return entityData.get(SIZE)!=0; }
        BlockPos center() { return entityData.get(CENTER); }
        Direction front() { return entityData.get(FRONT); }

        @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
            builder.define(SIZE,0).define(PILOT,false).define(WAITING,false).define(CENTER,BlockPos.ZERO)
                    .define(FRONT,Direction.SOUTH).define(DOWN,-1).define(BACK,-3);
        }

        @Override public EntityDimensions getDimensions(Pose pose) {
            int size=entityData.get(SIZE);
            return size==0?super.getDimensions(pose):EntityDimensions.fixed((size>>>16)/16f,(size&0xffff)/16f);
        }

        @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
            super.onSyncedDataUpdated(key);
            if (key==SIZE) refreshDimensions();
        }

        @Override public boolean isPickable() { return hatch() && !isRemoved(); }
        @Override public boolean isAttackable() { return false; }
        @Override public boolean canBeHitByProjectile() { return false; }

        boolean reachable(ServerPlayer p) {
            if (p.level()!=level() || !isPickable() || !p.mayBuild() || !p.canInteractWithEntity(this,0)
                    || p.containerMenu!=p.inventoryMenu || !p.inventoryMenu.getCarried().isEmpty()
                    || !level().mayInteract(p,blockPosition())) return false;
            var eye=p.getEyePosition();
            var box=getBoundingBox();
            if (box.contains(eye)) return true;
            var end=eye.add(p.getLookAngle().scale(p.entityInteractionRange()));
            var hit=box.clip(eye,end);
            if (hit.isEmpty()) return false;
            var blocked=level().clip(new ClipContext(eye,hit.get(),ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
            return blocked.getType()==HitResult.Type.MISS;
        }

        @Override public InteractionResult interact(Player player,InteractionHand hand) {
            if (!isPickable() || hand!=InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (level().isClientSide) return InteractionResult.SUCCESS;
            if (player instanceof ServerPlayer p && pad!=null && !pad.isRemoved()) pad.board(p,this);
            return InteractionResult.CONSUME;
        }

        @Override protected void addAdditionalSaveData(CompoundTag tag) {}
        @Override protected void readAdditionalSaveData(CompoundTag tag) {}
        @Override public boolean canUsePortal(boolean passengers) { return false; }
        @Override protected boolean canAddPassenger(Entity passenger) { return !hatch() && !isVehicle() && passenger instanceof Player; }
        @Override public Vec3 getPassengerRidingPosition(Entity passenger) { return position(); }
        @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
            return level().isClientSide?position():home;
        }

        // 跨维加载期间可能在同一帧收到多次下降位移，保持本地乘员跟随座椅
        @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps) {
            super.lerpTo(x,y,z,yaw,pitch,steps);
            if (level().isClientSide && getFirstPassenger() instanceof Player rider) positionRider(rider);
        }

        void move(CompoundTag data) {
            var center=center();
            int time=data.getInt("Time");
            int down=data.contains("Descent")?data.getInt("Descent"):-1;
            boolean back=data.getBoolean("Return");
            entityData.set(DOWN,down);
            entityData.set(BACK,back?time:-3);
            if (back) entityData.set(WAITING,time==-2 && down<0);
            int top=level().getMaxBuildHeight()-20;
            double y;
            if (down>=0) {
                y=altitude(down,top,center.getY(),level().dimension()!=Transit.MOONS.get("to_ice"))+SEAT_HEIGHT;
            } else if (back) {
                double t=Math.clamp((time-IGNITION)/(double)(ORBIT-IGNITION),0,1);
                y=center.getY()+SEAT_HEIGHT+(top-center.getY())*t*t;
            } else y=center.getY()+32+lift(time,center.getY(),level().getMaxBuildHeight());
            setPos(center.getX()+.5,y,center.getZ()+.5);
        }

        @Override public void tick() {
            super.tick();
            if (level().isClientSide) return;
            if (hatch()) {
                if (pad==null || pad.isRemoved() || !pad.prepared()) discard();
            } else if (!(getFirstPassenger() instanceof ServerPlayer p && active(p))) discard();
        }
    }
}
