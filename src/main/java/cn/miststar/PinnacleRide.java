package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid="miststar")
record PinnacleRide(int keys) implements CustomPacketPayload {
    static final int UP=1,DOWN=2,FORWARD=4,BACK=8,LEFT=16,RIGHT=32;
    static final Type<PinnacleRide> TYPE=MiststarPayloads.type("pinnacle_ride");
    private static final String GLIDE="miststar_pinnacle_glide";
    private static final ResourceLocation GLIDE_GRAVITY=ResourceLocation.parse("miststar:pinnacle_descent");
    private static final double SLOW_GRAVITY=.01;

    @Override public Type<PinnacleRide> type() { return TYPE; }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToServer(TYPE,StreamCodec.ofMember(
                (message,buf)->buf.writeByte(message.keys),buf->new PinnacleRide(buf.readUnsignedByte())),
                (message,ctx)->{
                    var player=ctx.player();
                    if (player.getVehicle() instanceof PinnacleBird bird) bird.steer(player,message.keys);
                });
    }

    static Vec3 motion(float yaw,int keys) {
        var forward=Vec3.directionFromRotation(0,yaw);
        double along=((keys&FORWARD)!=0?1:0)-((keys&BACK)!=0?1:0);
        double across=((keys&LEFT)!=0?1:0)-((keys&RIGHT)!=0?1:0);
        var horizontal=forward.scale(along).add(forward.z*across,0,-forward.x*across);
        double vertical=(keys&DOWN)!=0?-.56:(keys&UP)!=0?.68:0;
        return horizontal.normalize().scale(along>0?1.16:.6).add(0,vertical,0);
    }

    static Vec3 dismount(PinnacleBird bird,LivingEntity rider) {
        var w=bird.level();
        // 只在近地时寻找两侧下鸟点，避免从高处瞬移到地面或穿过薄墙
        if (bird.feeding() || bird.preparing()) {
            int side=rider instanceof Player p && bird.ownedBy(p)?90:-90;
            for (int turn:new int[]{side,-side,0,180}) {
                var direction=Vec3.directionFromRotation(0,bird.getYRot()+turn);
                var offset=direction.scale((bird.getBbWidth()/2+rider.getBbWidth()/2+.75)/Math.max(Math.abs(direction.x),Math.abs(direction.z)));
                var base=BlockPos.containing(bird.position().add(offset));
                if (!w.hasChunkAt(base)) continue;
                for (int dy:new int[]{0,1,-1,-2}) {
                    var floor=base.above(dy);
                    if (!w.getFluidState(floor).isEmpty()) continue;
                    var spot=DismountHelper.findSafeDismountLocation(rider.getType(),w,floor,true);
                    if (spot!=null && w.noCollision(rider,rider.getDimensions(rider.getPose()).makeBoundingBox(spot))
                            && w.clip(new ClipContext(bird.position().add(0,1.5,0),spot.add(0,1,0),
                            ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,rider)).getType()==HitResult.Type.MISS) return spot;
                }
            }
        }
        if (rider instanceof Player player) soften(player);
        return rider.position();
    }

    static void soften(Player player) {
        if (!canCushion(player)) return;
        player.setOnGround(false);
        player.resetFallDistance();
        cushion(player);
        if (player.hasEffect(MobEffects.SLOW_FALLING))
            player.getPersistentData().putString(GLIDE,player.level().dimension().location().toString());
    }

    private static boolean canCushion(Player p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative() && !p.getAbilities().mayfly
                && !p.getAbilities().flying && !p.isFallFlying() && !p.isNoGravity() && !p.hasEffect(MobEffects.LEVITATION);
    }

    private static void cushion(Player player) {
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,40,0,false,false,true));
    }

    // 1.21.1 的缓降在 travel 内取 min(g,0.01)，长时间下落的服务端校验却读取实体重力属性。
    // 只同步真实下降期间的有效重力，按其余装备合算后的数值求倍率，不写基础值或永久修饰符。
    private static void syncGravity(AttributeInstance gravity,boolean descending) {
        if (gravity==null) return;
        var old=gravity.getModifier(GLIDE_GRAVITY);
        if (descending) {
            double other=gravity.getValue()/(old==null?1:1+old.amount());
            if (other>SLOW_GRAVITY && Double.isFinite(other)) {
                double factor=SLOW_GRAVITY/other-1;
                if (old==null || Math.abs(old.amount()-factor)>1e-10)
                    gravity.addOrUpdateTransientModifier(new AttributeModifier(GLIDE_GRAVITY,factor,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                return;
            }
        }
        if (old!=null) gravity.removeModifier(GLIDE_GRAVITY);
    }

    @SubscribeEvent public static void descend(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var data=player.getPersistentData();
        var gravity=player.getAttribute(Attributes.GRAVITY);
        if (!data.contains(GLIDE)) {
            syncGravity(gravity,false);
            return;
        }
        if (!canCushion(player) || !player.hasEffect(MobEffects.SLOW_FALLING) || player.onGround()
                || player.isPassenger() || player.isInWaterOrBubble() || player.isInLava()
                || !data.getString(GLIDE).equals(player.level().dimension().location().toString())) {
            data.remove(GLIDE);
            syncGravity(gravity,false);
            return;
        }
        if (player.tickCount%20==0) cushion(player);
        syncGravity(gravity,player.getKnownMovement().y<0 && player.getDeltaMovement().y<=0 && !player.onClimbable());
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        var player=event.getEntity();
        // 玩家保存根载具前分离双方，双人先后离线也只留一只鸟
        if (player.getVehicle() instanceof PinnacleBird) player.stopRiding();
    }

    @SubscribeEvent public static void stopping(ServerStoppingEvent event) {
        // 关服先存玩家，再断开连接。双人载具不会写进玩家的 RootVehicle，须在首轮存档前离背。
        for (var world:event.getServer().getAllLevels()) for (var player:world.players())
            if (player.getVehicle() instanceof PinnacleBird) player.stopRiding();
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void transit(EntityTravelToDimensionEvent event) {
        if (event.getEntity() instanceof Player player && player.getVehicle() instanceof PinnacleBird) player.stopRiding();
    }
}
