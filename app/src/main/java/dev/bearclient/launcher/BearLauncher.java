package dev.bearclient.launcher;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Random;

/** Bear Client app: one window to install / update / remove the client and open the Minecraft Launcher. */
public final class BearLauncher {
    private static final Color BG = new Color(0x0B0D14), CARD = new Color(0x15151C), LINE = new Color(0x2C2C38),
            GOLD = new Color(0xE8A04A), TEXT = new Color(0xE0E0E8), DIM = new Color(0x8A8FA8);

    private static final String[] BEAR = {
            "..BBB....BBB..", ".BBEBBBBBBEBB.", ".BBBBBBBBBBBB.", ".BBKKBBBBKKBB.", ".BBBBBBBBBBBB.",
            ".BBBBTTTTBBBB.", "..BBTTKKTTBB..", "..BBBTTTTBBB..", "...BBBBBBBB..."};

    private final Installer.Config cfg = new Installer.Config();
    private final JFrame frame = new JFrame("Bear Client");
    private final JTextArea log = new JTextArea();
    private final JLabel statusLabel = new JLabel();
    private final JLabel folderLabel = new JLabel();
    private final JProgressBar progress = new JProgressBar();
    private final JLabel ramLabel = new JLabel();
    private Pill install, launch, remove;

    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()); } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> new BearLauncher().show());
    }

    /** Rounded, hover-animated button. */
    private static final class Pill extends JButton {
        private static final long serialVersionUID = 1L;
        private final boolean primary;
        private boolean hover;

        Pill(String text, boolean primary) {
            super(text);
            this.primary = primary;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setForeground(primary ? new Color(0x1A1208) : TEXT);
            setFont(getFont().deriveFont(Font.BOLD, primary ? 15f : 13f));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
        }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color base = primary ? GOLD : new Color(0x22222E);
            if (!isEnabled()) base = new Color(0x2A2A34);
            else if (hover) base = base.brighter();
            g.setColor(base);
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
            if (!primary) { g.setColor(LINE); g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14); }
            g.dispose();
            super.paintComponent(g0);
        }
    }

    /** Header: night sky, moon, pines and the pixel bear. */
    private static final class Header extends JComponent {
        private static final long serialVersionUID = 1L;
        private final long t0 = System.currentTimeMillis();

        Header() {
            setPreferredSize(new Dimension(760, 150));
            new Timer(60, e -> repaint()).start();
        }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            int w = getWidth(), h = getHeight();
            g.setPaint(new GradientPaint(0, 0, new Color(0x060A20), 0, h, new Color(0x2E2557)));
            g.fillRect(0, 0, w, h);
            float time = (System.currentTimeMillis() - t0) / 1000f;
            Random r = new Random(42);
            for (int i = 0; i < 40; i++) {
                int x = r.nextInt(w), y = r.nextInt(h * 2 / 3);
                float a = (float) (0.5 + 0.5 * Math.sin(time * 1.8 + i));
                g.setColor(new Color(1f, 1f, 1f, 0.25f + 0.6f * a));
                g.fillRect(x, y, 2, 2);
            }
            g.setColor(new Color(0xF4EFD0));
            g.fillOval(w - 120, 18, 46, 46);
            g.setColor(new Color(0x06150E));
            for (int i = 0; i < 12; i++) {
                int cx = 20 + i * 70 + (i % 3) * 9, ht = 60 + (i * 37 % 40);
                int[] xs = {cx, cx - ht / 4, cx + ht / 4}, ys = {h - ht, h, h};
                g.fillPolygon(xs, ys, 3);
            }
            g.setColor(new Color(0x0F3322));
            g.fillRect(0, h - 16, w, 16);
            int px = 8, bx = 70, by = h - 16 - BEAR.length * px + (int) (Math.sin(time * 3) * 2);
            for (int ry = 0; ry < BEAR.length; ry++) {
                for (int cx = 0; cx < BEAR[ry].length(); cx++) {
                    char ch = BEAR[ry].charAt(cx);
                    if (ch == '.') continue;
                    g.setColor(ch == 'B' ? new Color(0x6B4423) : ch == 'E' ? new Color(0xA06A4A) : ch == 'T' ? new Color(0xC9A074) : new Color(0x140C08));
                    g.fillRect(bx + cx * px, by + ry * px, px, px);
                }
            }
            g.setFont(getFont().deriveFont(Font.BOLD, 44f));
            String title = "BEAR CLIENT";
            int tx = 220, ty = 70;
            g.setColor(new Color(0, 0, 0, 120));
            g.drawString(title, tx + 3, ty + 3);
            float sweep = (time * 5f) % (title.length() + 10) - 5f;
            int x = tx;
            for (int i = 0; i < title.length(); i++) {
                float k = Math.max(0f, 1f - Math.abs(i - sweep) / 2.5f);
                g.setColor(new Color(Math.round(0xE8 + (255 - 0xE8) * k), Math.round(0xA0 + (255 - 0xA0) * k), Math.round(0x4A + (255 - 0x4A) * k)));
                String ch = String.valueOf(title.charAt(i));
                g.drawString(ch, x, ty);
                x += g.getFontMetrics().stringWidth(ch);
            }
            g.setFont(getFont().deriveFont(Font.PLAIN, 14f));
            g.setColor(new Color(0xC8CCE0));
            g.drawString("Survival-ready client  \u2022  Minecraft " + Installer.MC_VERSION + "  \u2022  Fabric", tx + 2, ty + 28);
            g.dispose();
        }
    }

    private JPanel card(String title) {
        JPanel p = new JPanel() {
            private static final long serialVersionUID = 1L;

            @Override protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(CARD);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
                g.setColor(LINE);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
                g.dispose();
            }
        };
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(new EmptyBorder(12, 16, 14, 16));
        JLabel t = new JLabel(title);
        t.setForeground(GOLD);
        t.setFont(t.getFont().deriveFont(Font.BOLD, 13f));
        t.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(t);
        p.add(Box.createVerticalStrut(8));
        return p;
    }

    private JCheckBox check(String text, boolean on) {
        JCheckBox c = new JCheckBox(text, on);
        c.setOpaque(false);
        c.setForeground(TEXT);
        c.setFocusPainted(false);
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        return c;
    }

    private void show() {
        try (InputStream in = BearLauncher.class.getResourceAsStream("/icon.png")) {
            if (in != null) frame.setIconImage(ImageIO.read(in));
        } catch (IOException ignored) {}

        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(BG);
        root.add(new Header(), BorderLayout.NORTH);

        JPanel left = card("STATUS");
        statusLabel.setForeground(TEXT);
        statusLabel.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        left.add(statusLabel);
        left.add(Box.createVerticalStrut(10));
        folderLabel.setForeground(DIM);
        folderLabel.setFont(folderLabel.getFont().deriveFont(11f));
        folderLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        left.add(folderLabel);
        left.add(Box.createVerticalStrut(6));
        Pill change = new Pill("Change Minecraft folder...", false);
        change.setAlignmentX(Component.LEFT_ALIGNMENT);
        change.addActionListener(e -> chooseFolder());
        left.add(change);

        JPanel right = card("OPTIONS");
        JSlider ram = new JSlider(2, 16, cfg.ramGb);
        ram.setOpaque(false);
        ram.setAlignmentX(Component.LEFT_ALIGNMENT);
        ramLabel.setForeground(TEXT);
        ramLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        updateRam();
        ram.addChangeListener(e -> { cfg.ramGb = ram.getValue(); updateRam(); });
        JCheckBox jvm = check("Optimized JVM flags (smoother frame times)", cfg.optimizedJvm);
        JCheckBox tex = check("Install Bear Basic Textures pack", cfg.basicTextures);
        JCheckBox en = check("Enable the pack automatically", cfg.enablePack);
        JCheckBox sep = check("Separate game folder (fresh instance)", cfg.separateFolder);
        jvm.addActionListener(e -> cfg.optimizedJvm = jvm.isSelected());
        tex.addActionListener(e -> { cfg.basicTextures = tex.isSelected(); en.setEnabled(tex.isSelected()); });
        en.addActionListener(e -> cfg.enablePack = en.isSelected());
        sep.addActionListener(e -> { cfg.separateFolder = sep.isSelected(); refresh(); });
        right.add(ramLabel); right.add(ram); right.add(jvm); right.add(tex); right.add(en); right.add(sep);

        JPanel mid = new JPanel(new GridLayout(1, 2, 12, 0));
        mid.setOpaque(false);
        mid.add(left);
        mid.add(right);

        install = new Pill("INSTALL / UPDATE", true);
        launch = new Pill("Open Minecraft Launcher", false);
        remove = new Pill("Uninstall", false);
        install.addActionListener(e -> run(true));
        remove.addActionListener(e -> run(false));
        launch.addActionListener(e -> {
            if (!Installer.openLauncher()) append("Couldn't find the Minecraft Launcher. Open it from your Start menu / Applications.");
        });
        JPanel buttons = new JPanel(new GridLayout(1, 3, 10, 0));
        buttons.setOpaque(false);
        buttons.add(install); buttons.add(launch); buttons.add(remove);
        buttons.setPreferredSize(new Dimension(700, 44));

        progress.setIndeterminate(false);
        progress.setBorderPainted(false);
        progress.setForeground(GOLD);
        progress.setBackground(LINE);
        progress.setPreferredSize(new Dimension(700, 6));

        log.setEditable(false);
        log.setBackground(new Color(0x0E0E14));
        log.setForeground(new Color(0xB5B9CC));
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        log.setBorder(new EmptyBorder(8, 10, 8, 10));
        JScrollPane scroll = new JScrollPane(log);
        scroll.setBorder(BorderFactory.createLineBorder(LINE));
        scroll.setPreferredSize(new Dimension(700, 120));

        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        bottom.add(buttons);
        bottom.add(Box.createVerticalStrut(8));
        bottom.add(progress);
        bottom.add(Box.createVerticalStrut(8));
        bottom.add(scroll);

        JPanel body = new JPanel(new BorderLayout(0, 12));
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(0, 16, 16, 16));
        body.add(mid, BorderLayout.CENTER);
        body.add(bottom, BorderLayout.SOUTH);
        root.add(body, BorderLayout.CENTER);

        frame.setContentPane(root);
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setSize(760, 700);
        frame.setMinimumSize(new Dimension(760, 700));
        frame.setLocationRelativeTo(null);
        refresh();
        frame.setVisible(true);
        append("Ready. Close the Minecraft Launcher before installing, then press INSTALL / UPDATE.");
    }

    private void updateRam() { ramLabel.setText("Memory for Minecraft: " + cfg.ramGb + " GB"); }

    private void chooseFolder() {
        JFileChooser fc = new JFileChooser(cfg.mcDir.toFile());
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        fc.setDialogTitle("Choose your .minecraft folder (the one with launcher_profiles.json)");
        if (fc.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
            cfg.mcDir = fc.getSelectedFile().toPath();
            refresh();
        }
    }

    private void refresh() {
        List<String> lines = Installer.status(cfg);
        StringBuilder sb = new StringBuilder("<html>");
        for (String l : lines) {
            String color = l.startsWith("OK") ? "#3FA564" : l.startsWith("MISS") ? "#FF6B6B" : "#8A8FA8";
            sb.append("<span style='color:").append(color).append("'>").append(l, 0, 4).append("</span>")
              .append(l.substring(4).replace("&", "&amp;").replace("<", "&lt;")).append("<br>");
        }
        statusLabel.setText(sb.append("</html>").toString());
        folderLabel.setText("<html>Game folder: " + cfg.gameDir() + "</html>");
    }

    private void append(String msg) {
        SwingUtilities.invokeLater(() -> {
            log.append(msg + "\n");
            log.setCaretPosition(log.getDocument().getLength());
        });
    }

    private void run(boolean doInstall) {
        install.setEnabled(false);
        remove.setEnabled(false);
        progress.setIndeterminate(true);
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() {
                try {
                    if (doInstall) Installer.install(cfg, BearLauncher.this::append);
                    else Installer.uninstall(cfg, BearLauncher.this::append);
                } catch (Exception ex) {
                    append("ERROR: " + ex.getMessage());
                }
                return null;
            }

            @Override protected void done() {
                install.setEnabled(true);
                remove.setEnabled(true);
                progress.setIndeterminate(false);
                refresh();
            }
        }.execute();
    }
}
