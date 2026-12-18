package livequiz.client.screens;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.formdev.flatlaf.FlatClientProperties;

import livequiz.client.App;
import livequiz.client.Screen;
import livequiz.client.ui.AnswerStyle;
import livequiz.client.ui.ChatPanel;
import livequiz.client.ui.RoundedPanel;
import livequiz.client.ui.PaintedComponent;
import livequiz.client.ui.Theme;
import livequiz.client.ui.Ui;
import livequiz.common.Message;
import livequiz.common.MessageType;
import livequiz.common.Protocol;
import livequiz.common.Question;
import livequiz.common.Quiz;

/**
 * The quiz editor (FR-13): questions on the left, the selected one on the right.
 * Problems are checked as you type and shown in words next to the question
 * (error prevention, H5), using the same rules the server checks.
 */
public final class QuizEditorScreen extends Screen {

    private static final long serialVersionUID = 1L;

    /** One question while it is being edited. */
    private static final class Draft {
        String text = "";
        String[] options = {"", "", "", ""};
        int optionCount = Protocol.MAX_OPTIONS;
        int correct;
        int timeLimit = Protocol.DEFAULT_TIME_LIMIT_S;

        Question toQuestion() {
            return new Question(text.trim(),
                    Arrays.stream(options, 0, optionCount).map(String::trim).toList(), correct, timeLimit);
        }

        static Draft of(Question q) {
            Draft d = new Draft();
            d.text = q.text();
            d.optionCount = q.options().size();
            for (int i = 0; i < d.optionCount; i++) {
                d.options[i] = q.options().get(i);
            }
            d.correct = q.correctIndex();
            d.timeLimit = q.timeLimitSeconds();
            return d;
        }
    }

    private final long quizId;
    private final DefaultListModel<Draft> drafts = new DefaultListModel<>();
    private final JList<Draft> list = new JList<>(drafts);
    private final JTextField title = new JTextField();
    private final JTextField description = new JTextField();
    private final JTextArea questionText = new JTextArea(3, 20);
    private final JSpinner timeLimit = new JSpinner(new SpinnerNumberModel(Protocol.DEFAULT_TIME_LIMIT_S,
            Protocol.MIN_TIME_LIMIT_S, Protocol.MAX_TIME_LIMIT_S, 5));
    private final JComboBox<String> optionCount = new JComboBox<>(new String[] {"2 answers", "3 answers", "4 answers"});
    private final JTextField[] options = new JTextField[Protocol.MAX_OPTIONS];
    private final JRadioButton[] correct = new JRadioButton[Protocol.MAX_OPTIONS];
    private final JPanel[] optionRows = new JPanel[Protocol.MAX_OPTIONS];
    private final JLabel questionProblem = Ui.errorLine();
    private final JLabel status = Ui.label(" ", Theme.semibold(Theme.SMALL), Theme.MUTED);
    private final JButton save = Ui.primary("Save quiz", e -> save());
    private final JLabel heading;
    private boolean loading;
    private boolean dirty;
    private boolean saving;

    public QuizEditorScreen(App app, Quiz quiz) {
        super(app, new BorderLayout());
        this.quizId = quiz == null ? 0 : quiz.id();
        heading = Ui.title(quiz == null ? "New quiz" : "Edit quiz", Theme.H3);
        JButton back = Ui.ghost("\u2190  Quizzes", e -> leave());
        back.getAccessibleContext().setAccessibleName("Back to quizzes");
        add(Ui.topBar(Ui.row(12, back, heading), Ui.rowRight(12, status, save)), BorderLayout.NORTH);

        JPanel body = Ui.transparent(new BorderLayout(20, 0));
        body.setBorder(Ui.pad(24, 32, 24, 32));
        body.add(leftColumn(), BorderLayout.WEST);
        body.add(form(), BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);

        if (quiz != null) {
            title.setText(quiz.title());
            description.setText(quiz.description());
            for (Question q : quiz.questions()) {
                drafts.addElement(Draft.of(q));
            }
        }
        if (drafts.isEmpty()) {
            drafts.addElement(new Draft());
        }
        list.setSelectedIndex(0);
        dirty = false;
        validateAll();
    }

    // ================================================================ layout

