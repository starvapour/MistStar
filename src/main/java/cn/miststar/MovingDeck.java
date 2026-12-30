package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

// 原版实体索引按中心区块查询，宽甲板边缘必须独立于这个索引
public abstract class MovingDeck implements BodySurface {
    private static final CopyOnWriteArrayList<MovingDeck> ACTIVE=new CopyOnWriteArrayList<>();
    // 上升速度最多每刻 0.13 格，留出一帧插值误差
    private static final double SKIN=.16, EPS=1e-7;
    final LivingEntity owner;
    Vec3 origin;
    private float heading;
    AABB bounds;

    MovingDeck(LivingEntity owner) { this.owner=owner; }

    final void track(float yaw) {
        align(yaw);
        ACTIVE.addIfAbsent(this);
        SkyHits.register(this);
    }
    static void unload(net.minecraft.world.level.Level level) {
        ACTIVE.removeIf(deck->deck.owner.level()==level);
    }
    final void forget() { ACTIVE.remove(this); SkyHits.unregister(this); }

    final void align(float yaw) {
        origin=owner.position();
        heading=yaw;
        bounds=place(yaw);
    }
    @Override public LivingEntity entity() { return owner; }
    @Override public AABB extent() { return bounds; }
    @Override public boolean inReach(net.minecraft.world.entity.player.Player player,double range) {
        var eye=player.getEyePosition();
        return clip(eye,eye.add(player.getLookAngle().scale(range)),.1f)!=null;
    }

    abstract AABB place(float yaw);
    abstract void intersect(AABB query,Hits hits);

    // 只有粗筛相交后才分配结果，玩家和普通生物共用几何
    static final class Hits {
        private final List<VoxelShape> original;
        private List<VoxelShape> result;
        private final double ceiling;
        private double surface=Double.NEGATIVE_INFINITY;
        private AABB feet;

        Hits(List<VoxelShape> original,double ceiling) {
            this.original=result=original;
            this.ceiling=ceiling;
        }

        void add(AABB part) {
            if (original==null) {
                if (part.maxY<=ceiling) surface=Math.max(surface,part.maxY);
                return;
            }
            // 原版不会拦住移动前已经相交的盒子，仅在向下扫过脚底时为浅陷的脚补上支撑
            if (feet!=null && part.maxY>feet.minY && part.maxY-feet.minY<=SKIN && part.minY<feet.minY
                    && part.intersects(feet)) {
                part=new AABB(part.minX,part.minY,part.minZ,part.maxX,feet.minY,part.maxZ);
            }
            if (part.maxY>ceiling) return;
            if (result==original) result=new ArrayList<>(original);
            result.add(Shapes.create(part));
        }
    }

    public static List<VoxelShape> collisions(EntityGetter level,Entity entity,AABB box,List<VoxelShape> original) {
        if (ACTIVE.isEmpty()) return original;
        Hits hits=null;
        for (var deck:ACTIVE) {
            var owner=deck.owner;
            if (owner==entity || owner.level()!=level || !owner.isAlive() || !deck.bounds.intersects(box)) continue;
            if (owner instanceof EclipseColony hive && entity instanceof EclipseBee bee && bee.belongsTo(hive)) continue;
            // 服务端向前模拟了数刻，验证玩家移动时不要把突起的侧壁推回玩家身上
            double ceiling=entity instanceof ServerPlayer p && p.getY()>=deck.origin.y+owner.getBbHeight()*.45
                    ? p.getY()+.1 : Double.POSITIVE_INFINITY;
            hits=new Hits(hits==null?original:hits.result,ceiling);
            if (entity instanceof LivingEntity) {
                var feet=entity.getBoundingBox();
                if (box.minY<feet.minY && box.maxY==feet.maxY) hits.feet=feet;
            }
            deck.intersect(box,hits);
        }
        return hits==null?original:hits.result;
    }

    final void tick(float yaw) {
        if (origin==null || origin.equals(owner.position()) && yaw==heading) return;
        var w=owner.level();
        // 玩家只由本机位移，白海雀只由服务端位移
        if (w.isClientSide) {
            for (var p:w.players())
                if (p.isLocalPlayer() && !p.getAbilities().flying) carry(p,origin,heading,yaw);
        } else if (owner instanceof Roost) {
            for (var bird:w.getEntitiesOfClass(Wildlife.Auk.class,bounds.inflate(.01)))
                if (bird.isAlive() && !bird.jetting()) carry(bird,origin,heading,yaw);
        }
        align(yaw);
    }

    final void carry(LivingEntity walker,Vec3 old,float previous,float yaw) {
        if (walker.isPassenger() || walker.isSpectator()
                || walker.getDeltaMovement().y>0 || old.distanceToSqr(owner.position())>4) return;
        var feet=walker.getBoundingBox();
        // 上升甲板可能在玩家下一次向下移动前先碰到脚底，按上一帧的真实表面做垂直扫掠
        double rise=owner.getY()-old.y;
        double below=Math.max(walker.onGround()?.005:0,rise);
        var contact=new AABB(feet.minX+EPS,feet.minY-below-EPS,feet.minZ+EPS,
                feet.maxX-EPS,feet.minY+EPS,feet.maxZ-EPS);
        if (!bounds.intersects(contact)) return;
        var hits=new Hits(null,feet.minY+SKIN);
        intersect(contact,hits);
        if (hits.surface==Double.NEGATIVE_INFINITY) return;
        double lift=hits.surface+rise-feet.minY;
        if (!walker.onGround() && lift<=0) return;
        var relative=walker.position().subtract(old);
        var delta=owner.position().add(relative.yRot((float)Math.toRadians(previous-yaw))).subtract(walker.position());
        delta=new Vec3(delta.x,lift,delta.z);
        var allowed=Entity.collideBoundingBox(walker,delta,feet,owner.level(),List.of());
        walker.setPos(walker.position().add(allowed));
    }
}
