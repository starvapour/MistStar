package cn.miststar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import static cn.miststar.NpcRole.*;

final class CityResidents {
    private CityResidents() {}
    static final int CHUNK_LIMIT = 4;

    // 只为新城编排街面岗位，原建筑内的居民和补员各自沿用原来的家庭与职业
    static void populate(CityPlan plan) {
        switch (plan.city.kind()) {
            case SEA -> new Streets(plan, 60).sacred();
            case TREE -> new Streets(plan, 72).ancestral();
            case PORT -> new Streets(plan, 80).port();
            case WALL -> {}
        }
    }

    private static final class Streets {
        private final CityPlan plan;
        private final int limit;
        private final List<BlockPos> homes = new ArrayList<>();
        private final List<BlockPos> fixtures = new ArrayList<>();
        private final Map<Long, Integer> counts = new HashMap<>();
        private Rotation side = Rotation.NONE;

        Streets(CityPlan plan, int limit) {
            this.plan = plan;
            this.limit = limit;
            for (var part : plan.parts.values()) for (var point : part.points) {
                if (point.action().equals("person")) register(point.pos());
                else fixtures.add(point.pos());
            }
        }

        private void register(BlockPos home) {
            homes.add(home);
            counts.merge(new ChunkPos(home).toLong(), 1, Integer::sum);
        }

        private boolean add(NpcRole role, int x, int z) { return post(role, "", x, z); }
        private void job(String key, int x, int z) { post(role(key), key, x, z); }

        private void family(NpcRole adult, NpcRole young, int x, int z, int dx, int dz) {
            if (add(adult, x, z)) add(young, x + dx, z + dz);
        }

        // 岗位只在原街段三格内让位，不改动地形，跨种子和朝向复用相同的局部坐标
        private boolean post(NpcRole role, String job, int x, int z) {
            if (homes.size() >= limit) return false;
            for (int r = 0; r <= 3; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                var loc = new BlockPos(x + dx, 1, z + dz).rotate(side);
                var pos = plan.city.pos(loc.getX(), 1, loc.getZ());
                if (counts.getOrDefault(new ChunkPos(pos).toLong(), 0) >= CHUNK_LIMIT
                        || occupied(pos) || !streetSpace(plan, pos, role)) continue;
                if (job.isEmpty()) plan.npc(role, loc.getX(), 1, loc.getZ());
                else plan.job(job, loc.getX(), 1, loc.getZ());
                register(pos);
                return true;
            }
            return false;
        }

        private boolean occupied(BlockPos pos) {
            for (var other : homes) if (other.distSqr(pos) < 16) return true;
            for (var other : fixtures) if (other.distSqr(pos) < 9) return true;
            return false;
        }

        private void sacred() {
            // 太阳塔的四面水街、学舍与图书馆，南面两座泊站的横向航道保持畅通
            for (int s : new int[]{-1, 1}) {
                job("engineer", s * 11, -7);
                add(XIHAI_PATROL, s * 22, 1);
                family(XIHAI_WANDERER, XIHAI_CHILD, s * 23, 11, s * 4, 3);
                job("scholar", s * 9, -29);
                add(XIHAI_WANDERER, s * 14, 35);
                add(XIHAI_CONVOY, s * 53, -8);
                add(XIHAI_WANDERER, s * 68, 20);
                add(XIHAI_WANDERER, s * 94, 88);
                add(XIHAI_MECHANIC, s * 66, 65);
                add(XIHAI_PATROL, s * 14, 102);
                add(XIHAI_WANDERER, s * 12, 117);
                add(XIHAI_WANDERER, s * 37, -86);
                add(XIHAI_CONVOY, s * 7, -102);
                add(XIHAI_WANDERER, s * 118, 11);
            }
            job("teacher", 6, 54);
            add(XIHAI_PATROL, -5, 127);
            add(XIHAI_WANDERER, -106, 4);
            add(XIHAI_MECHANIC, -121, 1);
            add(XIHAI_WANDERER, -126, -4);
            add(XIHAI_MECHANIC, 104, -4);
            add(XIHAI_WANDERER, 116, -11);
            add(XIHAI_WANDERER, 7, -122);
            add(XIHAI_WANDERER, -7, -115);
            for (int x : new int[]{-72, 72, 36, -36, 96, -96}) {
                add(XIHAI_WANDERER, x, -3);
                add(XIHAI_CONVOY, x, 4);
            }
        }

