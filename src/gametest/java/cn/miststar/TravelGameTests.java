package cn.miststar;

import cn.miststar.weather.WeatherKind;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;

/** What one server decides alone about conditions, weather, crystals and the ways to travel. The voyages are connection cases. */
@GameTestHolder("miststar")
public final class TravelGameTests {
    private static final String EMPTY = "miststar:gametest/empty";
    private static final BlockPos CENTER = new BlockPos(2, 1, 2);
    private static final BlockPos BESIDE = new BlockPos(1, 1, 1);

    private TravelGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> travel() {
        return Stream.of(
                test("conditions_slow_their_victim", 100, TravelGameTests::conditionsSlowTheirVictim),
                test("abyssal_venom_hurts_every_second", 200, TravelGameTests::abyssalVenomHurtsEverySecond),
                test("shock_is_grounded", 100, TravelGameTests::shockIsGrounded),
                test("feather_radiation_hurts_twice", 200, TravelGameTests::featherRadiationHurtsTwice),
                test("siphon_armor_stops_radiation", 100, TravelGameTests::siphonArmorStopsRadiation),
                test("crystal_falls_without_damage", 1200, TravelGameTests::crystalFallsWithoutDamage),
                test("crystal_resists_weak_blows", 100, TravelGameTests::crystalResistsWeakBlows),
                test("crystal_breaks_and_ascends", 200, TravelGameTests::crystalBreaksAndAscends),
                test("weather_keeps_its_rhythm", 100, TravelGameTests::weatherKeepsItsRhythm),
                test("weather_is_harmless_by_default", 100, TravelGameTests::weatherIsHarmlessByDefault),
                test("cocoon_tide_continues_its_sky", 100, TravelGameTests::cocoonTideContinuesItsSky),
                test("ring_takes_only_anchors", 100, TravelGameTests::ringTakesOnlyAnchors),
                test("earth_species_are_known", 100, TravelGameTests::earthSpeciesAreKnown)).toList();
    }

    private static TestFunction test(String name, int timeout, Consumer<GameTestHelper> body) {
        return new TestFunction("travel", "travel." + name, EMPTY, Rotation.NONE, timeout, 0, true, false, 1, 1, true, body);
    }

    private static void conditionsSlowTheirVictim(GameTestHelper helper) {
        var player = TravelTestPlayer.join(helper, CENTER);
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        double attack = player.getAttributeValue(Attributes.ATTACK_SPEED);
        slows(helper, player, Conditions.frost(), .7 * speed, attack);
        slows(helper, player, Conditions.shock(), .55 * speed, .65 * attack);
        slows(helper, player, Conditions.trance(), .85 * speed, .8 * attack);
        TravelTestPlayer.leave(player);
        helper.succeed();
    }

    private static void slows(GameTestHelper helper, LivingEntity victim, Holder<MobEffect> effect, double speed, double attack) {
        victim.addEffect(new MobEffectInstance(effect, 100));
        near(helper, speed, victim.getAttributeValue(Attributes.MOVEMENT_SPEED), "movement speed under " + effect.getRegisteredName());
        near(helper, attack, victim.getAttributeValue(Attributes.ATTACK_SPEED), "attack speed under " + effect.getRegisteredName());
        victim.removeEffect(effect);
    }

