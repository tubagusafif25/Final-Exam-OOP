package livequiz.net;

import java.io.IOException;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import livequiz.common.LineChannel;
import livequiz.common.Message;
import livequiz.common.MessageType;
import livequiz.common.ProtocolException;

/**
 * A minimal scripted client for integration tests: real socket, real {@link LineChannel},
 * and a queue of what arrived so a test can wait for one message type.
 */
final class TestClient implements AutoCloseable {

    private final LineChannel channel;
    private final Socket socket;
    private final BlockingQueue<Message> inbox = new LinkedBlockingQueue<>();
    private final List<Message> seen = new ArrayList<>();
    volatile String closedReason;

    TestClient(int port, String role) throws IOException {
        socket = new Socket("127.0.0.1", port);
        channel = new LineChannel(socket, "test-" + role);
        channel.start(new LineChannel.Listener() {
            @Override
            public void onMessage(LineChannel c, Message m) {
                inbox.add(m);
            }

            @Override
            public void onBadLine(LineChannel c, ProtocolException p) {
            }

            @Override
            public void onClosed(LineChannel c, String reason) {
                closedReason = reason;
            }
        });
        send(Message.of(MessageType.HELLO).with("role", role).with("version", "test"));
        await(MessageType.WELCOME);
    }

    void send(Message m) {
        channel.send(m);
    }

    /** Raw access, for sending lines that are not valid messages. */
    void sendRaw(String line) throws IOException {
        socket.getOutputStream().write((line + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        socket.getOutputStream().flush();
    }

    /** Waits up to 5 s for a message of this type, skipping others. */
    Message await(MessageType type) {
        return await(type, 5_000);
    }

    Message await(MessageType type, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        synchronized (seen) {
            for (int i = 0; i < seen.size(); i++) {
                if (seen.get(i).type() == type) {
                    return seen.remove(i);
                }
            }
        }
        try {
            while (true) {
                long left = deadline - System.currentTimeMillis();
                Message m = left <= 0 ? null : inbox.poll(left, TimeUnit.MILLISECONDS);
                if (m == null) {
                    throw new AssertionError("No " + type + " within " + timeoutMs + " ms");
                }
                if (m.type() == type) {
                    return m;
                }
                synchronized (seen) {
                    seen.add(m);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted");
        }
    }

    /** Cuts the connection without saying goodbye, like a crashed client or a pulled cable. */
    void crash() throws IOException {
        socket.setSoLinger(true, 0);
        socket.close();
    }

    @Override
    public void close() {
        channel.close("test done");
    }
}
