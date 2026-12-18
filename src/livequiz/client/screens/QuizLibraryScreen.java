package livequiz.client.screens;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Map;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

import livequiz.client.App;
import livequiz.client.Screen;
import livequiz.client.ui.RoundedPanel;
import livequiz.client.ui.Theme;
import livequiz.client.ui.Ui;
import livequiz.client.ui.WidthTrackingPanel;
import livequiz.client.ui.WrapLayout;
import livequiz.common.Message;
import livequiz.common.MessageType;
import livequiz.common.Quiz;

/** The host's home: the saved quizzes, each with Host, Edit and Delete (FR-01, FR-02). */
public final class QuizLibraryScreen extends Screen {

    private static final long serialVersionUID = 1L;
    private static final int CARD_W = 340;
    private static final int CARD_H = 210;

    private final JPanel grid = new WidthTrackingPanel(new WrapLayout(FlowLayout.LEFT, 16, 16));
    private final JLabel count = Ui.muted(" ");
    private boolean openingRoom;

    public QuizLibraryScreen(App app) {
        super(app, new BorderLayout());
        JPanel right = Ui.rowRight(8,
                Ui.small(app.connection().serverName().isBlank() ? "" : "Server: " + app.connection().serverName()),
                Ui.secondary("Game history", e -> app.show(new HistoryScreen(app))),
                Ui.ghost("Sign out", e -> {
                    app.connection().disconnect();
                    app.goHome();
                }));
        add(Ui.topBar(Ui.logo(22f), right), BorderLayout.NORTH);

        JPanel body = Ui.transparent(new BorderLayout(0, 16));
        body.setBorder(Ui.pad(28, 32, 0, 32));
        JPanel header = Ui.transparent(new BorderLayout());
        JPanel titles = Ui.column(Ui.title("Your quizzes", Theme.H2), count);
        header.add(titles, BorderLayout.WEST);
        JButton create = Ui.primary("+  New quiz", e -> app.show(new QuizEditorScreen(app, null)));
        header.add(Ui.rowRight(0, create), BorderLayout.EAST);
        body.add(header, BorderLayout.NORTH);

        grid.setBorder(Ui.pad(0, 0, 24, 0));
        JScrollPane scroll = new JScrollPane(grid);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        body.add(scroll, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);
    }

    @Override
    public void onShown() {
        refresh();
    }

    private void refresh() {
        app.send(MessageType.QUIZ_LIST);
    }

    @Override
    public void onMessage(Message m) {
        switch (m.type()) {
            case QUIZZES -> showQuizzes(m.getObjects("quizzes"));
            case QUIZ -> app.show(new QuizEditorScreen(app, Quiz.fromMap(m.getMap("quiz"))));
            case QUIZ_DELETED -> {
                app.toast("Quiz deleted.");
                refresh();
            }
            default -> {
                // Other messages are not for this screen.
            }
        }
    }

    @Override
    public boolean onError(String code, String text, String inReplyTo) {
        openingRoom = false;
        return false;
    }

    private void showQuizzes(List<Map<String, Object>> quizzes) {
        grid.removeAll();
        count.setText(quizzes.isEmpty() ? "No quizzes yet."
                : quizzes.size() + (quizzes.size() == 1 ? " quiz" : " quizzes") + " · pick one to host");
        if (quizzes.isEmpty()) {
            grid.add(emptyState());
        }
        for (Map<String, Object> q : quizzes) {
            grid.add(card(q));
        }
        grid.revalidate();
        grid.repaint();
    }

    private JPanel emptyState() {
        RoundedPanel card = Ui.card(new BorderLayout(0, 12));
        card.setPreferredSize(new Dimension(CARD_W * 2, 180));
        card.add(Ui.title("Make your first quiz", Theme.H3), BorderLayout.NORTH);
        card.add(Ui.paragraph("A quiz is a list of questions, each with 2 to 4 answers and a time limit. "
                + "Press \"New quiz\" to start.", Theme.regular(Theme.BODY), Theme.MUTED), BorderLayout.CENTER);
        return card;
    }

    private JPanel card(Map<String, Object> q) {
        long id = ((Number) q.get("id")).longValue();
        String title = String.valueOf(q.get("title"));
        String description = String.valueOf(q.getOrDefault("description", ""));
        int questions = q.get("questionCount") instanceof Number n ? n.intValue() : 0;

        RoundedPanel card = Ui.card(new BorderLayout(0, 10));
        card.setPreferredSize(new Dimension(CARD_W, CARD_H));
        JPanel text = Ui.transparent(new BorderLayout(0, 6));
        JLabel name = Ui.title(title, Theme.H3);
        name.setToolTipText(title);
        text.add(name, BorderLayout.NORTH);
        text.add(Ui.paragraph(description.isBlank() ? "No description." : description,
                Theme.regular(15f), Theme.MUTED), BorderLayout.CENTER);
        text.add(Ui.label(questions + (questions == 1 ? " question" : " questions"), Theme.semibold(Theme.SMALL),
                Theme.ACCENT_TEXT), BorderLayout.SOUTH);
        card.add(text, BorderLayout.CENTER);

        JButton host = Ui.primary("Host", e -> openRoom(id));
        host.getAccessibleContext().setAccessibleName("Host " + title);
        JButton edit = Ui.secondary("Edit", e -> app.send(Message.of(MessageType.QUIZ_GET).with("id", id)));
        edit.getAccessibleContext().setAccessibleName("Edit " + title);
        JButton delete = Ui.danger("Delete", e -> delete(id, title));
        delete.getAccessibleContext().setAccessibleName("Delete " + title);
        JPanel actions = Ui.transparent(new BorderLayout());
        actions.add(Ui.row(8, host, edit), BorderLayout.WEST);
        actions.add(delete, BorderLayout.EAST);
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    private void openRoom(long id) {
        if (openingRoom) {
            return;
        }
        openingRoom = true;
        app.send(Message.of(MessageType.CREATE_ROOM).with("quizId", id));
    }

    private void delete(long id, String title) {
        int answer = JOptionPane.showConfirmDialog(app.frame(),
                "Delete \"" + title + "\"? Past game results stay in the history.",
                "Delete quiz", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.OK_OPTION) {
            app.send(Message.of(MessageType.QUIZ_DELETE).with("id", id));
        }
    }
}
