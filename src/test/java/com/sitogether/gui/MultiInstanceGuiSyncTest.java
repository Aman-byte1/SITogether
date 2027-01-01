package com.sitogether.gui;

import com.sitogether.app.AppContext;
import com.sitogether.app.SitogetherApp;
import com.sitogether.dao.DatabaseConnection;
import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.model.Event;
import com.sitogether.model.Room;
import com.sitogether.model.Student;
import com.sitogether.model.Workshop;
import javafx.application.Platform;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * GUI test verifying the automatic background synchronization of the
 * {@link com.sitogether.gui.CoordinatorScreen} and its panes without
 * overwriting unsaved {@link com.sitogether.gui.EventFormPane} inputs:
 * another instance cancels a participant, and the coordinator screen
 * must show the promoted participant a moment later while the unsaved
 * form text survives.
 *
 * <p>Needs a display; run with the {@code gui-tests} profile.
 */
@Tag("gui")
class MultiInstanceGuiSyncTest {

    @TempDir
    static Path tempDir;

    private static Path dbPath;
    private static SitogetherApp app;
    private static Stage stage;

    @BeforeAll
    static void boot() throws Exception {
        dbPath = tempDir.resolve("gui-sync-test.db");
        System.setProperty("sitogether.db", dbPath.toString());

        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException alreadyRunning) {
            // Toolkit already started by an earlier GUI test.
        }

        app = new SitogetherApp();
        app.init();
        onFx(() -> {
            stage = new Stage();
            app.start(stage);
            stage.show();
        });
    }

    @AfterAll
    static void tearDown() throws Exception {
        onFx(() -> {
            if (stage != null) {
                stage.close();
            }
        });
        if (app != null) {
            app.stop();
        }
        System.clearProperty("sitogether.db");
        // Closing the stage implicitly exits the JavaFX toolkit of this JVM.
        // The gui-tests profile runs every test class in its own JVM, so the
        // next class starts with a fresh toolkit (a shut-down toolkit can
        // never be restarted in the same JVM).
        Platform.exit();
    }

    private static void onFx(Runnable action) throws Exception {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        Throwable[] error = new Throwable[1];
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                done.countDown();
            }
        });
        if (!done.await(30, TimeUnit.SECONDS)) {
            fail("JavaFX action timed out");
        }
        if (error[0] != null) {
            throw new AssertionError("JavaFX thread error: " + error[0], error[0]);
        }
    }

    private static Object field(Object owner, String name) throws Exception {
        Field f = owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(owner);
    }

    @Test
    @DisplayName("Coordinator ParticipantsPane auto-refreshes promotion from another instance without overwriting form input")
    void coordinatorAutoRefreshesAndPreservesUnsavedFormInput() throws Exception {
        // Seed a full event with Abel confirmed and Sara waitlisted via an external instance.
        AppContext externalInstance = new AppContext(DatabaseConnection.openFile(dbPath));
        try {
            LocalDate date = LocalDate.now().plusDays(14);
            Room room = externalInstance.getRoomManager().recommendRooms(
                    date, LocalTime.of(11, 0), LocalTime.of(12, 0), 1, null).get(0);
            Event event = new Workshop("E5", "Auto Sync Workshop", "Testing GUI auto-refresh",
                    date, LocalTime.of(11, 0), LocalTime.of(12, 0), 1,
                    ParticipationType.OPTIONAL, EventScope.ALL_STUDENTS, "", 0,
                    new ArrayList<>(), room, null);
            externalInstance.publishEvent(event);

            Student abel = externalInstance.findStudent("SIT-ST-2029-00145");
            Student sara = externalInstance.findStudent("SIT-ST-2029-00088");
            externalInstance.registerForEvent(event, abel);
            externalInstance.registerForEvent(event, sara);

            // Show CoordinatorScreen and select E5 in ParticipantsPane, plus type unsaved form text.
            CoordinatorScreen[] screenHolder = new CoordinatorScreen[1];
            onFx(() -> {
                app.showCoordinator();
                CoordinatorScreen screen = (CoordinatorScreen) stage.getScene().getRoot();
                screenHolder[0] = screen;
                try {
                    ParticipantsPane participantsPane = (ParticipantsPane) field(screen, "participantsPane");
                    participantsPane.manualRefresh();
                    participantsPane.showEvent(app.getContext().findEvent("E5"));

                    EventFormPane form = (EventFormPane) field(screen, "eventForm");
                    TextField titleField = (TextField) field(form, "titleField");
                    titleField.setText("Unsaved Draft Title");

                    TableView<?> confirmed = (TableView<?>) field(participantsPane, "confirmedTable");
                    TableView<?> waitlist = (TableView<?>) field(participantsPane, "waitlistTable");
                    assertEquals(1, confirmed.getItems().size());
                    assertEquals(1, waitlist.getItems().size());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // External student instance cancels Abel -> Sara is promoted to confirmed.
            externalInstance.cancelRegistration(externalInstance.findEvent("E5"), abel);

            // Wait for the 2.5s auto-refresh scheduler to detect PRAGMA data_version change and update UI.
            boolean synced = false;
            long deadline = System.currentTimeMillis() + 8000L;
            while (System.currentTimeMillis() < deadline && !synced) {
                boolean[] result = new boolean[1];
                onFx(() -> {
                    try {
                        ParticipantsPane participantsPane =
                                (ParticipantsPane) field(screenHolder[0], "participantsPane");
                        TableView<?> confirmed = (TableView<?>) field(participantsPane, "confirmedTable");
                        TableView<?> waitlist = (TableView<?>) field(participantsPane, "waitlistTable");
                        Label summary = (Label) field(participantsPane, "eventSummary");
                        ComboBox<Event> combo = (ComboBox<Event>) field(participantsPane, "eventCombo");
                        result[0] = combo.getValue() != null
                                && "E5".equals(combo.getValue().getEventId())
                                && confirmed.getItems().size() == 1
                                && waitlist.getItems().isEmpty()
                                && summary.getText().contains("Waitlisted: 0");
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });
                if (result[0]) {
                    synced = true;
                } else {
                    Thread.sleep(250);
                }
            }
            assertTrue(synced, "Coordinator ParticipantsPane should auto-refresh to show Sara promoted and waitlist empty");

            // Confirm unsaved form input was preserved and Sara is the confirmed participant.
            onFx(() -> {
                try {
                    EventFormPane form = (EventFormPane) field(screenHolder[0], "eventForm");
                    TextField titleField = (TextField) field(form, "titleField");
                    assertEquals("Unsaved Draft Title", titleField.getText(),
                            "auto-refresh must not overwrite unsaved form inputs");

                    Event reloadedE5 = app.getContext().findEvent("E5");
                    assertEquals("CONFIRMED",
                            reloadedE5.findRegistration("SIT-ST-2029-00088").getStatus().name());

                    // Navigating away must stop the background scheduler cleanly.
                    AutoRefreshScheduler scheduler =
                            (AutoRefreshScheduler) field(screenHolder[0], "autoRefresh");
                    app.showWelcome();
                    assertTrue(scheduler.isStopped(), "scheduler must stop when leaving screen");
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        } finally {
            externalInstance.closeDatabase();
        }
    }
}
