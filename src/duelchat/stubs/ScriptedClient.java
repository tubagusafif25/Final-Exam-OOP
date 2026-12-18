package duelchat.stubs;

import duelchat.common.LineCodec;
import duelchat.common.LineProtocol;
import duelchat.common.Message;
import duelchat.common.Protocol;
import duelchat.common.ProtocolException;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Scripted test client — the "A" half of the interface test pair.
 *
 * <p>It drives the real server through a scripted conversation and prints every
 * frame it receives, which turns the report's test cases into something
 * executable. Run the server first, then:</p>
 *
 * <pre>java duelchat.stubs.ScriptedClient [host] [port]</pre>
 *
 * <p>Steps:</p>
 * <ul>
 *   <li>{@code SEND <frame>} – encodes a well-formed frame through the real codec;</li>
 *   <li>{@code RAW <line>} – writes bytes verbatim, used to provoke protocol
 *       errors the encoder itself would refuse to build;</li>
 *   <li>{@code SLEEP <ms>} – waits for asynchronous replies;</li>
 *   <li>{@code QUIT} – closes the socket.</li>
 * </ul>
 */
public final class ScriptedClient {

    private static final String[] SCRIPT = {
            // TC-01 registration + auto login
            "SEND REGISTER|alice|secret123",
            "SLEEP 250",
            // TC-02 duplicate username
            "RAW REGISTER|alice|secret123",
            // TC-03 wrong password (indistinguishable from unknown user)
            "RAW LOGIN|alice|wrongpassword",
            // TC-04 login while already authenticated
            "SEND LOGIN|alice|secret123",
            // TC-05 ordinary chat
            "SEND CHAT|hello everyone",
            // TC-06 delimiter / newline escaping round-trip
            "SEND CHAT|escapes \\p stay a pipe and \\n stay a newline",
            "SLEEP 250",
            // TC-07 roster + heartbeat
            "SEND USER_LIST",
            "SEND PING",
            // TC-08 game command outside a game
            "SEND MOVE|0|0",
            // TC-09 unknown command
            "RAW BOGUS|command",
            // TC-10 wrong arity
            "RAW LOGIN|alice",
            // TC-11 empty command code
            "RAW |login|with|empty|code",
            // TC-12 frame longer than the reader limit (8192 chars) -> ERR + resync
            "RAW CHAT|" + "x".repeat(9000),
            "SLEEP 300",
            // TC-13 clean logout
            "SEND LOGOUT",
            "SLEEP 300",
            "QUIT"
    };

    private ScriptedClient() {
    }

    public static void main(String[] args) throws Exception {
        String host = args.length >= 1 ? args[0] : "127.0.0.1";
        int port = args.length >= 2 ? Integer.parseInt(args[1]) : 50252;

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 5000);
            Protocol protocol = new LineProtocol(socket);
            OutputStream rawOut = socket.getOutputStream();

            Thread reader = new Thread(() -> {
                try {
                    while (true) {
                        System.out.println("   <- " + protocol.read());
                    }
                } catch (ProtocolException e) {
                    System.out.println("   <- PROTOCOL ERROR: " + e.getMessage());
                } catch (IOException e) {
                    System.out.println("   <- connection closed (" + e.getMessage() + ")");
                }
            }, "scripted-reader");
            reader.setDaemon(true);
            reader.start();

            for (String step : SCRIPT) {
                int splitAt = step.indexOf(' ');
                String verb = splitAt < 0 ? step : step.substring(0, splitAt);
                String payload = splitAt < 0 ? "" : step.substring(splitAt + 1);

                switch (verb) {
                    case "SEND": {
                        Message message = LineCodec.decode(payload);
                        System.out.println("   -> " + message);
                        protocol.write(message);
                        break;
                    }
                    case "RAW":
                        System.out.println("   -> (raw) " + payload);
                        rawOut.write((payload + "\n").getBytes(StandardCharsets.UTF_8));
                        rawOut.flush();
                        break;
                    case "SLEEP":
                        Thread.sleep(Long.parseLong(payload));
                        break;
                    case "QUIT":
                        return;
                    default:
                        throw new IllegalStateException("Unknown step: " + step);
                }
            }
        }
    }
}
