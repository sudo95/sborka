package sborka.core;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;

/** Small window shown while the game is closed. Without window support the update simply runs silently. */
final class StatusWindow {
    private JFrame frame;
    private JLabel title, text;
    private JProgressBar bar;
    private JButton button;

    static StatusWindow open() {
        StatusWindow w = new StatusWindow();
        try {
            if (!GraphicsEnvironment.isHeadless()) SwingUtilities.invokeAndWait(w::build);
        } catch (Exception | LinkageError e) {
            e.printStackTrace();
            w.frame = null;
        }
        return w;
    }

    private void build() {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
        catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException e) { e.printStackTrace(); }
        title = new JLabel(" ");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 17f));
        text = new JLabel(" ");
        text.setFont(text.getFont().deriveFont(13f));
        bar = new JProgressBar();
        bar.setIndeterminate(true);
        button = new JButton("Понятно");
        button.setVisible(false);
        button.addActionListener(e -> System.exit(0));

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setBorder(BorderFactory.createEmptyBorder(18, 22, 16, 22));
        body.add(title, BorderLayout.NORTH);
        body.add(text, BorderLayout.CENTER);
        Box bottom = Box.createHorizontalBox();
        bottom.add(bar);
        bottom.add(Box.createHorizontalGlue());
        bottom.add(button);
        body.add(bottom, BorderLayout.SOUTH);

        JFrame f = new JFrame("Обновление сборки");
        f.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE); // not in the middle of replacing files
        f.setResizable(false);
        f.setAlwaysOnTop(true); // the launcher usually reopens right on top of it
        f.setContentPane(body);
        frame = f;
        say("Обновляю сборку…", "Не запускай игру, это займёт пару секунд.");
        f.setVisible(true);
    }

    private void say(String head, String message) {
        title.setText(head);
        String html = message.replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>");
        text.setText("<html><body style='width:270px'>" + html + "</body></html>");
        frame.pack();
        frame.setLocationRelativeTo(null);
    }

    /** Stays until it is closed or until the game has started again and picked up the result file. */
    void finish(boolean ok, String message, Path result) {
        if (frame == null) return;
        SwingUtilities.invokeLater(() -> {
            bar.setVisible(false);
            button.setVisible(true);
            say(ok ? "Готово, можно запускать игру" : "Обновление не поставилось", message);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.getRootPane().setDefaultButton(button);
            frame.toFront();
            new Timer(500, e -> { if (!Files.exists(result)) System.exit(0); }).start();
        });
    }
}
