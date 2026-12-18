package livequiz.client.screens;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.filechooser.FileNameExtensionFilter;

import livequiz.client.App;
import livequiz.client.Screen;
import livequiz.client.ui.LeaderboardView;
import livequiz.client.ui.RoundedPanel;
import livequiz.client.ui.PaintedComponent;
import livequiz.client.ui.Theme;
import livequiz.client.ui.Ui;
import livequiz.common.Message;
import livequiz.common.MessageType;

/** Past games (FR-13): who won, how hard each question was, and export to CSV for a spreadsheet. */
public final class HistoryScreen extends Screen {

    private static final long serialVersionUID = 1L;
    private static final String DATE_FORMAT = "d MMM yyyy, HH:mm";

    private final DefaultListModel<Map<String, Object>> games = new DefaultListModel<>();
    private final JList<Map<String, Object>> list = new JList<>(games);
    private final JPanel detail = Ui.transparent(new BorderLayout());
    private final JLabel count = Ui.muted("Loading…");

    public HistoryScreen(App app) {
        super(app, new BorderLayout());
        JButton back = Ui.ghost("\u2190  Quizzes", e -> app.show(new QuizLibraryScreen(app)));
        back.getAccessibleContext().setAccessibleName("Back to quizzes");
        add(Ui.topBar(Ui.row(12, back, Ui.title("Game history", Theme.H3)), count), BorderLayout.NORTH);

        JPanel body = Ui.transparent(new BorderLayout(20, 0));
        body.setBorder(Ui.pad(24, 32, 24, 32));
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new GameRenderer());
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showDetail(list.getSelectedValue());
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        scroll.setPreferredSize(new Dimension(340, 100));
        body.add(scroll, BorderLayout.WEST);
        body.add(detail, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);
    }

    @Override
    public void onShown() {
        app.send(MessageType.HISTORY);
    }

    @Override
    public void onMessage(Message m) {
        if (m.type() == MessageType.GAMES) {
            games.clear();
            for (Map<String, Object> g : m.getObjects("games")) {
                games.addElement(g);
            }
            count.setText(games.isEmpty() ? "No games yet" : games.size() + (games.size() == 1 ? " game" : " games"));
            if (games.isEmpty()) {
                showEmpty();
            } else {
                list.setSelectedIndex(0);
            }
        } else if (m.type() == MessageType.CSV) {
            saveCsv(m.getString("fileName", "livequiz.csv"), m.getString("text", ""));
        }
    }

    private void showEmpty() {
        detail.removeAll();
        RoundedPanel card = Ui.card(new BorderLayout(0, 12));
        card.add(Ui.title("No games yet", Theme.H3), BorderLayout.NORTH);
        card.add(Ui.paragraph("When you host a game, the results are saved here: scores, each answer and how "
                + "hard each question was.", Theme.regular(Theme.BODY), Theme.MUTED), BorderLayout.CENTER);
        detail.add(card, BorderLayout.NORTH);
        detail.revalidate();
        detail.repaint();
    }

    private void showDetail(Map<String, Object> g) {
        detail.removeAll();
        if (g == null) {
            detail.revalidate();
            return;
        }
        long id = num(g.get("id"));
        RoundedPanel card = Ui.card(new BorderLayout(0, 18));
        JPanel head = Ui.transparent(new BorderLayout());
        head.add(Ui.column(Ui.title(String.valueOf(g.get("quizTitle")), Theme.H2),
                Ui.muted(date(g.get("startedAt")) + "  ·  PIN " + g.get("pin"))), BorderLayout.WEST);
        JButton export = Ui.primary("Export CSV", e -> app.send(Message.of(MessageType.EXPORT_CSV).with("gameId", id)));
        export.getAccessibleContext().setAccessibleName("Export this game's results as CSV");
        head.add(Ui.rowRight(0, export), BorderLayout.EAST);
        card.add(head, BorderLayout.NORTH);

        JPanel center = Ui.transparent(new BorderLayout(0, 18));
        JPanel stats = Ui.transparent(new GridLayout(1, 4, 12, 0));
        stats.add(stat("Players", String.valueOf(num(g.get("playerCount")))));
        stats.add(stat("Questions", String.valueOf(num(g.get("questionCount")))));
        stats.add(stat("Average correct", num(g.get("accuracy")) + "%"));
        Object winner = g.get("winner");
        stats.add(stat("Winner", winner == null ? "—" : winner + " (" + String.format("%,d", num(g.get("winnerScore")))
                + ")"));
        center.add(stats, BorderLayout.NORTH);

        List<Map<String, Object>> questions = new ArrayList<>();
        if (g.get("questions") instanceof List<?> raw) {
            for (Object o : raw) {
                if (o instanceof Map<?, ?> map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> q = (Map<String, Object>) map;
                    questions.add(q);
                }
            }
        }
        JPanel chartPart = Ui.transparent(new BorderLayout(0, 8));
        chartPart.add(Ui.label("How many players got each question right", Theme.semibold(Theme.BODY), Theme.INK),
                BorderLayout.NORTH);
        QuestionChart chart = new QuestionChart(questions);
        JScrollPane chartScroll = new JScrollPane(chart);
        chartScroll.setBorder(null);
        chartScroll.getViewport().setBackground(Theme.SURFACE);
        chartPart.add(chartScroll, BorderLayout.CENTER);
        center.add(chartPart, BorderLayout.CENTER);
        card.add(center, BorderLayout.CENTER);
        detail.add(card, BorderLayout.CENTER);
        detail.revalidate();
        detail.repaint();
    }

    private static JComponent stat(String label, String value) {
        RoundedPanel box = new RoundedPanel(new BorderLayout(0, 2), Theme.BACKGROUND, Theme.BACKGROUND, 12);
        box.setBorder(Ui.pad(12, 14, 12, 14));
        box.add(Ui.small(label), BorderLayout.NORTH);
        JLabel v = Ui.title(value, Theme.H3);
        v.setToolTipText(value);
        box.add(v, BorderLayout.CENTER);
        return box;
    }

    private void saveCsv(String fileName, String text) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Save results as CSV");
        chooser.setSelectedFile(new File(fileName));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV spreadsheet (*.csv)", "csv"));
        if (chooser.showSaveDialog(app.frame()) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = chooser.getSelectedFile();
        if (!file.getName().toLowerCase().endsWith(".csv")) {
            file = new File(file.getParentFile(), file.getName() + ".csv");
        }
        try {
            // A byte order mark so Excel opens names with accents correctly.
            Files.writeString(file.toPath(), "\uFEFF" + text, StandardCharsets.UTF_8);
            app.toast("Saved " + file.getName() + ".");
        } catch (IOException e) {
            app.error("Could not save the file: " + e.getMessage());
        }
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0;
    }

    private static String date(Object millis) {
        return new SimpleDateFormat(DATE_FORMAT).format(new Date(num(millis)));
    }

    // ================================================================ views

    private static final class GameRenderer extends JPanel implements ListCellRenderer<Map<String, Object>> {
        private static final long serialVersionUID = 1L;
        private final JLabel title = Ui.label(" ", Theme.semibold(Theme.BODY), Theme.INK);
        private final JLabel line = Ui.small(" ");

        GameRenderer() {
            super(new BorderLayout(0, 2));
            setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.LINE),
                    Ui.pad(10, 14, 10, 14)));
            add(title, BorderLayout.NORTH);
            add(line, BorderLayout.SOUTH);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Map<String, Object>> l, Map<String, Object> g,
                                                      int index, boolean selected, boolean focus) {
            title.setText(String.valueOf(g.get("quizTitle")));
            Object winner = g.get("winner");
            line.setText(date(g.get("startedAt")) + "  ·  " + num(g.get("playerCount")) + " players"
                    + (winner == null ? "" : "  ·  " + winner + " won"));
            setBackground(selected ? Theme.ACCENT_SOFT : Theme.SURFACE);
            getAccessibleContext().setAccessibleName(title.getText() + ", " + line.getText());
            return this;
        }
    }

    /** One horizontal bar per question: percent correct, with the hardest one called out in words. */
    private static final class QuestionChart extends PaintedComponent {
        private static final long serialVersionUID = 1L;
        private static final int ROW_H = 54;
        private final transient List<Map<String, Object>> questions;
        private final int hardest;

        QuestionChart(List<Map<String, Object>> questions) {
            this.questions = questions;
            int worst = -1;
            long worstRate = Long.MAX_VALUE;
            for (int i = 0; i < questions.size(); i++) {
                long rate = num(questions.get(i).get("correctRate"));
                if (rate < worstRate) {
                    worstRate = rate;
                    worst = i;
                }
            }
            this.hardest = questions.size() > 1 ? worst : -1;
            setPreferredSize(new Dimension(400, Math.max(1, questions.size()) * ROW_H));
            setOpaque(true);
            setBackground(Theme.SURFACE);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < questions.size(); i++) {
                sb.append("Question ").append(i + 1).append(": ").append(num(questions.get(i).get("correctRate")))
                        .append("% correct. ");
            }
            getAccessibleContext().setAccessibleDescription(sb.toString());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.smooth(g);
            g2.setColor(getBackground());
            g2.fillRect(0, 0, getWidth(), getHeight());
            int labelW = Math.min(320, getWidth() / 2);
            int barX = labelW + 16;
            int barMax = getWidth() - barX - 200;
            for (int i = 0; i < questions.size(); i++) {
                Map<String, Object> q = questions.get(i);
                int y = i * ROW_H;
                long rate = num(q.get("correctRate"));
                g2.setFont(Theme.regular(15f));
                FontMetrics fm = g2.getFontMetrics();
                g2.setColor(Theme.INK);
                String label = "Q" + (i + 1) + "  " + q.get("text");
                g2.drawString(LeaderboardView.ellipsize(label, fm, labelW), 0, y + 22 + fm.getAscent() / 2 - 4);
                g2.setColor(Theme.BACKGROUND);
                g2.fill(new RoundRectangle2D.Double(barX, y + 10, barMax, 24, 8, 8));
                g2.setColor(i == hardest ? Theme.ACCENT : Theme.SUCCESS);
                g2.fill(new RoundRectangle2D.Double(barX, y + 10, Math.max(4, barMax * rate / 100.0), 24, 8, 8));
                g2.setFont(Theme.semibold(14f));
                g2.setColor(Theme.INK);
                String value = rate + "%  ·  " + String.format("%.1f s", num(q.get("avgMs")) / 1000.0)
                        + (i == hardest ? "  · hardest" : "");
                g2.drawString(value, barX + barMax + 12, y + 27);
            }
            g2.dispose();
        }
    }
}
