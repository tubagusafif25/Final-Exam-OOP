package livequiz.client.net;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import livequiz.common.Protocol;

/**
 * Finds liveQuiz servers on the local network by UDP broadcast (FR-03),
 * so players pick a server from a list instead of typing an IP address.
 */
public final class ServerDiscovery {

    /** One server that answered. */
    public record Found(String host, int port, String name) {
        public String address() {
            return host + ":" + port;
        }
    }

    private ServerDiscovery() {
    }

    /** Broadcasts and collects answers for {@code waitMs}. Never throws: an empty list means none found. */
    public static List<Found> search(int waitMs) {
        Map<String, Found> found = new LinkedHashMap<>();
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setBroadcast(true);
            byte[] request = Protocol.DISCOVERY_REQUEST.getBytes(StandardCharsets.UTF_8);
            for (InetAddress target : broadcastAddresses()) {
                try {
                    socket.send(new DatagramPacket(request, request.length, target, Protocol.DISCOVERY_PORT));
                } catch (IOException ignored) {
                    // Some interfaces refuse broadcast; the others may still work.
                }
            }
            long deadline = System.currentTimeMillis() + waitMs;
            byte[] buffer = new byte[256];
            while (true) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0) {
                    break;
                }
                socket.setSoTimeout((int) left);
                DatagramPacket reply = new DatagramPacket(buffer, buffer.length);
                try {
                    socket.receive(reply);
                } catch (SocketTimeoutException e) {
                    break;
                }
                Found server = parse(reply);
                if (server != null) {
                    found.putIfAbsent(server.address(), server);
                }
            }
        } catch (IOException e) {
            // No network: fall through with whatever was found.
        }
        return new ArrayList<>(found.values());
    }

    private static Found parse(DatagramPacket reply) {
        String text = new String(reply.getData(), 0, reply.getLength(), StandardCharsets.UTF_8).trim();
        String[] parts = text.split(" ", 3);
        if (parts.length < 2 || !Protocol.DISCOVERY_REPLY.equals(parts[0])) {
            return null;
        }
        try {
            int port = Integer.parseInt(parts[1]);
            String name = parts.length > 2 ? parts[2].replace('_', ' ') : reply.getAddress().getHostAddress();
            return new Found(reply.getAddress().getHostAddress(), port, name);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static List<InetAddress> broadcastAddresses() {
        List<InetAddress> targets = new ArrayList<>();
        try {
            targets.add(InetAddress.getByName("255.255.255.255"));
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp()) {
                    continue;
                }
                for (InterfaceAddress address : ni.getInterfaceAddresses()) {
                    if (address.getBroadcast() != null) {
                        targets.add(address.getBroadcast());
                    }
                }
            }
        } catch (IOException e) {
            // Keep whatever we have.
        }
        return targets;
    }
}
