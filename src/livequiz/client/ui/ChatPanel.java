package livequiz.client.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import com.formdev.flatlaf.FlatClientProperties;

import livequiz.common.Protocol;

/** Lobby chat (FR-12): a scrolling list of messages, a text box and the reaction buttons. */
public final class ChatPanel extends RoundedPanel {

    private static final long serialVersionUID = 1L;
    private static final int MAX_MESSAGES = 200;

    private final JPanel list = new JPanel();
    private final JScrollPane scroll;
    private final JTextField input = new JTextField();

    public ChatPanel(Consumer<String> onSend, Consumer<String> onReact) {
        super(new BorderLayout(0, 10), Theme.SURFACE, Theme.LINE, Theme.RADIUS);
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        setPreferredSize(new Dimension(320, 420));

        add(Ui.title("Chat", Theme.H3), BorderLayout.NORTH);

        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setOpaque(false);
        JPanel top = new WidthTrackingPanel(new BorderLayout());
        top.add(list, BorderLayout.NORTH);
        scroll = new JScrollPane(top);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);
        addEmptyHint();

        input.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Say something…");
        input.setFont(Theme.regular(Theme.BODY));
        input.setPreferredSize(new Dimension(100, Theme.TARGET));
        input.getAccessibleContext().setAccessibleName("Chat message");
        input.setDocument(new LimitedDocument(Protocol.CHAT_MAX_LENGTH));
        Runnable send = () -> {
            String text = input.getText().trim();
            if (!text.isEmpty()) {
                onSend.accept(text);
                input.setText("");
            }
        };
        input.addActionListener(e -> send.run());
        JButton sendButton = Ui.secondary("Send", e -> send.run());

        JPanel inputRow = Ui.transparent(new BorderLayout(8, 0));
        inputRow.add(input, BorderLayout.CENTER);
        inputRow.add(sendButton, BorderLayout.EAST);

        JPanel bottom = Ui.transparent(new BorderLayout(0, 8));
        bottom.add(inputRow, BorderLayout.NORTH);
        if (onReact != null) {
            bottom.add(reactionBar(onReact, false), BorderLayout.SOUTH);
        }
        add(bottom, BorderLayout.SOUTH);
    }

    /** A row of the six reaction buttons. */
    public static JPanel reactionBar(Consumer<String> onReact, boolean dark) {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 0));
        bar.setOpaque(false);
        String[] names = {"Applause", "Laugh", "Wow", "Fire", "Dead", "Love"};
        for (int i = 0; i < Protocol.REACTIONS.length; i++) {
            String emoji = Protocol.REACTIONS[i];
            JButton b = new JButton(new ReactionIcon(emoji, 26));
            b.setPreferredSize(new Dimension(Theme.TARGET, Theme.TARGET));
            b.setToolTipText("Send " + names[i].toLowerCase());
            b.getAccessibleContext().setAccessibleName("React: " + names[i]);
            b.putClientProperty(FlatClientProperties.STYLE, dark
                    ? "background: #2C2E3B; hoverBackground: #3A3D4D; borderWidth: 0; arc: 999; margin: 0,0,0,0"
                    : "background: #F4F5F9; hoverBackground: #E2E4EC; borderWidth: 0; arc: 999; margin: 0,0,0,0");
            b.addActionListener(e -> onReact.accept(emoji));
            bar.add(b);
        }
        return bar;
    }

    private void addEmptyHint() {
        JTextArea hint = Ui.paragraph("No messages yet. Say hi while you wait!", Theme.regular(Theme.SMALL),
                Theme.MUTED);
        hint.setName("hint");
        list.add(hint);
    }

    public void add(String from, String text, boolean fromHost) {
        if (list.getComponentCount() == 1 && "hint".equals(list.getComponent(0).getName())) {
            list.removeAll();
        }
        if (list.getComponentCount() >= MAX_MESSAGES) {
            list.remove(0);
        }
        JPanel line = Ui.transparent(new BorderLayout(0, 2));
        line.setBorder(BorderFactory.createEmptyBorder(4, 0, 6, 0));
        line.add(Ui.label(from + (fromHost ? "  · host" : ""), Theme.semibold(Theme.SMALL),
                fromHost ? Theme.ACCENT_TEXT : Theme.MUTED), BorderLayout.NORTH);
        JTextArea body = Ui.paragraph(text, Theme.regular(15f), Theme.INK);
        line.add(body, BorderLayout.CENTER);
        line.getAccessibleContext().setAccessibleName(from + " says " + text);
        line.setAlignmentX(LEFT_ALIGNMENT);
        list.add(line);
        list.revalidate();
        SwingUtilities.invokeLater(() -> {
            JScrollBar bar = scroll.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    /** A text field document that refuses text past a length limit. */
    public static final class LimitedDocument extends javax.swing.text.PlainDocument {
        private static final long serialVersionUID = 1L;
        private final int max;

        public LimitedDocument(int max) {
            this.max = max;
        }

        @Override
        public void insertString(int offs, String str, javax.swing.text.AttributeSet a)
                throws javax.swing.text.BadLocationException {
            if (str == null) {
                return;
            }
            int room = max - getLength();
            if (room <= 0) {
                return;
            }
            super.insertString(offs, str.length() > room ? str.substring(0, room) : str, a);
        }
    }
}
