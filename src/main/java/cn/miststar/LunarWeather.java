package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import static cn.miststar.weather.WeatherKind.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

final class LunarWeather {
    static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (level.dimension()==Transit.MOONS.get("to_ice")) {
            IceMeteor.tick(level);
            return;
        }
        if (level.dimension()!=Transit.MOONS.get("to_storm")
                || level.players().isEmpty() || level.getGameTime()%20!=0 || level.random.nextInt(MOON_STORM.chance.get())!=0) return;
        // 每次电暴只抽取一位观察者附近的已加载地表
        var players=level.players().stream().filter(p->p.isAlive() && !p.isSpectator() && WeatherControl.enabled(level,p.blockPosition(),MOON_STORM)).toList();
        if (players.isEmpty()) return;
        var center=players.get(level.random.nextInt(players.size())).blockPosition();
        for (int i=0;i<6;i++) {
            double angle=level.random.nextDouble()*Math.PI*2;
            int radius=12+level.random.nextInt(38);
            var sample=center.offset((int)(radius*Math.cos(angle)),0,(int)(radius*Math.sin(angle)));
            if (level.isPositionEntityTicking(sample) && WeatherControl.enabled(level,sample,MOON_STORM) && strike(level,sample)!=null) break;
        }
    }

    static LightningBolt strike(ServerLevel level,BlockPos sample) {
        if (MOON_STORM.strength()==0 || level.dimension()!=Transit.MOONS.get("to_storm") || !level.hasChunkAt(sample)) return null;
        var ground=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,sample);
        // 与原版一致，露天避雷针优先接闪，雷声和冲击声由闪电实体播放
        var rod=level.getPoiManager().findClosest(type->type.is(PoiTypes.LIGHTNING_ROD),
                pos->level.hasChunkAt(pos) && pos.getY()+1==level.getHeight(Heightmap.Types.WORLD_SURFACE,pos.getX(),pos.getZ()),
                ground,128,PoiManager.Occupancy.ANY);
        var target=rod.map(pos->pos.above()).orElse(ground);
        if (!level.getWorldBorder().isWithinBounds(target) || level.isOutsideBuildHeight(target)) return null;
        return discharge(level,target,MOON_STORM);
    }

    static LightningBolt discharge(ServerLevel level,BlockPos target,cn.miststar.weather.WeatherKind kind) {
        if (kind.igniteFire==null || kind.strength()==0 || !level.hasChunkAt(target)
                || !level.getWorldBorder().isWithinBounds(target) || level.isOutsideBuildHeight(target)) return null;
        var bolt=EntityType.LIGHTNING_BOLT.create(level);
        if (bolt==null) return null;
        bolt.moveTo(Vec3.atBottomCenterOf(target));
        // Vanilla couples fire and damage via thunderHit. The real bolt handles sound, flash and rods only.
        visual(bolt);
        if (!level.addFreshEntity(bolt)) return null;
        consequences(level,target,kind,bolt);
        return bolt;
    }

    static void visual(LightningBolt bolt) {
        bolt.getPersistentData().putBoolean("miststar_controlled",true);
        bolt.setVisualOnly(true);
    }

    // Vanilla can also roll a strike during an ordinary thunderstorm in the star dimension.
    static void natural(ServerLevel w,LightningBolt bolt) {
        if (!PlanetEcology.nativeWorld(w) || !w.isThundering() || bolt.getCause()!=null
                || bolt.getPersistentData().getBoolean("miststar_controlled")) return;
        visual(bolt);
        var p=bolt.blockPosition();
        if (STAR_THUNDER.strength()>0 && w.hasChunkAt(p) && w.getWorldBorder().isWithinBounds(p) && !w.isOutsideBuildHeight(p))
            consequences(w,p,STAR_THUNDER,bolt);
    }

    private static void consequences(ServerLevel level,BlockPos target,cn.miststar.weather.WeatherKind kind,LightningBolt bolt) {
        if (kind.igniteFire.get() && level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOFIRETICK)
                && level.isEmptyBlock(target)) {
            var fire=net.minecraft.world.level.block.BaseFireBlock.getState(level,target);
            if (fire.canSurvive(level,target)) level.setBlockAndUpdate(target,fire);
        }
        if (kind.damageEntities.get() || kind.moveEntities.get() || kind.breakBlocks.get())
            WeatherPhysics.impact(level,target,kind,bolt);
    }
}
