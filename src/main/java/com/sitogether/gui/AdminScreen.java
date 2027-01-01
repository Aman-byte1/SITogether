package com.sitogether.gui;

import com.sitogether.app.SitogetherApp;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.exception.RoomConflictException;
import com.sitogether.model.Event;
import com.sitogether.model.Registration;
import com.sitogether.model.Room;
import com.sitogether.model.Staff;
import com.sitogether.model.Student;
import com.sitogether.util.CollectionSortUtil;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalDate;

/**
 * The administrator screen gives the administrator the overview tools:
 * all events with status management, all students and staff, the rooms
 * with their schedules, and the registration and attendance summaries.
 *
 * <p>The administrator can change the status of an event (upcoming,
 * completed, cancelled) - cancelling and completing an event releases
 * its reusable equipment through the shared context. A background
 * auto-refresh keeps the screen in sync with other running instances.
 */
public class AdminScreen extends BorderPane implements RefreshableScreen {

    private final SitogetherApp app;
    private final ObservableList<Event> eventRows = FXCollections.observableArrayList();
    private final TableView<Event> eventsTable = new TableView<>(eventRows);
    private final VBox detailsBox = new VBox(6);
    private final Label detailsTitle = UITheme.cardTitle("Event details");
    private final ObservableList<SummaryRow> summaryRows = FXCollections.observableArrayList();
    private final TableView<SummaryRow> summaryTable = new TableView<>(summaryRows);
    private final TableView<Room> roomsTable = new TableView<>();
    private final ObservableList<RoomScheduleRow> scheduleRows = FXCollections.observableArrayList();
    private final TableView<RoomScheduleRow> scheduleTable = new TableView<>(scheduleRows);
    private final TableView<Student> studentsTable = new TableView<>();
    private final TableView<Staff> staffTable = new TableView<>();
    private final Label actionStatus = new Label("");
    private final AutoRefreshScheduler autoRefresh;
    private Event selectedEvent;
    private String selectedEventId;
    private String selectedRoomName;
    private boolean suppressEventSelection;
    private boolean suppressRoomSelection;

    /**
     * Builds the administrator screen with all four tabs and starts the
     * background auto-refresh.
     *
     * @param app the application used for navigation and data access
     */
    public AdminScreen(SitogetherApp app) {
        this.app = app;
        setTop(buildHeader());
        setCenter(buildTabs());
        refreshEvents();
        autoRefresh = new AutoRefreshScheduler(this, app.getContext(), this::refreshEvents);
    }

    /**
     * Stops the background auto-refresh task of this screen. Called by
     * {@link com.sitogether.app.SitogetherApp} when navigating away.
     */
    @Override
    public void stopAutoRefresh() {
        autoRefresh.stop();
    }

    /**
     * Builds the teal header with the screen title and the main menu
     * button.
     *
     * @return the header layout
     */
    private HBox buildHeader() {
        HBox header = new HBox(16);
        header.setPadding(new Insets(16, 28, 16, 28));
        header.setAlignment(Pos.CENTER_LEFT);
        header.setStyle("-fx-background-color: " + UITheme.TEAL + ";");

        VBox titles = new VBox(2);
        titles.getChildren().addAll(
                UITheme.headerLabel("SITogether - Administrator"),
                UITheme.whiteText("Overview of events, people, rooms and records."));

        Button backButton = UITheme.secondaryButton("Main menu");
        backButton.setOnAction(e -> app.showWelcome());

        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(titles, spacer, backButton);
        return header;
    }

    /**
     * Builds the four tabs (Events, People, Rooms, Registration and
     * Attendance) of the administrator workplace.
     *
     * @return the tab pane with all tabs
     */
    private TabPane buildTabs() {
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getTabs().addAll(
                new Tab("Events", buildEventsView()),
                new Tab("People", buildPeopleView()),
                new Tab("Rooms", buildRoomsView()),
                new Tab("Registration & Attendance", buildSummaryView()));
        return tabs;
    }

    // ---------- tab 1: events and status management ----------