        private void ancestral() {
            // 内环只安排祭司与守卫，来客和家庭分布在祈愿门以外
            for (var turn : Rotation.values()) {
                side = turn;
                add(QIYUE_GUARD, -3, 170);
                job("pilgrim", 2, 151);
                add(QIYUE_FORAGER, -59, 144);
                family(QIYUE_FORAGER, QIYUE_CHILD, 41, 144, 5, 0);
                add(QIYUE_SCOUT, 2, 125);
                add(QIYUE_PRIEST, 3, 86);
                add(QIYUE_GUARD, -2, 62);
                add(QIYUE_PRIEST, 2, 44);
                add(QIYUE_GUARD, -2, 30);
                add(QIYUE_PRIEST, 16, 77);
            }
            side = Rotation.NONE;
            add(QIYUE_FORAGER, 7, 156);
            job("pilgrim", -8, 163);
            add(QIYUE_SCOUT, 23, 155);
            for (var turn : Rotation.values()) {
                side = turn;
                add(QIYUE_SCOUT, 74, 144);
                add(QIYUE_FORAGER, -34, 144);
            }
        }

        private void port() {
            // 学院街的海图广场连到商街，码头两端的旅客各走一侧
            for (int s : new int[]{-1, 1}) {
                family(XINYU_RESIDENT, XINYU_CHILD, s * 8, -22, s * 3, 4);
                add(QIYUE_GUARD, s * 12, -6);
                add(XINYU_FIELD, s * 3, -31);
                add(XINYU_RESIDENT, s * 4, 15);
                add(QIYUE_FORAGER, s * 5, 30);
                add(HENGGUANG_TRAVELER, s * 13, 41);
                job("trader", s * 23, 35);
                add(XINYU_HOST, s * 39, 35);
                add(QIYUE_SCOUT, s * 45, 54);
                add(XINYU_RESIDENT, s * 80, 54);
                add(XINYU_VOYAGER, s * 106, 90);
                add(XINYU_FIELD, s * 80, -78);
                add(QIYUE_GUARD, s * 2, -107);
                add(XINYU_RESIDENT, s * 60, -12);
                add(HENGGUANG_TRAVELER, s * 105, -12);
            }
            family(QIYUE_FORAGER, QIYUE_CHILD, -60, -44, 5, 0);
            family(HENGGUANG_TRAVELER, HENGGUANG_CHILD, 58, -44, 0, 5);
            family(XINYU_RESIDENT, XINYU_CHILD, 91, -78, 5, 0);
            job("researcher", -63, -80);
            add(XINYU_FIELD, -35, -112);
            add(QIYUE_SCOUT, -131, -43);
            add(XINYU_RESIDENT, -131, 16);
            job("fisher", -166, 74);
            add(QIYUE_GUARD, -153, 77);
            add(XINYU_VOYAGER, -114, 91);
            add(XINYU_VOYAGER, 115, 91);
            add(XINYU_RESIDENT, 129, 75);
            job("shipwright", 171, 77);
            add(QIYUE_GUARD, 163, 89);
            add(XINYU_RESIDENT, 126, 44);
            add(QIYUE_FORAGER, 126, -42);
            add(XINYU_RESIDENT, 126, -77);
            add(HENGGUANG_TRAVELER, 58, -113);
            add(QIYUE_SCOUT, 3, -165);
            add(QIYUE_FORAGER, -165, -75);
            add(XINYU_RESIDENT, 166, -11);
            for (int z : new int[]{-132, -97, -68, -46, -26, 35, 59, 70}) {
                add(XINYU_RESIDENT, 57, z);
                add(QIYUE_FORAGER, 127, z);
            }
        }
    }

