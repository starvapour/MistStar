package cn.miststar;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

final class SkyAngling {
    private static final String NEXT="miststar:next_cloud_lure";

    private static final Map<String,List<String>> LURES=Map.ofEntries(
            Map.entry("sea_jet_hunter",List.of("river_fly_bait","glow_bait","spinner_bait","shoal_bait")),
            Map.entry("sky_cone_snail",List.of("glow_bait","spinner_bait","trophy_bait")),
            Map.entry("pale_hover_orb",List.of("polar_bait","trophy_bait","sandworm_bait")),
            Map.entry("taiji_bird",List.of("spinner_bait","trophy_bait")),
            Map.entry("blue_spine_drake",List.of("spinner_bait","trophy_bait")),
            Map.entry("gilded_cliff_bird",List.of("shoal_bait","kelp_bait","spinner_bait")),
            Map.entry("goldscale_butterfly",List.of("glow_bait","spinner_bait")),
            Map.entry("mottled_plain_vulture",List.of("sandworm_bait","trophy_bait")),
            Map.entry("strata_wing_drake",List.of("polar_bait","shoal_bait","river_fly_bait")),
            Map.entry("longneck_raptor",List.of("trophy_bait","spinner_bait")),
            Map.entry("crimson_ring_dragonbird",List.of("river_fly_bait","shoal_bait")),
            Map.entry("irrigator_drake",List.of("kelp_bait")),
            Map.entry("flutebeak_crane",List.of("sandworm_bait","river_fly_bait")),
            Map.entry("grey_ring_crane",List.of("shoal_bait","sandworm_bait")),
            Map.entry("sea_crow",List.of("shoal_bait","reef_bait")),
            Map.entry("white_auk",List.of("shoal_bait","reef_bait")),
            Map.entry("glow_eye_vulture",List.of("spinner_bait","trophy_bait")),
            Map.entry("celestial_songbird",List.of("river_fly_bait","shoal_bait")),
            Map.entry("polar_gull",List.of("polar_bait","shoal_bait")),
            Map.entry("pelagic_wind_dancer",List.of("glow_bait","reef_bait")),
            Map.entry("spirit_tendril_butterfly",List.of("river_fly_bait","spinner_bait")),
            Map.entry("living_flying_disc",List.of("spinner_bait")),
            Map.entry("prism_dancer",List.of("glow_bait","spinner_bait")),
            Map.entry("nightglow_butterfly",List.of("glow_bait")),
            Map.entry("drumwing_butterfly",List.of("glow_bait","spinner_bait")));
    private static final Set<String> RARE=Set.of("pale_hover_orb","sky_cone_snail","gilded_cliff_bird",
            "blue_spine_drake","prism_dancer","goldscale_butterfly","sea_jet_hunter");

    static boolean tick(ServerPlayer p,FishingHook h,SeaFishing.Cast c) {
        var w=p.serverLevel();
        var pos=h.blockPosition();
        if (h.tickCount<8 || c.input(p)==1 || h.onGround() || h.horizontalCollision || c.waterTicks>0
                || !w.hasChunkAt(pos) || !w.isEmptyBlock(pos) || !w.canSeeSky(pos) || !w.mayInteract(p,pos)) return false;
        String bait=SeaFishing.bait(p);
        boolean high=vault(w,pos);
        // 低空只在钩旁已有追饵者时短暂悬停，平抛过水和普通水钓照旧
        if (!high && c.skyTicks==0 && (h.tickCount!=8 || bait.isEmpty()
                || pos.getY()<w.getHeight(Heightmap.Types.MOTION_BLOCKING,pos.getX(),pos.getZ())+6
                || find(p,h,bait)==null)) return false;
        // 云层托住拟饵，抵消原版鱼钩在空气中每刻增加的向下速度
        int age=++c.skyTicks;
        if (high) {
            if (c.cloudCenter==null) c.cloudCenter=h.position();
            if (age==1 || age%10==0) {
                // 临近咬钩窗口时按真实候选者的位置卷云，不预先掷出渔获
                Mob near=null;
                if (age%80>=60 && !bait.isEmpty()) {
                    near=w.getEntitiesOfClass(Mob.class,h.getBoundingBox().inflate(15),
                            m->eligible(m,bait) && reachable(p,h,m)).stream()
                            .min(java.util.Comparator.comparingDouble(h::distanceToSqr)).orElse(null);
                }
                c.clouds(p,h,near);
            }
        } else c.cloudCenter=null;
        if (!high && age>20) {
            c.skyTicks=0;
            return false;
        }
        h.setDeltaMovement(0,.03+.026*Math.cos(age*.14),0);
        if (age%4==1) {
            SpinningPackets.send(p,0,(int)p.distanceTo(h),-2,0);
            w.sendParticles(ParticleTypes.CLOUD,h.getX(),h.getY()-.15,h.getZ(),2,.26,.045,.26,.007);
        }
        if (age%(high?80:20)!=0 || bait.isEmpty()) return true;
        var prey=find(p,h,bait);
        if (high && prey==null) prey=arrive(p,h,bait);
        if (prey!=null && c.bite(p,h,prey,bait))
            w.sendParticles(ParticleTypes.GUST,h.getX(),h.getY(),h.getZ(),1,0,0,0,0);
        return true;
    }

