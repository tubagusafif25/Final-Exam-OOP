package duelchat.server;

import duelchat.common.Message;

/**
 * One server-side verb. The dispatcher looks the message type up in a
 * {@code Map<MessageType, ServerCommand>} and invokes the matching lambda, so
 * adding a command means registering exactly one object here instead of
 * growing a switch statement.
 */
@FunctionalInterface
public interface ServerCommand {

    /**
     * Executes the command on behalf of a client.
     *
     * @param client  the authenticated (or anonymous) sender
     * @param message the decoded frame
     * @throws CommandException for a business-rule violation; the dispatcher
     *                          turns it into an {@code ERR} frame for the client
     * @throws Exception        for unexpected failures; also answered with ERR,
     *                          and logged server-side
     */
    void execute(ClientHandler client, Message message) throws Exception;
}
