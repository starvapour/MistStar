package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

/** 仅记录死亡造成的空岗。住宅、货箱和城镇声望均由各自的系统持有。 */
final class CityRepopulation extends SavedData {
    static final int DELAY = 24000, RETRY = 600, PERIOD = 80;
    private record Vacancy(BlockPos home, NpcRole role, String job, UUID id, UUID relative, long due) {}
    private final Set<BlockPos> homes = new HashSet<>();
    private final PriorityQueue<Vacancy> due = new PriorityQueue<>(Comparator.comparingLong(Vacancy::due));

    static CityRepopulation data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(CityRepopulation::new,
                (tag, provider) -> load(tag), null), "miststar_city_vacancies");
    }

    static CityRepopulation load(CompoundTag tag) {
        var state = new CityRepopulation();
        for (var record : tag.getList("Vacancies", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) record;
            if (!row.hasUUID("Id") || !row.contains("Home") || !row.contains("Due")) continue;
            try {
                String job = row.getString("Job");
                NpcRole role = NpcRole.valueOf(row.getString("Role"));
                if (!job.isEmpty() && CityResidents.role(job) != role) continue;
                if (role == NpcRole.QIYUE_SENTINEL && job.isEmpty()) role = NpcRole.QIYUE_GUARD;
                if (role == NpcRole.XIHAI_ATTENDANT && job.isEmpty() && !row.getBoolean("LandDuty")) role = NpcRole.XIHAI_PATROL;
                state.add(new Vacancy(BlockPos.of(row.getLong("Home")), role, job, row.getUUID("Id"),
                        row.hasUUID("Relative") ? row.getUUID("Relative") : null, row.getLong("Due")));
            } catch (IllegalArgumentException ignored) {
                // 已移除的职业或种族不能占用另一位居民的编制。
            }
        }
        return state;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag rows = new ListTag();
        for (var slot : due) {
            CompoundTag row = new CompoundTag();
            row.putLong("Home", slot.home.asLong());
            row.putString("Role", slot.role.name());
            row.putString("Job", slot.job);
            if (slot.role == NpcRole.XIHAI_ATTENDANT) row.putBoolean("LandDuty", true);
            row.putUUID("Id", slot.id);
            if (slot.relative != null) row.putUUID("Relative", slot.relative);
            row.putLong("Due", slot.due);
            rows.add(row);
        }
        tag.put("Vacancies", rows);
        return tag;
    }

    private boolean add(Vacancy slot) {
        return homes.add(slot.home) && due.offer(slot);
    }

    boolean pending(BlockPos home) { return homes.contains(home); }

    static void died(ServerLevel w, LanxingNpc npc) {
        if (!npc.cityResident() || npc.homePos() == null || npc.isAlive()) return;
        var state = data(w);
        if (state.add(new Vacancy(npc.homePos(), npc.role(), npc.cityJob(), npc.getUUID(),
                npc.companionId(), w.getGameTime() + DELAY))) state.setDirty();
    }

    static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel w) || w.getGameTime() % PERIOD != 0 ||
                w.players().isEmpty() || !NaturalRecovery.enabled(w)) return;
        data(w).advance(w, w.getGameTime(), w.players());
    }

    // 单维度每轮最多查四条到期记录，只补一位。失败的岗位让出队首，远处的城不申请区块票。
    void advance(ServerLevel w, long now, List<ServerPlayer> players) {
        for (int budget = 4; budget > 0 && !due.isEmpty() && due.peek().due <= now; budget--) {
            Vacancy slot = due.remove();
            if (fill(w, slot, players)) {
                homes.remove(slot.home);
                setDirty();
                break;
            }
            // 重试时间只是限流，单纯的重试无需反复重写存档。
            due.add(new Vacancy(slot.home, slot.role, slot.job, slot.id, slot.relative, now + RETRY));
        }
    }

    private static boolean fill(ServerLevel w, Vacancy slot, List<ServerPlayer> players) {
        BlockPos home = slot.home;
        boolean nearby = false;
        for (ServerPlayer p : players) {
            if (p.isSpectator() || !p.isAlive() || p.level() != w) continue;
            double d = p.distanceToSqr(home.getX()+.5, home.getY(), home.getZ()+.5);
            if (d <= 12*12) return false;
            if (d <= 96*96) nearby = true;
        }
        if (!nearby || !w.isInWorldBounds(home) || !w.getWorldBorder().isWithinBounds(home)
                || w.getChunkSource().getChunkNow(home.getX()>>4, home.getZ()>>4) == null
                || !w.isPositionEntityTicking(home) || !w.hasChunksAt(home.offset(-3,0,-3), home.offset(3,0,3))) return false;
        // 保存中断时岗位 UUID 和附近任职者均可拦截重复补员。
        if (w.getEntity(slot.id) instanceof LanxingNpc existing && existing.isAlive()) return true;
        if (!w.getEntitiesOfClass(LanxingNpc.class, new AABB(home).inflate(24),
                n -> n.isAlive() && n.cityResident() && home.equals(n.homePos())).isEmpty()) return true;
        var npc = slot.role.type.get().create(w);
        if (npc == null) return false;
        npc.moveTo(home.getX()+.5, home.getY(), home.getZ()+.5, w.random.nextFloat()*360, 0);
        npc.bindCity(slot.job, home);
        npc.restoreCityFamily(slot.id, slot.relative);
        if (!CityResidents.suitable(w, npc) || !w.noCollision(npc)
                || !w.getEntities(npc, npc.getBoundingBox(), e -> e.isAlive() && e.isPickable()).isEmpty()) return false;
        var adult = slot.role.young() ? CityResidents.guardian(w, npc) : null;
        if (slot.role.young() && adult == null) return false;
        if (!w.addFreshEntity(npc)) return false;
        if (adult != null) npc.pairWith(adult);
        return true;
    }
}
