package cn.miststar;

import java.util.Locale;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;

public enum NpcRole {
    XIHAI_WANDERER(1.50F, 2.80F, 2.4242F, 44, 8, 0x365962, 0x72ced7),
    XIHAI_MECHANIC(1.40F, 2.60F, 2.2738F, 46, 10, 0x385765, 0xcd9354),
    XIHAI_CONVOY(1.40F, 2.56F, 2.2403F, 44, 8, 0x426e74, 0xc8ed86),
    XIHAI_PATROL(1.55F, 2.78F, 2.3958F, 50, 12, 0x21646a, 0xe5ae5c),
    XIHAI_ATTENDANT(1.55F, 2.78F, 2.3958F, 50, 12, 0x294558, 0xa3cbd6),
    QIYUE_PRIEST(0.60F, 1.65F, 1.445F, 24, 2, 0xd5dcf1, 0x57578b),
    QIYUE_FORAGER(0.56F, 1.61F, 1.445F, 22, 2, 0x698862, 0xc9d9af),
    QIYUE_SCOUT(0.56F, 1.61F, 1.4422F, 24, 3, 0x475e53, 0xc0cbc3),
    QIYUE_SENTINEL(0.68F, 1.76F, 1.523F, 32, 6, 0xe4e8e9, 0x614c41),
    QIYUE_GUARD(0.68F, 1.76F, 1.523F, 32, 6, 0x384760, 0xdab377),
    QIYUE_APPRENTICE(0.42F, 1.14F, 0.9525F, 16, 0, 0x927458, 0xd7e5f5),
    XINYU_RESIDENT(0.45F, 1.15F, 0.9202F, 20, 2, 0x596cb2, 0xffe095),
    XINYU_FIELD(0.43F, 1.14F, 0.9202F, 22, 2, 0x426086, 0xe2e5d1),
    XINYU_HOST(0.47F, 1.14F, 0.9202F, 20, 0, 0xebd2ae, 0x935b52),
    XINYU_VOYAGER(0.45F, 1.15F, 0.9202F, 22, 2, 0x30577a, 0xf9c565),
    HENGGUANG_TRAVELER(0.56F, 1.55F, 1.2875F, 22, 2, 0xacbbca, 0x495e98),
    HENGGUANG_PHYSICIAN(0.54F, 1.57F, 1.3246F, 24, 2, 0xe7f2ef, 0x599991),
    HENGGUANG_GUIDE(0.56F, 1.58F, 1.3256F, 24, 2, 0x869d8d, 0xecf7ed),
    HENGGUANG_CHILD(0.46F, 1.17F, 0.9061F, 14, 0, 0xf4ebe7, 0xac9dcb),
    XIHAI_CHILD(0.88F, 1.80F, 1.49F, 24, 3, 0x416574, 0xb8eed7),
    XINYU_CHILD(0.42F, 1.04F, 0.83F, 16, 0, 0x72799d, 0xffefac),
    QIYUE_CHILD(0.42F, 1.14F, 0.9525F, 16, 0, 0xdbe8ea, 0x457795);

    public final String id = name().toLowerCase(Locale.ROOT);
    public final String race = id.substring(0, id.indexOf('_'));
    public final float width, height;
    public final boolean aquatic;
    public final DeferredHolder<EntityType<?>, EntityType<LanxingNpc>> type;
    private final int health, armor;

    NpcRole(float width, float height, float eye, int health, int armor, int base, int spots) {
        this.width = width;
        this.height = height;
        this.health = health;
        this.armor = armor;
        aquatic = id.startsWith("xihai_") && !id.equals("xihai_attendant");
        type = Miststar.ENTITIES.register(id, () -> EntityType.Builder.<LanxingNpc>of(
                (type, level) -> new LanxingNpc(type, level, this), MobCategory.CREATURE)
                .sized(width, height).eyeHeight(eye).clientTrackingRange(10).build("miststar:" + id));
        Miststar.ITEMS.register(id + "_spawn_egg", () -> new DeferredSpawnEggItem(type, base, spots, new Item.Properties()));
    }

    boolean cityGuard() { return this == QIYUE_GUARD || this == XIHAI_PATROL; }

    public boolean young() { return this == QIYUE_APPRENTICE || id.endsWith("_child"); }

    NpcRole guardian() {
        return switch (this) {
            case XIHAI_CHILD -> XIHAI_WANDERER;
            case QIYUE_CHILD -> QIYUE_FORAGER;
            case XINYU_CHILD -> XINYU_RESIDENT;
            case QIYUE_APPRENTICE -> XINYU_FIELD;
            default -> HENGGUANG_TRAVELER;
        };
    }

    static void register(IEventBus bus) {
        bus.addListener((EntityAttributeCreationEvent event) -> {
            for (NpcRole role : values()) event.put(role.type.get(), Mob.createMobAttributes()
                    .add(Attributes.MAX_HEALTH, role.health).add(Attributes.ARMOR, role.armor)
                    .add(Attributes.MOVEMENT_SPEED, role == QIYUE_SCOUT ? .29 : .23).build());
        });
        NeoForge.EVENT_BUS.addListener(NpcRole::ensureCompanion);
    }

    // 刷怪蛋等单体入口须补齐成年同伴，区块重载和已编队的聚落居民沿用原关系
    private static void ensureCompanion(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof LanxingNpc child) || !child.role().young() || child.hasCompanion() || child.cityResident()
                || event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)) return;
        // 原版刷怪蛋点水面时把脚点放在最上层水格。沿同一水柱下移，给同行成人留足三格水深。
        if (child.role() == XIHAI_CHILD && level.isWaterAt(child.blockPosition())) {
            for (int i = 0; i < 2 && !level.isWaterAt(child.blockPosition().above(2)); i++) {
                if (!level.isWaterAt(child.blockPosition().below())) break;
                child.setPos(child.getX(), child.getY()-1, child.getZ());
            }
        }
        if (child.cityChild() && (!CityResidents.suitable(level, child) || !level.noCollision(child))) {
            event.setCanceled(true);
            return;
        }
        NpcRole adult = child.role().guardian();
        LanxingNpc leader = adult.type.get().create(level);
        for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var pos = child.blockPosition().relative(direction, 2);
            if (!level.hasChunkAt(pos)) continue;
            leader.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, child.getYRot(), 0);
            if (!CityResidents.suitable(level, leader) || !level.noCollision(leader)) continue;
            child.pairWith(leader);
            if (level.addFreshEntity(leader)) return;
            break;
        }
        event.setCanceled(true);
    }
}