    private JComponent leftColumn() {
        JPanel column = Ui.transparent(new BorderLayout(0, 12));
        column.setPreferredSize(new Dimension(320, 100));

        RoundedPanel info = Ui.card(new GridBagLayout());
        info.setBorder(Ui.pad(16, 16, 16, 16));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(0, 0, 4, 0);
        info.add(fieldLabel("Title"), c);
        title.setDocument(new ChatPanel.LimitedDocument(Protocol.TITLE_MAX));
        title.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "e.g. Week 5 review");
        title.setPreferredSize(new Dimension(100, Theme.TARGET));
        title.getAccessibleContext().setAccessibleName("Quiz title");
        c.insets = new Insets(0, 0, 10, 0);
        info.add(title, c);
        c.insets = new Insets(0, 0, 4, 0);
        info.add(fieldLabel("Description (optional)"), c);
        description.setDocument(new ChatPanel.LimitedDocument(Protocol.QUESTION_TEXT_MAX));
        description.setPreferredSize(new Dimension(100, Theme.TARGET));
        description.getAccessibleContext().setAccessibleName("Quiz description");
        c.insets = new Insets(0, 0, 0, 0);
        info.add(description, c);
        onChange(title, this::markDirty);
        onChange(description, this::markDirty);
        column.add(info, BorderLayout.NORTH);

