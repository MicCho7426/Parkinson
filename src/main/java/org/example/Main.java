package org.example;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Starts the desktop application and initializes its Swing UI on the event dispatch thread. */
public class Main {

    /** Configures the system look and feel when available, then launches the main window. */
    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // Fall back to Swing's default look and feel when the system one is unavailable.
        }

        SwingUtilities.invokeLater(() -> {
            ShimmerDesktopApp app = new ShimmerDesktopApp();
            app.setVisible(true);
        });
    }
}