    private static List<Mob> nearby(ServerPlayer p,FishingHook h,String bait) {
        return p.serverLevel().getEntitiesOfClass(Mob.class,h.getBoundingBox().inflate(15),
                m->eligible(m,bait) && reachable(p,h,m));
    }

    private static Mob find(ServerPlayer p,FishingHook h,String bait) {
        var nearby=nearby(p,h,bait);
        if (nearby.isEmpty()) return null;
        int rarity=SeaFishing.rare(p);
        if (rarity>0 && p.getRandom().nextInt(4)<rarity && nearby.stream().anyMatch(m->RARE.contains(id(m))))
            nearby.removeIf(m->!RARE.contains(id(m)));
        return nearby.stream().min(java.util.Comparator.comparingDouble(h::distanceToSqr)).orElseThrow();
    }

    static boolean vault(ServerLevel w,BlockPos pos) {
        return pos.getY()>=216 && !w.isOutsideBuildHeight(pos) && w.hasChunkAt(pos)
                && w.getBiome(pos).is(Cocoon.id("cloud_vault"));
    }

    private static String id(Mob m) {
        var key=BuiltInRegistries.ENTITY_TYPE.getKey(m.getType());
        return key.getNamespace().equals("miststar")?key.getPath():"";
    }

    static boolean takes(String species,String bait) {
        return LURES.getOrDefault(species,List.of()).contains(bait);
    }

    static boolean eligible(Mob m,String bait) {
        if (!takes(id(m),bait) || m instanceof OwnableEntity pet && pet.getOwnerUUID()!=null
                || m instanceof SkyConeSnail s && (s.grounded() || s.warning() || s.diving() || s.climbing())
                || m instanceof SkyReaper blade && blade.mode()!=SkyReaper.HOVER) return false;
        return m.isAlive() && !m.onGround() && !m.isInWater() && !m.hasCustomName()
                && !m.isPersistenceRequired() && !m.isInvulnerable() && !m.isPassenger() && !m.isVehicle()
                && !m.isLeashed() && !m.isNoAi() && !Husbandry.isYoung(m) && !m.isBaby() && !SeaFishing.busy(m);
    }

    private static boolean reachable(ServerPlayer p,FishingHook h,Mob mob) {
        var w=p.serverLevel();
        return mob.distanceToSqr(p)<784 && w.hasChunkAt(mob.blockPosition()) && w.canSeeSky(mob.blockPosition()) && w.mayInteract(p,mob.blockPosition())
                && p.hasLineOfSight(mob) && w.clip(new ClipContext(h.position(),mob.getEyePosition(),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,h)).getType()==HitResult.Type.MISS;
    }

