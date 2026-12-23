package cn.miststar.harness;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class Checksum {
    private Checksum() {}

    public static String sha256(Path file) throws IOException {
        try (InputStream input = Files.newInputStream(file)) {
            var digest = MessageDigest.getInstance("SHA-256");
            var buffer = new byte[1 << 16];
            for (int read = input.read(buffer); read >= 0; read = input.read(buffer)) digest.update(buffer, 0, read);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    /** Fails unless the downloaded file is the pinned one. */
    static Path require(Path file, String sha256) {
        try {
            String actual = sha256(file);
            if (!actual.equals(sha256)) throw new LaunchFailure(file.getFileName() + " has SHA-256 " + actual + ", pinned is " + sha256);
            return file;
        } catch (IOException error) {
            throw new LaunchFailure("Cannot read " + file, error);
        }
    }
}
