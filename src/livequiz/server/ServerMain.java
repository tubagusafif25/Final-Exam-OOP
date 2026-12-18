package livequiz.server;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;

import livequiz.common.Log;
import livequiz.common.Protocol;
import livequiz.db.Database;
import livequiz.db.JdbcGameDao;
import livequiz.db.JdbcQuizDao;

/**
 * Starts the liveQuiz server.
 *
 * <pre>
 *   java -cp "out;lib/*" livequiz.server.ServerMain [--port 5555] [--db data/livequiz.db] [--name "Room 101"]
 * </pre>
 */
public final class ServerMain {

    private ServerMain() {
    }

    public static void main(String[] args) throws Exception {
        int port = Protocol.DEFAULT_TCP_PORT;
        String dbPath = "data/livequiz.db";
        String name = defaultName();
        boolean console = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--port" -> port = Integer.parseInt(args[++i]);
                case "--db" -> dbPath = args[++i];
                case "--name" -> name = args[++i].replace(' ', '_');
                case "--console" -> console = true;
                default -> {
                    System.err.println("Unknown option " + args[i]);
                    System.err.println("Options: --port N  --db FILE  --name NAME  --console");
                    System.exit(2);
                }
            }
        }

        Database db = Database.open(dbPath);
        Log.info("db", "using " + dbPath);
        LiveQuizServer server = new LiveQuizServer(name, port, new JdbcQuizDao(db), new JdbcGameDao(db));
        try {
            server.start();
        } catch (java.net.BindException e) {
            Log.warn("server", "Port " + port + " is already in use. Is another liveQuiz server running?"
                    + " Close it or start this one with --port 5556.");
            db.close();
            System.exit(1);
        }
        DiscoveryResponder discovery = new DiscoveryResponder(server.port(), name);
        discovery.start();
        printAddresses(server.port());
        if (console) {
            ServerConsole.open(server);
        }

        CountDownLatch stopped = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            discovery.close();
            server.close();
            db.close();
            stopped.countDown();
        }, "shutdown"));
        stopped.await();
    }

    private static String defaultName() {
        try {
            return InetAddress.getLocalHost().getHostName().replace(' ', '_');
        } catch (Exception e) {
            return "liveQuiz";
        }
    }

    private static void printAddresses(int port) {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                for (InetAddress address : Collections.list(ni.getInetAddresses())) {
                    if (address.getAddress().length == 4) {
                        Log.info("server", "players can connect to " + address.getHostAddress() + ":" + port);
                    }
                }
            }
        } catch (Exception e) {
            Log.warn("server", "could not list network addresses: " + e.getMessage());
        }
    }
}
