package cn.miststar;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import org.apache.commons.io.FileUtils;

/** What a reset does to the files of a world, on a made-up world directory. */
@GameTestHolder("miststar")
public final class StarResetGameTests {
    @FunctionalInterface
    private interface FileTest {
        void run(GameTestHelper helper, Path world) throws IOException;
    }

    private StarResetGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> reset() {
        return List.of(
                test("star_reset_backs_up", StarResetGameTests::backsUp),
                test("star_reset_leaves_a_broken_world_alone", StarResetGameTests::leavesABrokenWorldAlone));
    }

    private static TestFunction test(String name, FileTest body) {
        return new TestFunction("travel", "travel." + name, "miststar:gametest/empty", Rotation.NONE, 100, 0, true, helper -> {
            try {
                var world = Files.createTempDirectory("miststar-reset").toRealPath();
                try {
                    body.run(helper, world);
                } finally {
                    FileUtils.deleteDirectory(world.toFile());
                }
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
            helper.succeed();
        });
    }

    private static void backsUp(GameTestHelper helper, Path world) throws IOException {
        String player = UUID.randomUUID() + ".json";
        var chunks = write(world.resolve("dimensions/miststar/mist_star/region/r.0.0.mca"), "chunks");
        var moon = write(world.resolve("dimensions/miststar/shuanglin/region/r.0.0.mca"), "chunks");
        var progress = write(world.resolve("advancements").resolve(player),
                "{\"miststar:field/echo\":{},\"minecraft:story/root\":{},\"DataVersion\":3955}");
        StarReset.queue(world);
        helper.assertFalse(queuesAgain(world), "A second reset was queued");
        var backup = StarReset.apply(world);
        helper.assertTrue(Files.notExists(chunks), "The chunks are still there");
        helper.assertTrue(Files.exists(moon), "A moon was reset too");
        helper.assertTrue(Files.readString(backup.resolve("mist_star/region/r.0.0.mca")).equals("chunks"), "The chunks were not backed up");
        helper.assertValueEqual(JsonParser.parseString(Files.readString(progress)).getAsJsonObject().keySet(),
                Set.of("minecraft:story/root", "DataVersion"), "advancements left");
        helper.assertTrue(Files.readString(backup.resolve("advancements").resolve(player)).contains("miststar:field/echo"),
                "The advancements were not backed up");
        helper.assertTrue(StarReset.apply(world) == null, "The reset ran again");
    }

    private static void leavesABrokenWorldAlone(GameTestHelper helper, Path world) throws IOException {
        var chunks = write(world.resolve("dimensions/miststar/mist_star/region/r.0.0.mca"), "chunks");
        write(world.resolve("advancements").resolve(UUID.randomUUID() + ".json"), "{ broken");
        StarReset.queue(world);
        helper.assertTrue(isRefused(world), "The reset went on over an unreadable file");
        helper.assertTrue(Files.exists(chunks), "The chunks are gone although the reset failed");
    }

    private static boolean queuesAgain(Path world) throws IOException {
        try {
            StarReset.queue(world);
            return true;
        } catch (FileAlreadyExistsException queued) {
            return false;
        }
    }

    private static boolean isRefused(Path world) throws IOException {
        try {
            StarReset.apply(world);
            return false;
        } catch (JsonParseException unreadable) {
            return true;
        }
    }

    private static Path write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        return Files.writeString(file, text);
    }
}
