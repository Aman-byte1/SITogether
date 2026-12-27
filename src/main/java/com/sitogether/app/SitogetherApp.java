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

// SitogetherApp starts the SITogether graphical application.
// It replaces the console menus of the old com.sitogether.app.Main:
// init() opens the SQLite database (and fills it with sample data the
// first time), start() shows the welcome screen and changes between the
// screens, stop() stops background refresh tasks and closes the database
// when the window is closed.
public class SitogetherApp extends Application {

    private AppContext context;
    private RuntimeException startupError;
    private Scene mainScene;
    private RefreshableScreen activeRefreshableScreen;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void init() {
        try {
            context = new AppContext();
        } catch (RuntimeException e) {
            startupError = e;
        }
    }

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

    @Override
    public void stop() {
        stopActiveScreenRefresh();
        if (context != null) {
            context.closeDatabase();
        }
    }

    public AppContext getContext() {
        return context;
    }

    // ---------- navigation between the screens ----------

    public void showWelcome() {
        switchRoot(new WelcomeScreen(this));
    }

    public void showParticipant(Participant participant) {
        switchRoot(new ParticipantScreen(this, participant));
    }

    public void showCoordinator() {
        switchRoot(new CoordinatorScreen(this));
    }

    public void showAdmin() {
        switchRoot(new AdminScreen(this));
    }

    private void switchRoot(Parent newRoot) {
        stopActiveScreenRefresh();
        if (newRoot instanceof RefreshableScreen refreshable) {
            activeRefreshableScreen = refreshable;
        }
        mainScene.setRoot(newRoot);
    }

    private void stopActiveScreenRefresh() {
        if (activeRefreshableScreen != null) {
            activeRefreshableScreen.stopAutoRefresh();
            activeRefreshableScreen = null;
        }
    }
}
