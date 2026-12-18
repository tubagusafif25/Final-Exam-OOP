package duelchat.server;

import duelchat.common.Constants;
import duelchat.common.Message;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything that is shared between all connected clients: the roster of
 * online users, the rolling chat history and pending game invitations.
 *
 * <p>The maps are guarded by the monitor of the lobby, but every method that
 * has to <em>send</em> first takes a snapshot under the lock and performs the
 * (potentially blocking) writes outside of it — a slow client can therefore
 * never stall the accept loop or another client's traffic.</p>
 */
public final class Lobby {

    private final Map<String, ClientHandler> online = new LinkedHashMap<>();
    private final Deque<Message> history = new ArrayDeque<>();
    /** target username -> username of the player who invited them. */
    private final Map<String, String> invitations = new LinkedHashMap<>();

    // -- roster -------------------------------------------------------------

    /**
     * Registers a freshly authenticated client.
     *
     * @return {@code false} if the username is already online (duplicate login)
     */
    public synchronized boolean join(ClientHandler handler) {
        String name = handler.username();
        if (online.containsKey(name)) {
            return false;
        }
        online.put(name, handler);
        return true;
    }

    /** Removes the client; returns {@code true} if it was actually online. */
    public synchronized boolean leave(ClientHandler handler) {
        String name = handler.username();
        boolean removed = online.remove(name) != null;
        if (removed) {
            // Its pending invitation (as inviter or target) is now meaningless.
            invitations.values().remove(name);
            invitations.remove(name);
        }
        return removed;
    }

    public synchronized boolean isOnline(String username) {
        return online.containsKey(username);
    }

    public synchronized ClientHandler find(String username) {
        return online.get(username);
    }

    public synchronized List<String> usernames() {
        return new ArrayList<>(online.keySet());
    }

    /**
     * Sends {@code message} to every online client.
     *
     * <p>Writes happen on a snapshot taken under the lock, so a broken socket
     * inside {@code send} cannot corrupt the roster.</p>
     */
    public void broadcast(Message message) {
        List<ClientHandler> targets;
        synchronized (this) {
            targets = new ArrayList<>(online.values());
        }
        for (ClientHandler target : targets) {
            target.send(message);
        }
    }

    /** Same, but only to clients other than {@code exclude}. */
    public void broadcastExcept(ClientHandler exclude, Message message) {
        List<ClientHandler> targets;
        synchronized (this) {
            targets = new ArrayList<>(online.values());
        }
        for (ClientHandler target : targets) {
            if (target != exclude) {
                target.send(message);
            }
        }
    }

    // -- chat history -------------------------------------------------------

    /** Appends a message to the rolling history (newest last). */
    public synchronized void record(Message message) {
        history.addLast(message);
        while (history.size() > Constants.HISTORY_LIMIT) {
            history.removeFirst();
        }
    }

    /** @return the retained history, oldest first. */
    public synchronized List<Message> history() {
        return new ArrayList<>(history);
    }

    // -- invitations --------------------------------------------------------

    /** Stores/overwrites a pending invitation from {@code from} to {@code to}. */
    public synchronized void invite(String from, String to) {
        invitations.put(to, from);
    }

    /** @return the inviter waiting for {@code target}, or {@code null}. */
    public synchronized String inviterOf(String target) {
        return invitations.get(target);
    }

    /** Drops the pending invitation addressed to {@code target}. */
    public synchronized void clearInvitation(String target) {
        invitations.remove(target);
    }
}
