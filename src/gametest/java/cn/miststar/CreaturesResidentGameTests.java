package cn.miststar;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Settlements, the people of the four races, their gadgets and services, and travelers. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class CreaturesResidentGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final BlockPos CENTER = new BlockPos(2, 1, 2);
    /** Settlements whose second resident is not always there. */
    private static final List<String> SOMETIMES_ALONE = List.of("CLINIC", "DYE", "LOFT");
    private static final int FIRST_SETTLEMENT_SLOT = 10;
    private static final int DAY = 24000;
    /** How long a resident lets a player wait before the next word. */
    private static final int TALK_TICKS = 10;

    private CreaturesResidentGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> roles() {
        return ExpectedContent.list("creatures_roles").stream().map(line -> line.split(" ")).map(row ->
                generated("role." + row[0], 100, helper -> livesAs(helper, row))).toList();
    }

    /**
     * Spawned from an egg, a grown-up comes alone and a child with an adult of its own.
     *
     * @param row role, health, armor and the role of a child's adult or a dash for a grown-up
     */
    private static void livesAs(GameTestHelper helper, String[] row) {
        String name = row[0];
        var role = Arrays.stream(NpcRole.values()).filter(candidate -> candidate.id.equals(name)).findFirst()
                .orElseThrow(() -> new IllegalStateException("No role " + name));
        if (role.aquatic) sea(helper);
        else CreaturesAnimalGameTests.floor(helper);
        var level = helper.getLevel();
        var npc = role.type.get().spawn(level, helper.absolutePos(CENTER), MobSpawnType.SPAWN_EGG);
        helper.assertTrue(npc != null, name + " did not spawn");
        helper.assertValueEqual(npc.role(), role, "role");
        helper.assertValueEqual(npc.getMaxHealth(), Float.parseFloat(row[1]), "health");
        helper.assertValueEqual(npc.getAttributeBaseValue(Attributes.ARMOR), Double.parseDouble(row[2]), "armor");
        var people = level.getEntitiesOfClass(LanxingNpc.class, helper.getBounds().inflate(2));
        boolean young = !row[3].equals("-");
        helper.assertValueEqual(people.size(), young ? 2 : 1, "people");
        if (young) helper.assertTrue(npc.companion() != null && npc.companion().role().id.equals(row[3]), "The child is without a " + row[3]);
        people.forEach(LanxingNpc::discard);
        helper.succeed();
    }

    /** Water around and in the structure within glass, deep enough for a grown sea dweller. */
    private static void sea(GameTestHelper helper) {
        for (var pos : BlockPos.betweenClosed(-2, 0, -2, 6, 5, 6)) {
            boolean shell = pos.getX() < -1 || pos.getZ() < -1 || pos.getX() > 5 || pos.getZ() > 5 || pos.getY() == 0;
            helper.setBlock(pos, shell ? Blocks.GLASS : Blocks.WATER);
        }
    }

    @GameTest(template = EMPTY)
    public static void creaturesChildNeedsRoomForAdult(GameTestHelper helper) {
        CreaturesAnimalGameTests.floor(helper);
        for (var pos : BlockPos.betweenClosed(0, 1, 0, 4, 3, 4)) if (pos.getX() != 2 || pos.getZ() != 2) helper.setBlock(pos, Blocks.STONE);
        var child = NpcRole.XINYU_CHILD.type.get().spawn(helper.getLevel(), helper.absolutePos(CENTER), MobSpawnType.SPAWN_EGG);
        helper.assertTrue(child == null || !child.isAddedToLevel(), "A child was left alone");
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(LanxingNpc.class, helper.getBounds()).isEmpty(), "Someone is in the hole");
        helper.succeed();
    }

    @GameTestGenerator
    public static Collection<TestFunction> settlements() {
        var rows = ExpectedContent.list("creatures_settlements").stream().map(line -> line.split(" ")).toList();
        return rows.stream().map(row -> generated("settlement." + row[0].toLowerCase(java.util.Locale.ROOT), Arena.LOADING_TICKS,
                helper -> isSettled(helper, row, FIRST_SETTLEMENT_SLOT + rows.indexOf(row)))).toList();
    }

    /** @param row settlement, first resident and second resident or null */
    private static void isSettled(GameTestHelper helper, String[] row, int slot) {
        var site = Settlement.valueOf(row[0]);
        var arena = Arena.onGrass(helper, slot);
        var level = arena.level;
        helper.startSequence().thenWaitUntil(arena::awaitLoaded).thenExecute(() -> {
            if (NpcRole.valueOf(row[1]).aquatic) {
                for (var pos : BlockPos.betweenClosed(arena.center.offset(-9, 0, -9), arena.center.offset(9, site.height + 1, 9)))
                    level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            helper.assertFalse(Settlement.nearby(level, arena.center, site, 100), "There is a settlement already");
            helper.assertTrue(site.admin(level, arena.center), "The settlement was not built");
            helper.assertTrue(Settlement.nearby(level, arena.center, site, 10), "The settlement is not on the map");
            helper.assertValueEqual(Settlement.nearest(level, arena.center), arena.center, "nearest settlement");
            var residents = arena.living(LanxingNpc.class);
            var roles = residents.stream().map(npc -> npc.role().name()).toList();
            helper.assertTrue(roles.contains(row[1]), row[1] + " is missing: " + roles);
            boolean alone = residents.size() == 1 && (row[2].equals("null") || SOMETIMES_ALONE.contains(row[0]));
            boolean paired = residents.size() == 2 && roles.contains(row[2]) && residents.getFirst().companion() == residents.getLast();
            helper.assertTrue(alone || paired, "Wrong residents: " + roles);
            helper.assertTrue(residents.stream().allMatch(npc -> npc.settlement() == site && npc.homePos().equals(arena.center)), "Wrong home");
            arena.close();
        }).thenSucceed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesGillRebreather(GameTestHelper helper) {
        var player = guest(helper);
        var stack = CreaturesTestPlayer.hold(player, Wildlife.get("xihai_gill_rebreather"), 1);
        player.setAirSupply(10);
        use(player);
        helper.assertValueEqual(player.getAirSupply(), player.getMaxAirSupply(), "air");
        for (var effect : List.of(MobEffects.WATER_BREATHING, MobEffects.DOLPHINS_GRACE, MobEffects.NIGHT_VISION))
            helper.assertTrue(player.hasEffect(effect), "No " + effect.getRegisteredName());
        helper.assertValueEqual(stack.getDamageValue(), 1, "wear");
        player.removeAllEffects();
        use(player);
        helper.assertTrue(player.getActiveEffects().isEmpty() && stack.getDamageValue() == 1, "It works while it recovers");
        CreaturesTestPlayer.leave(player);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesLunarMirrorByDay(GameTestHelper helper) {
        var player = guest(helper);
        CreaturesTestPlayer.hold(player, Wildlife.get("qiyue_lunar_mirror"), 1);
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 600));
        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 600));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getMaxLocalRawBrightness(player.blockPosition()) >= 10, "It is dark"))
                .thenExecute(() -> {
                    use(player);
                    helper.assertFalse(player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.CONFUSION), "The mirror did not help");
                    CreaturesTestPlayer.leave(player);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesLunarMirrorInTheDark(GameTestHelper helper) {
        for (var pos : BlockPos.betweenClosed(0, 0, 0, 4, 4, 4)) {
            boolean shell = pos.getX() % 4 == 0 || pos.getY() % 4 == 0 || pos.getZ() % 4 == 0;
            if (shell) helper.setBlock(pos, Blocks.STONE);
        }
        var player = CreaturesTestPlayer.join(helper.getLevel(), helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        var furball = helper.spawnWithNoFreeWill(Miststar.FURBALL.get(), new BlockPos(3, 1, 3));
        CreaturesTestPlayer.hold(player, Wildlife.get("qiyue_lunar_mirror"), 1);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getMaxLocalRawBrightness(player.blockPosition()) <= 6, "It is bright"))
                .thenExecute(() -> {
                    use(player);
                    helper.assertTrue(furball.hasEffect(MobEffects.GLOWING), "The furball does not glow");
                    helper.assertTrue(player.hasEffect(MobEffects.NIGHT_VISION), "No night vision");
                    CreaturesTestPlayer.leave(player);
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesMagnetGlider(GameTestHelper helper) {
        CreaturesAnimalGameTests.floor(helper);
        var player = guest(helper);
        CreaturesTestPlayer.hold(player, Wildlife.get("xinyu_magnet_glider"), 1);
        use(player);
        helper.assertTrue(player.hasEffect(MobEffects.SLOW_FALLING), "No slow falling");
        helper.assertTrue(player.getDeltaMovement().y > .5, "No lift");
        player.removeAllEffects();
        player.causeFallDamage(30, 1, player.damageSources().fall());
        helper.assertValueEqual(player.getHealth(), player.getMaxHealth(), "health after gliding down");
        player.setDeltaMovement(Vec3.ZERO);
        CreaturesTestPlayer.pass(player, 10);
        player.causeFallDamage(10, 1, player.damageSources().fall());
        helper.assertTrue(player.getHealth() < player.getMaxHealth(), "The glider still protects after the landing");
        CreaturesTestPlayer.leave(player);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesSilkTether(GameTestHelper helper) {
        CreaturesAnimalGameTests.floor(helper);
        var player = guest(helper);
        CreaturesTestPlayer.hold(player, Wildlife.get("hengguang_silk_tether"), 1);
        var item = helper.spawnItem(Items.DIAMOND, new BlockPos(4, 1, 4));
        player.setShiftKeyDown(true);
        use(player);
        helper.assertTrue(item.position().distanceTo(player.position()) < .1, "The item did not come");
        player.setShiftKeyDown(false);
        player.getCooldowns().removeCooldown(player.getMainHandItem().getItem());
        var furball = helper.spawn(Miststar.FURBALL.get(), new BlockPos(4, 1, 4));
        player.interactOn(furball, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem()), "The tether missed");
        double before = furball.distanceTo(player);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(furball.distanceTo(player) < before - 1, "The furball was not pulled"))
                .thenExecute(() -> CreaturesTestPlayer.leave(player))
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesWhistleBell(GameTestHelper helper) {
        var player = guest(helper);
        var stack = CreaturesTestPlayer.hold(player, Wildlife.get("furball_whistle_bell"), 1);
        use(player);
        var luck = player.getEffect(MobEffects.LUCK);
        helper.assertTrue(luck != null && luck.getAmplifier() == 1, "No luck");
        helper.assertTrue(player.hasEffect(MobEffects.REGENERATION), "No regeneration");
        helper.assertFalse(stack.isDamageableItem(), "The bell wears out");
        helper.assertTrue(player.getCooldowns().isOnCooldown(stack.getItem()), "No cooldown");
        CreaturesTestPlayer.leave(player);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesPhysicianHealsOnce(GameTestHelper helper) {
        CreaturesAnimalGameTests.floor(helper);
        var physician = helper.spawnWithNoFreeWill(NpcRole.HENGGUANG_PHYSICIAN.type.get(), CENTER);
        var player = guest(helper);
        var other = guest(helper);
        poison(player);
        physician.social.service(player);
        helper.assertFalse(player.hasEffect(MobEffects.POISON), "The poison is still there");
        helper.assertTrue(player.hasEffect(MobEffects.REGENERATION), "No regeneration");
        poison(player);
        passTime(player, "hengguang_physician", DAY - 1);
        physician.social.service(player);
        helper.assertTrue(player.hasEffect(MobEffects.POISON), "The physician healed twice in a day");
        poison(other);
        physician.social.service(other);
        helper.assertFalse(other.hasEffect(MobEffects.POISON), "One patient used up the treatment of another");
        passTime(player, "hengguang_physician", TALK_TICKS);
        physician.social.service(player);
        helper.assertFalse(player.hasEffect(MobEffects.POISON), "The physician did not heal the next day");
        CreaturesTestPlayer.leave(player);
        CreaturesTestPlayer.leave(other);
        helper.succeed();
    }

    /** Moves everything the player remembers of a role that many ticks into the past. */
    private static void passTime(ServerPlayer player, String role, int ticks) {
        var memory = player.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG).getCompound("miststar:" + role);
        if (memory.isEmpty()) throw new GameTestAssertException("The player does not remember " + role);
        for (var time : List.of("Talk", "Next", "Treated"))
            if (memory.contains(time)) memory.putLong(time, memory.getLong(time) - ticks);
    }

    private static void poison(ServerPlayer player) {
        player.addEffect(new MobEffectInstance(MobEffects.POISON, 600));
    }

    @GameTest(template = EMPTY)
    public static void creaturesPriestBefriendsOnceADay(GameTestHelper helper) {
        CreaturesAnimalGameTests.floor(helper);
        var priest = helper.spawnWithNoFreeWill(NpcRole.QIYUE_PRIEST.type.get(), CENTER);
        var player = guest(helper);
        priest.social.service(player);
        helper.assertValueEqual(favor(priest, player), 1, "favor after the first visit");
        passTime(player, "qiyue_priest", DAY - 1);
        priest.social.service(player);
        helper.assertValueEqual(favor(priest, player), 1, "favor after two visits in a day");
        passTime(player, "qiyue_priest", TALK_TICKS);
        priest.social.service(player);
        helper.assertValueEqual(favor(priest, player), 2, "favor after a visit the next day");
        helper.assertFalse(priest.refuses(player), "The priest refuses a friend");
        priest.hurt(player.damageSources().playerAttack(player), 1);
        helper.assertTrue(priest.refuses(player), "The priest trades with an attacker");
        CreaturesTestPlayer.leave(player);
        helper.succeed();
    }

    /** What the resident remembers of the player, as it is saved. */
    private static int favor(LanxingNpc npc, ServerPlayer player) {
        var account = npc.saveWithoutId(new CompoundTag()).getCompound("Relations").getCompound(player.getStringUUID());
        if (!account.contains("Favor", Tag.TAG_INT)) throw new GameTestAssertException("No favor is saved for the player: " + account);
        return account.getInt("Favor");
    }

    @GameTest(template = EMPTY)
    public static void creaturesDirections(GameTestHelper helper) {
        var english = english();
        var expected = Map.of("north", new Vec3(0, 0, -9), "northeast", new Vec3(9, 0, -9), "east", new Vec3(9, 0, 0), "southeast", new Vec3(9, 0, 9),
                "south", new Vec3(0, 0, 9), "southwest", new Vec3(-9, 0, 9), "west", new Vec3(-9, 0, 0), "northwest", new Vec3(-9, 0, -9));
        expected.forEach((name, target) -> {
            var direction = (TranslatableContents) NpcSocial.direction(Vec3.ZERO, target).getContents();
            helper.assertValueEqual(english.get(direction.getKey()).getAsString(), name, "direction of " + target);
        });
        helper.succeed();
    }

    /** What a client shows for each translation key, which the server does not know. */
    private static JsonObject english() {
        try (var reader = new InputStreamReader(Miststar.class.getResourceAsStream("/assets/miststar/lang/en_us.json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = Arena.LOADING_TICKS)
    public static void creaturesTravelers(GameTestHelper helper) {
        var arena = Arena.onStar(helper, 3, "prairie", Blocks.GRASS_BLOCK);
        var level = arena.level;
        var place = arena.center.west(20);
        var player = CreaturesTestPlayer.join(level, arena.at(0, 0));
        helper.startSequence()
                .thenWaitUntil(arena::awaitLoaded)
                .thenExecuteAfter(20, () -> {
                    helper.assertFalse(NpcTravel.spawn(level, player, place, Settlement.CAMP, level.random), "They came within sight");
                    CreaturesTestPlayer.move(player, level, arena.at(25, 0));
                    helper.assertFalse(NpcTravel.spawn(level, player, place, Settlement.OUTPOST, level.random), "Snow dwellers came to the prairie");
                    helper.assertTrue(NpcTravel.spawn(level, player, place, Settlement.CAMP, level.random), "Nobody came");
                    var travelers = arena.living(LanxingNpc.class);
                    var roles = new TreeSet<>(travelers.stream().map(LanxingNpc::role).toList());
                    helper.assertTrue(travelers.size() == 2 && roles.contains(NpcRole.QIYUE_FORAGER)
                            && (roles.contains(NpcRole.QIYUE_SCOUT) || roles.contains(NpcRole.QIYUE_CHILD)), "Wrong travelers: " + roles);
                    helper.assertTrue(travelers.stream().allMatch(npc -> npc.isWildEncounter() && npc.companion() != null), "They do not travel together");
                    helper.assertFalse(NpcTravel.spawn(level, player, place.south(6), Settlement.CAMP, level.random), "A second group came");
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertValueEqual(arena.living(LanxingNpc.class).size(), 2, "travelers near a player");
                    CreaturesTestPlayer.leave(player);
                })
                .thenWaitUntil(() -> helper.assertTrue(arena.living(LanxingNpc.class).isEmpty(), "They stay without a player"))
                .thenExecute(arena::close)
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesTravelRoutes(GameTestHelper helper) {
        var routes = Map.of("abyss", "WATCH", "rainbow_shelf", "WATCH", "prairie", "CAMP", "moonlight_forest", "CAMP", "snow_grove", "OUTPOST",
                "northern_plains", "OUTPOST", "river", "LAB", "star_isles", "DOCK", "gulong_rainforest", "FERRY", "indigo_glade", "DYE");
        routes.forEach((biome, site) -> {
            helper.assertValueEqual(NpcTravel.route(biome), Settlement.valueOf(site), "travelers of " + biome);
            helper.assertTrue(NpcTravel.route(biome).accepts(biome), site + " cannot stay in " + biome);
        });
        helper.assertTrue(NpcTravel.route("nuclear_wasteland") == null, "Someone travels the wasteland");
        helper.succeed();
    }

    private static ServerPlayer guest(GameTestHelper helper) {
        return CreaturesTestPlayer.join(helper.getLevel(), helper.absoluteVec(new Vec3(.5, 1, .5)));
    }

    private static void use(ServerPlayer player) {
        player.gameMode.useItem(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    private static TestFunction generated(String name, int ticks, java.util.function.Consumer<GameTestHelper> body) {
        return new TestFunction("creatures", "creatures." + name, "miststar:" + EMPTY, Rotation.NONE, ticks, 0, true, body);
    }
}
