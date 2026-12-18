package livequiz.server;

import livequiz.common.Message;

/**
 * Anything a {@link GameRoom} can send messages to. In production it is a
 * {@link ClientHandler}; in unit tests it is a fake that records what it received.
 */
public interface Peer {

    void send(Message message);

    /** A short label for logs. */
    String label();
}
