package livequiz.server;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;

import livequiz.common.Log;
import livequiz.common.Protocol;

/**
 * Answers UDP broadcasts from clients looking for a server on the LAN (FR-03),
 * so players never have to type an IP address. If the UDP port is taken, the
 * server still runs; players can then enter the address by hand.
 */
public final class DiscoveryResponder implements AutoCloseable {

    private final int tcpPort;
    private final String serverName;
    private DatagramSocket socket;

    public DiscoveryResponder(int tcpPort, String serverName) {
        this.tcpPort = tcpPort;
        this.serverName = serverName;
    }

    public void start() {
        try {
            socket = new DatagramSocket(Protocol.DISCOVERY_PORT);
            socket.setBroadcast(true);
        } catch (SocketException e) {
            Log.warn("discovery", "UDP port " + Protocol.DISCOVERY_PORT + " unavailable (" + e.getMessage()
                    + "). Players can still connect by IP address.");
            return;
        }
        Thread thread = new Thread(this::loop, "discovery");
        thread.setDaemon(true);
        thread.start();
        Log.info("discovery", "answering LAN discovery on UDP port " + Protocol.DISCOVERY_PORT);
    }

    private void loop() {
        byte[] buffer = new byte[256];
        while (!socket.isClosed()) {
            try {
                DatagramPacket request = new DatagramPacket(buffer, buffer.length);
                socket.receive(request);
                String text = new String(request.getData(), 0, request.getLength(), StandardCharsets.UTF_8).trim();
                if (!Protocol.DISCOVERY_REQUEST.equals(text)) {
                    continue;
                }
                byte[] reply = (Protocol.DISCOVERY_REPLY + " " + tcpPort + " " + serverName)
                        .getBytes(StandardCharsets.UTF_8);
                socket.send(new DatagramPacket(reply, reply.length, request.getAddress(), request.getPort()));
            } catch (IOException e) {
                if (!socket.isClosed()) {
                    Log.warn("discovery", e.getMessage());
                }
            }
        }
    }

    @Override
    public void close() {
        if (socket != null) {
            socket.close();
        }
    }
}
