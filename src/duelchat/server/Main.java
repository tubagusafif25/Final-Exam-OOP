package duelchat.server;

import duelchat.common.Constants;

import java.nio.file.Path;

/**
 * Entry point of the DuelChat server.
 *
 * <pre>java duelchat.server.Main [port] [userDatabaseFile]</pre>
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        int port = Constants.DEFAULT_PORT;
        Path database = Path.of("data", "users.db");

        if (args.length >= 1) {
            port = Integer.parseInt(args[0]);
        }
        if (args.length >= 2) {
            database = Path.of(args[1]);
        }

        FileUserRepository users = new FileUserRepository(database);
        GameServer server = new GameServer(port, users);

        // Ctrl-C / window close: say goodbye to the clients first.
        Runtime.getRuntime().addShutdownHook(new Thread(server::close, "duelchat-shutdown"));

        System.out.println("DuelChat server ready on port " + server.port()
                + " | accounts in " + database.toAbsolutePath() + ": " + users.count());

        server.start(); // blocks in the accept loop until close()
    }
}
