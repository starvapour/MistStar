package cn.miststar;

import java.util.function.BiConsumer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

// 只跟踪实测有大段身体伸出通行箱的种类。外包围仅用于筛选，从不充当命中或碰撞
@EventBusSubscriber(modid="miststar")
final class GiantBody<T extends LivingEntity> implements BodySurface {
    private final T mob;
    private final BiConsumer<T,BodyBoxes> pose;
    private final float radius,below,above;
    private final boolean scaled;
    private AABB base,bounds,posed;
    private BodyBoxes parts;
    private int tick;
    private float yaw,pitch,bodyYaw,headYaw,scale;

    private GiantBody(T mob,BiConsumer<T,BodyBoxes> pose,double radius,double below,double above,boolean scaled) {
        this.mob=mob;
        this.pose=pose;
        this.radius=(float)radius;
        this.below=(float)below;
        this.above=(float)above;
        this.scaled=scaled;
    }

    // 与雳震、千翼龙一样，在世界中使用双端共有的游戏刻。按个体错开，图鉴仍用独立时钟。
    static int cycle(LivingEntity mob,int period) {
        return mob.isAddedToLevel()?Math.floorMod(mob.level().getGameTime()+mob.getId(),period)
                :Math.floorMod(mob.tickCount,period);
    }

    // 快速摆动的鳍和翼可能在一刻内越过整个薄片。客户端取最近一次实际绘制的姿态。
    static final class Motion {
        private final int period;
        private float age;
        private int painted=-3;

        Motion(int period) { this.period=period; }

        float render(LivingEntity mob,float partial) {
            age=cycle(mob,period)+partial;
            painted=mob.tickCount;
            return age;
        }

        float hit(LivingEntity mob) {
            return mob.level().isClientSide && Math.abs(mob.tickCount-painted)<=2 ? age : cycle(mob,period);
        }
    }

    static GiantBody<?> of(LivingEntity mob) {
        return switch (mob) {
            case RockplateGiantDrake m -> new GiantBody<>(m,(drake,out)->RockplatePose.at(drake,1).build(drake,out),14,1,8,true);
            case PinnacleBird m -> new GiantBody<>(m,PinnacleBody::build,19,8,19,false);
            case Wildlife.Leafback m -> new GiantBody<>(m,FieldBody::build,4.8,1.9,5,true);
            case RainbowDrake m -> new GiantBody<>(m,FieldBody::build,5,.4,3.4,true);
            case StellarMigrant m -> new GiantBody<>(m,AvianBody::build,6.8,3.1,9,false);
            case CryogenicBeast m -> new GiantBody<>(m,AvianBody::build,4.2,.25,4,true);
            case OceanSquid m when !m.lantern() -> new GiantBody<>(m,WhaleBody::build,3,3,3.8,false);
            case BlueSpineDrake m -> new GiantBody<>(m,FieldBody::build,3,3,3.8,false);
            case Waveblade m -> new GiantBody<>(m,PlatedBody::build,3.6,.35,2.25,false);
            case EchoBasinWhale m -> new GiantBody<>(m,WhaleBody::build,7.6,2.6,4.8,true);
            case SighWhale m -> new GiantBody<>(m,WhaleBody::build,7.3,5,7,true);
            case Bladefin m -> new GiantBody<>(m,WhaleBody::build,8.5,8.5,10,false);
            case CavitationEel m -> new GiantBody<>(m,PelagicBody::build,3.5,3.5,4,false);
            case StormBell m -> new GiantBody<>(m,PelagicBody::build,7,1,14,false);
            case Ringfish m -> new GiantBody<>(m,PelagicBody::build,5.2,2,3.2,false);
            case Conetooth m -> new GiantBody<>(m,PelagicBody::build,5.9,2,3.5,true);
            case CavernMantisCrab m -> new GiantBody<>(m,HunterBody::build,12,.8,11.5,true);
            case PlainsHunter m -> new GiantBody<>(m,HunterBody::build,4.4,.5,3.4,false);
            case PorcelainFurBeast m -> new GiantBody<>(m,HunterBody::build,4.3,.6,4.5,true);
            case WoodlandPlatedBeast m -> new GiantBody<>(m,PlatedBody::build,4,.5,4.5,true);
            case FootmawDrake m -> new GiantBody<>(m,PlatedBody::build,3.6,.5,4,true);
            case SpiralHornDrake m -> new GiantBody<>(m,PlatedBody::build,3.6,.5,3.4,false);
            case GeothermalDrake m -> new GiantBody<>(m,PlatedBody::build,4.5,.5,2.3,false);
            default -> null;
        };
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void join(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof LivingEntity living) {
            var body=of(living);
            if (body!=null) SkyHits.register(body);
        }
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof LivingEntity living) SkyHits.forgetGiant(event.getLevel(),living);
    }

    @Override public T entity() { return mob; }

    @Override public boolean active() {
        if (mob instanceof OceanSquid squid) return !squid.isBaby();
        if (mob instanceof BlueSpineDrake drake) return !drake.late();
        if (mob instanceof SighWhale whale) return whale.stage()==0 || whale.stage()==3;
        return !(mob instanceof CavernMantisCrab crab && crab.isBaby());
    }

    @Override public AABB extent() {
        if (base!=mob.getBoundingBox()) {
            base=mob.getBoundingBox();
            double s=scaled?mob.getScale():1;
            double r=radius*s,x=mob.getX(),y=mob.getY(),z=mob.getZ();
            bounds=new AABB(x-r,y-below*s,z-r,x+r,y+above*s,z+r);
        }
        return bounds;
    }

    // 用数值先拒绝远处射线，移动中的远端个体也不用分配临时 AABB
    @Override public boolean intersects(AABB area) {
        double s=scaled?mob.getScale():1;
        double r=radius*s,x=mob.getX(),z=mob.getZ();
        return area.maxX>=x-r && area.minX<=x+r && area.maxZ>=z-r && area.minZ<=z+r
                && area.maxY>=mob.getY()-below*s && area.minY<=mob.getY()+above*s;
    }

    private BodyBoxes shape() {
        if (parts==null) parts=new BodyBoxes();
        else if (tick==mob.tickCount && yaw==mob.getYRot() && pitch==mob.getXRot()
                && bodyYaw==mob.yBodyRot && headYaw==mob.yHeadRot && scale==mob.getScale() && posed==mob.getBoundingBox()) return parts;
        tick=mob.tickCount;
        yaw=mob.getYRot();
        pitch=mob.getXRot();
        bodyYaw=mob.yBodyRot;
        headYaw=mob.yHeadRot;
        scale=mob.getScale();
        posed=mob.getBoundingBox();
        parts.clear();
        pose.accept(mob,parts);
        return parts;
    }

    @Override public Vec3 clip(Vec3 from,Vec3 to,float padding) {
        double t=shape().clip(from.x-mob.getX(),from.y-mob.getY(),from.z-mob.getZ(),
                to.x-from.x,to.y-from.y,to.z-from.z,padding);
        return t<=1?from.lerp(to,t):null;
    }

    @Override public boolean inReach(Player player,double range) {
        var p=player.getEyePosition();
        return extent().distanceToSqr(p)<range*range
                && shape().inReach(p.x-mob.getX(),p.y-mob.getY(),p.z-mob.getZ(),range);
    }
}
