package com.sitogether.app;

/**
 * Plain {@code main} entry point for the SITogether application.
 *
 * <p>Some launchers cannot start a class that extends {@link
 * javafx.application.Application} directly (for example older packaging
 * tools); this launcher simply forwards to {@link
 * SitogetherApp#main(String[])}, which starts the real JavaFX
 * application.
 */
public class Launcher {

    /**
     * Creates the launcher. All work happens in {@link #main}, so the
     * object itself holds no state.
     */
    public Launcher() {
    }

    /**
     * Starts the SITogether application.
     *
     * @param args command-line arguments passed through to the application
     */
    public static void main(String[] args) {
        SitogetherApp.main(args);
    }
}