        RoundedPanel questions = Ui.card(new BorderLayout(0, 10));
        questions.setBorder(Ui.pad(16, 16, 16, 16));
        questions.add(Ui.title("Questions", Theme.H3), BorderLayout.NORTH);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(52);
        list.setCellRenderer(new QuestionRenderer());
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                loadSelected();
            }
        });
        JScrollPane scroll = new JScrollPane(list, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.LINE));
        questions.add(scroll, BorderLayout.CENTER);

        JButton add = Ui.secondary("+ Add", e -> addQuestion());
        JButton up = Ui.ghost("\u2191", e -> move(-1));
        up.setToolTipText("Move up");
        up.getAccessibleContext().setAccessibleName("Move question up");
        JButton down = Ui.ghost("\u2193", e -> move(1));
        down.setToolTipText("Move down");
        down.getAccessibleContext().setAccessibleName("Move question down");
        JButton remove = Ui.danger("Delete", e -> removeQuestion());
        remove.getAccessibleContext().setAccessibleName("Delete question");
        for (JButton b : new JButton[] {up, down}) {
            b.setPreferredSize(new Dimension(Theme.TARGET, Theme.TARGET));
        }
        JPanel buttons = Ui.transparent(new BorderLayout());
        buttons.add(Ui.row(4, add, up, down), BorderLayout.WEST);
        buttons.add(remove, BorderLayout.EAST);
        questions.add(buttons, BorderLayout.SOUTH);
        column.add(questions, BorderLayout.CENTER);
        return column;
    }

    private JComponent form() {
        RoundedPanel card = Ui.card(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridwidth = 3;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.anchor = GridBagConstraints.NORTHWEST;
        c.insets = new Insets(0, 0, 6, 0);
        card.add(fieldLabel("Question"), c);

        questionText.setDocument(new ChatPanel.LimitedDocument(Protocol.QUESTION_TEXT_MAX));
        questionText.setLineWrap(true);
        questionText.setWrapStyleWord(true);
        questionText.setFont(Theme.semibold(20f));
        questionText.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Type your question");
        questionText.getAccessibleContext().setAccessibleName("Question text");
        questionText.setFocusTraversalKeysEnabled(false);
        questionText.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent e) {
                if (e.getKeyCode() == java.awt.event.KeyEvent.VK_TAB) {
                    e.consume();
                    if (e.isShiftDown()) {
                        questionText.transferFocusBackward();
                    } else {
                        questionText.transferFocus();
                    }
                }
            }
        });
        JScrollPane textScroll = new JScrollPane(questionText);
        textScroll.setPreferredSize(new Dimension(400, 96));
        c.insets = new Insets(0, 0, 16, 0);
        card.add(textScroll, c);
        onChange(questionText, this::formChanged);

        c.gridwidth = 1;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        c.insets = new Insets(0, 0, 6, 16);
        card.add(fieldLabel("Time limit (seconds)"), c);
        c.gridx = 1;
        card.add(fieldLabel("Answers"), c);
        c.gridx = 0;
        c.gridy = 3;
        timeLimit.setPreferredSize(new Dimension(120, Theme.TARGET));
        timeLimit.getAccessibleContext().setAccessibleName("Time limit in seconds");
        timeLimit.addChangeListener(e -> formChanged());
        c.insets = new Insets(0, 0, 18, 16);
        card.add(timeLimit, c);
        c.gridx = 1;
        optionCount.setSelectedIndex(2);
        optionCount.setPreferredSize(new Dimension(140, Theme.TARGET));
        optionCount.getAccessibleContext().setAccessibleName("Number of answers");
        optionCount.addActionListener(e -> formChanged());
        card.add(optionCount, c);

        c.gridx = 0;
        c.gridwidth = 3;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridy = 4;
        c.insets = new Insets(0, 0, 6, 0);
        card.add(fieldLabel("Answers: type each one and mark the correct one"), c);
        ButtonGroup group = new ButtonGroup();
        for (int i = 0; i < Protocol.MAX_OPTIONS; i++) {
            options[i] = new JTextField();
            options[i].setDocument(new ChatPanel.LimitedDocument(Protocol.OPTION_TEXT_MAX));
            options[i].setFont(Theme.regular(17f));
            options[i].setPreferredSize(new Dimension(300, 48));
            options[i].putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Answer " + (i + 1));
            options[i].getAccessibleContext().setAccessibleName("Answer " + (i + 1) + ", "
                    + AnswerStyle.of(i).shapeName());
            onChange(options[i], this::formChanged);
            correct[i] = new JRadioButton("Correct");
            correct[i].setFont(Theme.semibold(Theme.SMALL));
            correct[i].setOpaque(false);
            correct[i].getAccessibleContext().setAccessibleName("Answer " + (i + 1) + " is correct");
            correct[i].addActionListener(e -> formChanged());
            group.add(correct[i]);
            JPanel row = Ui.transparent(new BorderLayout(12, 0));
            row.add(new ShapeIcon(AnswerStyle.of(i)), BorderLayout.WEST);
            row.add(options[i], BorderLayout.CENTER);
            row.add(correct[i], BorderLayout.EAST);
            optionRows[i] = row;
            c.gridy = 5 + i;
            c.insets = new Insets(0, 0, 10, 0);
            card.add(row, c);
        }
        c.gridy = 9;
        c.insets = new Insets(6, 0, 0, 0);
        card.add(questionProblem, c);
        c.gridy = 10;
        c.weighty = 1;
        card.add(filler(), c);
        return card;
    }

    private static JComponent filler() {
        return Ui.transparent(new BorderLayout());
    }

    private static JLabel fieldLabel(String text) {
        return Ui.label(text, Theme.semibold(Theme.SMALL), Theme.INK);
    }

    private static void onChange(javax.swing.text.JTextComponent field, Runnable action) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                action.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                action.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                action.run();
            }
        });
    }

    // ================================================================ editing

    private Draft selected() {
        return list.getSelectedValue();
    }

    private void loadSelected() {
        Draft d = selected();
        if (d == null) {
            return;
        }
        loading = true;
        questionText.setText(d.text);
        timeLimit.setValue(d.timeLimit);
        optionCount.setSelectedIndex(d.optionCount - Protocol.MIN_OPTIONS);
        for (int i = 0; i < Protocol.MAX_OPTIONS; i++) {
            options[i].setText(d.options[i]);
            correct[i].setSelected(i == d.correct);
        }
        loading = false;
        showOptionRows(d.optionCount);
        validateAll();
    }

    private void formChanged() {
        if (loading) {
            return;
        }
        Draft d = selected();
        if (d == null) {
            return;
        }
        d.text = questionText.getText();
        d.timeLimit = (Integer) timeLimit.getValue();
        d.optionCount = optionCount.getSelectedIndex() + Protocol.MIN_OPTIONS;
        for (int i = 0; i < Protocol.MAX_OPTIONS; i++) {
            d.options[i] = options[i].getText();
            if (correct[i].isSelected()) {
                d.correct = i;
            }
        }
        if (d.correct >= d.optionCount) {
            d.correct = 0;
            correct[0].setSelected(true);
        }
        showOptionRows(d.optionCount);
        markDirty();
        list.repaint();
    }

    private void showOptionRows(int count) {
        for (int i = 0; i < Protocol.MAX_OPTIONS; i++) {
            optionRows[i].setVisible(i < count);
        }
    }

    private void markDirty() {
        if (!loading) {
            dirty = true;
        }
        validateAll();
    }

    private void addQuestion() {
        if (drafts.size() >= Protocol.MAX_QUESTIONS) {
            app.error("A quiz can have at most " + Protocol.MAX_QUESTIONS + " questions.");
            return;
        }
        Draft d = new Draft();
        Draft current = selected();
        if (current != null) {
            d.timeLimit = current.timeLimit;
        }
        int at = list.getSelectedIndex() + 1;
        drafts.add(at, d);
        list.setSelectedIndex(at);
        list.ensureIndexIsVisible(at);
        markDirty();
        questionText.requestFocusInWindow();
    }

    private void removeQuestion() {
        int index = list.getSelectedIndex();
        if (index < 0) {
            return;
        }
        if (drafts.size() == 1) {
            app.error("A quiz needs at least one question.");
            return;
        }
        Draft d = drafts.get(index);
        if (!d.text.isBlank()) {
            int answer = JOptionPane.showConfirmDialog(app.frame(), "Delete question " + (index + 1) + "?",
                    "Delete question", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.OK_OPTION) {
                return;
            }
        }
        drafts.remove(index);
        list.setSelectedIndex(Math.min(index, drafts.size() - 1));
        markDirty();
    }

    private void move(int delta) {
        int index = list.getSelectedIndex();
        int target = index + delta;
        if (index < 0 || target < 0 || target >= drafts.size()) {
            return;
        }
        Draft d = drafts.remove(index);
        drafts.add(target, d);
        list.setSelectedIndex(target);
        markDirty();
    }

    // ================================================================ validation and saving

    private Quiz buildQuiz() {
        List<Question> questions = new ArrayList<>();
        for (int i = 0; i < drafts.size(); i++) {
            questions.add(drafts.get(i).toQuestion());
        }
        return new Quiz(quizId, title.getText().trim(), description.getText().trim(), questions);
    }

    private void validateAll() {
        Draft d = selected();
        String problem = d == null ? null : d.toQuestion().problem();
        Ui.showError(questionProblem, problem);
        String quizProblem = buildQuiz().problem();
        if (quizProblem == null) {
            status.setForeground(Theme.SUCCESS);
            status.setText("\u2713  Ready to save" + (dirty ? " (unsaved changes)" : ""));
        } else {
            status.setForeground(Theme.MUTED);
            status.setText(dirty ? "Unsaved changes" : " ");
        }
    }

    private void save() {
        if (saving) {
            return;
        }
        Quiz quiz = buildQuiz();
        String problem = quiz.problem();
        if (problem != null) {
            app.error(problem);
            for (int i = 0; i < drafts.size(); i++) {
                if (drafts.get(i).toQuestion().problem() != null) {
                    list.setSelectedIndex(i);
                    break;
                }
            }
            if (quiz.title().isEmpty()) {
                title.requestFocusInWindow();
            }
            return;
        }
        saving = true;
        save.setEnabled(false);
        save.setText("Saving…");
        app.send(Message.of(MessageType.QUIZ_SAVE).with("quiz", quiz.toMap()));
    }

    @Override
    public void onMessage(Message m) {
        if (m.type() == MessageType.QUIZ_SAVED) {
            dirty = false;
            app.toast("Saved \"" + title.getText().trim() + "\".");
            app.show(new QuizLibraryScreen(app));
        }
    }

    @Override
    public boolean onError(String code, String text, String inReplyTo) {
        saving = false;
        save.setEnabled(true);
        save.setText("Save quiz");
        return false;
    }

    private void leave() {
        if (dirty) {
            int answer = JOptionPane.showConfirmDialog(app.frame(), "Leave without saving your changes?",
                    "Unsaved changes", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.OK_OPTION) {
                return;
            }
        }
        app.show(new QuizLibraryScreen(app));
    }

    // ================================================================ small views

    private static final class QuestionRenderer extends DefaultListCellRenderer {
        private static final long serialVersionUID = 1L;

        @Override
        public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean selected,
                                                      boolean focus) {
            Draft d = (Draft) value;
            String text = d.text.isBlank() ? "(no text yet)" : d.text.trim();
            boolean bad = d.toQuestion().problem() != null;
            JLabel label = (JLabel) super.getListCellRendererComponent(l,
                    (index + 1) + ".  " + text, index, selected, focus);
            label.setFont(Theme.regular(15f));
            label.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
            if (bad) {
                label.setText("\u26A0 " + label.getText());
                if (!selected) {
                    label.setForeground(Theme.ERROR);
                }
            }
            label.setToolTipText(bad ? d.toQuestion().problem() : text);
            return label;
        }
    }

    private static final class ShapeIcon extends PaintedComponent {
        private static final long serialVersionUID = 1L;
        private final AnswerStyle style;

        ShapeIcon(AnswerStyle style) {
            this.style = style;
            setPreferredSize(new Dimension(48, 48));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = Theme.smooth(g);
            g2.setColor(style.background());
            g2.fillRoundRect(0, 0, 48, 48, 12, 12);
            style.paintShape(g2, 12, 12, 24, style.foreground());
            g2.dispose();
        }
    }
}
