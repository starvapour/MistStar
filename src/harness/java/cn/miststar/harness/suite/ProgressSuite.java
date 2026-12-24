package cn.miststar.harness.suite;

import cn.miststar.harness.Check;
import cn.miststar.harness.ClientSpec;
import cn.miststar.harness.GameClient;
import cn.miststar.harness.GameServer;
import cn.miststar.harness.Json;
import cn.miststar.harness.ServerSpec;
import cn.miststar.harness.Stage;
import cn.miststar.harness.Suite;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.function.DoublePredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** What a player has found out, read and arranged, and that it stays theirs. */
public final class ProgressSuite implements Suite {
    private static final int FLOOR = 199;
    private static final String MIST_STAR = "miststar:mist_star";
    private static final String SURVEY = "miststar:survey";
    private static final String MAIL = "miststar:mail";
    private static final List<String> KEPT = List.of(SURVEY, "miststar:recent_scans", MAIL);
    private static final String MERCHANT = "qiyue_forager";
    private static final String DIVER = "miststar:groundshield_wing_beast";
    private static final int INTRO_MESSAGES = 7;
    /** Numbers in a merchant menu. */
    private static final int PAYMENT = 0, GOODS = 2, SECOND_HOTBAR_SLOT = 31;

    @Override
    public String name() {
        return "progress";
    }

    @Override
    public void run(Stage stage) {
        try (var client = stage.start(ClientSpec.named("client"))) {
            var spec = ServerSpec.named("server");
            try (var server = stage.start(spec)) {
                play(stage, server, client);
                stage.test("restart_and_rejoin", () -> {
                    var before = kept(server, client.playerName());
                    client.leave();
                    server.stop();
                    try (var restarted = stage.start(spec)) {
                        client.join(restarted);
                        Check.equal(before, kept(restarted, client.playerName()), "progress after the restart");
                        requireReadMail(restarted, client);
                        client.leave();
                    }
                });
            }
        }
        keepPlayersApart(stage);
    }

    private static void play(Stage stage, GameServer server, GameClient client) {
        stage.test("first_letter", () -> {
            client.join(server);
            String name = client.playerName();
            server.await("the terminal every player starts with", "player", Json.object("name", name),
                    player -> player.getAsJsonObject().getAsJsonArray("inventory").asList().stream()
                            .anyMatch(item -> item.getAsJsonObject().get("id").getAsString().equals("miststar:pda")));
            awaitData(server, name, MAIL, "the first letter", mail -> mail.has("introSent"));
            Check.that(!data(server, name, SURVEY).has("xinglan"), "The sender is known before the letter is read");
            openMail(server, client);
            client.clickDrawn("mail.miststar.unread");
            awaitData(server, name, MAIL, "every message to be read",
                    mail -> mail.has("xinglanShown") && mail.get("xinglanShown").getAsInt() == INTRO_MESSAGES);
            awaitData(server, name, SURVEY, "the sender in the survey", survey -> survey.has("xinglan"));
            closeTerminal(client);
        });
        stage.test("scan_with_the_terminal", () -> {
            buildFloor(server, "minecraft:overworld");
            scan(server, client);
        });
        stage.test("trade_by_mail", () -> tradeByMail(server, client));
        stage.test("night_and_shell_awards", () -> earnAwards(server, client));
        stage.test("blocked_dive_award", () -> blockDive(server, client));
        stage.test("death_and_respawn", () -> {
            String name = client.playerName();
            var before = kept(server, name);
            server.command("kill " + name);
            client.click("deathScreen.respawn");
            client.awaitNoScreen();
            server.await("the player alive again", "player", Json.object("name", name),
                    player -> player.getAsJsonObject().get("health").getAsDouble() > 0);
            Check.equal(before, kept(server, name), "progress after death");
            requireReadMail(server, client);
        });
    }

    private static void keepPlayersApart(Stage stage) {
        try (var server = stage.start(ServerSpec.named("shared-server").inDevelopment())) {
            stage.test("players_kept_apart", () -> {
                var first = visit(stage, server, "Alice", client -> {
                    buildFloor(server, "minecraft:overworld");
                    scan(server, client);
                    buyInPerson(server, client);
                    return kept(server, "Alice");
                });
                var other = visit(stage, server, "Bob", client -> {
                    awaitData(server, "Bob", MAIL, "the first letter", mail -> mail.has("introSent"));
                    return kept(server, "Bob");
                });
                Check.that(first.get(SURVEY).getAsJsonObject().has("stonehide"), "Alice lost her scan: " + first);
                Check.that(!other.toString().contains("stonehide"), "Bob has the scan of Alice: " + other);
                Check.that(!other.toString().contains(MERCHANT), "Bob has the merchant of Alice: " + other);
                Check.equal(first, visit(stage, server, "Alice", client -> kept(server, "Alice")), "progress of Alice on her return");
            });
        }
    }

