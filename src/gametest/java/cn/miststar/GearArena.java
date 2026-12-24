package cn.miststar;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** What the gear tests build into the empty template, which is 5 blocks wide and starts at height 1. */
final class GearArena {
    static final int LAST = 4;

    private GearArena() {}

    static TestFunction generated(String name, boolean skyAccess, Consumer<GameTestHelper> test) {
        return new TestFunction("defaultBatch", "gear." + name, "miststar:gametest/empty", Rotation.NONE, 100, 0, true, false, 1, 1, skyAccess, test);
    }

    /** Stone at height 1, so that a player stands at height 2. */
    static void floor(GameTestHelper helper) {
        layer(helper, 1, Blocks.STONE);
    }

    static void layer(GameTestHelper helper, int y, Block block) {
        for (var position : BlockPos.betweenClosed(0, y, 0, LAST, y, LAST)) helper.setBlock(position, block);
    }

    static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(Cocoon.id(id)).orElseThrow(() -> new IllegalStateException("No item miststar:" + id));
    }

    /** Uses the ticker the block itself provides. */
    static <T extends BlockEntity> void tickBlock(GameTestHelper helper, BlockPos relative, BlockEntityType<T> type, int ticks) {
        var level = helper.getLevel();
        var position = helper.absolutePos(relative);
        for (int tick = 0; tick < ticks; tick++) {
            var state = level.getBlockState(position);
            state.getTicker(level, type).tick(level, position, state, type.getBlockEntity(level, position));
        }
    }

    /** Entities in the test or up to a block outside. */
    static <T extends Entity> List<T> nearby(GameTestHelper helper, Class<T> type) {
        return helper.getLevel().getEntitiesOfClass(type, helper.getBounds().inflate(1));
    }

    static List<ItemStack> drops(GameTestHelper helper) {
        return nearby(helper, ItemEntity.class).stream().map(ItemEntity::getItem).toList();
    }

    static int dropped(GameTestHelper helper, Item item) {
        return drops(helper).stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    static void clearDrops(GameTestHelper helper) {
        nearby(helper, ItemEntity.class).forEach(ItemEntity::discard);
    }
}
