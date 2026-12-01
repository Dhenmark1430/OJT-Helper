package ojthelper;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.io.ByteArrayInputStream;
import java.util.Base64;
import javax.imageio.ImageIO;

/** Small drawing and layout helpers. All styling is Java, with no web files. */
public class Theme {
    public static final Color RED = new Color(128, 23, 25);
    public static final Color GREEN = new Color(29, 112, 26);
    public static final Color CREAM = new Color(250, 248, 237);
    public static final Color PAGE = new Color(242, 244, 240);
    public static final Color INK = new Color(37, 41, 36);
    public static final Color MUTED = new Color(115, 122, 108);

    public static Font font(int size, boolean bold) { return new Font("Segoe UI", bold ? Font.BOLD : Font.PLAIN, size); }
    public static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.putClientProperty("html.disable", true);
        label.setFont(font(size, bold));
        label.setForeground(color);
        return label;
    }
    public static JTextArea paragraph(String text, int size, Color color) {
        JTextArea area = new JTextArea(text);
        area.setFont(font(size, false));
        area.setForeground(color);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setBorder(null);
        return area;
    }
    // Arrange components vertically so each screen uses the same spacing.
    public static JPanel column() {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        return panel;
    }
    public static void put(JPanel panel, Component child, int gap) {
        if (child instanceof JComponent component) component.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(child);
        if (gap > 0) panel.add(Box.createVerticalStrut(gap));
    }
    public static JPanel row(Component... children) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        panel.setOpaque(false);
        for (Component child : children) panel.add(child);
        return panel;
    }
    public static JScrollPane scroll(Component view) {
        JScrollPane pane = new JScrollPane(view);
        pane.setBorder(null);
        pane.getViewport().setOpaque(false);
        pane.setOpaque(false);
        pane.getVerticalScrollBar().setUnitIncrement(20);
        pane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        return pane;
    }
    public static JButton button(String text, Color color) { return new SoftButton(text, color); }
    public static JButton button(String text) { return button(text, RED); }
    public static JPanel card() {
        Rounded panel = new Rounded(Color.WHITE, 22);
        panel.setBorder(new EmptyBorder(23, 24, 23, 24));
        return panel;
    }
    public static JLabel badge(String status) {
        Color color = status.equals("Accepted") || status.equals("Open") ? GREEN : status.equals("Rejected") ? RED : status.equals("Cancelled") ? MUTED : new Color(146, 108, 40);
        JLabel label = label("  " + status + "  ", 12, true, color);
        label.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(color.getRed(), color.getGreen(), color.getBlue(), 65)), new EmptyBorder(4, 6, 4, 6)));
        return label;
    }
    // The database stores a small encoded image. Java turns it back into a
    // picture for Swing, or shows the student's initial when there's no photo.
    public static JLabel photo(String data, String name, int size) {
        JLabel picture = label(name == null || name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(), size / 3, true, RED);
        picture.setHorizontalAlignment(SwingConstants.CENTER);
        picture.setOpaque(true); picture.setBackground(CREAM);
        picture.setBorder(BorderFactory.createLineBorder(new Color(224, 218, 203)));
        Dimension square = new Dimension(size, size);
        picture.setPreferredSize(square); picture.setMinimumSize(square); picture.setMaximumSize(square);
        picture.getAccessibleContext().setAccessibleName("Student profile photo: " + name);
        if (data != null && !data.isEmpty()) {
            try {
                Image image = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(data)));
                picture.setIcon(new ImageIcon(image.getScaledInstance(size, size, Image.SCALE_SMOOTH)));
                picture.setText("");
            } catch (Exception ignored) { picture.setToolTipText("Photo could not be read."); }
        } else picture.setToolTipText("No profile photo uploaded yet.");
        return picture;
    }
    public static void fieldStyle(JComponent field) {
        field.setFont(font(14, false));
        field.setForeground(INK);
        field.setBackground(new Color(252, 253, 249));
        field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(214, 220, 208)), new EmptyBorder(9, 11, 9, 11)));
        field.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(RED), new EmptyBorder(9, 11, 9, 11))); }
            @Override public void focusLost(FocusEvent e) { field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(214, 220, 208)), new EmptyBorder(9, 11, 9, 11))); }
        });
    }

    public static class Rounded extends JPanel {
        private final Color color;
        private final int radius;
        public Rounded(Color color, int radius) { this.color = color; this.radius = radius; setOpaque(false); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(color);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    public static class GradientCard extends JPanel {
        private float opacity = 0;
        public GradientCard() {
            setOpaque(false);
            Timer animation = new Timer(20, null);
            animation.addActionListener(e -> { opacity = Math.min(1, opacity + .07f); repaint(); if (opacity >= 1) animation.stop(); });
            animation.start();
        }
        @Override public void paint(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setComposite(AlphaComposite.SrcOver.derive(opacity));
            super.paint(g);
            g.dispose();
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(0, 0, new Color(116, 20, 24), 0, getHeight(), new Color(216, 23, 27)));
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 86, 86);
            g.setColor(new Color(255, 255, 255, 12));
            g.drawOval(getWidth() - 150, getHeight() - 220, 280, 280);
            g.drawOval(getWidth() - 190, getHeight() - 260, 360, 360);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    public static class GraphPaper extends JPanel {
        public GraphPaper() { setBackground(CREAM); }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            graphics.setColor(new Color(96, 101, 79, 28));
            for (int x = 20; x < getWidth(); x += 50) graphics.drawLine(x, 0, x, getHeight());
            for (int y = 20; y < getHeight(); y += 50) graphics.drawLine(0, y, getWidth(), y);
        }
    }

    public static class AuthInput extends JPasswordField {
        private final String hint;
        public AuthInput(String hint, boolean password) {
            this.hint = hint;
            setFont(font(24, true));
            setOpaque(false);
            setForeground(Color.WHITE);
            setCaretColor(Color.WHITE);
            setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(236, 194, 188)), new EmptyBorder(7, 0, 7, 0)));
            if (!password) setEchoChar((char) 0);
            getAccessibleContext().setAccessibleName(hint);
        }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (getDocument().getLength() == 0) {
                graphics.setFont(getFont());
                graphics.setColor(new Color(236, 190, 184));
                graphics.drawString(hint, 0, getHeight() / 2 + 8);
            }
        }
    }

    // Search-glass + graduation-cap logo, drawn directly with Java2D.
    public static class Logo extends JComponent {
        private final Color color;
        public Logo(int size, Color color) { this.color = color; setPreferredSize(new Dimension(size, size)); }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.scale(getWidth() / 110.0, getHeight() / 110.0);
            g.setColor(color);
            g.setStroke(new BasicStroke(9, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawOval(8, 8, 73, 73);
            g.drawLine(73, 73, 102, 102);
            g.fillPolygon(new int[]{21, 45, 69, 45}, new int[]{40, 27, 40, 53}, 4);
            g.fillPolygon(new int[]{30, 45, 60, 60, 45, 30}, new int[]{49, 57, 49, 62, 69, 62}, 6);
            g.setStroke(new BasicStroke(2));
            g.drawLine(68, 42, 68, 60);
            g.dispose();
        }
    }

    private static class SoftButton extends JButton {
        private final Color color;
        private boolean hover;
        SoftButton(String text, Color color) {
            super(text);
            this.color = color;
            setFont(font(13, true));
            setForeground(Color.WHITE);
            setBorder(new EmptyBorder(10, 18, 10, 18));
            setContentAreaFilled(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(!isEnabled() ? new Color(163, 170, 156) : hover ? color.brighter() : color);
            g.fillRoundRect(0, hover ? 0 : 1, getWidth(), getHeight() - 2, 14, 14);
            if (hasFocus()) { g.setColor(new Color(210, 164, 95)); g.setStroke(new BasicStroke(2)); g.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 13, 13); }
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}

