package cn.miststar;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.ObjDoubleConsumer;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// 只有已加载且需要精细判定的实体参与附加射线
public final class SkyHits implements CloudShape.Part,BodySurface {
    private static final CopyOnWriteArrayList<BodySurface> loaded=new CopyOnWriteArrayList<>();
    private final SkyLife mob;
    private final boolean storm;
    private final double scale;
    private double[] boxes;
    private int used;
    private double updated=Double.NaN;

    private SkyHits(SkyLife mob) {
        this.mob=mob;
        storm=mob.storm();
        scale=storm?SkyLife.STORM_SCALE:SkyLife.CLOUD_SCALE;
    }

    static void track(SkyLife mob) {
        for (var h:loaded) if (h.entity()==mob) return;
        loaded.add(new SkyHits(mob));
    }
    static void forget(SkyLife mob) { loaded.removeIf(h->h.entity()==mob); }

    static void register(BodySurface body) {
        for (var h:loaded) if (h==body) return;
        loaded.add(body);
    }
    static void unregister(BodySurface body) { loaded.removeIf(h->h==body); }

    @Override public SkyLife entity() { return mob; }
    @Override public AABB extent() { return mob.getBoundingBoxForCulling(); }

    private static boolean giant(Entity e) {
        for (var surface:loaded) if (surface.entity()==e) return true;
        return false;
    }

    // 原版网络包和实体交互都传入实体自己持有的 AABB，同尺寸或同位置的其他箱子不参与
    public static boolean reach(Player player,AABB target,double extra,boolean vanilla) {
        for (var h:loaded) {
            if (h.entity().level()!=player.level() || h.entity().getBoundingBox()!=target) continue;
            double range=player.entityInteractionRange()+extra;
            return h.entity().isAlive() && range>0 && h.inReach(player,range);
        }
        return vanilla;
    }

    @Override public boolean inReach(Player player,double range) {
        Vec3 eye=player.getEyePosition();
        double rangeSq=range*range;
        refresh();
        double x=eye.x-mob.getX(),y=eye.y-mob.getY(),z=eye.z-mob.getZ();
        for (int i=0;i<used;i+=6) {
            double dx=Math.max(0,Math.max(boxes[i]-x,x-boxes[i+3]));
            double dy=Math.max(0,Math.max(boxes[i+1]-y,y-boxes[i+4]));
            double dz=Math.max(0,Math.max(boxes[i+2]-z,z-boxes[i+5]));
            if (dx*dx+dy*dy+dz*dz<rangeSq) return true;
        }
        return false;
    }

    // 原版先选出其余实体，避免大碰撞箱的空白处把更远的真实目标盖住
    private record Ordinary(Predicate<Entity> original) implements Predicate<Entity> {
        @Override public boolean test(Entity e) { return !giant(e) && original.test(e); }
    }

    public static Predicate<Entity> ordinary(Predicate<Entity> filter) {
        return loaded.isEmpty()?filter:new Ordinary(filter);
    }

    public static EntityHitResult pick(Level level,Entity source,Vec3 from,Vec3 to,AABB area,
                                        Predicate<Entity> filter,double limitSq,float margin,
                                        boolean sight,EntityHitResult vanilla) {
        var parts=level.getPartEntities();
        if (parts.isEmpty() && loaded.isEmpty()) return vanilla;
        var original=filter instanceof Ordinary ordinary ? ordinary.original : filter;
        if (vanilla!=null) {
            Vec3 at=vanilla.getLocation();
            // 投射物重载返回目标原点，比较最近目标时要用箭实际碰到的那一面
            if (!sight) at=vanilla.getEntity().getBoundingBox().inflate(margin).clip(from,to).orElse(at);
            limitSq=Math.min(limitSq,from.distanceToSqr(at));
        }
        // NeoForge 的区段查询先筛母体。只穿过远端翼、首尾等部位时，补查本维已跟踪的分段。
        for (var part:parts) {
            if (!(part instanceof NightmareDrake.Section
                    || part instanceof WheelfaceBeast.Section || part instanceof GiantCentipede.Plate
                    || part instanceof WhiskerDrake.Limb || part instanceof SwellbackWhale.Piece)) continue;
            var parent=part.getParent();
            if (parent==source || part==source || !parent.isAlive() || parent.level()!=level
                    || !part.getBoundingBox().intersects(area) || !original.test(part)) continue;
            if (sight && source.getRootVehicle()==parent.getRootVehicle()) continue;
            var box=part.getBoundingBox().inflate(sight?part.getPickRadius():margin);
            var at=box.contains(from)?from:box.clip(from,to).orElse(null);
            if (at==null || from.distanceToSqr(at)>=limitSq) continue;
            vanilla=new EntityHitResult(part,at);
            limitSq=from.distanceToSqr(at);
        }
        for (var h:loaded) {
            var mob=h.entity();
            if (mob==source || mob.level()!=level || !mob.isAlive() || !h.extent().intersects(area)) continue;
            if (sight && source.getRootVehicle()==mob.getRootVehicle()) continue;
            if (!original.test(mob)) continue;
            Vec3 at=h.clip(from,to,sight?mob.getPickRadius():margin);
            if (at==null || from.distanceToSqr(at)>=limitSq) continue;
            vanilla=new EntityHitResult(mob,at);
            limitSq=from.distanceToSqr(at);
        }
        return vanilla;
    }

