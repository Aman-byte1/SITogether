import com.sitogether.app.AppContext;
import com.sitogether.app.SitogetherApp;
import com.sitogether.gui.CoordinatorScreen;
import com.sitogether.gui.ParticipantScreen;
import com.sitogether.model.Event;
import com.sitogether.model.Registration;
import com.sitogether.model.Room;
import com.sitogether.model.Student;
import com.sitogether.model.Workshop;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;

/**
 * GUI integration test for SITogether.
 *
 * This file is part of the project (src/test/java). It drives the REAL GUI
 * screens: selects an event in the student portal, clicks "Register", then
 * publishes a new event through the coordinator form - and checks the
 * results afterwards, including a full reload from the SQLite file
 * (simulated restart).
 *
 * It needs a display. On a machine with a normal desktop it starts in a
 * window; on a headless server it can run under a virtual display, for
 * example with xvfb-run. From the project folder:
 *
 *   mvn -q clean test-compile dependency:build-classpath -Dmdep.outputFile=target/cp.txt
 *   xvfb-run -a java -Dsitogether.db=target/test-db-gui/sitogether.db \
 *        -cp "target/classes:target/test-classes:$(cat target/cp.txt)" GuiInteractionTest
 *
 * Everything runs synchronously on the JavaFX thread: selection, button
 * clicks and listeners are executed one after another, so no waiting is
 * needed and the assertions are deterministic. The program exits with code
 * 0 when every check passed and 1 otherwise.
 */
public class GuiInteractionTest extends Application {

    private final SitogetherApp app = new SitogetherApp();
    private int passed = 0;
    private int failed = 0;

    @Override
    public void init() {
        app.init();
    }

    @Override
    public void start(Stage stage) throws Exception {
        app.start(stage);
        runTest(stage);
    }

