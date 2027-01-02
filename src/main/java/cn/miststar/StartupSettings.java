package cn.miststar;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class StartupSettings {
    static boolean adminFeatherEnabled(Path configDirectory) {
        // 在注册事件之前读取开关以便正式环境跳过未启用的全视者之羽
        var path = configDirectory.resolve("miststar-startup.properties");
        try {
            if (Files.notExists(path)) Files.writeString(path, "enableAdminFeather=true\n");
            var config = new java.util.Properties();
            try (var reader = Files.newBufferedReader(path)) {
                config.load(reader);
            }
            return Boolean.parseBoolean(config.getProperty("enableAdminFeather","true"));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
