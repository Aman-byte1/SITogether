package com.sitogether.gui;

import com.sitogether.app.AppContext;
import com.sitogether.enums.AttendanceStatus;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.RegistrationStatus;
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

// ParticipantsPane lets the coordinator pick an event and see its
// confirmed participants and FIFO waitlist, and record attendance for
// confirmed participants (present / absent / clear).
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
        eventCombo.setOnAction(e -> refresh());
        Button refreshButton = UITheme.cardSecondaryButton("Refresh");
        refreshButton.setOnAction(e -> refresh());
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

    // Called by the coordinator screen when another tab wants to show
    // the participants of a specific event.
    public void showEvent(Event event) {
        refreshEventChoices();
        eventCombo.setValue(event);
    }

    // Reloads the event dropdown and the tables from the current data.
    public void refreshEventChoices() {
        Event previouslySelected = eventCombo.getValue();
        eventChoices.setAll(context.getEvents());
        if (previouslySelected != null && eventChoices.contains(previouslySelected)) {
            eventCombo.setValue(previouslySelected);
        } else if (!eventChoices.isEmpty()) {
            eventCombo.setValue(eventChoices.get(0));
        }
        refresh();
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
        Event event = eventCombo.getValue();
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
        for (Registration registration : event.getRegistrations()) {
            if (registration.getStatus() == RegistrationStatus.CONFIRMED) {
                confirmedRows.add(new RegistrationRow(registration, 0));
            }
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
        } catch (RuntimeException e) {
            message.setText("The attendance could not be saved: " + e.getMessage());
        }
        refresh();
    }
}