    /**
     * Builds the events tab: the events table with the status buttons
     * and the details panel.
     *
     * @return the events tab layout
     */
    private VBox buildEventsView() {
        VBox view = new VBox(14);
        view.setPadding(new Insets(18));

        HBox toolbar = new HBox(12);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        Label statusLabel = UITheme.whiteText("Change status of selected event:");
        Button upcomingButton = UITheme.cardSecondaryButton("Set Upcoming");
        Button completedButton = UITheme.cardSecondaryButton("Set Completed");
        Button cancelledButton = UITheme.cardSecondaryButton("Cancel Event");
        upcomingButton.setOnAction(e -> changeStatus(EventStatus.UPCOMING));
        completedButton.setOnAction(e -> changeStatus(EventStatus.COMPLETED));
        cancelledButton.setOnAction(e -> changeStatus(EventStatus.CANCELLED));
        Button refreshButton = UITheme.smallSecondaryButton("Refresh");
        refreshButton.setOnAction(e -> manualRefresh());
        toolbar.getChildren().addAll(statusLabel, upcomingButton, completedButton, cancelledButton, refreshButton);

        HBox content = new HBox(16);
        VBox.setVgrow(content, Priority.ALWAYS);

        buildEventsTableColumns();
        eventsTable.setPlaceholder(new Label("No events have been published yet."));
        eventsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        eventsTable.getSelectionModel().selectedItemProperty().addListener((obs, old, event) -> {
            if (suppressEventSelection) return;
            selectedEvent = event;
            selectedEventId = event == null ? null : event.getEventId();
            refreshDetails();
        });

        VBox tableCard = UITheme.card();
        tableCard.getChildren().add(eventsTable);
        VBox.setVgrow(tableCard, Priority.ALWAYS);
        HBox.setHgrow(tableCard, Priority.ALWAYS);

        VBox detailsCard = UITheme.card();
        detailsCard.setPrefWidth(380);
        detailsBox.getChildren().add(UITheme.cardHint("Select an event to see the full details."));
        ScrollPane detailsScroll = new ScrollPane(detailsBox);
        detailsScroll.setFitToWidth(true);
        detailsScroll.setStyle("-fx-background-color: transparent;");
        VBox.setVgrow(detailsScroll, Priority.ALWAYS);
        detailsCard.getChildren().addAll(detailsTitle, detailsScroll, actionStatus);

        content.getChildren().addAll(tableCard, detailsCard);
        actionStatus.setWrapText(true);
        actionStatus.setStyle("-fx-text-fill: " + UITheme.ORANGE + "; -fx-font-size: 13px; -fx-font-weight: bold;");

        view.getChildren().addAll(toolbar, content);
        return view;
    }

