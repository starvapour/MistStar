package cn.miststar;

import java.util.HashMap;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Transit {
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("miststar","mist_star");
    static final ResourceKey<Level> STAR = ResourceKey.create(Registries.DIMENSION,ID);
    static final int IMPACT=79;
    static int duration(boolean truck) { return truck ? 84 : 42; }
    private static final String LUNAR_ORIGIN="miststar:lunar_origin";
    private record Flight(ServerPlayer player, ResourceKey<Level> source, int end, boolean truck, boolean admin,
                          Vec3 impulse, CompoundTag departure, String route, ResourceKey<Level> ringTarget, ItemStack towel) {}
    private static final HashMap<UUID,Flight> flights = new HashMap<>();
    record Signal(int player, Vec3 direction, boolean truck) implements CustomPacketPayload {
        static final Type<Signal> TYPE = MiststarPayloads.type("transit");
        @Override public Type<Signal> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(Signal.TYPE,StreamCodec.ofMember(
                (s,b)->{ b.writeVarInt(s.player); b.writeVec3(s.direction); b.writeBoolean(s.truck); },
                b->new Signal(b.readVarInt(),b.readVec3(),b.readBoolean())),
                (s,ctx)->TransitView.receive(s));
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(Transit::commands);
        NeoForge.EVENT_BUS.addListener(LunarWeather::tick);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,Transit::rememberSpawn);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent event)->{
            if (PlanetEcology.closedGates(event.getEntity().level()) && forbidden(event.getDimension())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event)->{
            if (PlanetEcology.closedGates(event.getLevel()) && event.getItemStack().is(net.minecraft.world.item.Items.ENDER_EYE)
                    && event.getLevel().getBlockState(event.getPos()).is(Blocks.END_PORTAL_FRAME)) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> flights.clear());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) ->
                flights.remove(event.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(Transit::tick);
    }

    static boolean home(Level level) {
        return level.dimension()==Level.OVERWORLD && level.dimensionType().effectsLocation().equals(ID);
    }

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("miststar_travel")
                .executes(ctx -> start(ctx.getSource().getPlayerOrException())));
    }

    static boolean active(ServerPlayer p) { return flights.containsKey(p.getUUID()) || Spaceflight.active(p); }

    private static boolean available(ServerPlayer p) {
        return p.isAlive() && !p.isPassenger() && !p.isSleeping() && !p.isSpectator() && !StarReset.queued(p.server);
    }

    private static boolean ready(ServerPlayer p,boolean admin) {
        return available(p) && (admin
                ? p.isCreative() && p.isHolding(stack -> stack.getItem() instanceof AdminFeather)
                : p.isHolding(Miststar.PDA.get()));
    }

    private static void message(ServerPlayer p,String key) {
        p.displayClientMessage(Component.translatable("travel.miststar."+key),true);
    }

    static boolean lottery(boolean returning,net.minecraft.util.RandomSource random) {
        return !returning && random.nextInt(5)==0;
    }

    static int start(ServerPlayer p) {
        return launch(p,false,false,null);
    }

    static int preview(ServerPlayer p,boolean truck) {
        return launch(p,true,truck,null);
    }

    private static int launch(ServerPlayer p,boolean admin,boolean forceTruck,String route) {
        if (active(p)) return 0;
        if (!ready(p,admin) || route==null && destination(p)==null) {
            message(p,"lost");
            return 0;
        }
        boolean truck = admin ? forceTruck : lottery(onStar(p),p.getRandom());
        var impulse=Vec3.directionFromRotation(0,p.getYRot()).scale(-1.05).add(0,.62,0);
        flights.put(p.getUUID(),new Flight(p,p.level().dimension(),p.server.getTickCount()+duration(truck),truck,admin,impulse,new CompoundTag(),route,null,null));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Signal(p.getId(),p.getLookAngle(),truck));
        p.level().playSound(null,p.blockPosition(),(truck ? WildSound.TRUCK : WildSound.WORMHOLE).sound(),SoundSource.PLAYERS,1,1);
        message(p,admin ? "feather" : "start");
        return 1;
    }

    static String towelRoute(ItemStack towel) {
        var cargo=PrismaticTowel.content(towel);
        if (cargo.is(Wildlife.get(FrostShade.SCUTE))) return "to_ice";
        if (cargo.is(Wildlife.get("geothermal_drake_observation"))) return "to_fire";
        if (cargo.is(Wildlife.get("thunder_shock_condensate"))) return "to_storm";
        return "";
    }

    static boolean towel(ServerPlayer p,ItemStack towel) {
        if (!towel.is(Miststar.TOWEL.get()) || !p.isHolding(s->s==towel) || active(p) || !available(p)) return false;
        String route=towelRoute(towel);
        if (route.isEmpty()) {
            p.displayClientMessage(Component.translatable(PrismaticTowel.content(towel).isEmpty()
                    ?"towel.miststar.wrap":"towel.miststar.refused"),true);
            return false;
        }
        if (PrismaticTowel.locked(towel)) {
            p.displayClientMessage(PrismaticTowel.navigation(towel),true);
            return false;
        }
        if (forbidden(p.level().dimension()) || p.server.getLevel(MOONS.get(route))==null) {
            message(p,"lost");
            return false;
        }
        flights.put(p.getUUID(),new Flight(p,p.level().dimension(),p.server.getTickCount()+duration(false),
                false,false,Vec3.ZERO,new CompoundTag(),route,null,towel));
        p.displayClientMessage(Rocket.text("signal"),true);
        p.level().playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,1,1);
        return true;
    }

    private static boolean holdingTowel(ServerPlayer p,Flight flight) {
        return available(p) && p.isHolding(s->s==flight.towel) && flight.route.equals(towelRoute(flight.towel));
    }

    private static boolean receiveRoute(ServerPlayer p,Flight flight) {
        PrismaticTowel.lock(flight.towel);
        p.getInventory().setChanged();
        p.inventoryMenu.broadcastChanges();
        p.displayClientMessage(Rocket.text("reply"),false);
        p.displayClientMessage(PrismaticTowel.navigation(flight.towel),false);
        var record=data(p);
        record.putBoolean("miststar:navigation/"+flight.route,true);
        p.getPersistentData().put(ServerPlayer.PERSISTED_NBT_TAG,record);
        if (MOONS.keySet().stream().allMatch(key->record.getBoolean("miststar:navigation/"+key)))
            Wildlife.award(p,"rocket_routes");
        Wildlife.award(p,"hitchhiker");
        return true;
    }

    static boolean launchRing(ServerPlayer p,ResourceKey<Level> target) {
        if (active(p)) return false;
        if (!available(p) || forbidden(target) || p.server.getLevel(target)==null) {
            message(p,"lost");
            return false;
        }
        flights.put(p.getUUID(),new Flight(p,p.level().dimension(),p.server.getTickCount()+CocoonFracture.TRANSFER_TICKS,
                false,false,Vec3.ZERO,new CompoundTag(),null,target,null));
        CocoonFracture.travel(p);
        return true;
    }

    private static void tick(ServerTickEvent.Post event) {
        var server=event.getServer();
        var iterator=flights.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry=iterator.next();
            var flight=entry.getValue();
            var p=flight.player;
            boolean ring=flight.ringTarget!=null;
            if (p.isRemoved()) {
                iterator.remove();
            } else if (p.level().dimension()!=flight.source || !(flight.towel!=null ? holdingTowel(p,flight) : ring ? available(p) : ready(p,flight.admin))) {
                iterator.remove();
                restore(p,flight);
                if (!ring && flight.towel==null) PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Signal(p.getId(),Vec3.ZERO,false));
                message(p,"stop");
            } else if (server.getTickCount()>=flight.end) {
                iterator.remove();
                boolean arrived=flight.towel!=null ? receiveRoute(p,flight) : ring ? ringArrival(p,flight.ringTarget) :
                        flight.route==null ? travel(p,flight.truck,!flight.admin) : visit(p,flight.route,flight.departure);
                if (!arrived) {
                    restore(p,flight);
                    message(p,"lost");
                }
            } else if (flight.truck && server.getTickCount()==flight.end-duration(true)+IMPACT) {
                // 取消传送时恢复撞击前的位置，转头不会改变来车方向
                capture(p,flight.departure);
                motion(p,flight.impulse);
            }
        }
    }

    private static boolean onStar(ServerPlayer p) {
        return p.level().dimension()==STAR || home(p.level());
    }

    private static CompoundTag data(ServerPlayer p) {
        return p.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG);
    }

    private static boolean forbidden(ResourceKey<Level> key) { return key==Level.NETHER || key==Level.END; }

    private static ServerLevel destination(ServerPlayer p) {
        var server = p.serverLevel().getServer();
        if (lunar(p.level())) {
            var origin=lunarOrigin(p);
            // 首航从卫星出发的玩家先回该卫星。已自行飞回时直接沿用终端的岚星目的地。
            if (origin.getBoolean("FromPad")) for (var moon:MOONS.values()) {
                if (moon==p.level().dimension() || !moon.location().toString().equals(origin.getString("world"))) continue;
                var level=server.getLevel(moon);
                if (level!=null) return level;
            }
        }
        if (onStar(p) || home(server.overworld())) return server.overworld();
        return server.getLevel(STAR);
    }

    private static String spawnTag(ResourceKey<Level> world) {
        return "miststar:spawn/"+world.location();
    }

    // 原版只保存最近一次重生点，在另一世界覆盖它之前留下副本
    private static void rememberSpawn(net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.getRespawnPosition()==null) return;
        var world=p.getRespawnDimension();
        if (world!=STAR && world!=Level.OVERWORLD) return;
        var record=data(p);
        String tag=spawnTag(world);
        if (event.getNewSpawn()==null || event.getSpawnLevel()==world) record.remove(tag);
        else {
            var spawn=new CompoundTag();
            spawn.putLong("pos",p.getRespawnPosition().asLong());
            spawn.putFloat("angle",p.getRespawnAngle());
            spawn.putBoolean("forced",p.isRespawnForced());
            record.put(tag,spawn);
        }
        p.getPersistentData().put(ServerPlayer.PERSISTED_NBT_TAG,record);
    }

    private static Vec3 personal(ServerPlayer p,ServerLevel level) {
        var key=level.dimension();
        var saved=data(p).getCompound(spawnTag(key));
        boolean current=p.getRespawnDimension()==key && p.getRespawnPosition()!=null;
        if (!current && saved.isEmpty()) return null;
        BlockPos pos=current ? p.getRespawnPosition() : BlockPos.of(saved.getLong("pos"));
        if (!level.getWorldBorder().isWithinBounds(pos)) return null;
        var state=level.getBlockState(pos);
        if (state.getBlock() instanceof net.minecraft.world.level.block.BedBlock && level.dimensionType().bedWorks()) {
            float angle=current ? p.getRespawnAngle() : saved.getFloat("angle");
            return net.minecraft.world.level.block.BedBlock.findStandUpPosition(net.minecraft.world.entity.EntityType.PLAYER,
                    level,pos,state.getValue(net.minecraft.world.level.block.BedBlock.FACING),angle)
                    .filter(v->level.getWorldBorder().isWithinBounds(BlockPos.containing(v)) && !level.containsAnyLiquid(
                            net.minecraft.world.entity.EntityType.PLAYER.getDimensions().makeBoundingBox(v))).orElse(null);
        }
        Vec3 point=Vec3.atBottomCenterOf(pos);
        return (current ? p.isRespawnForced() : saved.getBoolean("forced")) && safe(level,point) ? point : null;
    }

    private static void motion(ServerPlayer p,Vec3 velocity) {
        p.setDeltaMovement(velocity);
        p.connection.send(new ClientboundSetEntityMotionPacket(p));
        p.fallDistance=0;
    }

    private static void restore(ServerPlayer p,Flight flight) {
        var point=flight.departure;
        if (point.isEmpty() || p.level().dimension()!=flight.source || !p.isAlive() || p.isPassenger() || p.isSleeping()) return;
        p.connection.teleport(point.getDouble("x"),point.getDouble("y"),point.getDouble("z"),p.getYRot(),p.getXRot());
        motion(p,Vec3.ZERO);
    }

    static void capture(ServerPlayer p,CompoundTag departure) {
        departure.putString("world",p.level().dimension().location().toString());
        departure.putDouble("x",p.getX());
        departure.putDouble("y",p.getY());
        departure.putDouble("z",p.getZ());
        departure.putFloat("yaw",p.getYRot());
        departure.putFloat("pitch",p.getXRot());
    }

    private static boolean ringArrival(ServerPlayer p,ResourceKey<Level> key) {
        var target=p.server.getLevel(key);
        if (target==null) return false;
        // 光戒只认维度出生点，忽略个人床位和羽毛记录的出发地
        var point=key==Cocoon.KEY ? Cocoon.spawn(target) : worldSpawn(target);
        if (point==null || !safe(target,point)) return false;
        p.teleportTo(target,point.x,point.y,point.z,p.getYRot(),p.getXRot());
        if (p.level()!=target) return false;
        motion(p,Vec3.ZERO);
        p.resetFallDistance();
        Wildlife.award(p,"shatter_void");
        data(p).remove(LUNAR_ORIGIN);
        return true;
    }

    static void clearLunarOrigin(ServerPlayer p) { data(p).remove(LUNAR_ORIGIN); }

    static CompoundTag lunarOrigin(ServerPlayer p) { return data(p).getCompound(LUNAR_ORIGIN); }

    static boolean travel(ServerPlayer p,boolean truck) { return travel(p,truck,true); }

    private static boolean travel(ServerPlayer p,boolean truck,boolean terminal) {
        var target=destination(p);
        if (target==null) return false;
        boolean returning=onStar(p);
        Vec3 point=null;
        var origin=lunar(p.level())?lunarOrigin(p):null;
        if (origin!=null) {
            // 首程的起飞点只在返抵同一维度时生效。普通世界与羽毛旅行沿用终端原有目的地。
            if (origin.getBoolean("FromPad") && origin.getString("world").equals(target.dimension().location().toString()))
                point=returnPoint(origin,target);
        }
        if (point==null) point=arrival(p,target);
        if (point==null) return false;
        p.teleportTo(target,point.x,point.y,point.z,p.getYRot(),p.getXRot());
        if (p.level()!=target) return false;
        motion(p,Vec3.ZERO);
        data(p).remove(LUNAR_ORIGIN);
        if (returning || truck) Wildlife.award(p,returning ? "echo" : "truck");
        return true;
    }

    public static Vec3 arrival(ServerPlayer player,ServerLevel target) {
        if (target.dimension()==Cocoon.KEY) return Cocoon.spawn(target);
        Vec3 point=personal(player,target);
        return point!=null ? point : worldSpawn(target);
    }

    static Vec3 worldSpawn(ServerLevel level) {
        // 独立维度沿用岚星地形的出生搜索，避免误读主世界的共享坐标
        if (level.dimension()==STAR) return landing(level);
        var spawn=level.getSharedSpawnPos();
        level.getChunkAt(spawn);
        var point=Vec3.atBottomCenterOf(spawn);
        return safe(level,point) ? point : landing(level);
    }

    public static boolean lunar(Level world) {
        return MOONS.containsValue(world.dimension());
    }

    static final java.util.Map<String,ResourceKey<Level>> MOONS=java.util.Map.of(
            "to_ice",moonKey("shuanglin"),"to_fire",moonKey("gangli"),"to_storm",moonKey("qingshang"));

    static boolean rocketRoute(Level source,String route) {
        var target=MOONS.get(route);
        return target!=null && target!=source.dimension()
                && (source.dimension()==STAR || source.dimension()==Level.OVERWORLD || lunar(source));
    }

    private static ResourceKey<Level> moonKey(String name) {
        return ResourceKey.create(Registries.DIMENSION,ResourceLocation.fromNamespaceAndPath("miststar",name));
    }

    static int moon(ServerPlayer p,String action) {
        if (forbidden(p.level().dimension())) return 0;
        boolean returning=action.equals("moon_return");
        if (returning && !lunar(p.level()) && p.level().dimension()!=Cocoon.KEY) return 0;
        var key=action.equals("to_cocoon")?Cocoon.KEY:MOONS.get(action);
        if (!returning && (key==null || key==p.level().dimension() || p.server.getLevel(key)==null)) return 0;
        if (key==Cocoon.KEY || returning && p.level().dimension()==Cocoon.KEY)
            return launch(p,true,false,action);
        return launch(p,true,lottery(returning,p.getRandom()),action);
    }

    static boolean visit(ServerPlayer p,String action) {
        return visit(p,action,new CompoundTag());
    }

    // 返航位置属于整段旅程，驾驶员身份和登月舱则只属于当前航次。
    // 不拷贝旧舱凭证，旧舱与库存留在原地。箭段回收始终使用本次出发台的独立凭证。
    private static CompoundTag beacon(CompoundTag departure,CompoundTag flight,String route) {
        var tag=new CompoundTag();
        tag.putString("world",departure.getString("world"));
        tag.putDouble("x",departure.getDouble("x"));
        tag.putDouble("y",departure.getDouble("y"));
        tag.putDouble("z",departure.getDouble("z"));
        tag.putFloat("yaw",departure.getFloat("yaw"));
        tag.putFloat("pitch",departure.getFloat("pitch"));
        tag.putBoolean("FromPad",true);
        if (departure.contains("Center")) tag.putLong("Center",departure.getLong("Center"));
        tag.putBoolean("Pilot",flight.getBoolean("Pilot"));
        tag.putString("Route",route);
        return tag;
    }

    // 月间跳转保留第一次出发的位置，独立于终端的返程航标
    static boolean visit(ServerPlayer p,String action,CompoundTag beforeImpact) {
        var record=data(p);
        var origin=record.getCompound(LUNAR_ORIGIN);
        boolean back=action.equals("moon_return");
        boolean visiting=lunar(p.level()) || p.level().dimension()==Cocoon.KEY;
        if (back && !visiting) return false;
        var key=action.equals("to_cocoon")?Cocoon.KEY:MOONS.get(action);
        if (back) key=origin.isEmpty() ? Level.OVERWORLD :
                ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(origin.getString("world")));
        var target=p.server.getLevel(key);
        if (target==null || target==p.level()) return false;
        Vec3 point;
        float yaw=p.getYRot(),pitch=p.getXRot();
        if (back && !origin.isEmpty()) {
            point=returnPoint(origin,target);
            yaw=origin.getFloat("yaw");
            pitch=origin.getFloat("pitch");
        } else {
            point=beforeImpact.contains("Descent") && beforeImpact.getBoolean("FromPad")
                    ?Spaceflight.entry(target,beforeImpact):landing(target);
            if (!back && lunar(target)) {
                yaw=-90;
                pitch=0;
            }
        }
        if (point==null) return false;
        if (beforeImpact.getBoolean("FromPad")) {
            var first=visiting && origin.getBoolean("FromPad")?origin:beforeImpact;
            origin=beacon(first,beforeImpact,action);
        } else if (!visiting) {
            if (beforeImpact.isEmpty()) capture(p,origin);
            else origin=beforeImpact.copy();
        }
        p.teleportTo(target,point.x,point.y,point.z,yaw,pitch);
        if (p.level()!=target) return false;
        motion(p,Vec3.ZERO);
        p.resetFallDistance();
        if (back) record.remove(LUNAR_ORIGIN);
        else record.put(LUNAR_ORIGIN,origin);
        p.getPersistentData().put(ServerPlayer.PERSISTED_NBT_TAG,record);
        return true;
    }

    static Vec3 landing(ServerLevel level) {
        if (level.dimension()==Cocoon.KEY) return Cocoon.spawn(level);
        var start = level.dimension()==STAR ? level.getChunkSource().randomState().sampler().findSpawnPosition() : level.getSharedSpawnPos();
        if (lunar(level)) {
            var pad=LunarSurface.entrance(level.dimension().location().getPath());
            level.getChunkAt(pad);
            var arrival=nearby(level,pad);
            if (arrival!=null) return arrival;
            start=BlockPos.ZERO;
        }
        int step=level.dimension()==MOONS.get("to_fire") ? 64 : 16;
        // 新维度的区块尚未加载，先排除海面和深水，再读取实际地表
        var generator=level.getChunkSource().getGenerator();
        for (var column : BlockPos.spiralAround(start,8,Direction.EAST,Direction.SOUTH)) {
            var center=new BlockPos(start.getX()+step*(column.getX()-start.getX()),0,start.getZ()+step*(column.getZ()-start.getZ()));
            if ((level.dimension()==STAR || lunar(level)) && generator.getBaseHeight(center.getX(),center.getZ(),Heightmap.Types.OCEAN_FLOOR_WG,
                    level,level.getChunkSource().randomState())<=level.getSeaLevel()) continue;
            var result=surface(level,center);
            if (result!=null) return result;
        }
        return null;
    }

    private static Vec3 surface(ServerLevel level,BlockPos start) {
        for (var pos : BlockPos.spiralAround(start,8,Direction.EAST,Direction.SOUTH)) {
            level.getChunkAt(pos);
            var ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos);
            var point = Vec3.atBottomCenterOf(ground);
            if (safe(level,point)) return point;
        }
        return null;
    }

    private static Vec3 returnPoint(CompoundTag origin,ServerLevel level) {
        var start=new Vec3(origin.getDouble("x"),origin.getDouble("y"),origin.getDouble("z"));
        var base=BlockPos.containing(start);
        if (!level.getWorldBorder().isWithinBounds(base)) return null;
        level.getChunkAt(base);
        return safe(level,start)?start:nearby(level,base);
    }

    private static Vec3 nearby(ServerLevel level,BlockPos base) {
        for (var pos : BlockPos.withinManhattan(base,5,4,5)) {
            var point = Vec3.atBottomCenterOf(pos);
            if (safe(level,point)) return point;
        }
        return null;
    }

    static boolean safe(ServerLevel level,Vec3 point) {
        var feet = BlockPos.containing(point);
        var floor = level.getBlockState(feet.below());
        var body = new AABB(point.x-.3,point.y,point.z-.3,point.x+.3,point.y+1.8,point.z+.3);
        return level.getWorldBorder().isWithinBounds(body) && !level.isOutsideBuildHeight(feet.above())
                && floor.isFaceSturdy(level,feet.below(),Direction.UP) && !floor.is(Blocks.MAGMA_BLOCK)
                && !floor.is(Blocks.CACTUS) && !floor.is(Blocks.CAMPFIRE) && !floor.is(Blocks.SOUL_CAMPFIRE)
                && level.noCollision(body) && !level.containsAnyLiquid(body)
                && level.getBlockStates(body).noneMatch(s -> s.is(net.minecraft.tags.BlockTags.FIRE)
                        || s.is(Blocks.POWDER_SNOW) || s.is(Blocks.SWEET_BERRY_BUSH));
    }
}
