package cn.miststar;

import cn.miststar.weather.WeatherKind;
import cn.miststar.weather.WeatherSample;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// 浮空植物滤网根只牵引长出这一段根的巨球藻
final class SkyRoots {
    static final int LIMIT=3;
    static final double REACH=5.5;
    private Vec3 offset=Vec3.ZERO;
    private int rest;
    private final SphereAlga self;

    SkyRoots(SphereAlga alga) { self=alga; }

    private static boolean free(FlyingMob plant) {
        if (!plant.isAlive() || plant.isNoAi() || plant.isPassenger() || plant.isVehicle()
                || plant.getLeashData()!=null || plant.isInWaterOrBubble() || plant.isInLava()
                || plant.horizontalCollision || plant.verticalCollision || plant.onGround()) return false;
        if (plant instanceof Trileaf leaf) return !leaf.anchored() && leaf.mode()==Trileaf.FREE;
        return plant instanceof SphereAlga;
    }

    static boolean calm(WeatherSample sky) {
        return !sky.thunder() && sky.get(WeatherKind.TORNADO)==0 && sky.get(WeatherKind.STAR_THUNDER)==0 && sky.get(WeatherKind.BLIZZARD)<.6f;
    }

    private static boolean aloft(ServerLevel w,FlyingMob plant) {
        var at=plant.blockPosition();
        return w.hasChunkAt(at) && w.canSeeSky(at) && at.getY()>=w.getHeight(Heightmap.Types.MOTION_BLOCKING,at.getX(),at.getZ())+6
                && calm(LocalWeather.ambient(w,at));
    }

    private static boolean span(ServerLevel w,FlyingMob a,FlyingMob b) {
        var p=endpoint(a,a.position());
        var q=endpoint(b,b.position());
        var box=new AABB(p,q).inflate(.49,.35,.49);
        var low=BlockPos.containing(box.minX,box.minY,box.minZ);
        var high=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        return w.hasChunksAt(low,high) && w.getWorldBorder().isWithinBounds(box)
                && !w.containsAnyLiquid(box) && !w.getBlockCollisions(a,box).iterator().hasNext();
    }

    private boolean distance(FlyingMob other,boolean growing) {
        var d=other.position().subtract(self.position());
        double s=d.horizontalDistanceSqr();
        return Math.abs(d.y)<=(growing?1.3:1.8) && s>=(growing?1.6:1.08) && s<=(growing?20:REACH*REACH);
    }

    private static int attached(FlyingMob plant) {
        return plant.level().getEntitiesOfClass(SphereAlga.class,plant.getBoundingBox().inflate(REACH,2,REACH),
                a->a.isAlive() && a.rootId()==plant.getId() && free(a)).size();
    }

    static boolean woven(Entity plant) {
        if (!(plant instanceof FlyingMob flyer) || !(plant instanceof SphereAlga || plant instanceof Trileaf) || !free(flyer)) return false;
        return plant instanceof SphereAlga alga && alga.roots.partner()!=null || attached(flyer)>0;
    }

    // 同类只向较早出现的自由个体结网，已经带根的中心不再挂到别株
    boolean join(ServerLevel w) {
        if (rest>0 || self.rootId()>=0 || !free(self)) return false;
        var nearby=w.getEntitiesOfClass(FlyingMob.class,self.getBoundingBox().inflate(4.5,1.4,4.5),
                e->(e instanceof Trileaf || e instanceof SphereAlga a && a.getId()<self.getId() && a.rootId()<0)
                        && free(e) && distance(e,true));
        if (nearby.isEmpty() || attached(self)>0 || !aloft(w,self)) return false;
        // 密集人工群只检验最近四株的地形与局部气象
        var best=nearby.stream().sorted(java.util.Comparator.comparingDouble(e->self.distanceToSqr(e))).limit(4)
                .filter(e->attached(e)<LIMIT && span(w,self,e) && aloft(w,e)).findFirst().orElse(null);
        if (best==null) return false;
        self.rootId(best.getId());
        var delta=self.position().subtract(best.position()).multiply(1,0,1);
        offset=delta.scale(Math.clamp(delta.horizontalDistance(),1.65,3.8)/delta.horizontalDistance());
        return true;
    }

    FlyingMob partner() {
        int id=self.rootId();
        if (id<0 || !free(self)) return null;
        var e=self.level().getEntity(id);
        return e instanceof FlyingMob plant && free(plant) && distance(plant,false)?plant:null;
    }

    void split() {
        if (self.rootId()<0) return;
        self.rootId(-1);
        offset=Vec3.ZERO;
        rest=100;
    }

    Vec3 drift(ServerLevel w,Vec3 solo) {
        if (rest>0) rest--;
        int phase=self.tickCount+self.getId();
        if (self.rootId()<0 && phase%30==0 && rest==0) join(w);
        if (self.rootId()<0) return solo;
        var leader=partner();
        if (leader==null || phase%5==0 && !span(w,self,leader)
                || phase%20==0 && (!aloft(w,self) || !aloft(w,leader))) {
            split();
            return solo;
        }
        // 保留各自的微小摆动，只修正跟随者的速度
        var target=leader.position().add(offset).add(0,.10*Math.sin(phase*.054),0);
        var velocity=leader.getDeltaMovement().scale(.85).add(solo.scale(.15)).add(target.subtract(self.position()).scale(.066));
        double speed=velocity.length();
        return speed>.16?velocity.scale(.16/speed):velocity;
    }

    static Vec3 endpoint(FlyingMob mob,Vec3 position) {
        return position.add(0,(mob instanceof Trileaf?.255:.235)*mob.getScale(),0);
    }
}
