package com.sitogether.gui;

import com.sitogether.app.AppContext;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.exception.RegistrationException;
import com.sitogether.model.Event;
import com.sitogether.model.Registration;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.Queue;

/**
 * Lets the coordinator pick an event and see its confirmed participants
 * and FIFO waitlist, and record attendance for confirmed participants
 * (present / absent / clear).
 *
 * <p>The waitlist is shown through the event's FIFO queue, so the table
 * always shows exactly the order in which promotions will happen.
 */
public class ParticipantsPane extends VBox {

    private final AppContext context;
    private final ObservableList<Event> eventChoices = FXCollections.observableArrayList();
    private final ComboBox<Event> eventCombo = new ComboBox<>(eventChoices);
    private final Label eventSummary = UITheme.cardText("");
    private final ObservableList<RegistrationRow> confirmedRows = FXCollections.observableArrayList();
    private final TableView<RegistrationRow> confirmedTable = new TableView<>(confirmedRows);
    private final ObservableList<RegistrationRow> waitlistRows = FXCollections.observableArrayList();
    private final TableView<RegistrationRow> waitlistTable = new TableView<>(waitlistRows);
    private final Button presentButton = UITheme.cardSecondaryButton("Mark present");
    private final Button absentButton = UITheme.cardSecondaryButton("Mark absent");
    private final Button clearButton = UITheme.cardSecondaryButton("Clear record");
    private final Label message = new Label("");

    private String selectedEventId;
    private boolean suppressComboAction;

    /**
     * Builds the participants and attendance workplace and fills the
     * event dropdown with the current events.
     *
     * @param context the application context used for all data access
     */
    public ParticipantsPane(AppContext context) {
        this.context = context;
        setSpacing(12);

        // Show events as "E1 - title" instead of the Java object text.
        eventCombo.setConverter(new javafx.util.StringConverter<Event>() {
            @Override public String toString(Event event) {
                return event == null ? null : event.getEventId() + " - " + event.getTitle();
            }
            @Override public Event fromString(String text) { return null; }
        });

        VBox card = UITheme.card();
        VBox.setVgrow(card, Priority.ALWAYS);

        HBox topRow = new HBox(12);
        topRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Label selectLabel = UITheme.formLabel("Event:");
        eventCombo.setMaxWidth(560);
        eventCombo.setOnAction(e -> {
            if (suppressComboAction) return;
            Event selected = eventCombo.getValue();
            selectedEventId = selected == null ? null : selected.getEventId();
            refresh();
        });
        Button refreshButton = UITheme.cardSecondaryButton("Refresh");
        refreshButton.setOnAction(e -> manualRefresh());
        topRow.getChildren().addAll(selectLabel, eventCombo, refreshButton);

        buildConfirmedTable();
        buildWaitlistTable();
        VBox.setVgrow(confirmedTable, Priority.ALWAYS);

        HBox attendanceButtons = new HBox(10);
        presentButton.setOnAction(e -> setAttendance(AttendanceStatus.PRESENT));
        absentButton.setOnAction(e -> setAttendance(AttendanceStatus.ABSENT));
        clearButton.setOnAction(e -> setAttendance(AttendanceStatus.NOT_RECORDED));
        attendanceButtons.getChildren().addAll(
                UITheme.cardText("Attendance:"), presentButton, absentButton, clearButton);

        message.setWrapText(true);
        message.setStyle("-fx-text-fill: " + UITheme.ORANGE + "; -fx-font-size: 13px; -fx-font-weight: bold;");

        card.getChildren().addAll(
                UITheme.cardTitle("Participants and attendance"),
                topRow,
                eventSummary,
                UITheme.cardSectionTitle("Confirmed participants"),
                confirmedTable,
                attendanceButtons,
                UITheme.cardSectionTitle("Waitlist (first in, first out)"),
                waitlistTable,
                message);
        getChildren().add(card);
        refreshEventChoices();
    }

    /**
     * Shows the participants of the given event. Called by the
     * coordinator screen when another tab wants to show a specific
     * event; the latest data is reloaded first.
     *
     * @param event the event whose participants are shown
     */
    public void showEvent(Event event) {
        selectedEventId = event == null ? null : event.getEventId();
        try {
            context.reloadIfChanged();
        } catch (RuntimeException e) {
            message.setText("Could not reload the latest data: " + e.getMessage());
        }
        refreshEventChoices();
    }

    /**
     * Reloads the latest state from SQLite first and refreshes all
     * tables. Called by the explicit Refresh button.
     */
    public void manualRefresh() {
        try {
            context.reloadFromDatabase();
            refreshEventChoices();
        } catch (RuntimeException e) {
            message.setText("Could not reload participants from the database: " + e.getMessage());
        }
    }

    /**
     * Refreshes after the automatic background refresh applied a new
     * snapshot. Skips updating while the dropdown popup is open so a
     * user selection is never interrupted.
     */
    public void refreshFromSync() {
        if (eventCombo.isShowing()) {
            return;
        }
        refreshEventChoices();
    }

    /**
     * Reloads the event dropdown and the tables from the current data
     * while preserving the selected event and confirmed participant by
     * ID.
     */
    public void refreshEventChoices() {
        String desiredEventId = selectedEventId;
        if (desiredEventId == null && eventCombo.getValue() != null) {
            desiredEventId = eventCombo.getValue().getEventId();
        }

        suppressComboAction = true;
        try {
            eventChoices.setAll(context.getEvents());
            Event match = findEventById(desiredEventId);
            if (match != null) {
                eventCombo.setValue(match);
                selectedEventId = match.getEventId();
            } else if (!eventChoices.isEmpty()) {
                eventCombo.setValue(eventChoices.get(0));
                selectedEventId = eventChoices.get(0).getEventId();
            } else {
                eventCombo.setValue(null);
                selectedEventId = null;
            }
        } finally {
            suppressComboAction = false;
        }
        refresh();
    }

