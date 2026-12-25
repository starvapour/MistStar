package cn.miststar.harness;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;

/** One game client at a time on this machine. The operating system drops the lock when its holder dies. */
final class ClientLock implements AutoCloseable {
    private static final Duration POLL = Duration.ofSeconds(1);

    private final FileChannel channel;
    private final FileLock lock;

    private ClientLock(FileChannel channel, FileLock lock) {
        this.channel = channel;
        this.lock = lock;
    }

    static ClientLock acquire(Path directory, String holder, Duration limit) {
        var holderFile = directory.resolve("client.lock.holder");
        var deadline = Instant.now().plus(limit);
        try {
            Files.createDirectories(directory);
            var channel = FileChannel.open(directory.resolve("client.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            boolean announced = false;
            while (true) {
                boolean late = Instant.now().isAfter(deadline);
                var lock = late ? null : channel.tryLock();
                if (lock != null) {
                    Files.writeString(holderFile, holder);
                    return new ClientLock(channel, lock);
                }
                String current = Files.exists(holderFile) ? Files.readString(holderFile) : "an unnamed run";
                if (late) {
                    channel.close();
                    throw new RunFailure("Waited " + limit.toMinutes() + " minutes for the game client lock, held by " + current);
                }
                if (!announced) System.out.println("Waiting for the game client lock, held by " + current);
                announced = true;
                Thread.sleep(POLL);
            }
        } catch (IOException error) {
            throw new RunFailure("Cannot take the game client lock in " + directory, error);
        } catch (InterruptedException interrupted) {
            throw new RunFailure("Interrupted while waiting for the game client lock", interrupted);
        }
    }

    /** Waits past one poll, so that a run taking the lock suite by suite lets a queued one in between. */
    @Override
    public void close() {
        try {
            lock.release();
            channel.close();
            Thread.sleep(POLL.multipliedBy(2));
        } catch (IOException error) {
            throw new RunFailure("Cannot release the game client lock", error);
        } catch (InterruptedException interrupted) {
            throw new RunFailure("Interrupted after releasing the game client lock", interrupted);
        }
    }
}