    // WTHIT 使用自己的射线，保留它对方块、流体和实体候选的统一排序
    public static List<Entity> overlay(List<Entity> entities,Level level,Entity viewer,Vec3 from,Vec3 dir,
                                        double distance,ObjDoubleConsumer<HitResult> accept) {
        if (loaded.isEmpty()) return entities;
        var to=from.add(dir.scale(distance));
        var area=new AABB(from,to).inflate(1.e-7);
        for (var h:loaded) {
            var mob=h.entity();
            if (mob==viewer || mob.level()!=level || !mob.isAlive() || !h.extent().intersects(area)) continue;
            Vec3 at=h.clip(from,to,0);
            if (at!=null) accept.accept(new EntityHitResult(mob,at),from.distanceToSqr(at));
        }
        for (var e:entities) if (giant(e)) return entities.stream().filter(other->!giant(other)).toList();
        return entities;
    }

    // 首次有射线靠近时才计算当刻形状，多人共用局部坐标缓存
    private void refresh() {
        double time=mob.shapeTime();
        if (time==updated) return;
        used=0;
        if (boxes==null) boxes=new double[(storm?404:240)*6];
        if (storm) CloudShape.lightningBody(time,this);
        else CloudShape.rainBody(time,this);
        updated=time;
    }

    @Override public void add(double x,double y,double z,double w,double h,double d,int tile,int alpha) {
        if (used+6>boxes.length) boxes=Arrays.copyOf(boxes,boxes.length*2);
        boxes[used++]=(x-w*.5)*scale;
        boxes[used++]=(y-h*.5)*scale;
        boxes[used++]=(z-d*.5)*scale;
        boxes[used++]=(x+w*.5)*scale;
        boxes[used++]=(y+h*.5)*scale;
        boxes[used++]=(z+d*.5)*scale;
    }

    @Override public Vec3 clip(Vec3 from,Vec3 to,float margin) {
        refresh();
        double x=from.x-mob.getX(),y=from.y-mob.getY(),z=from.z-mob.getZ();
        double dx=to.x-from.x,dy=to.y-from.y,dz=to.z-from.z;
        double nearest=Double.POSITIVE_INFINITY;
        // 三轴分别裁剪线段，起点在实体组织内时取零，不为每个云块创建碰撞箱或实体
        for (int i=0;i<used;i+=6) {
            double first=0,last=Math.min(1,nearest);
            for (int axis=0;axis<3;axis++) {
                double start=axis==0?x:axis==1?y:z;
                double delta=axis==0?dx:axis==1?dy:dz;
                double lo=boxes[i+axis]-margin-start,hi=boxes[i+axis+3]+margin-start;
                if (delta==0) {
                    if (lo>0 || hi<0) { first=Double.POSITIVE_INFINITY; break; }
                } else {
                    first=Math.max(first,(delta>0?lo:hi)/delta);
                    last=Math.min(last,(delta>0?hi:lo)/delta);
                    if (first>last) break;
                }
            }
            if (first<=last) nearest=first;
        }
        return nearest<=1?from.lerp(to,nearest):null;
    }
}
