package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import org.joml.Vector3f;

import static cn.miststar.NpcTrades.local;

final class SeaAngler {
    private static final DustParticleOptions LINE = new DustParticleOptions(new Vector3f(.75f, .88f, .91f), .55f);

    static boolean is(LanxingNpc npc) { return npc.cityJob().startsWith("angler_"); }

    static void bind(LanxingNpc npc) {
        npc.bindAngler();
        npc.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
        npc.setDropChance(EquipmentSlot.MAINHAND, 0);
    }

    static boolean fishing(LanxingNpc npc) {
        return is(npc) && npc.isAlive() && (npc.getVehicle() instanceof Boat || npc.getVehicle() instanceof AscendingCloud)
                && !busy(npc);
    }

    static boolean busy(LanxingNpc npc) {
        return is(npc) && (npc.getEntityData().get(LanxingNpc.REELED_UNTIL) > npc.level().getGameTime()
                || !npc.isPassenger() && npc.isInWater());
    }

    static void trade(LanxingNpc npc, NpcTrades table, int tier) {
        switch (tier) {
            case 1 -> {
                table.buy(local("leaper"), 8, 2);
                table.sell(4, local("baitfish_raw"), 4);
                table.sell(4, local("shoal_bait"), 6);
                table.sell(4, local("river_fly_bait"), 6);
                table.sell(12, local("ironbark_spinning_rod"), 1);
            }
            case 2 -> {
                table.buy(local("silver_bream_meat"), 7, 2);
                table.sell(5, local(npc.ledger.branch == 1 ? "ridgeback_fish_raw" : "raw_mudstripe_fillet"), 3);
                table.sell(6, local("reef_bait"), 5);
                table.sell(5, local("sandworm_bait"), 5);
                table.sell(5, local("kelp_bait"), 5);
                table.sell(8, local("angler_wallet"), 1);
            }
            case 3 -> {
                table.buy(local("flamefish"), 8, 2);
                table.sell(7, local("sevenstripe_fish"), 2);
                table.sell(22, table.enchant(new ItemStack(local("ironbark_spinning_rod")), Enchantments.LURE, 2));
                table.sell(8, local("glow_bait"), 4);
                table.sell(8, local("polar_bait"), 4);
                table.sell(10, local("trophy_bait"), 3);
            }
            case 4 -> {
                table.sell(12, local("spinner_bait"), 3);
                table.sell(24, table.enchant(new ItemStack(Items.ENCHANTED_BOOK), Enchantments.LURE, 3));
                table.sell(24, table.enchant(new ItemStack(Items.ENCHANTED_BOOK), Enchantments.LUCK_OF_THE_SEA, 3));
            }
            case 5 -> {
                table.sell(30, local("leviathan_bait"), 1);
                for (var key:java.util.List.of("heavy_lure","rare_lure"))
                    table.sell(38, table.enchant(new ItemStack(Items.ENCHANTED_BOOK), NpcTrades.inscription(key), 3));
                var rod = table.enchant(new ItemStack(local("ironbark_spinning_rod")), Enchantments.LURE, 3);
                table.sell(42, table.enchant(rod, Enchantments.LUCK_OF_THE_SEA, 3));
            }
        }
    }

    static void reelIn(LanxingNpc npc, int ticks) {
        var end = npc.level().getGameTime() + ticks;
        npc.getEntityData().set(LanxingNpc.REELED_UNTIL, Math.max(end, npc.getEntityData().get(LanxingNpc.REELED_UNTIL)));
        if (npc.getTradingPlayer() instanceof ServerPlayer player) player.closeContainer();
        npc.setTradingPlayer(null);
    }

    static void attacked(LanxingNpc npc, Player player) {
        if (player.isCreative() || player.isSpectator()) return;
        if (player instanceof ServerPlayer server) npc.ledger.boycott(server);
        if (npc.distanceToSqr(player) >= 576) {
            reelIn(npc, 100);
            return;
        }
        npc.defense.engage(player, npc.position(), false);
        // 只召集直接目击事发点与袭击者的成年同族
        for (var ally : npc.level().getEntitiesOfClass(LanxingNpc.class, npc.getBoundingBox().inflate(24))) {
            if (ally == npc || !ally.isAlive() || ally.role().young() || !npc.role().race.equals(ally.role().race)
                    || npc.distanceToSqr(ally) >= 576 || !ally.hasLineOfSight(npc) || !ally.hasLineOfSight(player)) continue;
            if (player instanceof ServerPlayer server) ally.ledger.boycott(server);
            ally.defense.engage(player, npc.position(), false);
        }
    }

    static void hook(LanxingNpc npc, ServerLevel world, Player player) {
        npc.swing(InteractionHand.MAIN_HAND);
        npc.playSound(SoundEvents.FISHING_BOBBER_THROW, 1, 1);
        var from = npc.getEyePosition();
        var delta = player.getBoundingBox().getCenter().subtract(from);
        int steps = (int) Math.ceil(delta.length() * 3);
        for (int i = 0; i < steps; i++) {
            var point = from.add(delta.scale((double) i / steps));
            world.sendParticles(LINE, point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }
        if (player.hurt(npc.damageSources().mobAttack(npc), 3)) {
            var pull = delta.multiply(1, 0, 1).normalize().scale(-.45);
            player.push(pull.x, .13, pull.z);
            player.hurtMarked = true;
        }
    }

    static void rescue(LanxingNpc npc, ServerLevel world) {
        if (npc.isUnderWater()) npc.getJumpControl().jump();
        if (npc.tickCount % 20 != 0) return;
        // 游向最近可上岸的位置，无岸时依靠浮水目标保持呼吸
        var base = npc.blockPosition();
        for (BlockPos feet : BlockPos.withinManhattan(base, 10, 2, 10)) {
            if (!world.hasChunkAt(feet) || !world.getBlockState(feet.below()).isFaceSturdy(world, feet.below(), Direction.UP)
                    || !world.isEmptyBlock(feet) || !world.isEmptyBlock(feet.above())) continue;
            if (npc.getNavigation().moveTo(feet.getX() + .5, feet.getY(), feet.getZ() + .5, 1.25)) {
                world.sendParticles(ParticleTypes.SPLASH, npc.getX(), npc.getY(), npc.getZ(), 4, .2, .1, .2, .1);
                return;
            }
        }
    }
}
