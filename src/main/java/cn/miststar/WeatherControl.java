package cn.miststar;

import cn.miststar.weather.WeatherKind;
import static cn.miststar.weather.WeatherKind.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Short lived, world-local overrides. A feather never edits the world's weather timer. */
public final class WeatherControl {
    static final int RADIUS=64, SECONDS=120;
    static final List<String> OPTIONS=List.of("auto","clear","canopy_rain","blizzard","vortex","sandstorm",
            "ocean_storm","tornado","sea_fog","cloud_rain","thunderhead","radiation","warmth","dawn_fog","meteor","fire_rain","moon_storm");
    private static final Map<ServerLevel,LinkedHashMap<UUID,Area>> AREAS=new WeakHashMap<>();
    record Area(BlockPos center,WeatherKind kind,long expires) {
        boolean contains(BlockPos p) {
            long dx=(long)p.getX()-center.getX(),dz=(long)p.getZ()-center.getZ();
            return dx*dx+dz*dz<=RADIUS*RADIUS;
        }
    }

    static List<String> options(Level w) {
        if (Transit.lunar(w)) return List.of("auto","clear",LocalWeather.MOONS.get(w.dimension().location().getPath()).key);
        if (w.dimension()==Level.OVERWORLD || PlanetEcology.nativeWorld(w))
            return OPTIONS.subList(0,OPTIONS.indexOf("meteor"));
        return List.of();
    }
    static Area area(ServerLevel w,BlockPos p) {
        var areas=AREAS.get(w);
        Area result=null;
        if (areas!=null) for (var a:areas.values())
            if (a.expires>w.getGameTime() && a.contains(p)) result=a;
        return result;
    }
    static boolean enabled(ServerLevel w,BlockPos p,WeatherKind k) {
        var a=area(w,p);
        return a==null?k.at(w.getGameTime())>0:a.kind==k && k.strength()>0;
    }
    static boolean active(ServerLevel w) {
        var areas=AREAS.get(w);
        if (areas==null) return false;
        if (w.getGameTime()%5==0) {
            areas.entrySet().removeIf(e->e.getValue().expires<=w.getGameTime()
                    || !(w.getPlayerByUUID(e.getKey()) instanceof ServerPlayer owner) || !owner.isCreative());
            if (areas.isEmpty()) AREAS.remove(w);
        }
        return !areas.isEmpty();
    }
    static int select(ServerPlayer p,String option) {
        var w=p.serverLevel();
        if (!p.isCreative() || !p.isHolding(stack->stack.getItem() instanceof AdminFeather)
                || !options(w).contains(option)) return 0;
        var kind=Arrays.stream(values()).filter(k->k.key.equals(option)).findFirst().orElse(null);
        if (kind!=null && kind.strength()==0) return AdminFeather.fail(p,"weather_disabled");
        var areas=AREAS.computeIfAbsent(w,l->new LinkedHashMap<>());
        areas.remove(p.getUUID());
        if (option.equals("auto")) {
            areas.values().removeIf(a->a.contains(p.blockPosition()));
        } else {
            areas.put(p.getUUID(),new Area(p.blockPosition(),kind,w.getGameTime()+SECONDS*20));
        }
        p.displayClientMessage(Component.translatable("admin.miststar.weather_set",
                Component.translatable("weather.miststar."+option)),true);
        return 1;
    }
    public static boolean riptide(Player player) {
        if (player.isInWater()) return true;
        var w=player.level();
        if (Transit.lunar(w)) return false;
        var feet=player.blockPosition();
        var top=BlockPos.containing(feet.getX(),player.getBoundingBox().maxY,feet.getZ());
        if (w instanceof ServerLevel server) {
            if (!PlanetEcology.nativeWorld(w) && area(server,feet)==null) return player.isInWaterOrRain();
            // 局部晴天也能覆盖原版大雨。沿用原版脚下与碰撞箱顶部两处采样。
            return LocalWeather.wet(server,feet) || !feet.equals(top) && LocalWeather.wet(server,top);
        }
        return !masked(w) && player.isInWaterOrRain() || w.isClientSide && WeatherView.rainingAt(w,top);
    }

    // This reference is set by the receiving client only. Integrated server levels are distinct.
    private static java.lang.ref.WeakReference<Level> masked=new java.lang.ref.WeakReference<>(null);
    static void mask(Level w) {
        if (masked.get()!=w) masked=new java.lang.ref.WeakReference<>(w);
    }
    public static boolean masked(Level w) { return w.isClientSide && masked.get()==w; }
}
