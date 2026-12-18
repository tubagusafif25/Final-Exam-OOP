package livequiz.server;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;

/** An optional window (start the server with {@code --console}) showing live rooms, players and message rate. */
public final class ServerConsole {

    private static final int REFRESH_MS = 1_000;

    private ServerConsole() {
    }

    public static void open(LiveQuizServer server) {
        SwingUtilities.invokeLater(() -> build(server));
    }

    private static void build(LiveQuizServer server) {
        livequiz.client.ui.Theme.install();
        JFrame frame = new JFrame("liveQuiz server · " + server.name() + " · port " + server.port());
        JLabel clients = stat();
        JLabel rooms = stat();
        JLabel rate = stat();
        JPanel stats = new JPanel(new GridLayout(1, 3, 16, 0));
        stats.setBorder(BorderFactory.createEmptyBorder(16, 16, 8, 16));
        stats.add(clients);
        stats.add(rooms);
        stats.add(rate);

        DefaultTableModel model = new DefaultTableModel(
                new Object[] {"PIN", "Quiz", "Phase", "Question", "Players online", "Host"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(model);
        table.setRowHeight(28);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder(8, 16, 16, 16));

        frame.setLayout(new BorderLayout());
        frame.add(stats, BorderLayout.NORTH);
        frame.add(scroll, BorderLayout.CENTER);
        frame.setSize(760, 420);
        frame.setLocationByPlatform(true);
        frame.setDefaultCloseOperation(JFrame.HIDE_ON_CLOSE);
        frame.setVisible(true);

        long[] lastCount = {server.messageCount()};
        new Timer(REFRESH_MS, e -> {
            long count = server.messageCount();
            rate.setText("<html><b>" + (count - lastCount[0]) + "</b><br>messages / s</html>");
            lastCount[0] = count;
            clients.setText("<html><b>" + server.clients().size() + "</b><br>connections</html>");
            List<GameRoom> list = server.rooms().rooms();
            rooms.setText("<html><b>" + list.size() + "</b><br>open games</html>");
            model.setRowCount(0);
            for (GameRoom room : list) {
                model.addRow(new Object[] {
                    room.pin(), room.quiz().title(), room.phase() + (room.isPaused() ? " (paused)" : ""),
                    (room.questionIndex() + 1) + " / " + room.quiz().size(),
                    room.connectedPlayerCount() + " / " + room.players().size(),
                    room.hostConnected() ? "online" : "offline"
                });
            }
        }).start();
    }

    private static JLabel stat() {
        JLabel label = new JLabel();
        label.setFont(label.getFont().deriveFont(Font.PLAIN, 16f));
        return label;
    }
}
