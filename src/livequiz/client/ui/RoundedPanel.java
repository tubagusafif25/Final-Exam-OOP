package livequiz.client.ui;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.geom.RoundRectangle2D;

import javax.swing.JPanel;

/** A panel with a rounded background and an optional hairline border. */
public class RoundedPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private Color fill;
    private Color border;
    private final int radius;

    public RoundedPanel(LayoutManager layout, Color fill, Color border, int radius) {
        super(layout);
        this.fill = fill;
        this.border = border;
        this.radius = radius;
        setOpaque(false);
    }

    public void setFill(Color fill) {
        this.fill = fill;
        repaint();
    }

    public void setBorderColor(Color border) {
        this.border = border;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g);
        RoundRectangle2D shape = new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1.0, getHeight() - 1.0,
                radius * 2.0, radius * 2.0);
        if (fill != null) {
            g2.setColor(fill);
            g2.fill(shape);
        }
        if (border != null) {
            g2.setColor(border);
            g2.draw(shape);
        }
        g2.dispose();
        super.paintComponent(g);
    }
}
