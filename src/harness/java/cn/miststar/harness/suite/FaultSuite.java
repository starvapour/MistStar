package cn.miststar.harness.suite;

import cn.miststar.harness.Check;
import cn.miststar.harness.ClientSpec;
import cn.miststar.harness.ServerSpec;
import cn.miststar.harness.Stage;
import cn.miststar.harness.Suite;
import cn.miststar.harness.agent.GameAgent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Suites that must fail. They prove that a run goes red, ends in time and leaves nothing behind. */
public record FaultSuite(String name, Consumer<Stage> body) implements Suite {
    public static List<Suite> all() {
        return List.of(
                new FaultSuite("fault_assertion", FaultSuite::failAssertion),
                new FaultSuite("fault_empty", stage -> {}),
                new FaultSuite("fault_missing", FaultSuite::swapCase),
                new FaultSuite("fault_client_killed", FaultSuite::killClient),
                new FaultSuite("fault_server_exit", FaultSuite::startServerOnTakenPort),
                new FaultSuite("fault_server_hang", FaultSuite::freezeServer));
    }

    @Override
    public void run(Stage stage) {
        body.accept(stage);
    }

    private static void failAssertion(Stage stage) {
        try (var server = stage.start(ServerSpec.named("server"))) {
            stage.test("bedrock_is_air", () -> Check.equal("minecraft:air", server.block(0, -64, 0), "bottom block"));
        }
    }

    private static void swapCase(Stage stage) {
        stage.test("first", () -> {});
        stage.test("not_listed", () -> {});
    }

    private static void killClient(Stage stage) {
        try (var server = stage.start(ServerSpec.named("server")); var client = stage.start(ClientSpec.named("client"))) {
            stage.test("client_survives", () -> {
                client.join(server);
                var game = ProcessHandle.of(client.driver().pid()).orElseThrow();
                game.destroyForcibly();
                game.onExit().get(60, TimeUnit.SECONDS);
                client.world();
            });
        }
    }

    private static void startServerOnTakenPort(Stage stage) {
        try (var taken = new ServerSocket(0, 1, InetAddress.getByName(GameAgent.HOST));
                var server = stage.start(ServerSpec.named("server"), taken.getLocalPort())) {
            stage.test("server_is_up", () -> server.block(0, -64, 0));
        } catch (IOException error) {
            throw new UncheckedIOException("Cannot take a port", error);
        }
    }

    private static void freezeServer(Stage stage) {
        try (var server = stage.start(ServerSpec.named("server"))) {
            stage.test("server_answers", () -> {
                freeze(server.pid());
                server.block(0, -64, 0);
            });
        }
    }

    private static void freeze(long pid) throws IOException, InterruptedException {
        int code = new ProcessBuilder("kill", "-STOP", Long.toString(pid)).inheritIO().start().waitFor();
        Check.equal(0, code, "exit code of kill -STOP");
    }
}
