package cn.miststar;

import static cn.miststar.TestPlayers.holding;
import static cn.miststar.TestPlayers.look;
import static cn.miststar.TestPlayers.survivor;
import static cn.miststar.TestPlayers.tick;
import static cn.miststar.TestPlayers.use;
import static cn.miststar.TestPlayers.useOn;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Stasis jars and the archive that keeps what is in them. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class GearStasisGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final BlockPos FLOOR = new BlockPos(3, 1, 2);
    private static final int COOLDOWN = 8;
    private static final Map<StasisJar.Metal, Jar> JARS = Map.of(
            StasisJar.Metal.COPPER, new Jar(5, false),
            StasisJar.Metal.IRON, new Jar(5, false),
            StasisJar.Metal.QUARTZ, new Jar(5, false),
            StasisJar.Metal.GOLD, new Jar(5, true),
            StasisJar.Metal.EMERALD, new Jar(5, false),
            StasisJar.Metal.DIAMOND, new Jar(15, false),
            StasisJar.Metal.NETHERITE, new Jar(15, true));

    private GearStasisGameTests() {}

    /** @param reusable whether the jar takes another occupant after its first */
    private record Jar(float healthLimit, boolean reusable) {}

    @GameTestGenerator
    public static Collection<TestFunction> stasisJarsKeepTheirOccupant() {
        return ExpectedContent.list("gear_stasis_metals").stream().map(name -> GearArena.generated("stasis_jar." + name, true,
                helper -> keepsOccupant(helper, StasisJar.Metal.valueOf(name.toUpperCase(Locale.ROOT))))).toList();
    }

    private static void keepsOccupant(GameTestHelper helper, StasisJar.Metal metal) {
        GearArena.floor(helper);
        var player = holding(survivor(helper, 0.5, 2, 2.5), new ItemStack(metal.ready.get()));
        float limit = JARS.get(metal).healthLimit();
        var golem = golem(helper, limit + 0.5f);
        player.interactOn(golem, InteractionHand.MAIN_HAND);
        helper.assertTrue(golem.isAlive() && player.getMainHandItem().is(metal.ready.get()), "A golem above the limit was taken");

        golem.setHealth(limit);
        golem.setCustomName(Component.literal("Rusty"));
        player.interactOn(golem, InteractionHand.MAIN_HAND);
        var jar = player.getMainHandItem();
        helper.assertTrue(golem.isRemoved() && jar.is(metal.filled.get()), "The golem at the limit was not taken");
        var token = token(jar);
        helper.assertTrue(archive(helper).find(token) != null, "The golem is not in the archive");

        tick(player, COOLDOWN);
        useOn(helper, player, FLOOR, Direction.UP);
        helper.assertTrue(player.getMainHandItem().is(metal.filled.get()) && archive(helper).find(token) != null, "A locked jar released its golem");

        var copy = unlock(helper, player).copy();
        useOn(helper, player, FLOOR, Direction.UP);
        helper.assertTrue(helper.getLevel().getEntity(golem.getUUID()) instanceof IronGolem released && released != golem
                && released.getHealth() == limit && released.getCustomName().getString().equals("Rusty"), "The golem did not come back as it was");
        var empty = JARS.get(metal).reusable() ? metal.ready.get() : metal.spent.get();
        helper.assertTrue(player.getMainHandItem().is(empty), "Left with " + player.getMainHandItem());
        helper.assertTrue(archive(helper).find(token) == null, "The archive still holds the released golem");

        helper.getLevel().getEntity(golem.getUUID()).discard();
        holding(player, copy);
        tick(player, COOLDOWN);
        useOn(helper, player, FLOOR, Direction.UP);
        helper.assertEntityNotPresent(EntityType.IRON_GOLEM);
        helper.assertTrue(player.getMainHandItem().is(metal.filled.get()), "A copied jar was emptied");
        helper.succeed();
    }

    @GameTest(template = EMPTY, skyAccess = true)
    public static void stasisGoldJarHoldsFourSeals(GameTestHelper helper) {
        GearArena.floor(helper);
        var gold = StasisJar.Metal.GOLD;
        var player = holding(survivor(helper, 0.5, 2, 2.5), new ItemStack(gold.ready.get()));
        for (int left = 3; left >= 0; left--) {
            var golem = golem(helper, 1);
            player.interactOn(golem, InteractionHand.MAIN_HAND);
            unlock(helper, player);
            useOn(helper, player, FLOOR, Direction.UP);
            helper.getLevel().getEntity(golem.getUUID()).discard();
            var jar = player.getMainHandItem();
            helper.assertTrue(jar.is(left == 0 ? gold.spent.get() : gold.ready.get()) && StasisJar.seals(jar) == left,
                    "Expected " + left + " seals on " + jar + ", found " + StasisJar.seals(jar));
            tick(player, COOLDOWN);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY, skyAccess = true)
    public static void stasisEmeraldJarCares(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = holding(survivor(helper, 0.5, 2, 2.5), new ItemStack(StasisJar.Metal.EMERALD.ready.get()));
        var golem = golem(helper, 2);
        golem.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 6000));
        golem.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 6000));
        player.interactOn(golem, InteractionHand.MAIN_HAND);
        var clock = (ServerLevelData) helper.getLevel().getLevelData();
        long captured = clock.getGameTime();
        clock.setGameTime(captured + 3 * 200);
        try {
            unlock(helper, player);
            useOn(helper, player, FLOOR, Direction.UP);
        } finally {
            clock.setGameTime(captured);
        }
        var released = (LivingEntity) helper.getLevel().getEntity(golem.getUUID());
        helper.assertValueEqual(released.getHealth(), 5f, "health after three times 200 ticks");
        helper.assertTrue(!released.hasEffect(MobEffects.WEAKNESS) && released.hasEffect(MobEffects.MOVEMENT_SPEED),
                "Only the harmful effect goes away, left: " + released.getActiveEffects());
        helper.succeed();
    }

    /** A jar takes an image of a player, never the player. */
    @GameTest(template = EMPTY, skyAccess = true)
    public static void stasisJarTakesOnlyTheImageOfAPlayer(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = holding(survivor(helper, 0.5, 2, 2.5), new ItemStack(StasisJar.READY.get(), 2));
        var model = holding(survivor(helper, 2.5, 2, 0.5), new ItemStack(Items.DIAMOND));
        model.setHealth(4);
        for (boolean hit : new boolean[] {true, false}) {
            player.getInventory().selected = 0;
            player.interactOn(model, InteractionHand.MAIN_HAND);
            helper.assertTrue(model.isAlive() && model.getHealth() == 4
                    && model.getMainHandItem().is(Items.DIAMOND), "The player was changed by the capture");
            var jar = filled(player).copyAndClear();
            var rest = player.getMainHandItem().copy();
            holding(player, jar);
            unlock(helper, player);
            useOn(helper, player, FLOOR, Direction.UP);
            var echoes = helper.getEntities(StasisEcho.TYPE.get());
            helper.assertValueEqual(echoes.size(), 1, "number of echoes");
            var echo = echoes.getFirst();
            var look = echo.appearance().getCompound("PlayerLook");
            helper.assertTrue(look.hasUUID("SkinId") && look.getUUID("SkinId").equals(model.getUUID()), "The echo is of somebody else: " + look);
            helper.assertValueEqual(look.getString("mainhand"), "minecraft:diamond", "what the echo holds");
            if (hit) echo.hurt(helper.getLevel().damageSources().playerAttack(player), 1);
            else {
                tick(echo, 99);
                helper.assertFalse(echo.isRemoved(), "The echo vanished before 100 ticks");
                tick(echo, 1);
            }
            helper.assertTrue(echo.isRemoved(), "The echo did not vanish");
            holding(player, rest);
            tick(player, COOLDOWN);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY, skyAccess = true)
    public static void stasisJarStandsAsABlock(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = holding(survivor(helper, 0.5, 2, 2.5), new ItemStack(StasisJar.READY.get()));
        player.interactOn(golem(helper, 1), InteractionHand.MAIN_HAND);
        var token = token(player.getMainHandItem());
        tick(player, COOLDOWN);
        player.setShiftKeyDown(true);
        useOn(helper, player, FLOOR, Direction.UP);
        player.setShiftKeyDown(false);
        helper.assertBlockPresent(StasisJar.BLOCK.get(), FLOOR.above());
        helper.assertTrue(player.getMainHandItem().isEmpty(), "The placed jar is still in the hand");
        useOn(helper, player, FLOOR.above(), Direction.UP);
        helper.assertBlockPresent(Blocks.AIR, FLOOR.above());
        helper.assertTrue(player.getMainHandItem().is(StasisJar.FILLED.get()) && token(player.getMainHandItem()).equals(token),
                "Another jar came back: " + player.getMainHandItem());
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void stasisQuartzJarIsALamp(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = holding(survivor(helper, 0.5, 2, 2.5), new ItemStack(StasisJar.Metal.QUARTZ.ready.get()));
        useOn(helper, player, FLOOR, Direction.UP);
        var lamp = FLOOR.above();
        helper.assertBlockProperty(lamp, BlockStateProperties.LIT, false);
        helper.setBlock(lamp.east(), Blocks.REDSTONE_BLOCK);
        helper.assertBlockProperty(lamp, BlockStateProperties.LIT, true);
        helper.assertValueEqual(helper.getBlockState(lamp).getLightEmission(helper.getLevel(), helper.absolutePos(lamp)), 15, "light");
        helper.setBlock(lamp.east(), Blocks.AIR);
        helper.assertBlockProperty(lamp, BlockStateProperties.LIT, false);
        helper.succeed();
    }

    /** Crafting two jars together moves the occupant and keeps each shell. */
    @GameTest(template = EMPTY)
    public static void stasisJarsSwapContentsInCrafting(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = holding(survivor(helper, 0.5, 2, 2.5), new ItemStack(StasisJar.READY.get()));
        player.interactOn(golem(helper, 1), InteractionHand.MAIN_HAND);
        var source = player.getMainHandItem();
        var grid = CraftingInput.of(2, 1, List.of(source, new ItemStack(StasisJar.Metal.GOLD.ready.get())));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level)
                .orElseThrow(() -> new IllegalStateException("No recipe moves the contents")).value();
        var result = recipe.assemble(grid, level.registryAccess());
        helper.assertTrue(result.is(StasisJar.Metal.GOLD.filled.get()) && token(result).equals(token(source))
                && StasisJar.locked(result), "Crafted " + result);
        var rest = recipe.getRemainingItems(grid);
        helper.assertTrue(rest.getFirst().is(StasisJar.READY.get()) && rest.get(1).isEmpty(), "Left " + rest);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void stasisArchiveSurvivesSaving(GameTestHelper helper) {
        var archive = new StasisArchive();
        var kept = occupant();
        var released = occupant();
        archive.store(kept);
        archive.store(released);
        helper.assertTrue(archive.isDirty(), "An archive with a new occupant is not saved");
        archive.setDirty(false);
        archive.release(released.getUUID("StasisToken"));
        helper.assertTrue(archive.isDirty(), "An archive without its released occupant is not saved");
        var loaded = StasisArchive.load(archive.save(new CompoundTag(), helper.getLevel().registryAccess()).copy());
        helper.assertValueEqual(loaded.find(kept.getUUID("StasisToken")), kept, "occupant after loading");
        helper.assertTrue(loaded.find(released.getUUID("StasisToken")) == null, "A released occupant was loaded");
        helper.succeed();
    }

    private static CompoundTag occupant() {
        var data = new CompoundTag();
        data.putUUID("StasisToken", UUID.randomUUID());
        data.putString("id", "minecraft:iron_golem");
        return data;
    }

    private static ItemStack filled(ServerPlayer player) {
        return player.getInventory().items.stream().filter(stack -> stack.is(StasisJar.FILLED.get())).findFirst()
                .orElseThrow(() -> new IllegalStateException("No filled jar"));
    }

    private static IronGolem golem(GameTestHelper helper, float health) {
        var golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 3.5f, 2, 2.5f);
        golem.setHealth(health);
        return golem;
    }

    /** A jar is only unlocked when nothing is in reach. */
    private static ItemStack unlock(GameTestHelper helper, ServerPlayer player) {
        tick(player, COOLDOWN);
        player.setShiftKeyDown(true);
        look(player, Direction.EAST.toYRot(), -90);
        use(player);
        player.setShiftKeyDown(false);
        var jar = player.getMainHandItem();
        helper.assertFalse(StasisJar.locked(jar), "The jar is still locked");
        tick(player, COOLDOWN);
        return jar;
    }

    private static StasisArchive archive(GameTestHelper helper) {
        return StasisArchive.get(helper.getLevel());
    }

    private static UUID token(ItemStack jar) {
        var data = StasisJar.preview(jar);
        if (!data.hasUUID("StasisToken")) throw new IllegalStateException("No occupant in " + jar);
        return data.getUUID("StasisToken");
    }
}