    private static <T> T visit(Stage stage, GameServer server, String username, Function<GameClient, T> stay) {
        try (var client = stage.start(ClientSpec.named("client-" + username.toLowerCase()).playing(username))) {
            client.join(server);
            Check.equal(username, client.playerName(), "username");
            var result = stay.apply(client);
            client.leave();
            return result;
        }
    }

    /** Scans an animal four blocks ahead by holding the mouse button in the scanner. */
    private static void scan(GameServer server, GameClient client) {
        String name = client.playerName();
        server.command("summon miststar:stonehide 4.5 " + (FLOOR + 1) + " 10.5 {NoAI:1b}");
        stand(server, client, "minecraft:overworld", 4.5, 16);
        hold(server, client, "miststar:pda");
        client.press("key.attack");
        client.hold("key.attack");
        awaitData(server, name, SURVEY, "the animal in the survey", survey -> survey.has("stonehide"));
        client.release("key.attack");
        client.press("key.use");
        var recent = server.observer().call("playerData", Json.object("name", name, "key", "miststar:recent_scans")).getAsJsonArray();
        Check.equal("stonehide", recent.get(0).getAsString(), "newest scan");
    }

    /** Buys from a merchant of the highest tier with a single offer, which has the merchant write a letter. */
    private static void buyInPerson(GameServer server, GameClient client) {
        String name = client.playerName();
        server.command("summon miststar:" + MERCHANT + " 10.5 " + (FLOOR + 1) + " 8.5 {NoAI:1b,DeathLootTable:\"minecraft:empty\",Xp:250,Unlocked:5,TradeBranch:1,Offers:{Recipes:["
                + "{buy:{id:\"miststar:white_coin\",count:3},sell:{id:\"minecraft:paper\",count:8},maxUses:12}]}}");
        stand(server, client, "minecraft:overworld", 10.5, 15);
        pocketCoins(server, client);
        client.press("key.use");
        buy(client);
        awaitData(server, name, MAIL, "the merchant's letter", mail -> shop(mail) != null);
        leaveShop(server, client);
    }

    private static void tradeByMail(GameServer server, GameClient client) {
        String name = client.playerName();
        buyInPerson(server, client);
        server.command("kill @e[type=miststar:" + MERCHANT + "]");
        pocketCoins(server, client);
        openMail(server, client);
        client.clickDrawn("mail.miststar.merchant.unread");
        awaitData(server, name, MAIL, "the letter to be read", mail -> shop(mail).has("Read"));
        client.clickDrawn("mail.miststar.merchant.open");
        buy(client);
        awaitData(server, name, MAIL, "the remote purchase", mail -> shop(mail).getAsJsonObject("Offers").getAsJsonArray("Recipes")
                .get(0).getAsJsonObject().get("uses") instanceof JsonElement uses && uses.getAsInt() == 1);
        awaitAward(server, name, "remote_market");
        leaveShop(server, client);
    }

    /** Kills a night hunter that is after the player, and an armoured animal with the enchantment against shells. */
    private static void earnAwards(GameServer server, GameClient client) {
        String name = client.playerName();
        buildFloor(server, MIST_STAR);
        server.command("time set midnight");
        stand(server, client, MIST_STAR, 4.5, 0);
        server.command("effect give " + name + " minecraft:resistance 120 3");
        server.command("execute in " + MIST_STAR + " run summon miststar:white_ridge 4.5 " + (FLOOR + 1) + " 11.5 {Tags:[\"hunter\"]}");
        double health = server.player(name).get("health").getAsDouble();
        server.await("the hunter's first bite", "player", Json.object("name", name),
                player -> player.getAsJsonObject().get("health").getAsDouble() < health);
        server.command("damage @e[tag=hunter,limit=1] 100000 minecraft:player_attack by " + name);
        awaitAward(server, name, "night_vigil");

        server.command("item replace entity " + name + " weapon.mainhand with minecraft:iron_sword[minecraft:enchantments={levels:{\"miststar:shell_breaker\":1}}]");
        server.command("execute in " + MIST_STAR + " run summon miststar:stonehide 4.5 " + (FLOOR + 1) + " 10.5 {NoAI:1b,Tags:[\"armoured\"]}");
        server.command("damage @e[tag=armoured,limit=1] 100000 minecraft:player_attack by " + name);
        awaitAward(server, name, "shell_crack");
    }

    /** Holds up a shield until a bird has dived into it and dropped to the ground, then kills the bird. */
    private static void blockDive(GameServer server, GameClient client) {
        String name = client.playerName();
        stand(server, client, MIST_STAR, 4.5, 0);
        server.command("effect give " + name + " minecraft:resistance 120 3");
        hold(server, client, "minecraft:shield");
        client.hold("key.use");
        server.command("execute in " + MIST_STAR + " run summon " + DIVER + " 4.5 " + (FLOOR + 1) + " 10.5 {Tags:[\"diver\"]}");
        awaitDiver(server, "the bird circling above the player", height -> height > 7);
        awaitDiver(server, "the bird on the ground after its dive", height -> height < 1.5);
        client.release("key.use");
        server.command("damage @e[tag=diver,limit=1] 100000 minecraft:player_attack by " + name);
        awaitAward(server, name, "wing_breaker");
    }

