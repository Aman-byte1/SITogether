package com.sitogether.gui;

import com.sitogether.app.AppContext;
import com.sitogether.app.SitogetherApp;
import com.sitogether.model.Event;
import com.sitogether.model.Registration;
import com.sitogether.model.Room;
import com.sitogether.model.Student;
import com.sitogether.model.Workshop;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * GUI integration test for SITogether. It drives the REAL JavaFX
 * screens: it selects an event in the student portal, clicks
 * "Register", publishes an event through the coordinator form, checks
 * the edit-mode locks - and verifies a full reload from the SQLite file
 * (simulated restart).
 *
 * <p>This test needs a DISPLAY, so it is tagged {@code @Tag("gui")} and
 * NOT run by the default {@code mvn clean test}. It runs with:
 * <pre>  mvn clean test -Pgui-tests             (with a normal desktop)
 *  xvfb-run -a mvn clean test -Pgui-tests (on a headless machine)</pre>
 *
 * <p>Everything that touches JavaFX controls runs on the JavaFX
 * application thread (see the {@code onFx} helper); database work runs
 * on the test thread, exactly like the real application
 * ({@code Application.init} is not the FX thread either).
 */
@Tag("gui")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class GuiInteractionTest {

    @TempDir
    static Path tempDir;

    private static SitogetherApp app;
    private static Stage stage;

    @BeforeAll
    static void bootApplication() throws Exception {
        // 1. The tests use their own temporary database, never sitogether.db.
        System.setProperty("sitogether.db",
                tempDir.resolve("gui-test.db").toString());

        // 2. Start the JavaFX toolkit once for the whole test class.
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException alreadyRunning) {
            // toolkit already started by an earlier test - that is fine
        }

        // 3. Boot the real application the same way Application.launch does.
        app = new SitogetherApp();
        app.init();
        onFx(() -> {
            stage = new Stage();
            app.start(stage);
            stage.toFront();
        });
    }

    @AfterAll
    static void shutDown() {
        app.stop();          // closes the SQLite database like the window close does
        // Closing the stage (and this Platform.exit) ends the JavaFX toolkit
        // for THIS JVM. The gui-tests profile runs every test class in its
        // own JVM (reuseForks=false), so the next class boots a fresh toolkit.
        Platform.exit();
    }

    // Runs the given action on the JavaFX application thread and waits
    // until it is finished. Errors are rethrown on the test thread.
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
            fail("the JavaFX action did not finish within 30 seconds");
        }
        if (error[0] != null) {
            throw new AssertionError("JavaFX thread threw " + error[0], error[0]);
        }
    }

    // ---------- helpers for reaching into the screens ----------

    private static Object field(Object owner, String name) throws Exception {
        Field f = owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(owner);
    }

    private static Button findButton(javafx.scene.Parent root, String text) {
        for (javafx.scene.Node node : root.lookupAll(".button")) {
            if (node instanceof Button && text.equals(((Button) node).getText())) {
                return (Button) node;
            }
        }
        throw new IllegalStateException("button not found: " + text);
    }

    // ---------- the test flow ----------

    @Test
    @Order(1)
    @DisplayName("The sample data is loaded and the window is shown")
    void applicationStarts() {
        AppContext context = app.getContext();
        assertNotNull(context);
        assertEquals(4, context.getEvents().size(), "the fresh database is seeded");
        assertTrue(stage.isShowing(), "the SITogether window is open");
    }

    @Test
    @Order(2)
    @DisplayName("A student registers for E2 through the real GUI")
    void studentRegistersThroughGui() throws Exception {
        Student sara = app.getContext().findStudent("SIT-ST-2029-00088");
        assertNotNull(sara);

        onFx(() -> {
            ParticipantScreen studentScreen = new ParticipantScreen(app, sara);
            stage.getScene().setRoot(studentScreen);

            TableView<Event> eventsTable;
            Label actionStatus;
            try {
                eventsTable = (TableView<Event>) field(studentScreen, "eventsTable");
                actionStatus = (Label) field(studentScreen, "actionStatus");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            // Select E2 in the upcoming events table.
            int rowIndex = -1;
            for (int i = 0; i < eventsTable.getItems().size(); i++) {
                if (eventsTable.getItems().get(i).getEventId().equals("E2")) rowIndex = i;
            }
            assertTrue(rowIndex >= 0, "E2 is visible in the upcoming events table");
            eventsTable.getSelectionModel().select(rowIndex);

            Event e2 = app.getContext().findEvent("E2");
            assertTrue(e2.findRegistration("SIT-ST-2029-00088") == null,
                    "no registration before the click");

            Button registerButton = findButton(studentScreen, "Register for this event");
            assertFalse(registerButton.isDisabled(),
                    "the register button is enabled for an eligible student");
            registerButton.fire();

            assertTrue(actionStatus.getText().contains("confirmed"),
                    "a confirmation message is shown, was: " + actionStatus.getText());
        });

        // The registration reached the model AND the database.
        Registration reg = app.getContext().findEvent("E2")
                .findRegistration("SIT-ST-2029-00088");
        assertNotNull(reg);
        assertEquals(com.sitogether.enums.RegistrationStatus.CONFIRMED, reg.getStatus());
    }

    @Test
    @Order(3)
    @DisplayName("A past-dated event is not shown as upcoming (correction 2)")
    void pastDatedEventIsNotUpcoming() throws Exception {
        Student sara = app.getContext().findStudent("SIT-ST-2029-00088");

        // Publish an event dated yesterday.
        Room pastRoom = app.getContext().getRoomManager().recommendRooms(
                LocalDate.now().minusDays(1), LocalTime.of(9, 0), LocalTime.of(10, 0),
                2, null).get(0);
        Event pastEvent = new Workshop("E99", "Past Date Test Workshop",
                "Published by the automated GUI test with a past date.",
                LocalDate.now().minusDays(1), LocalTime.of(9, 0), LocalTime.of(10, 0), 2,
                com.sitogether.enums.ParticipationType.OPTIONAL,
                com.sitogether.enums.EventScope.ALL_STUDENTS, "", 0,
                new ArrayList<>(), pastRoom, null);
        app.getContext().publishEvent(pastEvent);

        onFx(() -> {
            ParticipantScreen refreshedScreen = new ParticipantScreen(app, sara);
            stage.getScene().setRoot(refreshedScreen);
            TableView<Event> refreshedTable;
            try {
                refreshedTable = (TableView<Event>) field(refreshedScreen, "eventsTable");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            boolean pastShown = false;
            boolean futureShown = false;
            for (Event shown : refreshedTable.getItems()) {
                if (shown.getEventId().equals("E99")) pastShown = true;
                if (shown.getEventId().equals("E2")) futureShown = true;
            }
            assertFalse(pastShown, "the past-dated event is not shown as upcoming");
            assertTrue(futureShown, "the future event is still shown as upcoming");
        });
    }

    @Test
    @Order(4)
    @DisplayName("The coordinator publishes a new event through the form")
    void coordinatorPublishesEventThroughForm() throws Exception {
        onFx(() -> {
            CoordinatorScreen coordinatorScreen = new CoordinatorScreen(app);
            stage.getScene().setRoot(coordinatorScreen);

            Object form;
            try {
                form = field(coordinatorScreen, "eventForm");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            int eventsBefore = app.getContext().getEvents().size();

            try {
                ((TextField) field(form, "titleField")).setText("GUI Interaction Test Seminar");
                ((TextArea) field(form, "descriptionField")).setText("Published by the automated GUI test.");
                ((ComboBox<String>) field(form, "typeCombo")).setValue("Seminar");
                ((ComboBox<String>) field(form, "participationCombo"))
                        .setValue("Optional (participants register themselves)");
                ((ComboBox<String>) field(form, "scopeCombo")).setValue("All students");
                ((TextField) field(form, "capacityField")).setText("30");
                ((DatePicker) field(form, "datePicker")).setValue(LocalDate.now().plusDays(30));
                ((TextField) field(form, "startField")).setText("10:00");
                ((TextField) field(form, "endField")).setText("12:00");

                Method findRooms = form.getClass().getDeclaredMethod("findAvailableRooms");
                findRooms.setAccessible(true);
                findRooms.invoke(form);

                ComboBox<?> roomCombo = (ComboBox<?>) field(form, "roomCombo");
                assertFalse(roomCombo.getItems().isEmpty(), "the form finds free rooms");
                roomCombo.getSelectionModel().selectFirst();
                ((Button) field(form, "submitButton")).fire();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            Label formMessage;
            try {
                formMessage = (Label) field(form, "formMessage");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            assertTrue(formMessage.getText().contains("published successfully"),
                    "a success message is shown, was: " + formMessage.getText());
        });

        Event created = app.getContext().getEvents()
                .get(app.getContext().getEvents().size() - 1);
        assertEquals("GUI Interaction Test Seminar", created.getTitle());
        assertEquals(com.sitogether.enums.EventStatus.UPCOMING, created.getStatus());
    }

    @Test
    @Order(5)
    @DisplayName("Edit mode locks the type and audience fields; create mode unlocks them (correction 1)")
    void editModeLocksAndCreateModeUnlocks() throws Exception {
        Event created = app.getContext().getEvents()
                .get(app.getContext().getEvents().size() - 1);

        onFx(() -> {
            CoordinatorScreen coordinatorScreen = new CoordinatorScreen(app);
            stage.getScene().setRoot(coordinatorScreen);

            Object form;
            try {
                form = field(coordinatorScreen, "eventForm");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            try {
                Method editMethod = form.getClass().getDeclaredMethod("editEvent", Event.class);
                editMethod.setAccessible(true);
                editMethod.invoke(form, created);

                assertTrue(((ComboBox<?>) field(form, "typeCombo")).isDisabled(),
                        "edit mode: the event type is locked");
                assertTrue(((ComboBox<?>) field(form, "participationCombo")).isDisabled(),
                        "edit mode: the participation type is locked");
                assertTrue(((ComboBox<?>) field(form, "scopeCombo")).isDisabled(),
                        "edit mode: the audience scope is locked");
                assertTrue(((ComboBox<?>) field(form, "departmentCombo")).isDisabled(),
                        "edit mode: the department is locked");
                assertTrue(((ComboBox<?>) field(form, "yearCombo")).isDisabled(),
                        "edit mode: the academic year is locked");

                boolean rolesLocked = true;
                javafx.scene.layout.Pane rolesPane = (javafx.scene.layout.Pane) field(form, "rolesPane");
                for (javafx.scene.Node node : rolesPane.getChildren()) {
                    if (node instanceof javafx.scene.control.CheckBox
                            && !((javafx.scene.control.CheckBox) node).isDisabled()) {
                        rolesLocked = false;
                    }
                }
                assertTrue(rolesLocked, "edit mode: the staff role checkboxes are locked");

                assertFalse(((TextField) field(form, "titleField")).isDisabled(),
                        "edit mode: the title stays editable");
                assertFalse(((TextField) field(form, "capacityField")).isDisabled(),
                        "edit mode: the capacity stays editable (optional event)");
                assertTrue(((Label) field(form, "lockedFieldsNote")).isVisible(),
                        "edit mode: the explanation for the locked fields is visible");

                Method resetMethod = form.getClass().getDeclaredMethod("resetToCreateMode");
                resetMethod.setAccessible(true);
                resetMethod.invoke(form);

                assertFalse(((ComboBox<?>) field(form, "typeCombo")).isDisabled(),
                        "create mode: the event type is enabled again");
                assertFalse(((ComboBox<?>) field(form, "scopeCombo")).isDisabled(),
                        "create mode: the audience scope is enabled again");
                assertFalse(((Label) field(form, "lockedFieldsNote")).isVisible(),
                        "create mode: the note is hidden again");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    @Order(6)
    @DisplayName("Everything the GUI created survives a real restart from the SQLite file")
    void publishedDataSurvivesRestart() {
        app.getContext().closeDatabase();
        AppContext fresh = new AppContext();

        Event guiEvent = null;
        for (Event event : fresh.getEvents()) {
            if (event.getTitle().equals("GUI Interaction Test Seminar")) guiEvent = event;
        }
        assertNotNull(guiEvent, "the event published through the form is in the database");
        assertNotNull(fresh.findEvent("E2").findRegistration("SIT-ST-2029-00088"),
                "the registration made through the GUI is in the database");
        fresh.closeDatabase();
    }
}
