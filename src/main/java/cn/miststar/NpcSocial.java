package cn.miststar;

import cn.miststar.weather.WeatherKind;
import java.util.Comparator;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import static cn.miststar.NpcRole.*;

final class NpcSocial {
    private static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> FIELD_SPECIMENS =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, Cocoon.id("field_specimens"));
    private static final Set<String> NORTHERN = Set.of("snowdisc_quadruped", "glacier_shadow_beast", "jointclaw_monkey");
    private static final Set<String> HUNTERS = Set.of("night_cat", "steppe_carapace_runner", "mirror_snake",
            "green_vine_snake", "prismatic_reef_shark", "fishing_beast", "cavitation_eel", "sea_jet_hunter",
            "burrow_trap_beast", "longneck_raptor", "giant_centipede", "twin_saw_serpent", "mistjaw_drake");
    private final LanxingNpc npc;
    private long greetAt, reactAt, pairAt, replyAt;
    private UUID visitor, responder;

    NpcSocial(LanxingNpc npc) { this.npc = npc; }

    private Component line(String key, Object... args) {
        if (!npc.cityJob().isEmpty() && (key.equals("greet") || key.startsWith("chat.") || Bank.isClerk(npc)))
            return Component.translatable("npc.miststar.city." + npc.cityJob() + "." + key, args);
        String id = npc.landmark() == Landmark.LODGE ? "hunter" : npc.role().id;
        if (npc.role() == XIHAI_ATTENDANT && npc.cityResident() && (key.equals("greet") || key.startsWith("chat.")))
            id += ".museum";
        if (npc.role() == QIYUE_GUARD && npc.cityResident() && (key.equals("greet") || key.startsWith("chat."))
                && npc.level() instanceof ServerLevel world && CityWorld.at(world, npc.homePos()).equals(CityGrid.Kind.PORT.id))
            id += ".port";
        return Component.translatable("npc.miststar." + id + "." + key, args);
    }

    private void tell(ServerPlayer player, String key, Object... args) {
        NpcBubble.tell(npc, player, line(key, args));
    }

    static Component direction(Vec3 from, Vec3 to) {
        long sector = Math.round(Math.atan2(to.x - from.x, from.z - to.z) * 4 / Math.PI);
        return Component.translatable("message.miststar.crystal_soul.wind." + (sector & 7));
    }

    private static boolean needsCare(ServerPlayer p) {
        return p.getHealth() < .8F * p.getMaxHealth() || p.hasEffect(MobEffects.POISON)
                || p.hasEffect(MobEffects.WEAKNESS) || p.hasEffect(MobEffects.CONFUSION);
    }

    private static String item(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("miststar") ? id.getPath() : "";
    }

    private static boolean warm(ServerPlayer p) {
        return item(p.getItemBySlot(EquipmentSlot.CHEST)).equals("sunback_winter_cloak");
    }

    void service(ServerPlayer p) {
        Survey.discoverNpc(p,npc);
        var level = p.serverLevel();
        long now = level.getGameTime();
        // 服务冷却和首鉴记录按玩家保存，换一位同职业居民也不重复加好感
        CompoundTag root = p.getPersistentData();
        if (!root.contains(ServerPlayer.PERSISTED_NBT_TAG)) root.put(ServerPlayer.PERSISTED_NBT_TAG, new CompoundTag());
        var persisted = root.getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        String name = "miststar:" + (npc.cityJob().isEmpty() ? npc.role().id : "city_" + npc.cityJob());
        if (!persisted.contains(name)) persisted.put(name, new CompoundTag());
        var data = persisted.getCompound(name);
        if (now < data.getLong("Talk")) return;
        data.putLong("Talk", now + 10);
        boolean ready = now >= data.getLong("Next");
        int chat = data.getInt("Chat");
        data.putInt("Chat", (chat + 1) % 4);
        tell(p, "chat." + chat);
        if (npc.cityChild() || !npc.cityJob().isEmpty()) return;
        switch (npc.role()) {
            case HENGGUANG_PHYSICIAN -> {
                if (!needsCare(p)) tell(p, "service_healthy");
                else if (data.contains("Treated") && now - data.getLong("Treated") < (npc.tier() >= 3 ? 12000 : 24000))
                    tell(p, "service_cooldown");
                else {
                    data.putLong("Treated", now);
                    p.removeEffect(MobEffects.POISON);
                    p.removeEffect(MobEffects.WEAKNESS);
                    p.removeEffect(MobEffects.CONFUSION);
                    p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120));
                    Wildlife.award(p, "living_hair_guide");
                    npc.triggerExpression();
                    npc.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    tell(p, "service_healed");
                }
            }
            case QIYUE_SCOUT -> {
                if (!ready) return;
                data.putLong("Next", now + 600);
                Mob threat = nearestThreat(p, false);
                if (threat == null) tell(p, "service_clear");
                else {
                    var bearing = direction(p.position(), threat.position());
                    int distance = Math.round(p.distanceTo(threat));
                    // 两种定稿的方位与距离占位顺序相反，语言加载器会把数字格式转成字符串占位
                    if (p.clientInformation().language().equals("zh_cn")) tell(p, "service_found", bearing, distance);
                    else tell(p, "service_found", distance, bearing);
                }
            }
            case QIYUE_SENTINEL -> {
                var sample = LocalWeather.at(level, p.blockPosition());
                String weather = "clear";
                float strength = 0;
                for (var kind : WeatherKind.values()) if (sample.get(kind) > strength) {
                    strength = sample.get(kind);
                    weather = kind.key;
                }
                NpcBubble.tell(npc, p, Component.translatable("weather.miststar.now", Component.translatable("weather.miststar." + weather)));
                Mob threat = nearestThreat(p, true);
                if (threat != null) NpcBubble.tell(npc, p, threat.getDisplayName().copy().append(" ")
                        .append(direction(p.position(), threat.position())).append(" " + Math.round(p.distanceTo(threat))));
                tell(p, warm(p) ? "special" : "service_cold");
            }
            case XIHAI_ATTENDANT -> {
                if (chat != 2 && p.getInventory().contains(new ItemStack(Items.EMERALD))) tell(p, "chat.2");
            }
            case QIYUE_PRIEST -> {
                npc.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                if (ready) {
                    data.putLong("Next", now + 24000);
                    npc.befriend(p);
                }
            }
            case XINYU_FIELD -> {
                var stack = p.getMainHandItem();
                String id = item(stack);
                if (!stack.is(FIELD_SPECIMENS) && !id.endsWith("_observation") && !id.endsWith("_specimen") && !id.contains("fossil")
                        && !id.endsWith("_feather")) tell(p, "service_empty");
                else {
                    tell(p, "service_appraise", stack.getHoverName());
                    if (!data.getBoolean(id)) {
                        data.putBoolean(id, true);
                        npc.befriend(p);
                    }
                }
            }
            case HENGGUANG_GUIDE -> {
                if (!ready) return;
                data.putLong("Next", now + 2400);
                boolean rain = showers(level);
                if (rain) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400));
                Vec3 target = waterway(p);
                if (target != null) tell(p, rain ? "service_rain" : "service_dry", direction(p.position(), target));
            }
            case XINYU_HOST -> {
                if (!ready) return;
                data.putLong("Next", now + 200);
                NpcGadget.gather(level, npc, 12);
                tell(p, "service_furball");
                NpcBubble.say(npc, line("special"), null);
            }
        }
    }

    static boolean predator(Mob mob) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        return mob instanceof Enemy || id.getNamespace().equals("miststar")
                && (NORTHERN.contains(id.getPath()) || HUNTERS.contains(id.getPath()));
    }

    private static Mob nearestThreat(ServerPlayer p, boolean north) {
        return p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40), m -> {
            if (!m.isAlive() || m.distanceToSqr(p) > 1600 || m.isAlliedTo(p)) return false;
            return north ? NORTHERN.contains(BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).getPath())
                    : m.getTarget() == p || predator(m);
        }).stream().min(Comparator.comparingDouble(m -> m.distanceToSqr(p))).orElse(null);
    }

    private static Vec3 waterway(ServerPlayer p) {
        var level = p.serverLevel();
        Vec3 best = null;
        double range = 64 * 64;
        for (var lotus : level.getEntitiesOfClass(BoatLotus.class, p.getBoundingBox().inflate(64))) {
            if (p.distanceToSqr(lotus) <= range) {
                best = lotus.position();
                range = p.distanceToSqr(lotus);
            }
        }
        // 从近到远按水平环查找地表水，跳过未加载区块和已超出最近距离的列
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int r = 1; r * r <= range; r++) {
            for (int i = -r; i < r; i++) for (int side = 0; side < 4; side++) {
                int dx = switch (side) { case 0 -> i; case 1 -> r; case 2 -> -i; default -> -r; };
                int dz = switch (side) { case 0 -> -r; case 1 -> i; case 2 -> r; default -> -i; };
                pos.set(p.getBlockX() + dx, p.getBlockY(), p.getBlockZ() + dz);
                if (!level.hasChunkAt(pos)) continue;
                pos.setY(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) - 1);
                double d = pos.distSqr(p.blockPosition());
                if (d <= range && (level.getFluidState(pos).is(FluidTags.WATER)
                        || BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath().startsWith("rain_canopy_"))) {
                    best = Vec3.atCenterOf(pos);
                    range = d;
                }
            }
        }
        return best;
    }

    private boolean showers(ServerLevel level) {
        return LocalWeather.at(level, npc.blockPosition()).get(WeatherKind.CANOPY_RAIN) > 0;
    }

    void tick(ServerLevel level) {
        if ((npc.tickCount + npc.getId()) % 10 != 0 || npc.getTradingPlayer() != null) return;
        long now = level.getGameTime();
        if (npc.hasCompanion()) converse(now);
        if (npc.getEntityData().get(LanxingNpc.BUBBLE_END) > now) return;
        if (!(level.getNearestPlayer(npc, 6) instanceof ServerPlayer p)) {
            visitor = null;
            return;
        }
        if (now >= reactAt) {
            String key = reaction(level, p);
            if (key != null && NpcBubble.say(npc, line(key), p)) {
                npc.triggerExpression();
                reactAt = now + 900;
                visitor = p.getUUID();
                return;
            }
        }
        if (!p.getUUID().equals(visitor) && now >= greetAt && NpcBubble.say(npc, line("greet"), p)) {
            greetAt = now + 900;
            visitor = p.getUUID();
        }
    }

    private String reaction(ServerLevel level, ServerPlayer p) {
        if (!npc.cityJob().isEmpty()) return null;
        boolean torch = p.isHolding(Items.TORCH) || p.isHolding(Items.SOUL_TORCH);
        boolean react = switch (npc.role()) {
            case XIHAI_ATTENDANT -> torch || p.getLookAngle().dot(npc.getEyePosition().subtract(p.getEyePosition()).normalize()) > .99;
            case QIYUE_PRIEST -> torch && p.distanceToSqr(npc) < 9;
            case QIYUE_SENTINEL -> warm(p);
            case XINYU_RESIDENT -> {
                var sample = LocalWeather.at(level, npc.blockPosition());
                yield sample.thunder() || sample.get(WeatherKind.STAR_THUNDER) > 0;
            }
            case XINYU_VOYAGER -> !level.getEntitiesOfClass(EclipseColony.class, npc.getBoundingBox().inflate(32, 96, 32)).isEmpty();
            case HENGGUANG_GUIDE -> showers(level);
            case HENGGUANG_PHYSICIAN -> needsCare(p);
            case HENGGUANG_CHILD -> p.isHolding(stack -> item(stack).equals("celestial_songbird_feather") || item(stack).contains("furball"));
            default -> false;
        };
        if (react) return "special";
        return npc.role() == QIYUE_PRIEST && level.isNight() && !torch ? "special_night" : null;
    }

    void converse(long now) {
        if (pairAt == 0) pairAt = now + 1800 + npc.getRandom().nextInt(1801);
        if (now < pairAt && (responder == null || now < replyAt)) return;
        LanxingNpc other = npc.companion();
        if (other == null || npc.distanceToSqr(other) > 144 || other.getTradingPlayer() != null) return;
        if (responder != null) {
            if (other.getUUID().equals(responder) && now <= replyAt + 80) {
                if (!NpcBubble.say(other, other.social.pairLine(false, npc), null)) return;
            }
            responder = null;
            return;
        }
        // 固定问答角色顺序，同职同伴只由一人起头
        if (npc.role() == XIHAI_CONVOY || npc.role() == QIYUE_SCOUT || npc.role() == XINYU_FIELD
                || npc.role() == HENGGUANG_CHILD || npc.role() == QIYUE_CHILD
                || npc.role() == other.role() && !npc.groupId().equals(npc.getUUID())) return;
        if (!NpcBubble.say(npc, pairLine(true, other), null)) return;
        responder = other.getUUID();
        replyAt = now + 50;
        pairAt = other.social.pairAt = now + 1800 + npc.getRandom().nextInt(1801);
    }

    private Component pairLine(boolean first, LanxingNpc other) {
        if (Bank.isClerk(npc)) return line(first ? "chat.0" : "chat.1");
        if (npc.cityResident() || npc.cityChild() || other.cityChild())
            return Component.translatable(npc.role().young() ? "npc.miststar.city.follow" : "npc.miststar.city.guide");
        return switch (npc.role()) {
            case XIHAI_MECHANIC, XIHAI_CONVOY, QIYUE_SCOUT, QIYUE_FORAGER, QIYUE_APPRENTICE, XINYU_FIELD, HENGGUANG_TRAVELER -> line("pair");
            default -> line(first ? "chat.0" : "chat.1");
        };
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) -> {
            if (!(event.getPlayer() instanceof ServerPlayer p)) return;
            var block = event.getState().getBlock();
            var key = BuiltInRegistries.BLOCK.getKey(block);
            if (!key.getNamespace().equals("miststar")) return;
            String id = key.getPath();
            boolean sac = block == Miststar.POD.get();
            if (!sac && !id.equals("moonprayer_ancestor_log") && !id.equals("common_moonprayer_tree_log")) return;
            for (var witness : p.serverLevel().getEntitiesOfClass(LanxingNpc.class, new AABB(event.getPos()).inflate(12))) {
                if (witness.distanceToSqr(event.getPos().getCenter()) > 144) continue;
                if (sac ? !witness.role().id.startsWith("xihai_") : witness.role() != XIHAI_ATTENDANT) continue;
                witness.triggerExpression();
                if (sac && witness.role() != XIHAI_WANDERER) continue;
                if (sac) NpcBubble.say(witness, witness.social.line("special"), p);
                else NpcBubble.tell(witness, p, witness.social.line("special_warn"));
            }
        });
    }
}
