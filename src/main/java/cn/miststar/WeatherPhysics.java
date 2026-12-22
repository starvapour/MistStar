package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import cn.miststar.weather.*;
import static cn.miststar.weather.WeatherKind.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;

/** Moving fronts share world-space routes between observers, including during a handoff. */
final class WeatherPhysics {
    private static final Map<ServerLevel,List<Track>> tracks=new WeakHashMap<>();
    static final int LIFE=320, FADE=30;
    private static final int VIEW=62, RELAY=44, MAX_TRACKS=24;
    record Track(WeatherKind kind,BlockPos origin,long born) {
        double x(double age) {
            double drift=Math.sin(born*.078+origin.getX()*.31+origin.getZ()*.61);
            return origin.getX()+.5+(152-age)*(.047+.041*drift)+Math.sin(age*.035)*2.2+drift*4;
        }
        double z(double age) { return origin.getZ()+.5+(152-age)*.173; }
        BlockPos column(long now) { return BlockPos.containing(x(now-born),origin.getY(),z(now-born)); }
        double distanceSquared(BlockPos at,long now) {
            double dx=x(now-born)-at.getX(),dz=z(now-born)-at.getZ();
            return dx*dx+dz*dz;
        }
        boolean near(BlockPos at,long now,int radius) { return distanceSquared(at,now)<radius*radius; }
    }
    static Track nearby(ServerLevel w,BlockPos p,WeatherSample sample,Track previous) {
        var kind=sample.get(BLIZZARD)>0?BLIZZARD:sample.get(SANDSTORM)>0?SANDSTORM:sample.get(TORNADO)>0?TORNADO:null;
        if (kind==null) return null;
        return cover(tracks.computeIfAbsent(w,k->new ArrayList<>()),kind,p,w.getGameTime(),previous);
    }
    // 在旧风眼离开前预留新轨迹的渐入时间，不拖动原风眼，也不延长气象的实际作用范围
    static Track cover(List<Track> group,WeatherKind kind,BlockPos p,long now,Track previous) {
        Track best=null;
        double score=Double.MAX_VALUE;
        boolean covered=false;
        for (var route:group) {
            long age=now-route.born;
            if (route.kind!=kind || age<0 || age>=LIFE) continue;
            double distance=route.distanceSquared(p,now);
            if (distance>=VIEW*VIEW) continue;
            if (distance<RELAY*RELAY && age<LIFE-2*FADE-5) covered=true;
            // 两个观察者可共用同一条轨迹，交界处优先保留已显示的风眼
            double rank=distance+(age<FADE || age>LIFE-FADE?VIEW*VIEW:0)-(route==previous?256:0);
            if (rank<score) { score=rank; best=route; }
        }
        if (!covered && group.size()<MAX_TRACKS) {
            var next=new Track(kind,p,now);
            group.add(next);
            if (best==null) best=next;
        }
        return best;
    }
    static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel w)) return;
        if (!WeatherControl.active(w) && !PlanetEcology.nativeWorld(w) && !Transit.lunar(w)) {
            tracks.remove(w);
            return;
        }
        long now=w.getGameTime();
        if (now%5!=0) return;
        if (w.players().isEmpty()) { tracks.remove(w); return; }
        var group=tracks.computeIfAbsent(w,k->new ArrayList<>());
        group.removeIf(route->now-route.born>=LIFE || !WeatherControl.enabled(w,route.origin,route.kind) ||
                w.players().stream().noneMatch(p->route.near(p.blockPosition(),now,84)));
        for (var p:w.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            var at=p.blockPosition();
            var s=LocalWeather.current(p);
            if (s==null) continue;
            for (var k:WeatherSample.KINDS) {
                if (s.get(k)==0 || !WeatherControl.enabled(w,at,k) || k==METEOR || k==MOON_STORM) continue;
                if (k!=BLIZZARD && k!=TORNADO && k!=SANDSTORM && k.igniteFire==null && now%20==0) {
                    if (k.moveEntities.get()) gust(w,at,k,4);
                    if (k.breakBlocks.get() && (k==DAWN_FOG?DawnFog.exposed(w,at):LocalWeather.outdoors(w,at))) erode(w,at.below());
                }
            }
        }
        if (now%20==0) {
            var pick=w.players().get(w.random.nextInt(w.players().size()));
            var s=LocalWeather.current(pick);
            if (s!=null && !pick.isSpectator() && pick.isAlive()) {
                for (var k:List.of(THUNDERHEAD,VORTEX,OCEAN_STORM)) {
                    if (s.get(k)<=0 || w.random.nextInt(k.chance.get())!=0) continue;
                    var q=pick.blockPosition().offset(w.random.nextInt(33)-16,0,w.random.nextInt(33)-16);
                    if (!w.isPositionEntityTicking(q)) continue;
                    var target=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,q);
                    if (LocalWeather.at(w,target).get(k)>0) {
                        LunarWeather.discharge(w,target,k);
                        break;
                    }
                }
            }
        }
        for (var track:group) {
            var k=track.kind;
            var column=track.column(now);
            if (!w.isPositionEntityTicking(column) || !w.getWorldBorder().isWithinBounds(column)) continue;
            var foot=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,column);
            if (LocalWeather.at(w,foot).get(k)==0) continue;
            if (k.moveEntities.get()) gust(w,foot,k,k==TORNADO?10:7);
            if (k.breakBlocks.get() && now%20==0) erode(w,foot.below());
        }
    }
    static void erode(ServerLevel w,BlockPos p) {
        if (!w.hasChunkAt(p) || !w.getWorldBorder().isWithinBounds(p) || w.getBlockEntity(p)!=null) return;
        var state=w.getBlockState(p);
        if (state.is(Blocks.SNOW) || state.is(Blocks.SAND) || state.is(Blocks.RED_SAND) || state.is(BlockTags.LEAVES))
            w.destroyBlock(p,false);
    }
    static void gust(ServerLevel w,BlockPos center,WeatherKind k,int radius) {
        if (!k.moveEntities.get()) return;
        for (var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(center).inflate(radius,5,radius))) {
            if (e.isSpectator() || e instanceof Player pl && pl.isCreative()) continue;
            if (k==DAWN_FOG?LocalWeather.at(w,e.blockPosition()).get(k)==0:!LocalWeather.outdoors(w,e.blockPosition())) continue;
            var delta=e.position().subtract(Vec3.atBottomCenterOf(center)).multiply(1,0,1);
            double power=k.windForce.get()*Math.max(0,1-delta.length()/radius);
            if (power<=0) continue;
            var d=delta.normalize();
            if (k==TORNADO || k==BLIZZARD) d=new Vec3(-d.z-.3*d.x,.22,d.x-.3*d.z);
            if (k==TORNADO && e instanceof LivingFlyingDisc disc) {
                disc.breakAway(delta);
                power*=.32;
            }
            e.push(d.x*power,.2*power,d.z*power);
            e.hurtMarked=true;
        }
    }
    static void impact(ServerLevel w,BlockPos p,WeatherKind k,LightningBolt bolt) {
        if (k.damageEntities.get()) for (var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(p).inflate(3).expandTowards(0,5,0))) {
            if (e.isSpectator() || !LocalWeather.outdoors(w,e.blockPosition())) continue;
            if (e instanceof StormBell || e instanceof SkyLife) e.thunderHit(w,bolt);
            else e.hurt(w.damageSources().lightningBolt(),5);
        }
        if (k.moveEntities.get()) gust(w,p,k,4);
        if (k.breakBlocks.get()) erode(w,p.below());
    }
}
