package cn.miststar;

import static cn.miststar.TestPlayers.achieved;
import static cn.miststar.TestPlayers.holding;
import static cn.miststar.TestPlayers.survivor;
import static cn.miststar.TestPlayers.tick;
import static cn.miststar.TestPlayers.use;
import static cn.miststar.TestPlayers.useOn;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What a player wears, carries and enchants. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class GearEquipmentGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final BlockPos CENTER = new BlockPos(2, 1, 2);
    private static final int BACKPACK_SLOT = 9;
    private static final int JUMP = 1;
    private static final int FULL_PRESSURE = 1000;
    private static final int SPRINT = 32;

    private GearEquipmentGameTests() {}

    @GameTest(template = EMPTY)
    public static void crystalToolsMatchNetherite(GameTestHelper helper) {
        var player = survivor(helper, 2.5, 1, 2.5);
        for (var kind : List.of("sword", "pickaxe", "axe", "shovel", "hoe")) {
            var crystal = new ItemStack(GearArena.item("flowing_crystal_" + kind));
            var netherite = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace("netherite_" + kind)));
            helper.assertValueEqual(crystal.getMaxDamage(), netherite.getMaxDamage(), "durability of the " + kind);
            helper.assertTrue(crystal.has(DataComponents.FIRE_RESISTANT), "The " + kind + " burns");
            for (var block : List.of(Blocks.OBSIDIAN, Blocks.ANCIENT_DEBRIS, Blocks.OAK_LOG, Blocks.DIRT, Blocks.HAY_BLOCK)) {
                var state = block.defaultBlockState();
                helper.assertValueEqual(crystal.getDestroySpeed(state), netherite.getDestroySpeed(state), kind + " speed on " + block);
                helper.assertValueEqual(crystal.isCorrectToolForDrops(state), netherite.isCorrectToolForDrops(state), kind + " harvesting " + block);
            }
            for (var attribute : List.of(Attributes.ATTACK_DAMAGE, Attributes.ATTACK_SPEED)) {
                tick(holding(player, netherite), 1);
                double expected = player.getAttributeValue(attribute);
                tick(holding(player, crystal), 1);
                helper.assertValueEqual(player.getAttributeValue(attribute), expected, kind + " " + attribute.getRegisteredName());
            }
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void gearArmorPoints(GameTestHelper helper) {
        var player = survivor(helper, 2.5, 1, 2.5);
        assertArmor(helper, player, "flowing_crystal_", 22, 12);
        assertArmor(helper, player, "ironbark_", 13, 0);
        for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET)) player.setItemSlot(slot, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(GearArena.item(CrystalGear.COAT)));
        tick(player, 1);
        helper.assertValueEqual(player.getArmorValue(), 3, "armor of the winter cloak");
        helper.succeed();
    }

    private static void assertArmor(GameTestHelper helper, ServerPlayer player, String prefix, int armor, double toughness) {
        Map.of(EquipmentSlot.HEAD, "helmet", EquipmentSlot.CHEST, "chestplate", EquipmentSlot.LEGS, "leggings", EquipmentSlot.FEET, "boots")
                .forEach((slot, piece) -> player.setItemSlot(slot, new ItemStack(GearArena.item(prefix + piece))));
        tick(player, 1);
        helper.assertValueEqual(player.getArmorValue(), armor, prefix + "armor");
        helper.assertValueEqual(player.getAttributeValue(Attributes.ARMOR_TOUGHNESS), toughness, prefix + "toughness");
    }

    /** One unit of its own material mends a quarter of the gear on an anvil. */
    @GameTest(template = EMPTY)
    public static void gearIsMendedWithItsMaterial(GameTestHelper helper) {
        var player = survivor(helper, 2.5, 1, 2.5);
        Map.of("flowing_crystal_pickaxe", "flowing_crystal_reclaimed_shell", "flowing_crystal_boots", "flowing_crystal_reclaimed_shell",
                CrystalGear.COAT, "sunback_leather", "ironbark_helmet", "ironbark_ingot", FlightGear.GLIDER, FlightGear.MEMBRANE,
                "bellhart_pillow", "bellhart_leather", "needle_lanyard", "silkbind_spider_silk").forEach((gear, material) -> {
            var worn = new ItemStack(GearArena.item(gear));
            int most = worn.getMaxDamage() - 1;
            worn.setDamageValue(most);
            var anvil = new AnvilMenu(0, player.getInventory(), ContainerLevelAccess.NULL);
            anvil.getSlot(0).set(worn);
            anvil.getSlot(1).set(new ItemStack(GearArena.item(material)));
            anvil.createResult();
            helper.assertValueEqual(anvil.getSlot(2).getItem().getDamageValue(), most - worn.getMaxDamage() / 4, "damage of the mended " + gear);
        });
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void starTableEnchantsForItsPrice(GameTestHelper helper) {
        for (int y = 1; y <= 2; y++) for (var shelf : BlockPos.betweenClosed(0, y, 0, 4, y, 4))
            if (shelf.getX() % 4 == 0 || shelf.getZ() % 4 == 0) helper.setBlock(shelf, Blocks.BOOKSHELF);
        helper.setBlock(CENTER, StarEnchanting.BLOCK.get());
        var player = survivor(helper, 1.5, 1, 3.5);
        for (var catalyst : List.of(Items.LAPIS_LAZULI, GearArena.item(FlowingCrystal.SHARD))) {
            useOn(helper, player, CENTER, Direction.UP);
            helper.assertTrue(player.containerMenu instanceof StarEnchantMenu, "The table opened " + player.containerMenu);
            var menu = (StarEnchantMenu) player.containerMenu;
            for (var ingredient : List.of(new ItemStack(Items.BOOK), new ItemStack(catalyst, 3))) {
                player.getInventory().setItem(BACKPACK_SLOT, ingredient);
                menu.clicked(menu.findSlot(player.getInventory(), BACKPACK_SLOT).orElseThrow(), 0, ClickType.QUICK_MOVE, player);
            }
            helper.assertValueEqual(menu.cost[2], 30, "level of the third offer between 15 shelves");
            player.experienceLevel = 29;
            helper.assertFalse(menu.clickMenuButton(player, 2), "Enchanted without the levels");
            player.experienceLevel = 30;
            helper.assertTrue(menu.clickMenuButton(player, 2), "Not enchanted with 30 levels and three " + catalyst);
            helper.assertValueEqual(player.experienceLevel, 27, "levels left");
            helper.assertFalse(menu.getSlot(1).hasItem(), "Catalyst is left");
            var book = menu.getSlot(0).getItem().copy();
            helper.assertTrue(book.is(Items.ENCHANTED_BOOK) && !StarEnchantments.recorded(book).isEmpty(), "The book became " + book);
            player.closeContainer();
            helper.assertTrue(player.getInventory().contains(book), "The book did not come back from the table");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void starTableRollsWhatItShould(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var excluded = Set.of("minecraft:smite", "minecraft:bane_of_arthropods", "minecraft:soul_speed", "minecraft:impaling", "minecraft:channeling");
        var offered = new HashSet<String>();
        var items = new ArrayList<>(List.of(Items.BOOK, Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_BOOTS, Items.TRIDENT,
                Items.BOW, Items.ELYTRA));
        for (var id : List.of(RangedGear.PIPE, RangedGear.SLING, RangedGear.BLADE)) items.add(GearArena.item(id));
        for (Item item : items) {
            var stack = new ItemStack(item);
            var rolled = new HashSet<String>();
            for (int seed = 0; seed < 500; seed++) {
                for (var enchantment : StarEnchantMenu.roll(registries, stack, seed, 2, 30)) {
                    rolled.add(enchantment.enchantment.getRegisteredName());
                    helper.assertTrue(stack.is(Items.BOOK) || stack.supportsEnchantment(enchantment.enchantment),
                            item + " was offered " + enchantment.enchantment.getRegisteredName());
                }
            }
            helper.assertFalse(rolled.isEmpty(), item + " is never offered anything");
            helper.assertTrue(rolled.stream().noneMatch(excluded::contains), item + " was offered one of " + rolled);
            offered.addAll(rolled);
        }
        for (var id : ExpectedContent.list("gear_enchantments")) helper.assertTrue(offered.contains("miststar:" + id), id + " is never offered");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void walletHoldsItsLimitOfEachCoin(GameTestHelper helper) {
        var wallet = new ItemStack(GearArena.item(Wallet.ID));
        var coins = List.of(Miststar.WHITE_COIN.get(), Miststar.BLUE_COIN.get(), Miststar.PURPLE_COIN.get(), Miststar.RED_COIN.get());
        for (var coin : coins) {
            helper.assertValueEqual(Wallet.deposit(wallet, coin, 1000), 1000, "coins taken by the empty wallet");
            helper.assertValueEqual(Wallet.deposit(wallet, coin, 1000), 24, "coins taken up to the limit");
        }
        helper.assertValueEqual(Wallet.deposit(wallet, Items.EMERALD, 1), 0, "emeralds taken");
        helper.assertValueEqual(Wallet.withdraw(wallet, coins.getFirst(), 2000), 1024, "coins given back");
        var registries = helper.getLevel().registryAccess();
        var loaded = ItemStack.parseOptional(registries, (CompoundTag) wallet.save(registries));
        helper.assertValueEqual(coins.stream().map(coin -> Wallet.count(loaded, coin)).toList(), List.of(0, 1024, 1024, 1024), "coins after loading");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void walletMenuMovesCoins(GameTestHelper helper) {
        var white = Miststar.WHITE_COIN.get();
        var wallet = new ItemStack(GearArena.item(Wallet.ID));
        var player = holding(survivor(helper, 2.5, 1, 2.5), wallet);
        var inventory = player.getInventory();
        inventory.setItem(9, new ItemStack(white, 64));
        inventory.setItem(10, new ItemStack(Items.COBBLESTONE, 10));
        use(player);
        helper.assertTrue(player.containerMenu instanceof WalletMenu, "The wallet opened " + player.containerMenu);
        var menu = (WalletMenu) player.containerMenu;
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        menu.clicked(1, 0, ClickType.QUICK_MOVE, player);
        helper.assertTrue(menu.balance(0) == 64 && inventory.getItem(9).isEmpty() && inventory.getItem(10).getCount() == 10,
                "After shift-clicking coins and cobblestone: " + menu.balance(0) + " coins, " + inventory.items);
        for (var click : List.of(ClickType.PICKUP, ClickType.THROW, ClickType.QUICK_MOVE)) menu.clicked(27, 0, click, player);
        menu.clicked(5, 0, ClickType.SWAP, player);
        helper.assertTrue(player.getMainHandItem() == wallet && menu.getCarried().isEmpty(), "The open wallet was moved");
        menu.clickMenuButton(player, WalletMenu.action(0, true, false));
        helper.assertTrue(menu.getCarried().is(white) && menu.getCarried().getCount() == 1 && menu.balance(0) == 63, "Taking one coin failed");
        menu.clickMenuButton(player, WalletMenu.action(1, false, false));
        helper.assertTrue(menu.getCarried().getCount() == 1, "A white coin went to the blue ones");
        menu.clickMenuButton(player, WalletMenu.action(0, false, false));
        helper.assertTrue(menu.getCarried().isEmpty() && menu.balance(0) == 64, "Putting the coin back failed");
        menu.clickMenuButton(player, WalletMenu.action(0, false, true));
        helper.assertTrue(menu.balance(0) == 0 && inventory.countItem(white) == 64, "Taking a stack failed");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void campThawCaddyWarms(GameTestHelper helper) {
        var player = survivor(helper, 2.5, 1, 2.5);
        for (var item : List.of(Items.STICK, GearArena.item("thaw_caddy"))) {
            holding(player, new ItemStack(item));
            player.setTicksFrozen(100);
            player.addEffect(new MobEffectInstance(Conditions.frost(), 200));
            tick(player, 1);
            boolean cold = player.getTicksFrozen() > 0 && player.hasEffect(Conditions.frost());
            boolean warm = player.getTicksFrozen() == 0 && !player.hasEffect(Conditions.frost());
            helper.assertTrue(item == Items.STICK ? cold : warm, "Frozen for " + player.getTicksFrozen() + " ticks with " + item);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void campRemedyCaseGivesDosesInOrder(GameTestHelper helper) {
        var box = new ItemStack(GearArena.item("remedy_case"));
        CampGear.Remedy.store(box, List.of(ItemStack.EMPTY, new ItemStack(Items.HONEY_BOTTLE),
                PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS)));
        GearArena.floor(helper);
        var player = holding(survivor(helper, 2.5, 2, 2.5), box);
        player.addEffect(new MobEffectInstance(Conditions.venom(), 200));
        use(player);
        tick(player, 5);
        helper.assertTrue(player.hasEffect(Conditions.venom()), "The dose worked before 6 ticks");
        tick(player, 1);
        helper.assertFalse(player.hasEffect(Conditions.venom()) || player.hasEffect(MobEffects.MOVEMENT_SPEED), "The honey was not the first dose");
        helper.assertValueEqual(player.getInventory().countItem(Items.GLASS_BOTTLE), 1, "bottles given back");
        use(player);
        helper.assertFalse(player.isUsingItem(), "The next dose is ready at once");
        tick(player, 12);
        use(player);
        tick(player, 6);
        helper.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SPEED), "The second dose did not work");
        helper.assertTrue(CampGear.Remedy.contents(box).nonEmptyStream().findAny().isEmpty(), "The case is not empty");
        helper.assertValueEqual(player.getInventory().countItem(Items.GLASS_BOTTLE), 2, "bottles given back");
        helper.assertFalse(CampGear.Remedy.accepts(new ItemStack(Items.SPLASH_POTION)) || CampGear.Remedy.accepts(new ItemStack(Items.APPLE)),
                "The case accepts what is no remedy");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void campNeedleLanyardHoldsTools(GameTestHelper helper) {
        var player = holding(survivor(helper, 2.5, 1, 2.5), new ItemStack(Items.IRON_PICKAXE));
        var lanyard = new ItemStack(GearArena.item("needle_lanyard"));
        player.setItemInHand(InteractionHand.OFF_HAND, lanyard);
        for (int wear = 1; wear <= 2; wear++) {
            player.drop(false);
            player.drop(false);
            helper.assertTrue(player.getMainHandItem().is(Items.IRON_PICKAXE) && GearArena.drops(helper).isEmpty(), "The tool was dropped");
            helper.assertValueEqual(lanyard.getDamageValue(), wear, "wear of the lanyard after two quick drops");
            tick(player, 12);
        }
        holding(player, new ItemStack(Items.COBBLESTONE));
        player.drop(false);
        helper.assertValueEqual(GearArena.dropped(helper, Items.COBBLESTONE), 1, "cobblestone dropped");
        holding(player, new ItemStack(Items.IRON_PICKAXE));
        player.setShiftKeyDown(true);
        player.drop(false);
        helper.assertValueEqual(GearArena.dropped(helper, Items.IRON_PICKAXE), 1, "tools dropped while sneaking");
        helper.succeed();
    }

    @GameTest(template = EMPTY, skyAccess = true)
    public static void flightGliderNeedsDurability(GameTestHelper helper) {
        var player = survivor(helper, 2.5, 15, 2.5);
        var glider = new ItemStack(GearArena.item(FlightGear.GLIDER));
        player.setItemSlot(EquipmentSlot.CHEST, glider);
        helper.assertTrue(player.tryToStartFallFlying(), "The glider does not open");
        tick(player, 40);
        helper.assertTrue(player.isFallFlying() && glider.getDamageValue() > 0, "The glider closed or did not wear");
        player.stopFallFlying();
        glider.setDamageValue(glider.getMaxDamage() - 1);
        helper.assertFalse(player.tryToStartFallFlying(), "The broken glider opens");
        helper.succeed();
    }

    @GameTest(template = EMPTY, skyAccess = true)
    public static void flightJetPackSpendsPressure(GameTestHelper helper) {
        var player = survivor(helper, 2.5, 10, 2.5);
        var pack = new ItemStack(GearArena.item(FlightGear.JET));
        player.setItemSlot(EquipmentSlot.CHEST, pack);
        double height = player.getY();
        FlightGear.request(player, JUMP);
        tick(player, 6);
        helper.assertValueEqual(FlightGear.energy(pack), FULL_PRESSURE - 25, "pressure after one pulse");
        helper.assertTrue(pack.getDamageValue() == 1 && player.isFallFlying() && player.getDeltaMovement().y > 1,
                "One pulse left damage " + pack.getDamageValue() + " and movement " + player.getDeltaMovement());
        tick(player, 6);
        helper.assertTrue(player.getY() > height, "The jet pack does not lift");
        FlightGear.charge(pack, -FULL_PRESSURE);
        int damage = pack.getDamageValue();
        player.setDeltaMovement(Vec3.ZERO);
        height = player.getY();
        FlightGear.request(player, JUMP);
        tick(player, 6);
        helper.assertTrue(FlightGear.energy(pack) == 0 && pack.getDamageValue() == damage, "The empty jet pack pulses");
        helper.assertTrue(player.getDeltaMovement().y < 0 && player.getY() < height, "The empty jet pack thrusts: " + player.getDeltaMovement());

        pack.setDamageValue(300);
        holding(player, new ItemStack(GearArena.item("floating_thornfruit_seed_spine"), 2)).setShiftKeyDown(true);
        use(player);
        helper.assertTrue(FlightGear.energy(pack) == 300 && pack.getDamageValue() == 180 && player.getMainHandItem().getCount() == 1,
                "Refuelled to " + FlightGear.energy(pack) + " with damage " + pack.getDamageValue());
        helper.succeed();
    }

    @GameTest(template = EMPTY, skyAccess = true)
    public static void flightPulseWingsSpendEnergy(GameTestHelper helper) {
        var player = survivor(helper, 2.5, 10, 2.5);
        var wings = new ItemStack(GearArena.item(FlightGear.PULSE));
        player.setItemSlot(EquipmentSlot.CHEST, wings);
        FlightGear.request(player, JUMP);
        tick(player, 1);
        helper.assertFalse(player.isFallFlying(), "Empty wings fly");
        player.setShiftKeyDown(true);
        use(holding(player, new ItemStack(GearArena.item("charged_mist"))));
        player.setShiftKeyDown(false);
        helper.assertTrue(PulseEnergy.get(wings) == 3000 && player.getInventory().countItem(Items.GLASS_BOTTLE) == 1,
                "Charged to " + PulseEnergy.get(wings) + ", left with " + player.getMainHandItem());
        FlightGear.request(player, JUMP);
        tick(player, 10);
        helper.assertTrue(player.isFallFlying(), "Charged wings do not fly");
        helper.assertValueEqual(PulseEnergy.get(wings), 2960, "energy after 10 ticks");
        FlightGear.request(player, JUMP | SPRINT);
        tick(player, 10);
        helper.assertValueEqual(PulseEnergy.get(wings), 2900, "energy after 10 more ticks at a sprint");
        PulseEnergy.set(wings, 40);
        FlightGear.request(player, JUMP);
        tick(player, 10);
        helper.assertTrue(PulseEnergy.get(wings) == 0 && !player.isFallFlying(), "The wings fly without energy");
        helper.assertTrue(player.hasEffect(MobEffects.SLOW_FALLING), "No slow falling when the energy ends");
        helper.assertValueEqual(wings.getDamageValue(), 0, "wear from flying");
        player.hurt(helper.getLevel().damageSources().cactus(), 8);
        helper.assertValueEqual(wings.getDamageValue(), 2, "wear from 8 damage");
        helper.succeed();
    }

    @GameTest(template = EMPTY, skyAccess = true)
    public static void flightStarWingsLendFlight(GameTestHelper helper) {
        var player = survivor(helper, 2.5, 10, 2.5);
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(GearArena.item(FlightGear.STAR)));
        tick(player, 1);
        helper.assertTrue(player.getAbilities().mayfly, "The star wings do not let the player fly");
        player.getAbilities().flying = true;
        tick(player, 20);
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        tick(player, 1);
        helper.assertFalse(player.getAbilities().mayfly || player.getAbilities().flying, "The player flies without the wings");
        helper.assertTrue(player.hasEffect(MobEffects.SLOW_FALLING), "No slow falling after the wings are gone");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void figurineAlbumKeepsOneOfEach(GameTestHelper helper) {
        var player = holding(survivor(helper, 2.5, 1, 2.5), new ItemStack(Miststar.PDA.get()));
        var inventory = player.getInventory();
        var figurine = Figurines.changming();
        int page = Figurines.index(figurine);
        var named = new ItemStack(figurine, 3);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("First"));
        inventory.setItem(9, named.copy());
        inventory.setItem(10, new ItemStack(Items.COBBLESTONE));
        var menu = album(player);
        int first = FigurineAlbumMenu.PLAYER;
        for (int click = 0; click < 2; click++) menu.clicked(first, 0, ClickType.QUICK_MOVE, player);
        menu.clicked(first + 1, 0, ClickType.QUICK_MOVE, player);
        helper.assertTrue(inventory.getItem(9).getCount() == 2 && inventory.getItem(10).getCount() == 1, "Left " + inventory.items);

        menu = album(player);
        helper.assertTrue(ItemStack.matches(menu.getSlot(page).getItem(), named.copyWithCount(1)), "The album holds " + menu.getSlot(page).getItem());
        menu.clicked(page, 0, ClickType.PICKUP, player);
        helper.assertTrue(ItemStack.matches(menu.getCarried(), named.copyWithCount(1)), "Got " + menu.getCarried());
        helper.assertFalse(album(player).getSlot(page).hasItem(), "The album still holds the figurine");
        inventory.setItem(inventory.selected, ItemStack.EMPTY);
        helper.assertFalse(menu.stillValid(player), "The album stays open without the terminal");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void figurineAlbumIsFilledAndCleared(GameTestHelper helper) {
        var player = holding(survivor(helper, 2.5, 1, 2.5), new ItemStack(Miststar.PDA.get()));
        for (int count : new int[] {10, 100, FigurineAlbumMenu.SIZE}) {
            FigurineAlbumMenu.admin(player, count);
            helper.assertValueEqual(collected(player), (long) count, "figurines in the album");
            helper.assertValueEqual(achieved(player, "complete_album"), count == FigurineAlbumMenu.SIZE, "advancement for the full album");
        }
        FigurineAlbumMenu.admin(player, 0);
        helper.assertValueEqual(collected(player), 0L, "figurines in the cleared album");
        helper.succeed();
    }

    private static long collected(ServerPlayer player) {
        return album(player).slots.subList(0, FigurineAlbumMenu.SIZE).stream().filter(Slot::hasItem).count();
    }

    private static FigurineAlbumMenu album(ServerPlayer player) {
        var menu = new FigurineAlbumMenu(1, player.getInventory());
        player.containerMenu = menu;
        return menu;
    }
}
