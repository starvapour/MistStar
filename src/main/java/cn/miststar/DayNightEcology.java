package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import java.util.ArrayList;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class DayNightEcology {
    private DayNightEcology() {}
    static final Set<String> DAY_BOOST=Set.of("sunback","volt_runner","flutebeak_crane","gilded_cliff_bird",
            "bonecracker_bird","crimson_ring_dragonbird","drumwing_butterfly",
            "goldscale_butterfly","canopy_fanback_giant");
    static final Set<String> NIGHT_BOOST=Set.of("white_ridge","night_cat","silkbind_spider","twin_saw_serpent",
            "prism_beetle","crooked_tube_gnat","jointclaw_monkey","glacier_shadow_beast","glide_ghost_mouse",
            "wheelface_beast","skeletal_hand_insect","shatterbone_squid","bipolar_eel","darkeye_vault_runner",
            "dusk_bark_firefly","noctiluca_microbe","burrow_trap_beast",
            "prismcoat_beast","silkfoot","abyssal_lantern_squid","deep_gel_creature");

    static boolean active(Level level) { return PlanetEcology.nativeWorld(level); }
    static boolean night(Level level) { return night(level.getDayTime()); }
    private static boolean night(long time) {
        int t=Math.floorMod(time,24000);
        return t>=13200 && t<22800;
    }

    static String id(Entity entity) { return id(entity.getType()); }
    private static String id(EntityType<?> type) {
        var key=BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return key.getNamespace().equals("miststar")?key.getPath():"";
    }

    static boolean allow(String id,MobSpawnType reason,long dayTime,int sky,int block,float roll) {
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        if (block>=8 && (MiststarAggro.NIGHT_HOSTILE.contains(id)
                || sky>=6 && MiststarAggro.HOSTILE.contains(id))) return false;
        if (night(dayTime)) return !DAY_BOOST.contains(id) || roll<.15f;
        return Math.floorMod(dayTime,24000)>=12000 || !NIGHT_BOOST.contains(id) || roll<.18f
                || sky<6 && !id.equals(AmbushAnimal.GEL) && !id.equals("abyssal_lantern_squid");
    }

    // 原版生成和本地补刷均在最终落点判定一次，避免同一只生物连续抽签
    @SubscribeEvent
    public static void spawn(FinalizeSpawnEvent event) {
        var reason=event.getSpawnType();
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return;
        var world=event.getLevel();
        if (!active(world.getLevel())) return;
        var mob=event.getEntity();
        String id=id(mob);
        if (mob instanceof TaijiBird && night(world.getLevel()) && world.getBiome(mob.blockPosition()).is(Cocoon.id("xiankong_mountain"))
                && world.getBrightness(LightLayer.BLOCK,mob.blockPosition())>=8) event.setSpawnCancelled(true);
        if (!DAY_BOOST.contains(id) && !NIGHT_BOOST.contains(id) && !MiststarAggro.HOSTILE.contains(id)) return;
        var pos=mob.blockPosition();
        if (world.getDifficulty()==Difficulty.PEACEFUL && MiststarAggro.NIGHT_HOSTILE.contains(id)
                || !allow(id,reason,world.getLevel().getDayTime(),world.getBrightness(LightLayer.SKY,pos),
                world.getBrightness(LightLayer.BLOCK,pos),mob.getRandom().nextFloat())) event.setSpawnCancelled(true);
    }

    // 雨蓬树定时刻只生成地表虫群，实心树干内部的零天光不能视为幽窟
    static boolean colonize(ServerLevel w) {
        return !active(w) || allow(DuskFirefly.ID,MobSpawnType.NATURAL,w.getDayTime(),15,0,w.random.nextFloat());
    }

    // 整个维度共享巡逻预算，与普通补刷错开，不为候选点加载区块
    @SubscribeEvent
    public static void patrol(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel w) || w.getGameTime()%100!=10 || w.players().isEmpty()
                || !NaturalRecovery.enabled(w) || !night(w) || w.getDifficulty()==Difficulty.PEACEFUL) return;
        var players=w.players();
        var player=players.get(Math.floorMod(w.getGameTime()/100,players.size()));
        if (!player.isAlive() || player.isSpectator() || player.isCreative()) return;
        boolean vault=player.getY()>=216 && w.getBiome(player.blockPosition()).is(Cocoon.id("cloud_vault"));
        for (int attempt=0;attempt<2;attempt++) {
            double angle=w.random.nextDouble()*Math.PI*2;
            int radius=28+w.random.nextInt(21);
            var col=player.blockPosition().offset((int)Math.round(radius*Math.cos(angle)),0,
                    (int)Math.round(radius*Math.sin(angle)));
            if (!NaturalRecovery.ready(w,col)) continue;
            if (vault) {
                int altitude=Math.clamp(col.getY()+w.random.nextInt(17)-8,216,w.getMaxBuildHeight()-2);
                if (tryVault(w,col.atY(altitude))!=null) return;
                continue;
            }
            var pos=attempt==0?patrolSite(w,col):NaturalRecovery.site(w,col);
            if (pos!=null && NaturalRecovery.inRange(w,pos) && tryPatrol(w,pos)) return;
        }
    }

    // 首次按当前介质寻找夜猎层，第二次仍用通用取样覆盖林下、洞顶与深水
    static BlockPos patrolSite(ServerLevel w,BlockPos col) {
        var surface=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,col);
        var sea=col.atY(w.getSeaLevel()-3-w.random.nextInt(4));
        if (w.isWaterAt(sea) && Math.abs(col.getY()-sea.getY())<16
                && (w.getBiome(sea).is(Cocoon.id("abyss")) || w.getBiome(sea).is(Cocoon.id("polar_sea"))
                || w.getBiome(sea).is(Cocoon.id("rainbow_shelf")))) return sea;
        if (w.getBiome(col).is(Cocoon.id("deep_caverns")) || LocalWeather.nuclearRegion(w.getBiome(col))) {
            for (int i=0;i<14;i++) {
                var p=col.above(i);
                if (w.isOutsideBuildHeight(p.above())) break;
                if (w.isEmptyBlock(p) && !w.isEmptyBlock(p.above()) && w.isEmptyBlock(p.below())) return p;
            }
        }
        return surface;
    }

    // 云穹巡逻只占用高空，不改变冰原和雪林的常规生成表
    static SkyReaper tryVault(ServerLevel w,BlockPos p) {
        if (!NaturalRecovery.enabled(w) || !night(w) || w.getDifficulty()==Difficulty.PEACEFUL
                || p.getY()<216 || !NaturalRecovery.ready(w,p) || !NaturalRecovery.inRange(w,p)
                || p.getY()<w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ())+120
                || !w.getBiome(p).is(Cocoon.id("cloud_vault")) || w.getBrightness(LightLayer.BLOCK,p)>=8
                || !w.isEmptyBlock(p)
                || !w.getEntitiesOfClass(SkyReaper.class,new AABB(p).inflate(144,w.getHeight(),144),Entity::isAlive).isEmpty()
                || !w.getEntitiesOfClass(LivingEntity.class,new AABB(p),Entity::isAlive).isEmpty()) return null;
        return (SkyReaper)NaturalRecovery.spawn(w,p,Wildlife.REAPER.get());
    }

    private static final Set<String> OPEN_HUNTERS=Set.of(MirrorSnake.ID,MistjawDrake.ID,
            "steppe_carapace_runner",Ironwing.ID);

    static boolean tryPatrol(ServerLevel w,BlockPos p) {
        if (!NaturalRecovery.enabled(w) || !night(w) || w.getDifficulty()==Difficulty.PEACEFUL
                || !NaturalRecovery.ready(w,p) || w.getBrightness(LightLayer.BLOCK,p)>=8) return false;
        var state=w.getChunkSource().getLastSpawnState();
        if (state==null) return false;
        var biome=w.getBiome(p);
        boolean mountain=biome.is(Cocoon.id("xiankong_mountain"));
        boolean open=biome.is(Habitat.NORTH) || biome.is(SaltFlat.DESERT) || biome.is(Cocoon.id("xundi_rift"));
        if ((mountain || open) && !w.canSeeSky(p)) return false;
        // 露天补位的捕食者与夜行种共用同一区块的两只预算
        var chunk=new ChunkPos(p);
        var box=new AABB(chunk.getMinBlockX(),w.getMinBuildHeight(),chunk.getMinBlockZ(),
                chunk.getMaxBlockX()+1,w.getMaxBuildHeight(),chunk.getMaxBlockZ()+1);
        var local=new ArrayList<Mob>(2);
        w.getEntities(EntityTypeTest.forClass(Mob.class),box,m->m.isAlive()
                && (NIGHT_BOOST.contains(id(m)) || OPEN_HUNTERS.contains(id(m)) || mountain && m instanceof TaijiBird),local,2);
        if (local.size()>=2) return false;
        var settings=biome.value().getMobSettings();
        var groups=NaturalRecovery.GROUPS;
        int start=w.random.nextInt(groups.size());
        for (int i=0;i<groups.size();i++) {
            var group=groups.get((start+i)%groups.size());
            int cap=group.getMaxInstancesPerChunk()*state.getSpawnableChunkCount()/(17*17);
            if (state.getMobCategoryCounts().getInt(group)>=cap) continue;
            var table=settings.getMobs(group);
            if (table.isEmpty()) continue;
            var entries=EventHooks.getPotentialSpawns(w,group,p,table).unwrap().stream()
                    .filter(e->e.maxCount>0 && (MiststarAggro.NIGHT_HOSTILE.contains(id(e.type))
                            || mountain && e.type==Wildlife.TAIJI.get()
                            || open && OPEN_HUNTERS.contains(id(e.type)) && MiststarAggro.HOSTILE.contains(id(e.type)))
                            && table.unwrap().stream().anyMatch(t->t.type==e.type)).toList();
            if (entries.isEmpty()) continue;
            var row=WeightedRandomList.create(entries).getRandom(w.random).orElse(null);
            return row!=null && NaturalRecovery.spawn(w,p,row.type)!=null;
        }
        return false;
    }
}
