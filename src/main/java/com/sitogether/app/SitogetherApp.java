package com.sitogether.app;

import com.sitogether.gui.AdminScreen;
import com.sitogether.gui.CoordinatorScreen;
import com.sitogether.gui.DialogHelper;
import com.sitogether.gui.ParticipantScreen;
import com.sitogether.gui.RefreshableScreen;
import com.sitogether.gui.WelcomeScreen;
import com.sitogether.model.Participant;
import javafx.application.Application;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Starts the SITogether graphical application.
 *
 * <p>It replaces the console menus of the old console version: {@link
 * #init()} opens the SQLite database (and fills it with sample data the
 * first time), {@link #start(Stage)} shows the welcome screen, the
 * navigation methods change between the screens by replacing the root
 * of one shared scene (so the stylesheet stays), and {@link #stop()}
 * stops the background refresh tasks and closes the database when the
 * window is closed.
 */
public class SitogetherApp extends Application {

    /**
     * Creates the application. The real work happens in the JavaFX
     * lifecycle methods {@link #init()}, {@link #start(Stage)} and
     * {@link #stop()}.
     */
    public SitogetherApp() {
    }

    private AppContext context;
    private RuntimeException startupError;
    private Scene mainScene;
    private RefreshableScreen activeRefreshableScreen;

    /**
     * JavaFX entry point: launches the application lifecycle.
     *
     * @param args command-line arguments (currently unused)
     */
    public static void main(String[] args) {
        launch(args);
    }

    /**
     * Opens the SQLite database by creating the shared
     * {@link AppContext}. A database problem is stored here and shown
     * with a dialog in {@link #start(Stage)} instead of crashing.
     */
    @Override
    public void init() {
        try {
            context = new AppContext();
        } catch (RuntimeException e) {
            startupError = e;
        }
    }

    /**
     * Shows the welcome screen in a window of 1120 x 720 pixels and
     * loads the SITogether stylesheet into the one shared scene. When
     * {@link #init()} could not open the database, the error dialog is
     * shown and the window closes immediately.
     *
     * @param stage the main window of the application
     */
    @Override
    public void start(Stage stage) {
        stage.setTitle("SITogether - Shaggar Institute of Technology");
        stage.setMinWidth(1024);
        stage.setMinHeight(660);

        if (startupError != null) {
            DialogHelper.error("SITogether could not start because of a database problem:\n"
                    + startupError.getMessage() + "\nThe application will now close.");
            stage.close();
            return;
        }

        // One scene for the whole application; navigating between screens
        // only replaces the root of this scene, so the stylesheet stays.
        mainScene = new Scene(new WelcomeScreen(this), 1120, 720);
        mainScene.getStylesheets().add(
                getClass().getResource("/sitogether.css").toExternalForm());
        stage.setOnCloseRequest(e -> stopActiveScreenRefresh());
        stage.setScene(mainScene);
        stage.show();
    }

    /**
     * Stops the refresh scheduler of the active screen and closes the
     * database when the application (window) closes.
     */
    @Override
    public void stop() {
        stopActiveScreenRefresh();
        if (context != null) {
            context.closeDatabase();
        }
    }

    /**
     * Returns the shared application context with all loaded data and
     * managers.
     *
     * @return the {@link AppContext} created in {@link #init()}
     */
    public AppContext getContext() {
        return context;
    }

    // ---------- navigation between the screens ----------

    /**
     * Shows the welcome screen with the four role buttons.
     */
    public void showWelcome() {
        switchRoot(new WelcomeScreen(this));
    }

    /**
     * Shows the participant portal (student or staff) for the given
     * participant.
     *
     * @param participant the logged-in student or staff member
     */
    public void showParticipant(Participant participant) {
        switchRoot(new ParticipantScreen(this, participant));
    }

    /**
     * Shows the coordinator workplace with the events list, the event
     * form, the participants tab and the resources tab.
     */
    public void showCoordinator() {
        switchRoot(new CoordinatorScreen(this));
    }

    /**
     * Shows the administrator overview screen with the events, people,
     * rooms and registration summary tabs.
     */
    public void showAdmin() {
        switchRoot(new AdminScreen(this));
    }

    /**
     * Replaces the root of the one shared scene, so navigating between
     * the screens never reloads the stylesheet. The refresh scheduler
     * of the previous screen is stopped, and the new screen is
     * registered when it implements {@link RefreshableScreen}.
     *
     * @param newRoot the layout of the screen to show
     */
    private void switchRoot(Parent newRoot) {
        stopActiveScreenRefresh();
        if (newRoot instanceof RefreshableScreen refreshable) {
            activeRefreshableScreen = refreshable;
        }
        mainScene.setRoot(newRoot);
    }

    /**
     * Stops the background auto-refresh task of the currently visible
     * screen, if it has one.
     */
    private void stopActiveScreenRefresh() {
        if (activeRefreshableScreen != null) {
            activeRefreshableScreen.stopAutoRefresh();
            activeRefreshableScreen = null;
        }
    }
}
