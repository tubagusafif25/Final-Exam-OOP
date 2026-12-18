package livequiz.server;

import java.util.ArrayList;
import java.util.List;

import livequiz.common.Message;
import livequiz.common.MessageType;

/** Test stub for {@link Peer}: records every message the room sends to it. */
public final class FakePeer implements Peer {

    private final String label;
    private final List<Message> received = new ArrayList<>();

    public FakePeer(String label) {
        this.label = label;
    }

    @Override
    public synchronized void send(Message message) {
        received.add(message);
    }

    @Override
    public String label() {
        return label;
    }

    public synchronized List<Message> all() {
        return new ArrayList<>(received);
    }

    /** The newest message of this type, or {@code null}. */
    public synchronized Message last(MessageType type) {
        for (int i = received.size() - 1; i >= 0; i--) {
            if (received.get(i).type() == type) {
                return received.get(i);
            }
        }
        return null;
    }

    public synchronized long count(MessageType type) {
        return received.stream().filter(m -> m.type() == type).count();
    }

    public synchronized void clear() {
        received.clear();
    }
}
