package cn.miststar;

import static cn.miststar.ProgressPlayers.awarded;
import static cn.miststar.ProgressPlayers.stack;
import static cn.miststar.ProgressPlayers.with;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The trade by mail that a purchase from an experienced merchant opens. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class ProgressTradeGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final String FORAGER = "qiyue_forager";
    /** Merchant experience of the highest tier. */
    private static final int MASTER = 250;
    private static final int ALL = 0, BUY = 1, SELL = 2, NEWEST = 3;
    private static final Predicate<MerchantOffer> GOODS = offer -> !money(offer.getResult());

    private ProgressTradeGameTests() {}

    @GameTest(template = EMPTY)
    public static void masterMerchantInvitesABuyer(GameTestHelper helper) {
        with(helper, player -> {
            var merchant = merchant(helper, MASTER);
            trade(helper, player, visit(helper, player, merchant), GOODS);
            var contacts = RemoteTrade.contacts(player);
            helper.assertValueEqual(contacts.stream().map(RemoteTrade.Contact::key).toList(), List.of(FORAGER), "contacts");
            var contact = contacts.getFirst();
            helper.assertValueEqual(contact.letters().size(), 1, "letters");
            helper.assertValueEqual(contact.letters().getFirst().items().size(), merchant.getOffers().size(), "offers in the letter");
            helper.assertValueEqual(contact.read(), 0, "letters read");

            player.closeContainer();
            trade(helper, player, visit(helper, player, merchant), GOODS);
            helper.assertValueEqual(RemoteTrade.contacts(player).getFirst().letters().size(), 1, "letters after the same goods again");
        });
    }

    @GameTest(template = EMPTY)
    public static void reachingTheTopRankDoesNotInvite(GameTestHelper helper) {
        with(helper, player -> {
            var merchant = merchant(helper, MASTER - 1);
            trade(helper, player, visit(helper, player, merchant), GOODS);
            helper.assertTrue(merchant.getVillagerXp() >= MASTER, "The purchase did not lift the merchant to the top rank");
            helper.assertTrue(RemoteTrade.contacts(player).isEmpty(), "The purchase that reached the top rank brought a letter");
        });
    }

    @GameTest(template = EMPTY)
    public static void sellingDoesNotInvite(GameTestHelper helper) {
        with(helper, player -> {
            trade(helper, player, visit(helper, player, merchant(helper, MASTER)),
                    offer -> money(offer.getResult()) && !NpcTrades.exchange(offer));
            helper.assertTrue(RemoteTrade.contacts(player).isEmpty(), "Selling to a merchant brought a letter");
        });
    }

    @GameTest(template = EMPTY)
    public static void merchantLetterIsRead(GameTestHelper helper) {
        with(helper, player -> {
            befriend(helper, player, merchant(helper, MASTER));
            RemoteTrade.read(player, FORAGER, 2);
            helper.assertValueEqual(RemoteTrade.contacts(player).getFirst().read(), 0, "letters read past the end");
            RemoteTrade.read(player, FORAGER, 1);
            RemoteTrade.read(player, FORAGER, 0);
            helper.assertValueEqual(RemoteTrade.contacts(player).getFirst().read(), 1, "letters read");
        });
    }

    @GameTest(template = EMPTY)
    public static void remoteShopNeedsTheTerminal(GameTestHelper helper) {
        with(helper, player -> {
            befriend(helper, player, merchant(helper, MASTER));
            player.getInventory().clearContent();
            helper.assertFalse(RemoteTrade.open(player, FORAGER, ALL), "The shop opened without a terminal");
            player.getInventory().add(stack("pda"));
            helper.assertFalse(RemoteTrade.open(player, "hunter", ALL), "The shop of a stranger opened");
            helper.assertTrue(RemoteTrade.open(player, FORAGER, ALL), "The shop did not open");
            player.getInventory().clearContent();
            helper.assertFalse(player.containerMenu.stillValid(player), "The shop stays open without the terminal");
        });
    }

    @GameTest(template = EMPTY)
    public static void remoteShopFiltersItsOffers(GameTestHelper helper) {
        with(helper, player -> {
            befriend(helper, player, merchant(helper, MASTER));
            var all = offers(helper, player, ALL);
            var buying = offers(helper, player, BUY);
            var selling = offers(helper, player, SELL);
            helper.assertTrue(!buying.isEmpty() && buying.stream().allMatch(GOODS), "Something other than goods among the purchases");
            helper.assertTrue(!selling.isEmpty() && selling.stream().allMatch(offer -> money(offer.getResult()) && !NpcTrades.exchange(offer)),
                    "Something other than a sale among the sales");
            long exchanges = all.stream().filter(NpcTrades::exchange).count();
            helper.assertValueEqual((long) all.size(), buying.size() + selling.size() + exchanges, "number of offers");

            var other = merchant(helper, MASTER);
            other.getOffers();
            var added = new MerchantOffers();
            added.add(new MerchantOffer(new ItemCost(Miststar.WHITE_COIN.get(), 3), new ItemStack(Items.DRAGON_BREATH), 12, 0, 0));
            added.add(new MerchantOffer(new ItemCost(Items.ECHO_SHARD, 2), new ItemStack(Miststar.WHITE_COIN.get()), 12, 0, 0));
            other.overrideOffers(added);
            befriend(helper, player, other);
            helper.assertValueEqual(offers(helper, player, ALL).size(), all.size() + 2, "number of offers after the second letter");
            helper.assertValueEqual(offers(helper, player, NEWEST).stream().map(offer -> offer.getResult().getItem()).toList(),
                    List.<Item>of(Items.DRAGON_BREATH, Miststar.WHITE_COIN.get()), "offers of the second letter");
        });
    }

    /** Opening the shop again must not refill it, only the next delivery of the day does. */
    @GameTest(template = EMPTY)
    public static void remoteShopRestocksWithTheDay(GameTestHelper helper) {
        with(helper, player -> {
            var overworld = player.server.overworld();
            long now = overworld.getDayTime();
            try {
                overworld.setDayTime(7999);
                befriend(helper, player, merchant(helper, MASTER));
                helper.assertFalse(awarded(player, "remote_market"), "The advancement came before the first remote deal");
                trade(helper, player, open(helper, player, BUY), GOODS);
                helper.assertTrue(awarded(player, "remote_market"), "The first remote deal did not award the advancement");
                player.closeContainer();
                helper.assertValueEqual(uses(helper, player), 1, "uses after a deal and a second look");
                overworld.setDayTime(8000);
                helper.assertValueEqual(uses(helper, player), 0, "uses after a delivery");
            } finally {
                overworld.setDayTime(now);
            }
        });
    }

    private static int uses(GameTestHelper helper, ServerPlayer player) {
        return offers(helper, player, ALL).stream().mapToInt(MerchantOffer::getUses).sum();
    }

    @GameTest(template = EMPTY)
    public static void deliveriesComeTwiceADay(GameTestHelper helper) {
        Map.of(0L, -1L, 1999L, -1L, 2000L, 0L, 7999L, 0L, 8000L, 1L, 25999L, 1L, 26000L, 2L, 32000L, 3L).forEach((time, window) ->
                helper.assertValueEqual(RemoteTrade.window(time), window, "delivery at " + time));
        helper.succeed();
    }

    private static LanxingNpc merchant(GameTestHelper helper, int experience) {
        var merchant = helper.spawn(NpcRole.QIYUE_FORAGER.type.get(), new BlockPos(2, 1, 2));
        merchant.setNoAi(true);
        merchant.overrideXp(experience);
        return merchant;
    }

    /** Buys something from an experienced merchant, who is gone afterwards, and leaves the player with only a terminal. */
    private static void befriend(GameTestHelper helper, ServerPlayer player, LanxingNpc merchant) {
        trade(helper, player, visit(helper, player, merchant), GOODS);
        player.closeContainer();
        merchant.discard();
        player.getInventory().clearContent();
        player.getInventory().add(stack("pda"));
    }

    private static MerchantMenu visit(GameTestHelper helper, ServerPlayer player, LanxingNpc merchant) {
        player.interactOn(merchant, InteractionHand.MAIN_HAND);
        return shopMenu(helper, player);
    }

    private static MerchantMenu open(GameTestHelper helper, ServerPlayer player, int filter) {
        helper.assertTrue(RemoteTrade.open(player, FORAGER, filter), "The shop did not open with filter " + filter);
        return shopMenu(helper, player);
    }

    private static MerchantMenu shopMenu(GameTestHelper helper, ServerPlayer player) {
        helper.assertTrue(player.containerMenu instanceof MerchantMenu, "No shop is open but " + player.containerMenu);
        return (MerchantMenu) player.containerMenu;
    }

    private static List<MerchantOffer> offers(GameTestHelper helper, ServerPlayer player, int filter) {
        var offers = List.copyOf(open(helper, player, filter).getOffers());
        player.closeContainer();
        return offers;
    }

    /** Pays for the first offer of that kind and takes the goods, slot by slot as a client does. */
    private static void trade(GameTestHelper helper, ServerPlayer player, MerchantMenu menu, Predicate<MerchantOffer> kind) {
        var offers = menu.getOffers();
        var offer = offers.stream().filter(kind).findFirst().orElseThrow();
        int before = offer.getUses();
        player.getInventory().add(offer.getCostA().copy());
        player.getInventory().add(offer.getCostB().copy());
        menu.setSelectionHint(offers.indexOf(offer));
        menu.tryMoveItems(offers.indexOf(offer));
        menu.clicked(2, 0, ClickType.PICKUP, player);
        helper.assertValueEqual(offer.getUses(), before + 1, "uses of the offer for " + offer.getResult());
        helper.assertTrue(ItemStack.isSameItemSameComponents(menu.getCarried(), offer.getResult()), "Got " + menu.getCarried() + " for " + offer.getResult());
        menu.setCarried(ItemStack.EMPTY);
    }

    private static boolean money(ItemStack stack) {
        return stack.is(Items.EMERALD) || Wallet.isCoin(stack.getItem());
    }
}