    private void runTest(Stage stage) throws Exception {
        // ---------- part 1: student registers through the GUI ----------
        Student sara = app.getContext().findStudent("SIT-ST-2029-00088");
        ParticipantScreen studentScreen = new ParticipantScreen(app, sara);
        stage.getScene().setRoot(studentScreen);

        TableView<Event> eventsTable = (TableView<Event>) field(studentScreen, "eventsTable");
        Label actionStatus = (Label) field(studentScreen, "actionStatus");

        int rowIndex = -1;
        for (int i = 0; i < eventsTable.getItems().size(); i++) {
            if (eventsTable.getItems().get(i).getEventId().equals("E2")) rowIndex = i;
        }
        assertTrue("E2 visible in upcoming events table", rowIndex >= 0, rowIndex);
        eventsTable.getSelectionModel().select(rowIndex);

        Event e2 = app.getContext().findEvent("E2");
        assertTrue("no registration before clicking",
                e2.findRegistration("SIT-ST-2029-00088") == null, "clean");

        Button registerButton = findButton(studentScreen, "Register for this event");
        assertTrue("register button enabled for eligible student", !registerButton.isDisabled(),
                registerButton.isDisabled());
        registerButton.fire();

        assertTrue("message shown after register click",
                actionStatus.getText().contains("confirmed"), actionStatus.getText());
        Registration reg = e2.findRegistration("SIT-ST-2029-00088");
        assertTrue("registration saved through GUI",
                reg != null && reg.getStatus() == com.sitogether.enums.RegistrationStatus.CONFIRMED,
                reg == null ? "null" : reg.getStatus().name());

        // ---------- part 1b: past-dated events are not shown as upcoming ----------
        // Correction 2 of the review: an event whose date has passed must
        // not be presented as upcoming just because its status is still
        // UPCOMING. A past-dated event is published here and must be hidden
        // from the "Upcoming events" table, while the future sample events
        // stay visible.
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

        ParticipantScreen refreshedScreen = new ParticipantScreen(app, sara);
        stage.getScene().setRoot(refreshedScreen);
        TableView<Event> refreshedTable = (TableView<Event>) field(refreshedScreen, "eventsTable");
        boolean pastShown = false;
        boolean futureShown = false;
        for (Event shown : refreshedTable.getItems()) {
            if (shown.getEventId().equals("E99")) pastShown = true;
            if (shown.getEventId().equals("E2")) futureShown = true;
        }
        assertTrue("past-dated event is not shown as upcoming", !pastShown, "E99 hidden");
        assertTrue("future event still shown as upcoming", futureShown, "E2 visible");

        // ---------- part 2: coordinator publishes an event through the form ----------
        CoordinatorScreen coordinatorScreen = new CoordinatorScreen(app);
        stage.getScene().setRoot(coordinatorScreen);

        Object form = field(coordinatorScreen, "eventForm");
        int eventsBefore = app.getContext().getEvents().size();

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
        assertTrue("free rooms found by the form", !roomCombo.getItems().isEmpty(),
                roomCombo.getItems().size() + " rooms");
        roomCombo.getSelectionModel().selectFirst();
        ((Button) field(form, "submitButton")).fire();

        Label formMessage = (Label) field(form, "formMessage");
        assertTrue("publish message shown", formMessage.getText().contains("published successfully"),
                formMessage.getText());

        Event created = app.getContext().getEvents().get(app.getContext().getEvents().size() - 1);
        assertTrue("new event stored in context",
                app.getContext().getEvents().size() == eventsBefore + 1
                && created.getTitle().equals("GUI Interaction Test Seminar")
                && created.getStatus() == com.sitogether.enums.EventStatus.UPCOMING,
                created.getEventId() + " - " + created.getTitle());

        // ---------- part 3: edit mode locks the type and audience fields ----------
        // The correction for the review: while editing an existing event,
        // the fields whose values are not saved by saveEditedEvent() must
        // be disabled, and they must be enabled again in create mode.
        // (The form is still in create mode here, so editEvent() is
        // invoked first and the lock is checked afterwards.)
        Method editMethod = form.getClass().getDeclaredMethod("editEvent", Event.class);
        editMethod.setAccessible(true);
        editMethod.invoke(form, created);

        assertTrue("edit mode: event type locked", ((ComboBox<?>) field(form, "typeCombo")).isDisabled(),
                "disabled while editing");
        assertTrue("edit mode: participation locked", ((ComboBox<?>) field(form, "participationCombo")).isDisabled(),
                "disabled while editing");
        assertTrue("edit mode: audience scope locked", ((ComboBox<?>) field(form, "scopeCombo")).isDisabled(),
                "disabled while editing");
        assertTrue("edit mode: department locked", ((ComboBox<?>) field(form, "departmentCombo")).isDisabled(),
                "disabled while editing");
        assertTrue("edit mode: year locked", ((ComboBox<?>) field(form, "yearCombo")).isDisabled(),
                "disabled while editing");
        boolean rolesLocked = true;
        javafx.scene.layout.Pane rolesPane = (javafx.scene.layout.Pane) field(form, "rolesPane");
        for (javafx.scene.Node node : rolesPane.getChildren()) {
            if (node instanceof javafx.scene.control.CheckBox && !((javafx.scene.control.CheckBox) node).isDisabled()) {
                rolesLocked = false;
            }
        }
        assertTrue("edit mode: staff role checkboxes locked", rolesLocked, "all disabled while editing");

        assertTrue("edit mode: title still editable", !((TextField) field(form, "titleField")).isDisabled(),
                "enabled while editing");
        assertTrue("edit mode: capacity still editable (optional event)",
                !((TextField) field(form, "capacityField")).isDisabled(),
                "enabled while editing");
        assertTrue("edit note visible while editing", ((Label) field(form, "lockedFieldsNote")).isVisible(),
                "explanation shown");

        Method resetMethod = form.getClass().getDeclaredMethod("resetToCreateMode");
        resetMethod.setAccessible(true);
        resetMethod.invoke(form);
        assertTrue("create mode: event type enabled again",
                !((ComboBox<?>) field(form, "typeCombo")).isDisabled(), "re-enabled for new events");
        assertTrue("create mode: audience scope enabled again",
                !((ComboBox<?>) field(form, "scopeCombo")).isDisabled(), "re-enabled for new events");
        assertTrue("create mode: edit note hidden", !((Label) field(form, "lockedFieldsNote")).isVisible(),
                "note only in edit mode");

        // ---------- part 4: everything reached the database file ----------
        // Close the database (like the window close does) and load a fresh
        // context from the same file: this is a real restart check.
        app.getContext().closeDatabase();
        AppContext fresh = new AppContext();
        Event reloaded = fresh.findEvent(created.getEventId());
        assertTrue("published event survives a real restart", reloaded != null,
                reloaded == null ? "missing" : reloaded.getEventId() + " found");
        assertTrue("GUI registration survives a real restart",
                fresh.findEvent("E2").findRegistration("SIT-ST-2029-00088") != null,
                "E2 registration");
        fresh.closeDatabase();

        System.out.println();
        System.out.println("====================================");
        System.out.println("GUI TEST PASSED: " + passed + "   FAILED: " + failed);
        System.out.println("====================================");
        Platform.exit();
        System.exit(failed == 0 ? 0 : 1);
    }

    // ---------- helpers ----------

    private static Object field(Object owner, String name) throws Exception {
        Field f = owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(owner);
    }

    private Button findButton(javafx.scene.Parent root, String text) {
        for (javafx.scene.Node node : root.lookupAll(".button")) {
            if (node instanceof Button && text.equals(((Button) node).getText())) {
                return (Button) node;
            }
        }
        throw new IllegalStateException("button not found: " + text);
    }

    private void assertTrue(String name, boolean ok, Object detail) {
        if (ok) {
            passed++;
            System.out.println("[PASS] " + name + (detail != null ? "  (" + detail + ")" : ""));
        } else {
            failed++;
            System.out.println("[FAIL] " + name + "  ->  " + detail);
        }
    }

    @Override
    public void stop() {
        app.stop();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