    private void buildEventsTableColumns() {
        TableColumn<Event, String> idColumn = new TableColumn<>("ID");
        idColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getEventId()));
        idColumn.setPrefWidth(45);

        TableColumn<Event, String> titleColumn = new TableColumn<>("Event");
        titleColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getTitle()));
        titleColumn.setPrefWidth(205);
        UITheme.showFullText(titleColumn);

        TableColumn<Event, String> statusColumn = new TableColumn<>("Status");
        statusColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getStatus().name()));
        statusColumn.setPrefWidth(100);

        TableColumn<Event, String> dateColumn = new TableColumn<>("Date");
        dateColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getDate().toString()));
        dateColumn.setPrefWidth(100);

        TableColumn<Event, String> roomColumn = new TableColumn<>("Room");
        roomColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getRoom().getRoomName()));
        roomColumn.setPrefWidth(140);
        UITheme.showFullText(roomColumn);

        eventsTable.getColumns().setAll(idColumn, titleColumn, statusColumn, dateColumn, roomColumn);
        // columns may only become wider than their preferred size, never narrower
        for (TableColumn<?, ?> column : eventsTable.getColumns()) {
            column.setMinWidth(column.getPrefWidth());
        }
    }

    private void manualRefresh() {
        try {
            app.getContext().reloadFromDatabase();
            refreshEvents();
        } catch (RuntimeException e) {
            actionStatus.setText("Could not reload data from the database: " + e.getMessage());
        }
    }

    private void refreshEvents() {
        suppressEventSelection = true;
        try {
            eventRows.setAll(app.getContext().getEvents());
            Event match = selectedEventId == null ? null : app.getContext().findEvent(selectedEventId);
            selectedEvent = match;
            if (match != null) {
                eventsTable.getSelectionModel().select(match);
            } else {
                selectedEventId = null;
                eventsTable.getSelectionModel().clearSelection();
            }
        } finally {
            suppressEventSelection = false;
        }
        refreshSummary();
        refreshPeople();
        refreshRooms();
        refreshDetails();
    }

    private void refreshDetails() {
        detailsBox.getChildren().clear();
        if (selectedEvent == null) {
            detailsTitle.setText("Event details");
            detailsBox.getChildren().add(UITheme.cardHint("Select an event to see the full details."));
        } else {
            detailsTitle.setText(selectedEvent.getEventId() + " - " + selectedEvent.getTitle());
            detailsBox.getChildren().add(EventDetails.forOrganizer(selectedEvent));
        }
    }

    /**
     * Changes the status of the selected event after a confirmation
     * dialog. Status management follows the same rules as the console
     * version: reopening an event is only possible when its room slot
     * is free.
     *
     * @param newStatus the status to set for the selected event
     */
    private void changeStatus(EventStatus newStatus) {
        if (selectedEvent == null) {
            actionStatus.setText("Select an event in the table first.");
            return;
        }
        Event event = selectedEvent;
        if (event.getStatus() == newStatus) {
            actionStatus.setText("This event already has the status " + newStatus + ". Nothing was changed.");
            return;
        }
        String action = newStatus == EventStatus.CANCELLED ? "cancel" : "change";
        if (!DialogHelper.confirm("Do you want to " + action + " the status of \""
                + event.getTitle() + "\" from " + event.getStatus() + " to " + newStatus + "?")) {
            return;
        }
        try {
            app.getContext().changeEventStatus(event, newStatus);
            actionStatus.setText("Status updated. " + event.getEventId() + " is now " + newStatus + ".");
        } catch (RoomConflictException e) {
            actionStatus.setText(e.getMessage()
                    + " The event cannot be reopened. Change the room or the time first (coordinator screen).");
        } catch (RuntimeException e) {
            DialogHelper.error("The status change could not be saved: " + e.getMessage());
        }
        refreshEvents();
    }

    // ---------- tab 2: students and staff ----------

    private VBox buildPeopleView() {
        VBox view = new VBox(14);
        view.setPadding(new Insets(18));

        HBox peopleRow = new HBox(16);
        VBox.setVgrow(peopleRow, Priority.ALWAYS);

        VBox studentsCard = UITheme.card();
        Button refreshPeopleButton = UITheme.cardSecondaryButton("Refresh");
        refreshPeopleButton.setOnAction(e -> manualRefresh());
        HBox studentsHeader = new HBox(12, UITheme.cardTitle("Students"), refreshPeopleButton);
        studentsHeader.setAlignment(Pos.CENTER_LEFT);
        studentsCard.getChildren().add(studentsHeader);
        buildStudentColumns(studentsTable);
        studentsTable.setPlaceholder(new Label("No students registered yet."));
        studentsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        VBox.setVgrow(studentsTable, Priority.ALWAYS);
        studentsCard.getChildren().add(studentsTable);
        HBox.setHgrow(studentsCard, Priority.ALWAYS);

        VBox staffCard = UITheme.card();
        Button addStaffButton = UITheme.cardSecondaryButton("Register staff member");
        addStaffButton.setOnAction(e -> addStaffMember());
        buildStaffColumns(staffTable);
        staffTable.setPlaceholder(new Label("No staff members registered yet."));
        staffTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        VBox.setVgrow(staffTable, Priority.ALWAYS);
        HBox staffHeader = new HBox(12, UITheme.cardTitle("Staff members"), addStaffButton);
        staffHeader.setAlignment(Pos.CENTER_LEFT);
        staffCard.getChildren().addAll(staffHeader, staffTable);
        HBox.setHgrow(staffCard, Priority.ALWAYS);

        peopleRow.getChildren().addAll(studentsCard, staffCard);
        view.getChildren().add(peopleRow);
        refreshPeople();
        return view;
    }

    private void buildStudentColumns(TableView<Student> table) {
        TableColumn<Student, String> idColumn = new TableColumn<>("Student ID");
        idColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getParticipantId()));
        idColumn.setPrefWidth(150);
        UITheme.showFullText(idColumn);

        TableColumn<Student, String> nameColumn = new TableColumn<>("Full name");
        nameColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getFullName()));

        TableColumn<Student, String> departmentColumn = new TableColumn<>("Department");
        departmentColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getDepartment()));
        departmentColumn.setPrefWidth(120);

        TableColumn<Student, String> yearColumn = new TableColumn<>("Year");
        yearColumn.setCellValueFactory(data -> new SimpleStringProperty(
                String.valueOf(data.getValue().getYear())));
        yearColumn.setPrefWidth(50);

        table.getColumns().setAll(idColumn, nameColumn, departmentColumn, yearColumn);
    }

    private void buildStaffColumns(TableView<Staff> table) {
        TableColumn<Staff, String> idColumn = new TableColumn<>("Staff ID");
        idColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getParticipantId()));
        idColumn.setPrefWidth(90);

        TableColumn<Staff, String> nameColumn = new TableColumn<>("Full name");
        nameColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getFullName()));

        TableColumn<Staff, String> roleColumn = new TableColumn<>("Role");
        roleColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getRole().getDisplayName()));
        roleColumn.setPrefWidth(150);

        table.getColumns().setAll(idColumn, nameColumn, roleColumn);
    }

    // Fills the two people tables. Both lists are sorted alphabetically
    // with Comparator<Participant> (CollectionSortUtil), so the
    // administrator always sees the same, predictable order.
    private void refreshPeople() {
        studentsTable.getItems().setAll(
                CollectionSortUtil.participantsSortedByName(app.getContext().getStudents()));
        staffTable.getItems().setAll(
                CollectionSortUtil.participantsSortedByName(app.getContext().getStaffMembers()));
    }

    private void addStaffMember() {
        Staff newStaff = DialogHelper.askNewStaff(app.getContext());
        if (newStaff == null) return;
        try {
            app.getContext().createStaffProfile(newStaff.getParticipantId(),
                    newStaff.getFullName(), newStaff.getRole());
        } catch (RuntimeException e) {
            DialogHelper.error("The staff profile could not be saved: " + e.getMessage());
            return;
        }

        // Tell the administrator if the new staff member was enrolled in
        // upcoming mandatory events automatically.
        int enrolled = 0;
        for (Event event : app.getContext().getEvents()) {
            if (event.getStatus() == EventStatus.UPCOMING
                    && event.findRegistration(newStaff.getParticipantId()) != null) {
                enrolled++;
            }
        }
        DialogHelper.info("Staff profile created: " + newStaff.describe() + (enrolled > 0
                ? "\nAutomatically enrolled in " + enrolled + " upcoming mandatory event(s)."
                : "\nNo upcoming mandatory event matches this staff member yet."));
        refreshEvents();
    }

    // ---------- tab 3: rooms and room schedules ----------

    private VBox buildRoomsView() {
        VBox view = new VBox(14);
        view.setPadding(new Insets(18));

        HBox content = new HBox(16);
        VBox.setVgrow(content, Priority.ALWAYS);

        VBox roomsCard = UITheme.card();
        Button refreshRoomsButton = UITheme.cardSecondaryButton("Refresh");
        refreshRoomsButton.setOnAction(e -> manualRefresh());
        HBox roomsHeader = new HBox(12, UITheme.cardTitle("Rooms"), refreshRoomsButton);
        roomsHeader.setAlignment(Pos.CENTER_LEFT);
        roomsCard.getChildren().add(roomsHeader);
        buildRoomColumns(roomsTable);
        roomsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        VBox.setVgrow(roomsTable, Priority.ALWAYS);
        roomsCard.getChildren().add(roomsTable);
        HBox.setHgrow(roomsCard, Priority.ALWAYS);

        VBox scheduleCard = UITheme.card();
        scheduleCard.getChildren().add(UITheme.cardTitle("Room schedule (upcoming events)"));
        buildScheduleColumns();
        scheduleTable.setPlaceholder(new Label("No scheduled events for this room."));
        scheduleTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        VBox.setVgrow(scheduleTable, Priority.ALWAYS);
        scheduleCard.getChildren().add(scheduleTable);
        HBox.setHgrow(scheduleCard, Priority.ALWAYS);

        roomsTable.getSelectionModel().selectedItemProperty().addListener((obs, old, room) -> {
            if (suppressRoomSelection) return;
            selectedRoomName = room == null ? null : room.getRoomName();
            refreshRoomSchedule(room);
        });

        content.getChildren().addAll(roomsCard, scheduleCard);
        view.getChildren().add(content);
        refreshRooms();
        return view;
    }

    private void refreshRooms() {
        suppressRoomSelection = true;
        Room selectedRoom = null;
        try {
            roomsTable.getItems().setAll(app.getContext().getRooms());
            if (selectedRoomName != null) {
                for (Room room : roomsTable.getItems()) {
                    if (room.getRoomName().equals(selectedRoomName)) {
                        selectedRoom = room;
                        break;
                    }
                }
            }
            if (selectedRoom == null && !roomsTable.getItems().isEmpty()) {
                selectedRoom = roomsTable.getItems().get(0);
                selectedRoomName = selectedRoom.getRoomName();
            }
            if (selectedRoom != null) {
                roomsTable.getSelectionModel().select(selectedRoom);
            } else {
                roomsTable.getSelectionModel().clearSelection();
            }
        } finally {
            suppressRoomSelection = false;
        }
        refreshRoomSchedule(selectedRoom);
    }

    private void refreshRoomSchedule(Room room) {
        scheduleRows.clear();
        if (room == null) return;
        for (Event event : app.getContext().getEvents()) {
            // Only events that are still upcoming AND not yet over
            // occupy a room slot in this schedule.
            if (event.getRoom().getRoomName().equals(room.getRoomName())
                    && event.getStatus() == EventStatus.UPCOMING
                    && !event.getDate().isBefore(LocalDate.now())) {
                scheduleRows.add(new RoomScheduleRow(event));
            }
        }
    }

    private void buildRoomColumns(TableView<Room> table) {
        TableColumn<Room, String> nameColumn = new TableColumn<>("Room name");
        nameColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getRoomName()));
        nameColumn.setPrefWidth(140);

        TableColumn<Room, String> typeColumn = new TableColumn<>("Type");
        typeColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getRoomType().name()));

        TableColumn<Room, String> capacityColumn = new TableColumn<>("Capacity");
        capacityColumn.setCellValueFactory(data -> new SimpleStringProperty(
                String.valueOf(data.getValue().getCapacity())));
        capacityColumn.setPrefWidth(80);

        table.getColumns().setAll(nameColumn, typeColumn, capacityColumn);
    }

    private void buildScheduleColumns() {
        TableColumn<RoomScheduleRow, String> dateColumn = new TableColumn<>("Date");
        dateColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().date));
        dateColumn.setPrefWidth(90);

        TableColumn<RoomScheduleRow, String> timeColumn = new TableColumn<>("Time");
        timeColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().time));
        timeColumn.setPrefWidth(90);

        TableColumn<RoomScheduleRow, String> titleColumn = new TableColumn<>("Event");
        titleColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().title));

        scheduleTable.getColumns().setAll(dateColumn, timeColumn, titleColumn);
    }

    // ---------- tab 4: registration and attendance summary ----------

    private VBox buildSummaryView() {
        VBox view = new VBox(14);
        view.setPadding(new Insets(18));

        VBox card = UITheme.card();
        VBox.setVgrow(card, Priority.ALWAYS);

        HBox topRow = new HBox(12);
        topRow.setAlignment(Pos.CENTER_LEFT);
        Button refreshButton = UITheme.cardSecondaryButton("Refresh");
        refreshButton.setOnAction(e -> manualRefresh());
        topRow.getChildren().addAll(
                UITheme.cardTitle("Registration and attendance summary"),
                refreshButton);

        TableColumn<SummaryRow, String> idColumn = new TableColumn<>("ID");
        idColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().eventId));
        idColumn.setPrefWidth(45);

        TableColumn<SummaryRow, String> titleColumn = new TableColumn<>("Event");
        titleColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().title));
        titleColumn.setPrefWidth(180);
        UITheme.showFullText(titleColumn);

        TableColumn<SummaryRow, String> statusColumn = new TableColumn<>("Status");
        statusColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().status));
        statusColumn.setPrefWidth(90);

        TableColumn<SummaryRow, String> confirmedColumn = new TableColumn<>("Confirmed");
        confirmedColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().confirmed));
        confirmedColumn.setPrefWidth(80);

        TableColumn<SummaryRow, String> waitlistedColumn = new TableColumn<>("Waitlisted");
        waitlistedColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().waitlisted));
        waitlistedColumn.setPrefWidth(80);

        TableColumn<SummaryRow, String> presentColumn = new TableColumn<>("Present");
        presentColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().present));
        presentColumn.setPrefWidth(70);

        TableColumn<SummaryRow, String> absentColumn = new TableColumn<>("Absent");
        absentColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().absent));
        absentColumn.setPrefWidth(70);

        TableColumn<SummaryRow, String> notRecordedColumn = new TableColumn<>("Not recorded");
        notRecordedColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().notRecorded));
        notRecordedColumn.setPrefWidth(95);

        summaryTable.getColumns().setAll(idColumn, titleColumn, statusColumn, confirmedColumn,
                waitlistedColumn, presentColumn, absentColumn, notRecordedColumn);
        for (TableColumn<?, ?> column : summaryTable.getColumns()) {
            column.setMinWidth(column.getPrefWidth());
        }
        summaryTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        VBox.setVgrow(summaryTable, Priority.ALWAYS);
        summaryTable.setPlaceholder(new Label("No events have been published yet."));

        card.getChildren().addAll(topRow, summaryTable);
        view.getChildren().add(card);
        return view;
    }

    private void refreshSummary() {
        summaryRows.clear();
        for (Event event : app.getContext().getEvents()) {
            summaryRows.add(new SummaryRow(event));
        }
    }

    // ---------- small row classes for the tables ----------

    private static class RoomScheduleRow {
        private final String date;
        private final String time;
        private final String title;

        RoomScheduleRow(Event event) {
            this.date = event.getDate().toString();
            this.time = event.getStartTime() + " - " + event.getEndTime();
            this.title = event.getTitle();
        }
    }

    private static class SummaryRow {
        private final String eventId;
        private final String title;
        private final String status;
        private final String confirmed;
        private final String waitlisted;
        private final String present;
        private final String absent;
        private final String notRecorded;

        SummaryRow(Event event) {
            this.eventId = event.getEventId();
            this.title = event.getTitle();
            this.status = event.getStatus().name();
            this.confirmed = String.valueOf(event.getConfirmedCount());
            this.waitlisted = String.valueOf(event.getWaitlistCount());

            int presentCount = 0;
            int absentCount = 0;
            int notRecordedCount = 0;
            for (Registration registration : event.getRegistrations()) {
                if (registration.getStatus() != RegistrationStatus.CONFIRMED) continue;
                if (registration.getAttendanceStatus() == AttendanceStatus.PRESENT) presentCount++;
                else if (registration.getAttendanceStatus() == AttendanceStatus.ABSENT) absentCount++;
                else notRecordedCount++;
            }
            this.present = String.valueOf(presentCount);
            this.absent = String.valueOf(absentCount);
            this.notRecorded = String.valueOf(notRecordedCount);
        }
    }
}
