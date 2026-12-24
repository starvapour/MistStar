package cn.miststar;

import static cn.miststar.ProgressPlayers.stack;
import static cn.miststar.ProgressPlayers.with;

import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** When each letter is sent, and how reading it is recorded. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class ProgressMailGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final String UNNAMED = "mail.miststar.sender.mystery";
    private static final String XINGLAN = "mail.miststar.sender.xinglan";

    private static final ResourceKey<Level> SHUANGLIN = dimension("shuanglin"), GANGLI = dimension("gangli"), QINGSHANG = dimension("qingshang");

    private ProgressMailGameTests() {}

    private static ResourceKey<Level> dimension(String name) {
        return ResourceKey.create(Registries.DIMENSION, Cocoon.id(name));
    }

    @GameTest(template = EMPTY)
    public static void introLetterNeedsTheTerminal(GameTestHelper helper) {
        with(helper, player -> {
            helper.assertFalse(StarMail.checkIntro(player), "The letter came without a terminal");
            player.getInventory().add(stack("pda"));
            helper.assertTrue(StarMail.checkIntro(player), "The letter did not come with the terminal");
            helper.assertFalse(StarMail.checkIntro(player), "The letter came twice");
            helper.assertValueEqual(StarMail.readState(player).xinglan().messages().size(), 7, "messages of the first letter");
        });
    }

    @GameTest(template = EMPTY)
    public static void introLetterIsReadInOrder(GameTestHelper helper) {
        with(helper, player -> {
            player.getInventory().add(stack("pda"));
            StarMail.checkIntro(player);
            StarMail.readXinglan(player, 2);
            helper.assertValueEqual(shown(player), 0, "messages read after a skip");
            for (int count = 1; count <= 6; count++) StarMail.readXinglan(player, count);
            StarMail.readXinglan(player, 6);
            helper.assertValueEqual(shown(player), 6, "messages read");
            helper.assertFalse(StarMail.readState(player).revealed(), "The name was given before the last message");
            helper.assertFalse(Survey.known(player).contains("xinglan"), "The sender is in the survey before the last message");
            StarMail.readXinglan(player, 7);
            helper.assertTrue(StarMail.readState(player).revealed(), "The last message did not give the name");
            helper.assertTrue(Survey.known(player).contains("xinglan"), "The sender is not in the survey");
            StarMail.readXinglan(player, 8);
            helper.assertValueEqual(shown(player), 7, "messages read past the end");
        });
    }

    private static int shown(ServerPlayer player) {
        return StarMail.readState(player).xinglan().shown();
    }

    @GameTest(template = EMPTY)
    public static void battleLettersCanComeFirst(GameTestHelper helper) {
        with(helper, player -> {
            helper.assertTrue(StarMail.xinglanBattle(player, false), "No letter after a defeat");
            helper.assertFalse(StarMail.xinglanBattle(player, false), "A second letter after a defeat");
            helper.assertValueEqual(senders(player), List.of(UNNAMED), "senders before the first letter");
            player.getInventory().add(stack("pda"));
            StarMail.checkIntro(player);
            helper.assertTrue(StarMail.xinglanBattle(player, true), "No letter after a victory");
            helper.assertFalse(StarMail.xinglanBattle(player, true), "A second letter after a victory");
            helper.assertValueEqual(StarMail.readState(player).xinglan().order(), List.of("xinglan_defeat", "intro", "xinglan_victory"), "order of the letters");
            helper.assertValueEqual(senders(player).getFirst(), UNNAMED, "sender of the letter before the first one");
            helper.assertValueEqual(senders(player).getLast(), XINGLAN, "sender of the letter after the first one");
        });
    }

    private static List<String> senders(ServerPlayer player) {
        return StarMail.readState(player).xinglan().messages().stream().map(StarMail.Message::senderKey).toList();
    }

    @GameTest(template = EMPTY)
    public static void ringComesWithTheThirdMoon(GameTestHelper helper) {
        with(helper, player -> {
            StarMail.recordDimension(player, SHUANGLIN);
            StarMail.recordDimension(player, SHUANGLIN);
            StarMail.recordDimension(player, GANGLI);
            helper.assertFalse(StarMail.readState(player).celestialSent(), "The letter came before the third moon");
            helper.assertFalse(StarMail.giveRing(player), "The ring could be claimed without the letter");
            helper.assertTrue(StarMail.recordDimension(player, QINGSHANG), "The third moon brought no letter");
            helper.assertValueEqual(StarMail.readState(player).xinglan().messages().size(), 4, "messages of the letter");
            helper.assertTrue(StarMail.giveRing(player), "The ring could not be claimed");
            helper.assertTrue(player.getInventory().contains(stack(RiftRing.ID)), "The ring is not in the inventory");
        });
    }

    @GameTest(template = EMPTY)
    public static void figurineLettersFollowTheAlbum(GameTestHelper helper) {
        with(helper, player -> {
            helper.assertFalse(StarMail.albumMilestones(player, 9), "Nine figurines brought a letter");
            helper.assertTrue(StarMail.firstFigurine(player), "The first figurine brought no letter");
            helper.assertFalse(StarMail.firstFigurine(player), "The first figurine brought two letters");
            helper.assertValueEqual(artist(player).messages().size(), 4, "messages after the first figurine");
            helper.assertTrue(StarMail.albumMilestones(player, 10), "Ten figurines brought no letter");
            helper.assertValueEqual(artist(player).messages().size(), 6, "messages after ten figurines");
            IntStream.rangeClosed(1, 4).forEach(count -> StarMail.readArtist(player, count));
            helper.assertFalse(artist(player).identified(), "The artist is named before the second letter is read");
            StarMail.readArtist(player, 5);
            helper.assertTrue(artist(player).identified(), "The second letter does not name the artist");
            helper.assertTrue(Survey.known(player).contains("daoxue"), "The artist is not in the survey");
            helper.assertTrue(StarMail.albumMilestones(player, 100), "A hundred figurines brought no letter");
            helper.assertValueEqual(artist(player).messages().size(), 8, "messages after a hundred figurines");
            helper.assertTrue(StarMail.completeAlbum(player), "The whole album brought no letter");
            helper.assertValueEqual(artist(player).messages().size(), 11, "messages after the whole album");
        });
    }

    private static StarMail.Artist artist(ServerPlayer player) {
        return StarMail.readState(player).artist();
    }

    @GameTest(template = EMPTY)
    public static void changmingWritesAfterTheScans(GameTestHelper helper) {
        with(helper, player -> {
            Survey.complete(player, "stonehide");
            helper.assertValueEqual(StarMail.readState(player).changming().count(), 0, "messages after another scan");
            Survey.complete(player, NeuralTree.ID);
            helper.assertValueEqual(StarMail.readState(player).changming().count(), 5, "messages after the first scan");
            Survey.complete(player, NeuralTree.ID);
            helper.assertValueEqual(StarMail.readState(player).changming().count(), 5, "messages after the same scan");
            Survey.complete(player, ColdflameMistbird.ID);
            helper.assertValueEqual(StarMail.readState(player).changming().count(), 7, "messages after both scans");
            IntStream.rangeClosed(1, 3).forEach(count -> StarMail.readChangming(player, count));
            helper.assertFalse(StarMail.readState(player).changming().identified(), "The sender is named too early");
            StarMail.readChangming(player, 4);
            helper.assertTrue(StarMail.readState(player).changming().identified(), "The fourth message does not name the sender");
        });
    }

    @GameTest(template = EMPTY)
    public static void xiaojiFollowsTheJourney(GameTestHelper helper) {
        with(helper, player -> {
            helper.assertFalse(StarMail.scanXiaojiRival(player, PinnacleBird.ID), "A rival brought a letter before the first journey");
            StarMail.recordDimension(player, SHUANGLIN);
            StarMail.recordDimension(player, Cocoon.KEY);
            StarMail.visitCloudVault(player);
            StarMail.visitCloudVault(player);
            helper.assertTrue(StarMail.scanXiaojiRival(player, PinnacleBird.ID), "A rival brought no letter");
            helper.assertFalse(StarMail.scanXiaojiRival(player, SkyConeSnail.ID), "A second rival brought another letter");
            var letters = StarMail.readState(player).xiaoji();
            helper.assertValueEqual(letters.order(), List.of("space_first", "cocoon_after_space", "cloud_after_cocoon", "rival"), "letters");
            helper.assertValueEqual(letters.messages().size(), 13, "messages");
        });
    }

    @GameTest(template = EMPTY)
    public static void fengyuGivesTheNameInTheFourthMessage(GameTestHelper helper) {
        with(helper, player -> {
            StarMail.readFengyu(player, 1);
            helper.assertFalse(StarMail.readState(player).fengyu().active(), "A letter that was never sent is being read");
            StarMail.sendFengyu(player);
            IntStream.rangeClosed(1, 3).forEach(count -> StarMail.readFengyu(player, count));
            helper.assertFalse(StarMail.readState(player).fengyu().identified(), "The sender is named too early");
            StarMail.readFengyu(player, 4);
            helper.assertTrue(StarMail.readState(player).fengyu().identified(), "The fourth message does not name the sender");
        });
    }

    @GameTest(template = EMPTY)
    public static void mailStateSurvivesItsCodec(GameTestHelper helper) {
        var state = new StarMail.State(
                new StarMail.Xinglan(List.of("intro", "xinglan_victory"), List.of("intro time", "victory time"), 7),
                new StarMail.Artist("first time", "ten time", "hundred time", "album time", 5),
                new StarMail.Changming("scan time", "both time", 6, "after time", 2, "figure time", 4),
                new StarMail.Xiaoji(List.of("space_first", "rival"), List.of("space time", "rival time"), 3),
                new StarMail.Fengyu("book time", 1));
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        state.encode(buffer);
        helper.assertValueEqual(StarMail.State.decode(buffer), state, "decoded state");
        helper.assertValueEqual(buffer.readableBytes(), 0, "bytes left over");
        helper.succeed();
    }
}
