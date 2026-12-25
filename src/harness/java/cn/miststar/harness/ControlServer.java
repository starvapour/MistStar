package cn.miststar.harness;

import cn.miststar.harness.agent.GameAgent;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

/** Accepts the control connections of the games this run starts. */
final class ControlServer implements AutoCloseable {
    private static final int POLL_MILLISECONDS = 500;

    private final ServerSocket socket;

    ControlServer() {
        try {
            socket = new ServerSocket(0, 16, InetAddress.getByName(GameAgent.HOST));
        } catch (IOException error) {
            throw new RunFailure("Cannot open the control port", error);
        }
    }

    int port() {
        return socket.getLocalPort();
    }

    RemoteGame accept(GameProcess process, Instant deadline) {
        for (int left = left(deadline); left > 0; left = left(deadline)) {
            if (!process.alive()) throw new LaunchFailure(process.name() + " " + process.exit() + " before it was ready");
            try {
                socket.setSoTimeout(Math.min(POLL_MILLISECONDS, left));
                return greet(process, socket.accept(), deadline);
            } catch (SocketTimeoutException waiting) {
                continue;
            } catch (IOException error) {
                throw new RunFailure("Cannot accept " + process.name(), error);
            }
        }
        throw new LaunchFailure(process.name() + " was not ready within " + Limits.START.toSeconds() + " s");
    }

    private static RemoteGame greet(GameProcess process, Socket connection, Instant deadline) {
        try {
            connection.setSoTimeout(Math.max(1, left(deadline)));
            var input = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
            String line = input.readLine();
            if (line == null) throw new RunFailure(process.name() + " closed its connection without a word");
            var hello = JsonParser.parseString(line).getAsJsonObject();
            String instance = hello.get("instance").getAsString();
            if (!instance.equals(process.name()))
                throw new RunFailure("Expected " + process.name() + " to connect, but " + instance + " did");
            return new RemoteGame(process, connection, input, hello.get("pid").getAsLong());
        } catch (IOException | RuntimeException failure) {
            try {
                connection.close();
            } catch (IOException error) {
                failure.addSuppressed(error);
            }
            if (failure instanceof RunFailure known) throw known;
            throw new RunFailure(process.name() + " connected but did not introduce itself: " + failure, failure);
        }
    }

    private static int left(Instant deadline) {
        return (int) Duration.between(Instant.now(), deadline).toMillis();
    }

    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException error) {
            throw new RunFailure("Cannot close the control port", error);
        }
    }
}