    /** Waits until the height of the bird above the floor meets the condition. */
    private static void awaitDiver(GameServer server, String what, DoublePredicate condition) {
        server.await(what, "entities", Json.object("dimension", MIST_STAR, "type", DIVER, "x", 4, "y", FLOOR, "z", 6, "radius", 24),
                birds -> birds.getAsJsonArray().asList().stream()
                        .anyMatch(bird -> condition.test(bird.getAsJsonObject().get("y").getAsDouble() - FLOOR)));
    }

    /** Pays with the coins in the second hotbar slot and takes the goods. */
    private static void buy(GameClient client) {
        client.awaitScreen("MerchantScreen");
        client.clickSlot(SECOND_HOTBAR_SLOT, 0);
        client.clickSlot(PAYMENT, 0);
        client.clickSlot(GOODS, 0);
    }

    /** Closes the shop after one deal and checks what it cost and brought. */
    private static void leaveShop(GameServer server, GameClient client) {
        client.press("key.keyboard.escape");
        client.awaitNoScreen();
        server.await("three coins fewer and eight sheets of paper", "player", Json.object("name", client.playerName()),
                player -> carried(player, "miststar:white_coin") == 61 && carried(player, "minecraft:paper") == 8);
    }

    private static int carried(JsonElement player, String item) {
        return player.getAsJsonObject().getAsJsonArray("inventory").asList().stream().map(JsonElement::getAsJsonObject)
                .filter(stack -> stack.get("id").getAsString().equals(item)).mapToInt(stack -> stack.get("count").getAsInt()).sum();
    }

    /** Leaves the player with the terminal in hand and coins next to it. */
    private static void pocketCoins(GameServer server, GameClient client) {
        String name = client.playerName();
        server.command("clear " + name);
        server.command("item replace entity " + name + " hotbar.1 with miststar:white_coin 64");
        hold(server, client, "miststar:pda");
    }

    private static void openMail(GameServer server, GameClient client) {
        hold(server, client, "miststar:pda");
        client.press("key.use");
        client.clickTexture("miststar:textures/gui/pda_mail.png");
    }

    private static void closeTerminal(GameClient client) {
        client.press("key.inventory");
        client.awaitNoScreen();
    }

    /** The client got the state of the mail back if it shows the letter as read. */
    private static void requireReadMail(GameServer server, GameClient client) {
        openMail(server, client);
        client.clickDrawn("mail.miststar.read");
        closeTerminal(client);
    }

    private static void hold(GameServer server, GameClient client, String item) {
        server.command("item replace entity " + client.playerName() + " weapon.mainhand with " + item);
        client.await(item + " in hand", "world", Json.object(), world -> world.getAsJsonObject().get("mainHand").getAsString().equals(item));
    }

    private static void buildFloor(GameServer server, String dimension) {
        server.command("execute in " + dimension + " run forceload add 0 0");
        server.command("execute in " + dimension + " run fill 0 " + FLOOR + " 0 15 " + FLOOR + " 15 minecraft:grass_block");
    }

    /** Puts the player on the floor, looking south. */
    private static void stand(GameServer server, GameClient client, String dimension, double x, int pitch) {
        String name = client.playerName();
        server.command("execute in " + dimension + " run tp " + name + " " + x + " " + (FLOOR + 1) + " 6.5 0 " + pitch);
        client.await("the player at its place in " + dimension, "world", Json.object(), world -> {
            var player = world.getAsJsonObject();
            return player.get("dimension").getAsString().equals(dimension) && Math.abs(player.get("x").getAsDouble() - x) < 0.1
                    && Math.abs(player.get("y").getAsDouble() - FLOOR - 1) < 0.1 && Math.abs(player.get("xRot").getAsDouble() - pitch) < 0.1;
        });
        client.awaitNoScreen();
    }

    private static Map<String, JsonElement> kept(GameServer server, String name) {
        return KEPT.stream().collect(Collectors.toMap(Function.identity(),
                key -> server.observer().call("playerData", Json.object("name", name, "key", key))));
    }

    private static JsonObject data(GameServer server, String name, String key) {
        return server.observer().call("playerData", Json.object("name", name, "key", key)).getAsJsonObject();
    }

    private static void awaitData(GameServer server, String name, String key, String what, Predicate<JsonObject> condition) {
        server.await(what, "playerData", Json.object("name", name, "key", key),
                value -> value.isJsonObject() && condition.test(value.getAsJsonObject()));
    }

    private static JsonObject shop(JsonObject mail) {
        return mail.has("MerchantContacts") ? mail.getAsJsonObject("MerchantContacts").getAsJsonObject(MERCHANT) : null;
    }

    private static void awaitAward(GameServer server, String name, String award) {
        server.await("the advancement " + award, "count",
                Json.object("selector", "@a[name=" + name + ",advancements={miststar:field/" + award + "=true}]"), count -> count.getAsInt() == 1);
    }
}
