package org.example;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public class Main {

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // Gdy systemowy Look&Feel nie jest dostępny, używamy domyślnego Swing.
        }

        SwingUtilities.invokeLater(() -> {
            ShimmerDesktopApp app = new ShimmerDesktopApp();
            app.setVisible(true);
        });
    }
}