    // 在云穹仅引来原有天空物种或下方群系中确有高空飞行记录的过境者
    private static Mob arrive(ServerPlayer p,FishingHook h,String bait) {
        var w=p.serverLevel();
        int rare=SeaFishing.rare(p);
        if (!NaturalRecovery.enabled(w) || w.getGameTime()<p.getPersistentData().getLong(NEXT)
                || w.random.nextInt(8-rare)!=0) return null;
        var pos=h.blockPosition().above(2);
        if (!vault(w,pos) || !w.getWorldBorder().isWithinBounds(pos) || !w.mayInteract(p,pos)
                || !w.hasChunksAt(pos.offset(-2,0,-2),pos.offset(2,0,2))) return null;
        var floor=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,pos);
        if (pos.getY()<floor.getY()+120) return null;
        Mob m=null;
        if (takes(SkyReaper.ID,bait) && DayNightEcology.night(w)) {
            var offset=h.position().subtract(p.position()).normalize().scale(26);
            var patrol=BlockPos.containing(p.position().add(offset));
            if (vault(w,patrol) && w.getWorldBorder().isWithinBounds(patrol) && w.mayInteract(p,patrol))
                m=DayNightEcology.tryVault(w,patrol);
        }
        if (m==null && snailHabitat(w,pos,floor,bait)) m=SkyConeSnail.trySpawn(w,pos);
        if (m==null) m=passage(p,h,bait,pos,floor,rare);
        if (m==null) return null;
        p.getPersistentData().putLong(NEXT,w.getGameTime()+2400);
        return eligible(m,bait) && reachable(p,h,m)?m:null;
    }

    private static boolean snailHabitat(ServerLevel w,BlockPos pos,BlockPos floor,String bait) {
        return takes(SkyConeSnail.ID,bait) && Math.abs(pos.getY()-Math.max(216,floor.getY()+120)-8)<=16
                && w.getBiome(floor).is(PlanetEcology.NUCLEAR_WASTELAND);
    }

    static boolean suitable(ServerPlayer p,FishingHook h,String bait) {
        if (!nearby(p,h,bait).isEmpty()) return true;
        var w=p.serverLevel();
        var pos=h.blockPosition().above(2);
        if (!vault(w,pos) || !w.hasChunksAt(pos.offset(-2,0,-2),pos.offset(2,0,2))) return false;
        var floor=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,pos);
        return pos.getY()>=floor.getY()+120 && (takes(SkyReaper.ID,bait) && DayNightEcology.night(w)
                || snailHabitat(w,pos,floor,bait) || !passagePool(w,bait,pos,floor).isEmpty());
    }

    private static List<EntityType<? extends Mob>> passagePool(ServerLevel w,String bait,BlockPos pos,BlockPos floor) {
        var pool=new java.util.ArrayList<EntityType<? extends Mob>>();
        if (takes(SeaJetHunter.ID,bait) && SeaJetHunter.habitat(SeaJetHunter.TYPE.get(),w,MobSpawnType.NATURAL,pos,w.random))
            pool.add(SeaJetHunter.TYPE.get());
        for (EntityType<? extends Mob> type:List.<EntityType<? extends Mob>>of(Wildlife.TAIJI.get(),
                BlueSpineDrake.TYPE.get(),GildedCliffBird.TYPE.get(),GoldscaleButterfly.TYPE.get(),
                MottledPlainVulture.TYPE.get(),Wildlife.AUK.get(),StrataWingDrake.TYPE.get())) {
            var key=BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
            if (!takes(key,bait)) continue;
            if (type==StrataWingDrake.TYPE.get()) {
                if (!StrataWingDrake.habitat(StrataWingDrake.TYPE.get(),w,MobSpawnType.NATURAL,floor.above(12),w.random)) continue;
            } else if (!Habitat.listed(type,w,MobSpawnType.NATURAL,floor)) continue;
            if (type==GoldscaleButterfly.TYPE.get() && w.getRawBrightness(pos,0)<7) continue;
            pool.add(type);
        }
        return pool;
    }

    private static Mob passage(ServerPlayer p,FishingHook h,String bait,BlockPos pos,BlockPos floor,int rare) {
        var w=p.serverLevel();
        var pool=passagePool(w,bait,pos,floor);
        if (pool.isEmpty()) return null;
        if (rare>0 && w.random.nextInt(4)<rare && pool.stream().anyMatch(t->RARE.contains(BuiltInRegistries.ENTITY_TYPE.getKey(t).getPath())))
            pool.removeIf(t->!RARE.contains(BuiltInRegistries.ENTITY_TYPE.getKey(t).getPath()));
        var type=pool.get(w.random.nextInt(pool.size()));
        var column=new net.minecraft.world.phys.AABB(pos).inflate(72,w.getHeight(),72);
        if (w.getEntitiesOfClass(Mob.class,column,m->m.getType()==type && m.isAlive()).size()>=2) return null;
        var mob=type.create(w);
        if (mob==null) return null;
        mob.moveTo(Vec3.atBottomCenterOf(pos),w.random.nextFloat()*360,0);
        if (mob instanceof SeaJetHunter bird) bird.cruise();
        if (!reachable(p,h,mob) || !w.noCollision(mob) || !EventHooks.checkSpawnPosition(mob,w,MobSpawnType.EVENT)) return null;
        EventHooks.finalizeMobSpawn(mob,w,w.getCurrentDifficultyAt(pos),MobSpawnType.EVENT,null);
        return !mob.isSpawnCancelled() && eligible(mob,bait) && w.addFreshEntity(mob)?mob:null;
    }
}
