package livequiz.client.screens;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

import com.formdev.flatlaf.FlatClientProperties;

import livequiz.client.App;
import livequiz.client.net.ServerDiscovery;
import livequiz.client.ui.Theme;
import livequiz.client.ui.Ui;
import livequiz.common.Protocol;

/** Choose a server: ones found on the network, recent ones, or type an address. */
final class ServerPickerDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    record Choice(String host, int port, String name) {
        @Override
        public String toString() {
            return (name == null || name.isBlank() ? "" : name + "  ·  ") + host + ":" + port;
        }
    }

    private final DefaultListModel<Choice> model = new DefaultListModel<>();
    private final JList<Choice> list = new JList<>(model);
    private final JTextField hostField = new JTextField();
    private final JTextField portField = new JTextField();
    private final JLabel error = Ui.errorLine();
    private final JButton search = Ui.ghost("Search again", e -> search());
    private Choice result;

    ServerPickerDialog(App app, List<ServerDiscovery.Found> found) {
        super(app.frame(), "Choose a server", true);
        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        root.setBackground(Theme.SURFACE);

        JPanel top = Ui.transparent(new BorderLayout());
        top.add(Ui.title("Servers on your network", Theme.H3), BorderLayout.WEST);
        top.add(search, BorderLayout.EAST);
        root.add(top, BorderLayout.NORTH);

        for (ServerDiscovery.Found f : found) {
            model.addElement(new Choice(f.host(), f.port(), f.name()));
        }
        for (String recent : app.recentServers()) {
            Choice c = parse(recent);
            if (c != null && !contains(c)) {
                model.addElement(new Choice(c.host(), c.port(), "Recent"));
            }
        }
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFont(Theme.regular(Theme.BODY));
        list.setFixedCellHeight(Theme.TARGET);
        list.setCellRenderer(new DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean selected,
                                                          boolean focus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(l, value, index, selected, focus);
                label.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
                return label;
            }
        });
        list.addListSelectionListener(e -> {
            Choice c = list.getSelectedValue();
            if (c != null) {
                hostField.setText(c.host());
                portField.setText(String.valueOf(c.port()));
            }
        });
        list.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    use();
                }
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.setPreferredSize(new Dimension(420, 180));
        JPanel middle = Ui.transparent(new BorderLayout(0, 8));
        middle.add(scroll, BorderLayout.CENTER);
        middle.add(Ui.small(model.isEmpty() ? "None found. Type the address the server window shows."
                : "Pick one, or type an address below."), BorderLayout.SOUTH);
        root.add(middle, BorderLayout.CENTER);

        JPanel form = Ui.transparent(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(0, 0, 6, 8);
        c.anchor = GridBagConstraints.WEST;
        form.add(Ui.label("Address", Theme.semibold(Theme.SMALL), Theme.INK), c);
        c.gridx = 1;
        form.add(Ui.label("Port", Theme.semibold(Theme.SMALL), Theme.INK), c);
        c.gridy = 1;
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        hostField.setPreferredSize(new Dimension(260, Theme.TARGET));
        hostField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "e.g. 192.168.1.20");
        hostField.setText(app.serverHost());
        hostField.getAccessibleContext().setAccessibleName("Server address");
        form.add(hostField, c);
        c.gridx = 1;
        c.weightx = 0;
        portField.setPreferredSize(new Dimension(100, Theme.TARGET));
        portField.setText(String.valueOf(app.serverPort()));
        portField.getAccessibleContext().setAccessibleName("Server port");
        form.add(portField, c);
        c.gridy = 2;
        c.gridx = 0;
        c.gridwidth = 2;
        form.add(error, c);
        c.gridy = 3;
        JButton use = Ui.primary("Use this server", e -> use());
        form.add(Ui.rowRight(8, Ui.ghost("Cancel", e -> dispose()), use), c);
        root.add(form, BorderLayout.SOUTH);

        setContentPane(root);
        getRootPane().setDefaultButton(use);
        getRootPane().registerKeyboardAction(e -> dispose(),
                javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0),
                javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        setLocationRelativeTo(app.frame());
    }

    Choice ask() {
        setVisible(true);
        return result;
    }

    private boolean contains(Choice c) {
        for (int i = 0; i < model.size(); i++) {
            if (model.get(i).host().equals(c.host()) && model.get(i).port() == c.port()) {
                return true;
            }
        }
        return false;
    }

    private static Choice parse(String hostPort) {
        int colon = hostPort.lastIndexOf(':');
        if (colon <= 0) {
            return null;
        }
        try {
            return new Choice(hostPort.substring(0, colon), Integer.parseInt(hostPort.substring(colon + 1)), null);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void search() {
        search.setEnabled(false);
        search.setText("Searching…");
        Thread t = new Thread(() -> {
            List<ServerDiscovery.Found> found = ServerDiscovery.search(1_500);
            SwingUtilities.invokeLater(() -> {
                for (ServerDiscovery.Found f : found) {
                    Choice c = new Choice(f.host(), f.port(), f.name());
                    if (!contains(c)) {
                        model.add(0, c);
                    }
                }
                search.setEnabled(true);
                search.setText(found.isEmpty() ? "None found. Search again" : "Search again");
            });
        }, "discovery");
        t.setDaemon(true);
        t.start();
    }

    private void use() {
        String host = hostField.getText().trim();
        if (host.isEmpty() || host.contains(" ")) {
            Ui.showError(error, "Type the server's address, e.g. 192.168.1.20 or localhost.");
            return;
        }
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            port = -1;
        }
        if (port < 1 || port > 65_535) {
            Ui.showError(error, "The port is a number from 1 to 65535 (usually " + Protocol.DEFAULT_TCP_PORT + ").");
            return;
        }
        Choice selected = list.getSelectedValue();
        String name = selected != null && selected.host().equals(host) && selected.port() == port
                && !"Recent".equals(selected.name()) ? selected.name() : null;
        result = new Choice(host, port, name);
        dispose();
    }
}