    private static void abyssalVenomHurtsEverySecond(GameTestHelper helper) {
        floor(helper);
        var golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, CENTER);
        golem.addEffect(new MobEffectInstance(Conditions.venom(), 100));
        helper.runAfterDelay(110, () -> {
            near(helper, golem.getMaxHealth() - 5 * 3, golem.getHealth(), "health after five seconds of venom");
            helper.succeed();
        });
    }

    private static void featherRadiationHurtsTwice(GameTestHelper helper) {
        floor(helper);
        var golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, CENTER);
        Radiation.strike(golem, helper.spawnWithNoFreeWill(EntityType.PIG, BESIDE));
        helper.runAfterDelay(110, () -> {
            near(helper, golem.getMaxHealth() - 2, golem.getHealth(), "health after a feather's radiation");
            helper.succeed();
        });
    }

    private static void shockIsGrounded(GameTestHelper helper) {
        int[] ticksByLevel = {100, 55, 0};
        for (int level = 0; level < ticksByLevel.length; level++) {
            var victim = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CENTER);
            if (level > 0) {
                var boots = new ItemStack(Items.IRON_BOOTS);
                boots.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                        .getHolderOrThrow(ResourceKey.create(Registries.ENCHANTMENT, Cocoon.id("arc_grounding"))), level);
                victim.setItemSlot(EquipmentSlot.FEET, boots);
            }
            Conditions.shock(victim, victim, 100);
            var shock = victim.getEffect(Conditions.shock());
            helper.assertValueEqual(shock == null ? 0 : shock.getDuration(), ticksByLevel[level], "ticks of shock at Arc Grounding " + level);
            victim.discard();
        }
        helper.succeed();
    }

    private static void siphonArmorStopsRadiation(GameTestHelper helper) {
        var suit = Map.of(EquipmentSlot.HEAD, "siphon_algae_helmet", EquipmentSlot.CHEST, "siphon_algae_chestplate",
                EquipmentSlot.LEGS, "siphon_algae_leggings", EquipmentSlot.FEET, "siphon_algae_boots");
        var wearer = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, CENTER);
        suit.forEach((slot, piece) -> wearer.setItemSlot(slot, new ItemStack(Wildlife.get(piece))));
        suit.forEach((slot, piece) -> {
            wearer.setItemSlot(slot, ItemStack.EMPTY);
            helper.assertTrue(wearer.addEffect(new MobEffectInstance(Radiation.EFFECT, 100)), "Radiation was stopped without the " + piece);
            wearer.removeEffect(Radiation.EFFECT);
            wearer.setItemSlot(slot, new ItemStack(Wildlife.get(piece)));
        });
        helper.assertFalse(wearer.addEffect(new MobEffectInstance(Radiation.EFFECT, 100)), "Radiation got through a full suit");
        helper.succeed();
    }

    private static void crystalFallsWithoutDamage(GameTestHelper helper) {
        floor(helper);
        var witness = helper.spawnWithNoFreeWill(EntityType.PIG, BESIDE);
        var site = helper.absolutePos(CENTER);
        loadFlightPath(helper, site);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(flightPath(site).allMatch(chunk ->
                        helper.getLevel().isPositionEntityTicking(chunk.getMiddleBlockPosition(site.getY()))), "The flight path does not tick yet"))
                .thenExecute(() -> {
                    var crystal = FlowingCrystal.launch(helper.getLevel(), site, null, 1);
                    helper.assertTrue(crystal != null, "No crystal can fall here");
                    helper.assertTrue(crystal.getY() > site.getY() + 60, "The crystal starts low, at " + crystal.position());
                    helper.runAfterDelay(FlowingCrystal.DURATION + 10, () -> {
                        helper.assertTrue(crystal.isAlive() && crystal.position().distanceTo(Vec3.atBottomCenterOf(site)) < .1,
                                "The crystal is at " + crystal.position() + ", not at " + site);
                        forEachFloorBlock(position -> helper.assertBlockPresent(Blocks.STONE, position));
                        near(helper, witness.getMaxHealth(), witness.getHealth(), "health of a pig beside the impact");
                        helper.succeed();
                    });
                });
    }

    /**
     * A crystal comes from 24 blocks away, where the chunks of a GameTest do not tick by themselves. They tick only once
     * the two rings of chunks around them are loaded as well, which the ticks of a test can be too short for. The path
     * crosses the neighbouring tests, so its release is left to the end of the batch, when the runner does it.
     */
    private static void loadFlightPath(GameTestHelper helper, BlockPos site) {
        flightPath(site).forEach(chunk -> helper.getLevel().setChunkForced(chunk.x, chunk.z, true));
        ChunkPos.rangeClosed(new ChunkPos(site), 4).forEach(chunk -> helper.getLevel().getChunk(chunk.x, chunk.z));
    }

    private static Stream<ChunkPos> flightPath(BlockPos site) {
        return ChunkPos.rangeClosed(new ChunkPos(site), 2);
    }

    private static void crystalResistsWeakBlows(GameTestHelper helper) {
        floor(helper);
        var crystal = helper.spawn(Wildlife.CRYSTAL.get(), CENTER);
        var sources = helper.getLevel().damageSources();
        helper.assertFalse(crystal.hurt(sources.generic(), 6.9f), "A blow of less than 7 counted");
        helper.assertFalse(crystal.hurt(sources.arrow(EntityType.ARROW.create(helper.getLevel()), null), 50), "An arrow counted");
        near(helper, crystal.getMaxHealth(), crystal.getHealth(), "health after blows that do not count");
        helper.assertTrue(crystal.hurt(sources.generic(), 7), "A blow of 7 did not count");
        helper.succeed();
    }

    private static void crystalBreaksAndAscends(GameTestHelper helper) {
        floor(helper);
        var crystal = helper.spawn(Wildlife.CRYSTAL.get(), CENTER);
        helper.runAfterDelay(10, () -> {
            crystal.hurt(helper.getLevel().damageSources().generic(), 10_000);
            int shells = helper.getEntities(EntityType.ITEM, CENTER, 4).stream().map(ItemEntity::getItem)
                    .filter(stack -> stack.is(Wildlife.get(FlowingCrystal.SHARD))).mapToInt(ItemStack::getCount).sum();
            helper.assertTrue(shells >= 1 && shells <= 3, "A broken crystal dropped " + shells + " shells");
        });
        helper.runAfterDelay(40, () -> helper.assertTrue(!crystal.isRemoved() && crystal.getY() > helper.absolutePos(CENTER).getY() + 2,
                "The broken crystal does not rise, it is at " + crystal.position()));
        helper.runAfterDelay(130, () -> {
            helper.assertTrue(crystal.isRemoved(), "The crystal is still there, at " + crystal.position());
            var glow = BuiltInRegistries.BLOCK.get(Cocoon.id("crystal_glow"));
            for (int height = 0; height < 150; height++) helper.assertBlockNotPresent(glow, CENTER.above(height));
            helper.succeed();
        });
    }

    private record Rhythm(WeatherKind kind, int active, int period) {}

    private static void weatherKeepsItsRhythm(GameTestHelper helper) {
        for (var rhythm : List.of(new Rhythm(WeatherKind.BLIZZARD, 15300, 18000), new Rhythm(WeatherKind.VORTEX, 10800, 14400),
                new Rhythm(WeatherKind.SANDSTORM, 1340, 9500), new Rhythm(WeatherKind.CANOPY_RAIN, 2460, 7200),
                new Rhythm(WeatherKind.TORNADO, 970, 22100), new Rhythm(WeatherKind.OCEAN_STORM, 2460, 13600),
                new Rhythm(WeatherKind.THUNDERHEAD, 1480, 2100), new Rhythm(WeatherKind.METEOR, 2650, 6400),
                new Rhythm(WeatherKind.FIRE_RAIN, 1700, 4600), new Rhythm(WeatherKind.MOON_STORM, 4200, 5600))) {
            int margin = Math.min(rhythm.active, rhythm.period - rhythm.active) / 5;
            long start = -rhythm.kind.key.hashCode();
            for (int cycle = 0; cycle < 5; cycle++) {
                int active = 0;
                for (int tick = 0; tick < rhythm.period; tick++)
                    if (rhythm.kind.at(start + (long) cycle * rhythm.period + tick) > 0) active++;
                helper.assertTrue(Math.abs(active - rhythm.active) <= margin,
                        rhythm.kind + " was active for " + active + " ticks, expected " + rhythm.active + " give or take " + margin);
            }
        }
        helper.succeed();
    }

    private static void weatherIsHarmlessByDefault(GameTestHelper helper) {
        for (var kind : WeatherKind.values()) {
            Stream.concat(Stream.of(kind.damageEntities, kind.moveEntities, kind.breakBlocks), Stream.ofNullable(kind.igniteFire))
                    .forEach(harm -> helper.assertFalse(harm.get(), harm.getPath() + " is on by default"));
            near(helper, 0, kind.damage.get(), "default damage of " + kind);
        }
        near(helper, 1, WeatherKind.RADIATION.nuclearDamage.get(), "default damage of the wasteland");
        helper.succeed();
    }

    private static void cocoonTideContinuesItsSky(GameTestHelper helper) {
        int noon = 13_000;
        var calm = new CocoonTide.Wave(0, -1, 0, 0);
        helper.assertValueEqual(calm.day(500, noon), noon, "sky before the first storm");
        var storm = calm.catchNext(1000, noon);
        helper.assertValueEqual(CocoonTide.visible(storm.day(1000, noon)), 2, "scene when the storm starts");
        helper.assertValueEqual(CocoonTide.visible(storm.day(1000 + 70, noon)), 3, "scene in the middle of the storm");
        var twice = storm.catchNext(1010, noon);
        helper.assertValueEqual(twice.count(), 2, "storms in the queue after a second catch");
        long end = 1000 + 2 * 140;
        helper.assertTrue(twice.active(end - 1) && !twice.active(end), "Two storms do not last twice as long");
        helper.assertValueEqual(twice.day(end + 50, 0), 4 * 6000 + 50, "sky after two storms");
        var tide = new CocoonTide();
        tide.show(helper.getLevel(), twice);
        helper.assertValueEqual(CocoonTide.Wave.load(tide.save(new CompoundTag(), helper.getLevel().registryAccess())), twice, "tide read back");
        helper.succeed();
    }

    private static void ringTakesOnlyAnchors(GameTestHelper helper) {
        var anchor = Wildlife.get(RiftRing.COCOON);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var ring = new ItemStack(Wildlife.get(RiftRing.ID));
        var inventory = player.getInventory();
        inventory.setItem(9, new ItemStack(Items.ENDER_EYE));
        inventory.setItem(10, new ItemStack(anchor));
        var menu = new RiftRing.Socket(1, inventory, () -> ring);
        menu.quickMoveStack(player, 1);
        helper.assertTrue(RiftRing.anchor(ring).isEmpty(), "The ring took an ender eye");
        menu.quickMoveStack(player, 2);
        helper.assertTrue(RiftRing.anchor(ring).is(anchor), "The ring holds " + RiftRing.anchor(ring));
        helper.assertValueEqual(inventory.countItem(anchor), 0, "anchors in the inventory after setting one");
        menu.quickMoveStack(player, 0);
        helper.assertTrue(RiftRing.anchor(ring).isEmpty(), "The anchor did not come out");
        helper.assertValueEqual(inventory.countItem(anchor), 1, "anchors in the inventory after taking it out");
        helper.succeed();
    }

    private static void earthSpeciesAreKnown(GameTestHelper helper) {
        var missed = ExpectedContent.list("travel_earth_species").stream().filter(id -> !PlanetEcology.foreignItem(
                BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow(() -> new IllegalStateException("No item " + id)))).toList();
        helper.assertTrue(missed.isEmpty(), "Mist Star lets in " + missed);
        for (var item : List.of(Items.STONE, Items.OAK_LOG, Items.BREAD, Items.BONE_MEAL, Items.GRASS_BLOCK,
                Miststar.STRIPE_SAPLING.get().asItem(), Miststar.FISH_BUCKET.get()))
            helper.assertFalse(PlanetEcology.foreignItem(item), "Mist Star keeps out " + item);
        helper.succeed();
    }

    private static void floor(GameTestHelper helper) {
        forEachFloorBlock(position -> helper.setBlock(position, Blocks.STONE));
    }

    private static void forEachFloorBlock(Consumer<BlockPos> action) {
        BlockPos.betweenClosed(0, 0, 0, 4, 0, 4).forEach(action);
    }

    private static void near(GameTestHelper helper, double expected, double actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < 1e-3, what + ": expected " + expected + ", got " + actual);
    }
}
