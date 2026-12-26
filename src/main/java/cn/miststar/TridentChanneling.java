package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.phys.Vec3;
import static cn.miststar.weather.WeatherKind.MOON_STORM;
import static net.minecraft.world.level.storage.loot.parameters.LootContextParams.*;

/** 只在这一次引雷附魔结算期间，补充命中地点的局部雷暴判定。 */
public final class TridentChanneling implements AutoCloseable {
    private static final ThreadLocal<TridentChanneling> CURRENT=new ThreadLocal<>();
    private final TridentChanneling previous;
    private final ServerLevel level;
    private final ThrownTrident trident;
    private final Entity target;
    private final BlockPos hit;

    private TridentChanneling(ServerLevel level,ThrownTrident trident,Entity target,BlockPos hit) {
        this.level=level;
        this.trident=trident;
        this.target=target;
        this.hit=hit;
        previous=CURRENT.get();
        CURRENT.set(this);
    }

    public static TridentChanneling begin(Enchantment effect,ServerLevel level,Entity source,Entity target,Vec3 hit) {
        if (!(source instanceof ThrownTrident trident) || trident.level()!=level
                || !PlanetEcology.nativeWorld(level) && level.dimension()!=Transit.MOONS.get("to_storm")
                || level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).get(Enchantments.CHANNELING)!=effect) return null;
        return new TridentChanneling(level,trident,target,BlockPos.containing(hit));
    }

    @Override public void close() {
        if (previous==null) CURRENT.remove();
        else CURRENT.set(previous);
    }

    public static boolean localStorm(LootContext context) {
        var current=CURRENT.get();
        if (current==null || current.level!=context.getLevel() || !context.hasParam(ENCHANTMENT_LEVEL)
                || current.target!=context.getParamOrNull(THIS_ENTITY)) return false;
        Vec3 origin=context.getParamOrNull(ORIGIN);
        if (origin==null || !current.hit.equals(BlockPos.containing(origin))) return false;
        boolean rod=current.target==current.trident;
        if (rod ? !context.hasParam(BLOCK_STATE) : context.getParamOrNull(DIRECT_ATTACKING_ENTITY)!=current.trident) return false;
        // 避雷针本身计入阻挡高度，取针顶的气象，仍由原版判定命中方块及天空可见性
        var sample=LocalWeather.at(current.level,rod?current.hit.above():current.hit);
        return current.level.dimension()==Transit.MOONS.get("to_storm") ? sample.get(MOON_STORM)>0 : sample.thunder();
    }

    // 原版先使闪电入世，随后才写入玩家归因，入世事件不能只检查 getCause
    static boolean summoned(ServerLevel level,LightningBolt bolt) {
        var current=CURRENT.get();
        return current!=null && current.level==level && current.hit.equals(bolt.blockPosition());
    }
}
