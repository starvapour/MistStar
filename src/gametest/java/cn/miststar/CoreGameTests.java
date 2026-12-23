package cn.miststar;

import java.util.Collection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** One hand-written test and one generated sweep, to copy from. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class CoreGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final BlockPos CENTER = new BlockPos(2, 1, 2);

    private CoreGameTests() {}

    @GameTest(template = EMPTY)
    public static void planksDropThemselves(GameTestHelper helper) {
        helper.setBlock(CENTER, Miststar.PLANKS.get());
        helper.getLevel().destroyBlock(helper.absolutePos(CENTER), true);
        helper.succeedWhen(() -> helper.assertItemEntityCountIs(Miststar.PLANKS.get().asItem(), CENTER, 2, 1));
    }

    /** Every listed block has an item and is still the same block a second after it was placed. */
    @GameTestGenerator
    public static Collection<TestFunction> blocksStay() {
        return ExpectedContent.list("core_blocks").stream().map(name -> new TestFunction("core", "core.block_stays." + name,
                "miststar:" + EMPTY, Rotation.NONE, 100, 0, true, helper -> blockStays(helper, name))).toList();
    }

    private static void blockStays(GameTestHelper helper, String name) {
        var id = ResourceLocation.fromNamespaceAndPath("miststar", name);
        var block = BuiltInRegistries.BLOCK.getOptional(id).orElseThrow(() -> new IllegalStateException(id + " is not registered"));
        helper.assertTrue(block.asItem() != Items.AIR, id + " has no item");
        helper.setBlock(CENTER, block);
        helper.runAfterDelay(20, () -> {
            helper.assertBlockPresent(block, CENTER);
            helper.succeed();
        });
    }
}