    // 规划图空白处按城市整地后的介质判定，落地时仍由 suitable 检查实际方块与碰撞
    static boolean streetSpace(CityPlan plan, BlockPos pos, NpcRole role) {
        boolean sea = plan.city.kind() == CityGrid.Kind.SEA;
        if (sea != role.aquatic) return false;
        int half = role.width > 1 ? 1 : 0;
        if (half > 0) {
            // 成年汐海人的碰撞箱不越过尚未装饰的邻区块
            int x = pos.getX() & 15, z = pos.getZ() & 15;
            if (x < half || x + half > 15 || z < half || z + half > 15) return false;
        }
        if (!sea) {
            var base = pos.below();
            var floor = plan.planned(base);
            if (floor == null ? plan.city.ground(pos.getX(),pos.getZ()) != base.getY()
                    : !floor.getFluidState().isEmpty() || !floor.isFaceSturdy(EmptyBlockGetter.INSTANCE, base, Direction.UP))
                return false;
        }
        for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++)
            for (int y = 0; y < role.height; y++) {
                var state = plan.planned(pos.offset(x, y, z));
                if (state != null && !(sea ? state.is(Blocks.WATER) : state.isAir())) return false;
            }
        return true;
    }

    static NpcRole role(String job) {
        return switch (job) {
            case "teacher", "banker_xihai", "chef_xihai" -> XIHAI_WANDERER;
            case "engineer" -> XIHAI_MECHANIC;
            case "scholar" -> XIHAI_CONVOY;
            case "pilgrim", "chef_qiyue" -> QIYUE_PRIEST;
            case "tailor", "trader", "banker_qiyue" -> QIYUE_FORAGER;
            case "innkeeper", "fisher" -> QIYUE_SCOUT;
            case "shipwright" -> XINYU_VOYAGER;
            case "researcher" -> XINYU_FIELD;
            case "hunter" -> QIYUE_SENTINEL;
            case "machinist", "banker_xinyu", "chef_xinyu" -> XINYU_RESIDENT;
            case "botanist", "banker_hengguang", "chef_hengguang" -> HENGGUANG_TRAVELER;
            default -> throw new IllegalArgumentException(job);
        };
    }

    static boolean spawn(WorldGenLevel w, BlockPos feet, NpcRole role, String job) {
        return spawn(w, feet, role, job, 0);
    }

    static boolean spawn(WorldGenLevel w, BlockPos feet, NpcRole role, String job, float yaw) {
        if (!job.isEmpty()) role = role(job);
        var npc = role.type.get().create(w.getLevel());
        npc.moveTo(feet.getX() + .5, feet.getY(), feet.getZ() + .5, yaw, 0);
        npc.bindCity(job, feet);
        if (!suitable(w, npc)) return false;
        return w.addFreshEntity(npc);
    }

    // 生成阶段只读当前装饰区的方块，禁止通过正式世界的实体碰撞查询拉取相邻区块
    static boolean suitable(WorldGenLevel w, LanxingNpc npc) {
        var box = npc.getBoundingBox().deflate(.001);
        for (var pos : BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
            if (!w.hasChunkAt(pos)) return false;
            var state = w.getBlockState(pos);
            if (!state.getCollisionShape(w, pos).isEmpty()) return false;
            if (npc.aquatic() ? !state.getFluidState().is(FluidTags.WATER) : !state.getFluidState().isEmpty()) return false;
        }
        BlockPos base = npc.blockPosition().below();
        return npc.aquatic() || w.getBlockState(base).entityCanStandOn(w, base, npc);
    }

    private static boolean guard(LanxingNpc npc) {
        return npc.cityJob().isEmpty() && (npc.role().cityGuard() || npc.role() == XIHAI_ATTENDANT || npc.role() == XIHAI_CONVOY);
    }

    static LanxingNpc guardian(ServerLevel w, LanxingNpc child) {
        return w.getEntitiesOfClass(LanxingNpc.class, child.getBoundingBox().inflate(24), adult ->
                adult.cityResident() && adult.isAlive() && !adult.role().young()
                && (child.hasCompanion() ? adult.getUUID().equals(child.companionId()) &&
                    child.getUUID().equals(adult.companionId()) : !adult.hasCompanion())
                && adult.role().race.equals(child.role().race) && adult.aquatic() == child.aquatic()
                && adult.homePos().distSqr(child.homePos()) <= 576 && adult.distanceToSqr(child) <= 576)
                .stream().min(Comparator.comparingDouble(a -> a.homePos().distSqr(child.homePos()))).orElse(null);
    }

    static void witnessed(ServerPlayer p, LanxingNpc witness, String city, BlockPos pos, boolean theft) {
        if (p.isCreative() || p.isSpectator()) return;
        witness.ledger.boycott(p);
        witness.triggerExpression();
        NpcBubble.say(witness, Component.translatable(theft ? "npc.miststar.city.theft" : "npc.miststar.city.damage"), p);
        // 报警只传给本地居民，守卫响应以第一处事发位置为界
        boolean defended = false;
        for (var other : p.serverLevel().getEntitiesOfClass(LanxingNpc.class, new AABB(pos).inflate(32))) {
            if (!other.isAlive() || other.distanceToSqr(pos.getCenter()) > 1024) continue;
            if (witness.cityResident() ? !other.cityResident()
                    : other.landmark() != witness.landmark() || other.settlement() != witness.settlement()) continue;
            other.ledger.boycott(p);
            if (!guard(other)) continue;
            other.defense.engage(p, pos.getCenter(), false);
            defended = true;
        }
        if (!defended && !witness.role().young()) witness.defense.engage(p, pos.getCenter(), false);
    }

    // 居民只在玩家靠近时进行社交、家庭搜寻与巡查，离开后停止新增寻路
    static final class Routine extends Goal {
        private final LanxingNpc npc;
        boolean nearby;
        boolean resting, working, patrol;
        private int nextPath, nextMeeting, nextFamily;
        private int lookUntil;
        private LanxingNpc neighbor;

        Routine(LanxingNpc npc) {
            this.npc = npc;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        boolean social() { return nearby && !resting; }

        void update(ServerLevel w) {
            if (npc.tickCount != 1 && (npc.tickCount + npc.getId()) % 40 != 0) return;
            nearby = w.getNearestPlayer(npc, 64) != null;
            if (!nearby) return;
            schedule(w, w.getDayTime());
        }

        void schedule(ServerLevel w, long day) {
            long time = Math.floorMod(day, 24000);
            patrol = guard(npc);
            resting = !patrol && time >= 13000 && time < 23000;
            working = time >= 1000 && time < 8500 && !npc.role().young() && !patrol;
            if (npc.role().young() && !npc.hasCompanion() && npc.tickCount >= nextFamily) {
                // 仅绑定同族、同类介质的现有居民，尚未加载的另一半街区留待下次检查
                nextFamily = npc.tickCount + 200;
                var adult = guardian(w, npc);
                if (adult != null) npc.pairWith(adult);
            }
        }

        @Override public boolean canUse() { return npc.getTradingPlayer() == null; }

        @Override public void stop() {
            if (!npc.getNavigation().isDone()) npc.getNavigation().stop();
            endGlance();
        }

        private void endGlance() {
            lookUntil = 0;
            neighbor = null;
        }

        private int glanceDuration() { return neighbor == null ? 20 : 32; }

        private void beginGlance(LanxingNpc other) {
            neighbor = other;
            lookUntil = npc.tickCount + glanceDuration();
            glance();
        }

        // 目标隔刻运行，注视开始和结束时逐步收放俯仰角
        private void glance() {
            int left = lookUntil - npc.tickCount;
            if (left <= 0 || resting) {
                endGlance();
                return;
            }
            float pitch = Math.min(22, 3 * Math.min(glanceDuration() - left + 2, left));
            if (neighbor == null) {
                var base = npc.workstation();
                if (working && base.distSqr(npc.blockPosition()) <= 2.25)
                    npc.getLookControl().setLookAt(base.getX() + .5, base.getY() + .5, base.getZ() + .5, 30, pitch);
                else endGlance();
            } else if (!working && neighbor.isAlive() && neighbor.getTradingPlayer() == null && npc.distanceToSqr(neighbor) <= 36
                    && npc.hasLineOfSight(neighbor)) {
                npc.getLookControl().setLookAt(neighbor, 35, pitch);
            } else endGlance();
        }

        @Override public void tick() {
            if (!nearby) {
                stop();
                return;
            }
            if (lookUntil != 0) glance();
            if (npc.tickCount < nextPath) return;
            nextPath = npc.tickCount + 60 + npc.getRandom().nextInt(41);
            BlockPos base = working ? npc.workstation() : npc.homePos();
            if (!npc.level().hasChunkAt(base)) return;
            if (resting || working || Bank.isClerk(npc) || npc.isChef() || base.distSqr(npc.blockPosition()) > 144) {
                if (base.distSqr(npc.blockPosition()) > 2.25) {
                    npc.getNavigation().moveTo(base.getX() + .5, base.getY(), base.getZ() + .5, 1);
                } else {
                    npc.getNavigation().stop();
                    if (working) {
                        npc.swing(InteractionHand.MAIN_HAND);
                        beginGlance(null);
                    }
                }
                return;
            }
            if (!patrol && npc.tickCount >= nextMeeting) {
                nextMeeting = npc.tickCount + 400 + npc.getRandom().nextInt(301);
                var neighbors = npc.level().getEntitiesOfClass(LanxingNpc.class, npc.getBoundingBox().inflate(5), other ->
                        other != npc && other.cityResident() && other.isAlive() && other.getTradingPlayer() == null);
                for (var other : neighbors) if (npc.hasLineOfSight(other)) {
                    beginGlance(other);
                    npc.triggerExpression();
                    if (!npc.hasCompanion()) NpcBubble.say(npc, Component.translatable("npc.miststar.city.meeting"), null);
                    return;
                }
            }
            // 巡逻和散步只试一处已加载的近邻落脚点
            int range = patrol ? 8 : npc.role().young() ? 2 : 4;
            BlockPos p = base.offset(npc.getRandom().nextInt(range*2+1)-range, 0, npc.getRandom().nextInt(range*2+1)-range);
            var level = npc.level();
            if (!level.hasChunkAt(p)) return;
            if (npc.aquatic() ? !level.isWaterAt(p)
                    : !level.getFluidState(p).isEmpty() || !level.getBlockState(p.below()).entityCanStandOn(level, p.below(), npc)) return;
            npc.getNavigation().moveTo(p.getX()+.5, p.getY(), p.getZ()+.5, .82);
        }
    }
}