    /**
     * Finds an event by ID inside the dropdown's choices
     * (case-insensitive).
     *
     * @param eventId the event ID to find
     * @return the matching event, or {@code null} when not present
     */
    private Event findEventById(String eventId) {
        if (eventId == null) return null;
        for (Event event : eventChoices) {
            if (event.getEventId().equalsIgnoreCase(eventId)) {
                return event;
            }
        }
        return null;
    }

    private void buildConfirmedTable() {
        TableColumn<RegistrationRow, String> idColumn = new TableColumn<>("Participant ID");
        idColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().registration.getParticipant().getParticipantId()));
        idColumn.setPrefWidth(130);

        TableColumn<RegistrationRow, String> nameColumn = new TableColumn<>("Name");
        nameColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().registration.getParticipant().getFullName()));

        TableColumn<RegistrationRow, String> detailColumn = new TableColumn<>("Details");
        detailColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().registration.getParticipant().describe()));
        detailColumn.setPrefWidth(260);
        UITheme.showFullText(detailColumn);

        TableColumn<RegistrationRow, String> attendanceColumn = new TableColumn<>("Attendance");
        attendanceColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().registration.getAttendanceStatus().name()));
        attendanceColumn.setPrefWidth(110);

        confirmedTable.getColumns().setAll(idColumn, nameColumn, detailColumn, attendanceColumn);
        for (TableColumn<?, ?> column : confirmedTable.getColumns()) {
            column.setMinWidth(column.getPrefWidth());
        }
        confirmedTable.setPlaceholder(new Label("No confirmed participants."));
        confirmedTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
    }

    private void buildWaitlistTable() {
        TableColumn<RegistrationRow, String> positionColumn = new TableColumn<>("Position");
        positionColumn.setCellValueFactory(data -> new SimpleStringProperty(
                String.valueOf(data.getValue().position)));
        positionColumn.setPrefWidth(80);

        TableColumn<RegistrationRow, String> nameColumn = new TableColumn<>("Participant");
        nameColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().registration.getParticipant().describe()));

        waitlistTable.getColumns().setAll(positionColumn, nameColumn);
        waitlistTable.setPlaceholder(new Label("The waitlist is empty."));
        waitlistTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        waitlistTable.setPrefHeight(150);
    }

    // One row of the tables (a registration plus the waitlist position,
    // which is 0 for confirmed participants).
    private static class RegistrationRow {
        private final Registration registration;
        private final int position;

        RegistrationRow(Registration registration, int position) {
            this.registration = registration;
            this.position = position;
        }
    }

    private void refresh() {
        RegistrationRow previouslySelected = confirmedTable.getSelectionModel().getSelectedItem();
        String selectedParticipantId = previouslySelected == null
                ? null : previouslySelected.registration.getParticipant().getParticipantId();

        Event currentSelection = eventCombo.getValue();
        Event event = currentSelection == null ? null : context.findEvent(currentSelection.getEventId());
        if (event == null) {
            event = currentSelection;
        }

        confirmedRows.clear();
        waitlistRows.clear();
        if (event == null) {
            eventSummary.setText("No events exist yet. Publish an event first.");
            return;
        }
        eventSummary.setText(event.getEventId() + " - " + event.getTitle()
                + " | " + event.getParticipationType() + " | Status: " + event.getStatus()
                + " | Capacity: " + event.getCapacity()
                + " | Confirmed: " + event.getConfirmedCount()
                + " | Waitlisted: " + event.getWaitlistCount());

        // The waitlist is shown through the event's FIFO Queue (ArrayDeque):
        // the first waiting participant is the head of the queue, so the
        // table shows exactly the order in which promotions will happen.
        Queue<Registration> waitlist = event.waitlistQueue();
        int position = 0;
        while (!waitlist.isEmpty()) {
            position++;
            waitlistRows.add(new RegistrationRow(waitlist.poll(), position));
        }

        RegistrationRow rowToRestore = null;
        for (Registration registration : event.getRegistrations()) {
            if (registration.getStatus() == RegistrationStatus.CONFIRMED) {
                RegistrationRow row = new RegistrationRow(registration, 0);
                confirmedRows.add(row);
                if (selectedParticipantId != null
                        && registration.getParticipant().getParticipantId()
                        .equalsIgnoreCase(selectedParticipantId)) {
                    rowToRestore = row;
                }
            }
        }
        if (rowToRestore != null) {
            confirmedTable.getSelectionModel().select(rowToRestore);
        }
    }

    private void setAttendance(AttendanceStatus status) {
        Event event = eventCombo.getValue();
        RegistrationRow row = confirmedTable.getSelectionModel().getSelectedItem();
        if (event == null || row == null) {
            message.setText("Select a confirmed participant first.");
            return;
        }
        if (event.getStatus() == EventStatus.CANCELLED) {
            message.setText("This event is cancelled. Attendance cannot be recorded.");
            return;
        }
        try {
            context.recordAttendance(row.registration, event, status);
            message.setText("Attendance recorded for "
                    + row.registration.getParticipant().getFullName() + ": " + status.name() + ".");
        } catch (RegistrationException e) {
            message.setText(e.getMessage());
        } catch (RuntimeException e) {
            message.setText("The attendance could not be saved: " + e.getMessage());
        }
        refreshEventChoices();
    }
}
