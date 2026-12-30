package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import static cn.miststar.Settlement.*;

final class NpcTravel {
    private static final String VISIT_DAY = "miststar:furball_visit_day";
    private NpcTravel() {}

    static void register() { NeoForge.EVENT_BUS.addListener(NpcTravel::tick); }

    private static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel w) || w.getGameTime() % 200 != 0
                || w.players().isEmpty() || !NaturalRecovery.enabled(w)) return;
        for (var player : w.players()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            if (w.getDayTime() % 24000 < 1000 && pasture(w, player)) continue;
            // 每分钟每人一次判定，先过滤超过设施加权上限的随机值
            if (Math.floorMod(w.getGameTime() / 200 + player.getId(), 6) != 0) continue;
            float roll = w.random.nextFloat();
            if (roll >= .15f) continue;
            for (int i = 0; i < 8; i++) {
                double angle = w.random.nextDouble() * 2 * Math.PI;
                int range = 37 + w.random.nextInt(25);
                var col = player.blockPosition().offset((int)Math.round(Math.cos(angle) * range), 0,
                        (int)Math.round(Math.sin(angle) * range));
                if (!NaturalRecovery.ready(w, col)) continue;
                BlockPos p = w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, col);
                if (w.isWaterAt(p.below())) p = p.below(4);
                var site = route(biome(w, p));
                if (site == null || site == FERRY && !shore(w, p)) continue;
                if (roll >= .10f && !facility(w, player, site)) break;
                if (spawn(w, player, p, site, w.random)) break;
            }
        }
    }

    private static String biome(ServerLevel w, BlockPos p) {
        var id = w.getBiome(p).unwrapKey().orElseThrow().location();
        return id.getNamespace().equals("miststar") ? id.getPath() : "";
    }

    static Settlement route(String biome) {
        return switch (biome) {
            case "abyss", "rainbow_shelf" -> WATCH;
            case "prairie", "moonlight_forest" -> CAMP;
            case "snow_grove", "northern_plains" -> OUTPOST;
            case "river" -> LAB;
            case "star_isles" -> DOCK;
            case "gulong_rainforest" -> FERRY;
            case "indigo_glade" -> DYE;
            default -> null;
        };
    }

    private static boolean shore(ServerLevel w, BlockPos p) {
        for (var q : BlockPos.betweenClosed(p.offset(-5,-2,-5), p.offset(5,0,5)))
            if (w.isWaterAt(q) && w.isEmptyBlock(q.above())) return true;
        return false;
    }

    static boolean spawn(ServerLevel w, ServerPlayer player, BlockPos p, Settlement site, RandomSource random) {
        var first = prepare(w, player, p, site, site.primary);
        if (first == null) return false;
        LanxingNpc second = null;
        if (site.partner != null && (site != DYE || random.nextFloat() < .20f)) {
            // 同一支巡旅只选一次同行者，固定营地仍由采集者与探路者驻守
            var partner = site == CAMP && random.nextInt(5) == 0 ? NpcRole.QIYUE_CHILD : site.partner;
            for (var side : Direction.Plane.HORIZONTAL) {
                second = prepare(w, player, p.relative(side, 2), site, partner);
                if (second != null) break;
            }
            if (second == null) return false;
            first.pairWith(second);
        }
        // 先完成全组预检和双向绑定，再依次加入，避免幼体入场触发自动补伴
        if (!capacity(w, first, second) || !w.addFreshEntity(first)) return false;
        if (second == null || w.addFreshEntity(second)) return true;
        first.discard();
        return false;
    }

    private static LanxingNpc prepare(ServerLevel w, ServerPlayer player, BlockPos p, Settlement site, NpcRole role) {
        if (!NaturalRecovery.ready(w, p) || !site.accepts(biome(w, p)) || nearby(w,p,site,96)) return null;
        if (site == LAB && w.getBiome(p).value().coldEnoughToSnow(p)) return null;
        if (!role.aquatic && (w.getBlockState(p.below()).isAir() || !w.getFluidState(p).isEmpty())) return null;
        var npc = role.type.get().create(w);
        npc.moveTo(p.getX()+.5, p.getY(), p.getZ()+.5, w.random.nextFloat()*360, 0);
        double d = player.distanceToSqr(npc);
        if (site != TEA && (d < 36*36 || d > 64*64)) return null;
        if (!w.noCollision(npc) || !w.isUnobstructed(npc) || !w.getWorldBorder().isWithinBounds(npc.getBoundingBox())) return null;
        if (!role.aquatic && !w.getBlockState(p.below()).entityCanStandOn(w,p.below(),npc)) return null;
        int reach = role.aquatic ? 1 : 0;
        int height = role.aquatic ? 4 : 3;
        for (var q : BlockPos.betweenClosed(p.offset(-reach,0,-reach), p.offset(reach,height-1,reach))) {
            if (!site.accepts(biome(w,q)) || (role.aquatic ? !w.getBlockState(q).is(Blocks.WATER)
                    : !w.getFluidState(q).isEmpty() || !w.getBlockState(q).getCollisionShape(w,q).isEmpty())) return null;
        }
        for (var q : BlockPos.betweenClosed(p.offset(-1,-1,-1), p.offset(1,height-1,1))) {
            var s = w.getBlockState(q);
            if (s.is(BlockTags.FIRE) || s.is(Blocks.LAVA) || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.POWDER_SNOW)
                    || s.is(Blocks.POINTED_DRIPSTONE) || CampfireBlock.isLitCampfire(s) || s.getBlock() instanceof Needlewood
                    || s.is(Blocks.CACTUS) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.WITHER_ROSE)) return null;
        }
        npc.beginEncounter();
        return npc;
    }

    private static boolean capacity(ServerLevel w, LanxingNpc a, LanxingNpc b) {
        // 同时核对受影响的其他玩家，跨半径边界时仍按组内较近成员计数
        for (var p : w.players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            double d = b == null ? p.distanceToSqr(a) : Math.min(p.distanceToSqr(a), p.distanceToSqr(b));
            if (d > 256*256) continue;
            Set<UUID> groups = new HashSet<>();
            for (var other : w.getEntitiesOfClass(LanxingNpc.class, p.getBoundingBox().inflate(256), LanxingNpc::isWildEncounter)) {
                double distance = p.distanceToSqr(other);
                if (distance > 256*256 || !other.isAlive()) continue;
                if (d <= 128*128 && distance <= 128*128) return false;
                if (a.role() == NpcRole.XINYU_HOST && other.role() == a.role()) return false;
                groups.add(other.groupId());
                if (groups.size() >= 2) return false;
            }
        }
        return true;
    }

    private static boolean pasture(ServerLevel w, ServerPlayer player) {
        var adults = w.getEntitiesOfClass(Furball.class, player.getBoundingBox().inflate(32,12,32),
                f -> f.isAlive() && !f.isBaby() && TEA.accepts(biome(w,f.blockPosition())));
        if (adults.size() < 4) return false;
        long day = w.getDayTime()/24000 + 1;
        Set<BlockPos> checked = new HashSet<>();
        for (var f : adults) {
            var p = f.blockPosition();
            if (checked.contains(p) || f.getPersistentData().getLong(VISIT_DAY) == day || !NaturalRecovery.ready(w,p)) continue;
            var pen = enclosure(w,p);
            checked.addAll(pen);
            var herd = adults.stream().filter(a -> pen.contains(a.blockPosition())).toList();
            if (herd.size() < 4 || herd.stream().anyMatch(a -> a.getPersistentData().getLong(VISIT_DAY) == day)) continue;
            if (pen.stream().noneMatch(q -> w.getBrightness(LightLayer.BLOCK,q) > 0)) continue;
            // 将当日判定记录在同一围栏内的成年毛球上，避免多人和重载重复抽取
            herd.forEach(a -> a.getPersistentData().putLong(VISIT_DAY, day));
            if (w.random.nextFloat() >= .15f || nearby(w,p,TEA,96)) continue;
            for (var col : BlockPos.withinManhattan(p, 12, 0, 12)) {
                if (pen.contains(col)) continue;
                var q = w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,col);
                if (Math.abs(q.getY()-p.getY()) > 2 || w.getBlockState(q.below()).getBlock() instanceof FenceBlock) continue;
                if (spawn(w, player, q, TEA, w.random)) return true;
            }
        }
        return false;
    }

    private static Set<BlockPos> enclosure(ServerLevel w, BlockPos origin) {
        var queue = new ArrayDeque<BlockPos>();
        var cells = new HashSet<BlockPos>();
        queue.add(origin);
        cells.add(origin);
        boolean fence = false;
        while (!queue.isEmpty()) {
            var p = queue.remove();
            for (var side : Direction.Plane.HORIZONTAL) {
                var q = p.relative(side);
                if (cells.contains(q)) continue;
                if (origin.distSqr(q) > 121) return Set.of();
                var s = w.getBlockState(q);
                if (s.getBlock() instanceof FenceBlock || s.getBlock() instanceof WallBlock
                        || s.getBlock() instanceof FenceGateBlock && !s.getValue(BlockStateProperties.OPEN)) {
                    fence = true;
                    continue;
                }
                if (s.isCollisionShapeFullBlock(w,q) && w.getBlockState(q.above()).isCollisionShapeFullBlock(w,q.above())) continue;
                cells.add(q);
                queue.add(q);
            }
        }
        return fence ? cells : Set.of();
    }

    private static boolean facility(ServerLevel w, ServerPlayer player, Settlement site) {
        var p = player.blockPosition();
        if (site == DYE || site == FERRY) {
            var lamp = Wildlife.get(GlowdanceInsect.LAMP);
            for (var lotus : w.getEntitiesOfClass(BoatLotus.class, player.getBoundingBox().inflate(32))) {
                var at = lotus.blockPosition();
                if (!w.isWaterAt(at) && !w.isWaterAt(at.below())) continue;
                if (player.isHolding(lamp) && player.distanceToSqr(lotus) <= 12*12) return true;
                if (!w.getEntitiesOfClass(ItemFrame.class, lotus.getBoundingBox().inflate(12),
                        frame -> frame.getItem().is(lamp)).isEmpty()) return true;
            }
            return false;
        }
        if (site != WATCH && site != DOCK && site != LAB) return false;
        var target = site == WATCH ? Miststar.BEACON.get() : Shore.block(ThunderChime.ID);
        int posts = 0;
        // 先用区段调色板排除无标志设施的体积，玩家在水面也能识别海床
        for (int cx=(p.getX()-32)>>4; cx<=(p.getX()+32)>>4; cx++)
            for (int cz=(p.getZ()-32)>>4; cz<=(p.getZ()+32)>>4; cz++) {
                var chunk = w.getChunkSource().getChunkNow(cx,cz);
                if (chunk == null) continue;
                for (int i=0; i<chunk.getSections().length; i++) {
                    var section = chunk.getSection(i);
                    if (!section.maybeHas(s -> s.is(target))) continue;
                    int base = chunk.getSectionYFromSectionIndex(i)<<4;
                    for (int j=0; j<4096; j++) {
                        int x=j&15, y=j>>8, z=(j>>4)&15;
                        if (!section.getBlockState(x,y,z).is(target)) continue;
                        var q = chunk.getPos().getBlockAt(x,base+y,z);
                        if (Math.abs(q.getX()-p.getX()) > 32 || Math.abs(q.getZ()-p.getZ()) > 32) continue;
                        if (site == WATCH) {
                            if (WATCH.accepts(biome(w,q)) && w.isWaterAt(q.above())
                                    && w.getBlockState(q.below()).isFaceSturdy(w,q.below(),Direction.UP) && ++posts >= 4) return true;
                        } else if (q.distSqr(p) <= 32*32 && liveTree(w,q)) return true;
                    }
                }
            }
        return false;
    }

    static boolean nearThunderwood(ServerLevel w, BlockPos p) {
        return nearThunderwood(w, p, 12);
    }

    static boolean nearThunderwood(ServerLevel w, BlockPos p, int radius) {
        var leaves = Shore.block(Thunderwood.LEAVES);
        var log = Shore.block(Thunderwood.LOG);
        long sections = AiSearch.sections(w,p,radius,radius,s->s.is(log) || s.is(leaves));
        if (sections == 0) return false;
        var trunks = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        // 只从指定球内的活树树干或天然枝梢起算
        for (var q : BlockPos.betweenClosed(p.offset(-radius,-radius,-radius), p.offset(radius,radius,radius))) {
            if (!AiSearch.contains(sections,q) || p.distSqr(q) > radius * radius || !w.hasChunkAt(q)) continue;
            var state = w.getBlockState(q);
            if (state.is(log)) {
                var pos = q.immutable();
                seen.add(pos);
                trunks.add(pos);
            } else if (state.is(leaves) && state.getValue(Thunderwood.FORKED)
                    && w.getBlockState(q.below()).is(log) && w.getBlockState(q.below(2)).is(log)) return true;
        }
        // 高树的梢头可能在球外，沿相连树干查找天然树冠，采过枝的活树仍可识别
        while (!trunks.isEmpty()) {
            var pos = trunks.remove();
            for (var direction : Direction.values()) {
                var q = pos.relative(direction);
                if (p.distSqr(q) > 28 * 28 || !seen.add(q) || !w.hasChunkAt(q)) continue;
                var state = w.getBlockState(q);
                if (state.is(log)) trunks.add(q);
                else if (state.is(leaves) && !state.getValue(LeavesBlock.PERSISTENT)) return true;
            }
        }
        return false;
    }

    private static boolean liveTree(ServerLevel w, BlockPos p) {
        if (!w.hasChunksAt(p.offset(-10,0,-10), p.offset(10,0,10))) return false;
        var leaves = Shore.block(Thunderwood.LEAVES);
        var log = Shore.block(Thunderwood.LOG);
        for (var q : BlockPos.betweenClosed(p.offset(-10,-4,-10), p.offset(10,24,10))) {
            var state = w.getBlockState(q);
            if (state.is(leaves) && state.getValue(Thunderwood.FORKED)
                    && w.getBlockState(q.below()).is(log) && w.getBlockState(q.below(2)).is(log)) return true;
        }
        return false;
    }
}
