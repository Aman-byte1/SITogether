package com.sitogether.gui;

import com.sitogether.app.AppContext;
import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.StaffRole;
import com.sitogether.model.ClubGathering;
import com.sitogether.model.Event;
import com.sitogether.model.GuestSpeaker;
import com.sitogether.model.Room;
import com.sitogether.model.Seminar;
import com.sitogether.model.Workshop;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

// EventFormPane is the form the coordinator uses to publish a new event
// and to edit an existing one. The same layout is reused for both jobs:
// in edit mode the fields are filled with the event's values and the
// button says "Save changes" instead of "Publish event".
public class EventFormPane extends VBox {

    private final AppContext context;
    private final Runnable onEventChanged; // lets the coordinator screen refresh its tables
    private Event editingEvent;            // null while creating a new event

    // Event information
    private final TextField titleField = new TextField();
    private final TextArea descriptionField = new TextArea();
    private final ComboBox<String> typeCombo = new ComboBox<>(
            FXCollections.observableArrayList("Seminar", "Workshop", "Club Gathering"));

    // Audience
    private final ComboBox<String> participationCombo = new ComboBox<>(
            FXCollections.observableArrayList("Optional (participants register themselves)",
                    "Mandatory (audience is enrolled automatically)"));
    private final ComboBox<String> scopeCombo = new ComboBox<>(FXCollections.observableArrayList(
            "All students", "Selected students (department and year)", "All staff members",
            "Selected staff roles", "Students and staff together"));
    private final ComboBox<String> departmentCombo = new ComboBox<>(FXCollections.observableArrayList(
            "AI", "EE", "Space Science", "Nuclear Engineering", "Biotechnology", "ME"));
    private final ComboBox<String> yearCombo = new ComboBox<>(FXCollections.observableArrayList(
            "Any year", "1", "2", "3", "4", "5", "6", "7"));
    private final Label departmentLabel = UITheme.formLabel("Department:");
    private final Label yearLabel = UITheme.formLabel("Year:");
    private final Label rolesLabel = UITheme.formLabel("Staff roles:");
    private final FlowPane rolesPane = new FlowPane(10, 8);
    private final Label audienceHint = UITheme.cardHint("");

    // Schedule and room
    private final TextField capacityField = new TextField();
    private final Label capacityNote = UITheme.cardHint("");
    private final DatePicker datePicker = new DatePicker();
    private final TextField startField = new TextField();
    private final TextField endField = new TextField();
    private final ComboBox<Room> roomCombo = new ComboBox<>();
    private final Label roomHint = UITheme.cardHint("");

    // Guest speaker
    private final CheckBox speakerCheckBox = new CheckBox("This event has a guest speaker");
    private final TextField speakerNameField = new TextField();
    private final TextField speakerOrgField = new TextField();
    private final TextField speakerTopicField = new TextField();
    private final TextField speakerContactField = new TextField();

    private final Label modeLabel = UITheme.cardTitle("Publish a new event");
    private final Button submitButton = UITheme.primaryButton("Publish event");
    private final Button resetButton = UITheme.cardSecondaryButton("Back to new event");
    private final Label formMessage = new Label("");

    // Shown only while editing an existing event. It explains why the type
    // and audience fields are disabled: saveEditedEvent() only writes title,
    // description, schedule, capacity, room and guest speaker back to the
    // database, so changes in those fields could never be saved. Instead of
    // letting the coordinator type changes that are silently dropped, the
    // fields are locked and the reason is displayed here.
    private final Label lockedFieldsNote = UITheme.cardHint(
            "Note: the event type, participation type, audience scope, department, "
            + "academic year and staff roles cannot be changed anymore after an "
            + "event has been published. These settings are locked while editing. "
            + "Title, description, date, time, capacity, room and guest speaker "
            + "stay editable.");

    public EventFormPane(AppContext context, Runnable onEventChanged) {
        this.context = context;
        this.onEventChanged = onEventChanged;
        setSpacing(14);
        buildForm();
        applyAudienceVisibility();
        resetToCreateMode();
    }

    private void buildForm() {
        getChildren().add(modeLabel);

        VBox card = UITheme.card();
        VBox.setVgrow(card, Priority.ALWAYS);

        // The note sits at the top of the form and is only visible in edit
        // mode (see applyTypeAndAudienceLock()).
        lockedFieldsNote.setVisible(false);
        lockedFieldsNote.setManaged(false);
        card.getChildren().add(lockedFieldsNote);

        // ----- section 1: event information -----
        card.getChildren().add(UITheme.cardSectionTitle("1. Event information"));
        titleField.setPromptText("Event title");
        descriptionField.setPromptText("Short description of the event");
        descriptionField.setPrefRowCount(2);
        descriptionField.setWrapText(true);
        typeCombo.setMaxWidth(Double.MAX_VALUE);
        GridPane infoGrid = formGrid();
        infoGrid.add(UITheme.formLabel("Title:"), 0, 0);
        infoGrid.add(titleField, 1, 0);
        infoGrid.add(UITheme.formLabel("Description:"), 0, 1);
        infoGrid.add(descriptionField, 1, 1);
        infoGrid.add(UITheme.formLabel("Event type:"), 0, 2);
        infoGrid.add(typeCombo, 1, 2);
        card.getChildren().add(infoGrid);

        // ----- section 2: audience -----
        card.getChildren().add(UITheme.cardSectionTitle("2. Audience and participation"));
        participationCombo.setMaxWidth(Double.MAX_VALUE);
        scopeCombo.setMaxWidth(Double.MAX_VALUE);
        departmentCombo.setMaxWidth(Double.MAX_VALUE);
        yearCombo.setMaxWidth(Double.MAX_VALUE);

        for (StaffRole role : StaffRole.values()) {
            CheckBox roleBox = new CheckBox(role.getDisplayName());
            roleBox.setStyle("-fx-text-fill: " + UITheme.TEAL + ";");
            roleBox.selectedProperty().addListener((obs, old, val) -> updateCapacityNote());
            rolesPane.getChildren().add(roleBox);
        }

        GridPane audienceGrid = formGrid();
        audienceGrid.add(UITheme.formLabel("Participation:"), 0, 0);
        audienceGrid.add(participationCombo, 1, 0);
        audienceGrid.add(UITheme.formLabel("Audience:"), 0, 1);
        audienceGrid.add(scopeCombo, 1, 1);
        audienceGrid.add(departmentLabel, 0, 2);
        audienceGrid.add(departmentCombo, 1, 2);
        audienceGrid.add(yearLabel, 0, 3);
        audienceGrid.add(yearCombo, 1, 3);
        audienceGrid.add(rolesLabel, 0, 4);
        audienceGrid.add(rolesPane, 1, 4);
        card.getChildren().addAll(audienceGrid, audienceHint);

        participationCombo.valueProperty().addListener((obs, old, val) -> {
            boolean mandatory = val != null && val.startsWith("Mandatory");
            capacityField.setDisable(mandatory);
            updateCapacityNote();
        });
        scopeCombo.valueProperty().addListener((obs, old, val) -> {
            applyAudienceVisibility();
            updateCapacityNote();
        });
        departmentCombo.valueProperty().addListener((obs, old, val) -> updateCapacityNote());
        yearCombo.valueProperty().addListener((obs, old, val) -> updateCapacityNote());

        // ----- section 3: schedule and room -----
        card.getChildren().add(UITheme.cardSectionTitle("3. Schedule, room and capacity"));
        capacityField.setPromptText("Maximum number of participants");
        datePicker.setPromptText("Event date");
        startField.setPromptText("HH:MM");
        endField.setPromptText("HH:MM");
        startField.setPrefWidth(110);
        endField.setPrefWidth(110);
        roomCombo.setMaxWidth(Double.MAX_VALUE);

        HBox timeRow = new HBox(10);
        timeRow.setAlignment(Pos.CENTER_LEFT);
        Label fromLabel = new Label("from");
        Label toLabel = new Label("to");
        fromLabel.setStyle("-fx-text-fill: " + UITheme.TEAL + ";");
        toLabel.setStyle("-fx-text-fill: " + UITheme.TEAL + ";");
        timeRow.getChildren().addAll(datePicker, fromLabel, startField, toLabel, endField);

        Button findRoomsButton = UITheme.cardSecondaryButton("Find available rooms");
        findRoomsButton.setOnAction(e -> findAvailableRooms());
        HBox roomRow = new HBox(10);
        roomRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(roomCombo, Priority.ALWAYS);
        roomRow.getChildren().addAll(roomCombo, findRoomsButton);

        GridPane scheduleGrid = formGrid();
        scheduleGrid.add(UITheme.formLabel("Capacity:"), 0, 0);
        scheduleGrid.add(capacityField, 1, 0);
        scheduleGrid.add(new VBox(2, capacityNote), 2, 0);
        scheduleGrid.add(UITheme.formLabel("Date and time:"), 0, 1);
        scheduleGrid.add(timeRow, 1, 1);
        scheduleGrid.add(UITheme.formLabel("Room:"), 0, 2);
        scheduleGrid.add(roomRow, 1, 2);
        scheduleGrid.add(new VBox(2, roomHint), 2, 2);
        card.getChildren().add(scheduleGrid);

        // ----- section 4: guest speaker -----
        card.getChildren().add(UITheme.cardSectionTitle("4. Guest speaker (optional)"));
        speakerCheckBox.setStyle("-fx-text-fill: " + UITheme.TEAL + "; -fx-font-weight: bold;");
        GridPane speakerGrid = formGrid();
        speakerNameField.setPromptText("Speaker name");
        speakerOrgField.setPromptText("Organization");
        speakerTopicField.setPromptText("Presentation topic");
        speakerContactField.setPromptText("Email or phone (private, never shown to participants)");
        speakerGrid.add(UITheme.formLabel("Speaker:"), 0, 0);
        speakerGrid.add(speakerNameField, 1, 0);
        speakerGrid.add(UITheme.formLabel("Organization:"), 0, 1);
        speakerGrid.add(speakerOrgField, 1, 1);
        speakerGrid.add(UITheme.formLabel("Topic:"), 0, 2);
        speakerGrid.add(speakerTopicField, 1, 2);
        speakerGrid.add(UITheme.formLabel("Contact:"), 0, 3);
        speakerGrid.add(speakerContactField, 1, 3);
        card.getChildren().addAll(speakerCheckBox, speakerGrid);

        // ----- buttons -----
        HBox buttonRow = new HBox(12);
        submitButton.setOnAction(e -> submit());
        resetButton.setOnAction(e -> resetToCreateMode());
        buttonRow.getChildren().addAll(submitButton, resetButton);

        formMessage.setWrapText(true);
        formMessage.setStyle("-fx-text-fill: " + UITheme.ORANGE + "; -fx-font-size: 13px; -fx-font-weight: bold;");

        getChildren().addAll(card, buttonRow, formMessage);

        speakerCheckBox.selectedProperty().addListener((obs, old, val) -> updateSpeakerFields());
        updateSpeakerFields();
    }

    private GridPane formGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(10);
        // Fixed widths for the label and hint columns; the input column
        // takes the remaining space. Without these constraints the columns
        // squeeze each other and labels end up shortened with "...".
        javafx.scene.layout.ColumnConstraints labelColumn =
                new javafx.scene.layout.ColumnConstraints(140);
        javafx.scene.layout.ColumnConstraints inputColumn =
                new javafx.scene.layout.ColumnConstraints();
        inputColumn.setHgrow(Priority.ALWAYS);
        javafx.scene.layout.ColumnConstraints noteColumn =
                new javafx.scene.layout.ColumnConstraints(280);
        grid.getColumnConstraints().addAll(labelColumn, inputColumn, noteColumn);
        return grid;
    }

    // Shows or hides the audience questions depending on the selected scope.
    private void applyAudienceVisibility() {
        String scope = scopeCombo.getValue();
        boolean selectedStudents = "Selected students (department and year)".equals(scope);
        boolean selectedRoles = "Selected staff roles".equals(scope);
        boolean studentsAndStaff = "Students and staff together".equals(scope);

        departmentLabel.setVisible(selectedStudents);
        departmentLabel.setManaged(selectedStudents);
        departmentCombo.setVisible(selectedStudents);
        departmentCombo.setManaged(selectedStudents);
        yearLabel.setVisible(selectedStudents);
        yearLabel.setManaged(selectedStudents);
        yearCombo.setVisible(selectedStudents);
        yearCombo.setManaged(selectedStudents);
        rolesLabel.setVisible(selectedRoles || studentsAndStaff);
        rolesLabel.setManaged(selectedRoles || studentsAndStaff);
        rolesPane.setVisible(selectedRoles || studentsAndStaff);
        rolesPane.setManaged(selectedRoles || studentsAndStaff);

        if (selectedStudents) {
            audienceHint.setText("Only students of the selected department (and year) match this audience.");
        } else if (selectedRoles) {
            audienceHint.setText("Only staff members with at least one selected role match this audience.");
        } else if (studentsAndStaff) {
            audienceHint.setText("All students are included. Leave every staff role unchecked to include all staff members.");
        } else {
            audienceHint.setText("");
        }
    }

    // For mandatory events the capacity is the number of eligible
    // participants (the same rule the console version used), so the field
    // is disabled and the note shows the computed number.
    private void updateCapacityNote() {
        if (editingEvent != null) {
            // Edit mode: the capacity stored with the published event must
            // not be silently recomputed here, so the note only explains.
            capacityNote.setText(isMandatory()
                    ? "Mandatory event: the capacity follows the eligible audience and cannot be changed here."
                    : "Choose the maximum number of participants.");
            return;
        }
        boolean mandatory = isMandatory();
        if (mandatory) {
            int eligible = countEligible();
            capacityField.setText(String.valueOf(eligible));
            capacityNote.setText("Capacity is set automatically: " + eligible
                    + " eligible participant(s).");
        } else {
            capacityNote.setText("Choose the maximum number of participants.");
        }
    }

    // Locks or unlocks the fields that define WHAT an event is and WHO is
    // invited. They are disabled while an existing event is edited (their
    // changes are not saved by updateEventDetails) and enabled again as
    // soon as the form returns to create mode. The values stay visible so
    // the coordinator can still see the settings of the published event.
    private void applyTypeAndAudienceLock() {
        boolean editing = editingEvent != null;
        typeCombo.setDisable(editing);
        participationCombo.setDisable(editing);
        scopeCombo.setDisable(editing);
        departmentCombo.setDisable(editing);
        yearCombo.setDisable(editing);
        for (javafx.scene.Node node : rolesPane.getChildren()) {
            ((CheckBox) node).setDisable(editing);
        }
        lockedFieldsNote.setVisible(editing);
        lockedFieldsNote.setManaged(editing);
    }

    private void updateSpeakerFields() {
        boolean hasSpeaker = speakerCheckBox.isSelected();
        speakerNameField.setDisable(!hasSpeaker);
        speakerOrgField.setDisable(!hasSpeaker);
        speakerTopicField.setDisable(!hasSpeaker);
        speakerContactField.setDisable(!hasSpeaker);
    }

    private boolean isMandatory() {
        String value = participationCombo.getValue();
        return value != null && value.startsWith("Mandatory");
    }

    private int countEligible() {
        String scopeText = scopeCombo.getValue();
        EventScope scope = scopeFor(scopeText);
        String department = departmentCombo.getValue() == null ? "" : departmentCombo.getValue();
        int year = "Any year".equals(yearCombo.getValue()) || yearCombo.getValue() == null
                ? 0 : Integer.parseInt(yearCombo.getValue());
        return context.getEventManager().countEligibleStudents(scope, department, year)
                + context.getEventManager().countEligibleStaff(scope, selectedRoles());
    }

    private EventScope scopeFor(String scopeText) {
        if ("Selected students (department and year)".equals(scopeText)) return EventScope.SELECTED_STUDENTS;
        if ("All staff members".equals(scopeText)) return EventScope.ALL_STAFF;
        if ("Selected staff roles".equals(scopeText)) return EventScope.SELECTED_STAFF_ROLES;
        if ("Students and staff together".equals(scopeText)) return EventScope.STUDENTS_AND_STAFF;
        return EventScope.ALL_STUDENTS;
    }

    private ArrayList<StaffRole> selectedRoles() {
        ArrayList<StaffRole> roles = new ArrayList<>();
        int index = 0;
        for (javafx.scene.Node node : rolesPane.getChildren()) {
            CheckBox box = (CheckBox) node;
            if (box.isSelected()) roles.add(StaffRole.values()[index]);
            index++;
        }
        return roles;
    }

    private void selectRoles(List<StaffRole> roles) {
        int index = 0;
        for (javafx.scene.Node node : rolesPane.getChildren()) {
            ((CheckBox) node).setSelected(roles.contains(StaffRole.values()[index]));
            index++;
        }
    }

    // ---------- room search ----------

    private void findAvailableRooms() {
        String problem = checkScheduleInput();
        if (problem != null) {
            roomCombo.getItems().clear();
            roomHint.setText(problem);
            return;
        }
        int capacity = readCapacity();
        if (capacity <= 0) {
            roomHint.setText("Enter a capacity first (at least 1).");
            return;
        }
        try {
            context.reloadIfChanged();
        } catch (RuntimeException ignored) {
            // Fall back to current loaded state.
        }
        ObservableList<Room> freeRooms = FXCollections.observableArrayList(
                context.getRoomManager().recommendRooms(datePicker.getValue(),
                        LocalTime.parse(startField.getText().trim()),
                        LocalTime.parse(endField.getText().trim()),
                        capacity, editingEvent));
        roomCombo.setItems(freeRooms);
        if (freeRooms.isEmpty()) {
            roomHint.setText("No room is available for " + capacity + " participants at that time. "
                    + "Change the date, the time or the capacity and search again.");
        } else {
            roomCombo.getSelectionModel().selectFirst();
            roomHint.setText("Recommended room: " + freeRooms.get(0).getRoomName()
                    + " (smallest suitable room first). " + freeRooms.size() + " room(s) available.");
        }
    }

    // ---------- create and edit modes ----------

    // Fills the form with an existing event: edit mode.
    public void editEvent(Event event) {
        Event latest = context.findEvent(event.getEventId());
        editingEvent = latest != null ? latest : event;
        event = editingEvent;
        modeLabel.setText("Edit event " + event.getEventId() + " - " + event.getTitle());
        submitButton.setText("Save changes");

        titleField.setText(event.getTitle());
        descriptionField.setText(event.getDescription());
        typeCombo.setValue(event.getEventType());
        participationCombo.setValue(event.getParticipationType() == ParticipationType.MANDATORY
                ? "Mandatory (audience is enrolled automatically)"
                : "Optional (participants register themselves)");
        scopeCombo.setValue(scopeText(event.getEventScope()));
        departmentCombo.setValue(event.getTargetDepartment() == null || event.getTargetDepartment().isEmpty()
                ? "AI" : event.getTargetDepartment());
        yearCombo.setValue(event.getTargetYear() == 0 ? "Any year" : String.valueOf(event.getTargetYear()));
        selectRoles(event.getTargetStaffRoles());
        capacityField.setText(String.valueOf(event.getCapacity()));
        datePicker.setValue(event.getDate());
        startField.setText(event.getStartTime().toString());
        endField.setText(event.getEndTime().toString());
        roomCombo.setItems(FXCollections.observableArrayList(event.getRoom()));
        roomCombo.setValue(event.getRoom());
        roomHint.setText("The event currently uses room " + event.getRoom().getRoomName()
                + ". Search for available rooms to change it.");

        GuestSpeaker speaker = event.getGuestSpeaker();
        speakerCheckBox.setSelected(speaker != null);
        if (speaker != null) {
            speakerNameField.setText(speaker.getName());
            speakerOrgField.setText(speaker.getOrganization());
            speakerTopicField.setText(speaker.getTopic());
            speakerContactField.setText(speaker.getContact());
        } else {
            speakerNameField.clear();
            speakerOrgField.clear();
            speakerTopicField.clear();
            speakerContactField.clear();
        }
        applyAudienceVisibility();
        updateCapacityNote();
        updateSpeakerFields();
        applyTypeAndAudienceLock();
        formMessage.setText("");
    }

    // Clears the form: create mode.
    public void resetToCreateMode() {
        editingEvent = null;
        modeLabel.setText("Publish a new event");
        submitButton.setText("Publish event");
        titleField.clear();
        descriptionField.clear();
        typeCombo.setValue("Seminar");
        participationCombo.setValue("Optional (participants register themselves)");
        scopeCombo.setValue("All students");
        departmentCombo.setValue("AI");
        yearCombo.setValue("Any year");
        selectRoles(new ArrayList<>());
        capacityField.clear();
        datePicker.setValue(null);
        startField.clear();
        endField.clear();
        roomCombo.getItems().clear();
        roomHint.setText("Enter the schedule and capacity, then click \"Find available rooms\".");
        speakerCheckBox.setSelected(false);
        applyAudienceVisibility();
        updateCapacityNote();
        updateSpeakerFields();
        applyTypeAndAudienceLock();
        formMessage.setText("");
    }

    private String scopeText(EventScope scope) {
        switch (scope) {
            case SELECTED_STUDENTS: return "Selected students (department and year)";
            case ALL_STAFF: return "All staff members";
            case SELECTED_STAFF_ROLES: return "Selected staff roles";
            case STUDENTS_AND_STAFF: return "Students and staff together";
            default: return "All students";
        }
    }

    // ---------- submit ----------

    private void submit() {
        if (editingEvent == null) {
            publishNewEvent();
        } else {
            saveEditedEvent();
        }
    }

    private void publishNewEvent() {
        String problem = validateAll();
        if (problem != null) {
            formMessage.setText(problem);
            return;
        }
        if (isMandatory() && countEligible() == 0) {
            formMessage.setText("There are no eligible participants for this audience yet. Event not created.");
            return;
        }

        try {
            Room room = roomCombo.getValue();
            GuestSpeaker speaker = readSpeaker();
            boolean mandatory = isMandatory();
            Event published = context.publishNewEvent(
                    id -> createEventOfType(id, room, speaker));
            int enrolled = published.getConfirmedCount();
            // Reset the form first, THEN show the message, so the success
            // text is not cleared by the reset.
            resetToCreateMode();
            onEventChanged.run();
            formMessage.setText("Event " + published.getEventId() + " published successfully. Confirmed room: "
                    + room.getRoomName()
                    + (mandatory ? ". " + enrolled + " eligible participant(s) enrolled automatically." : ""));
        } catch (RuntimeException e) {
            formMessage.setText("The event could not be saved: " + e.getMessage());
        }
    }

    private void saveEditedEvent() {
        Event event = editingEvent;
        if (event.getStatus() == com.sitogether.enums.EventStatus.CANCELLED) {
            formMessage.setText("This event is cancelled. Cancelled events cannot be updated.");
            return;
        }
        String problem = validateAll();
        if (problem != null) {
            formMessage.setText(problem);
            return;
        }

        // Keep the current values of every field this method may change. If
        // saving fails, they are restored, so the event object really stays
        // "not saved" - the same honesty rule as for the message below.
        String oldTitle = event.getTitle();
        String oldDescription = event.getDescription();
        LocalDate oldDate = event.getDate();
        LocalTime oldStart = event.getStartTime();
        LocalTime oldEnd = event.getEndTime();
        int oldCapacity = event.getCapacity();
        Room oldRoom = event.getRoom();
        GuestSpeaker oldSpeaker = event.getGuestSpeaker();

        try {
            Room room = roomCombo.getValue();
            GuestSpeaker speaker = readSpeaker();

            if (!isMandatory()) {
                int newCapacity = readCapacity();
                if (newCapacity > room.getCapacity()) {
                    formMessage.setText(room.getRoomName() + " only has " + room.getCapacity()
                            + " seats. Enter a smaller capacity or choose another room.");
                    return;
                }
                if (newCapacity < event.getConfirmedCount()) {
                    formMessage.setText("You already have " + event.getConfirmedCount()
                            + " confirmed participants. The capacity cannot be smaller than that.");
                    return;
                }
            }

            if (!context.getRoomManager().isAvailable(room, datePicker.getValue(),
                    LocalTime.parse(startField.getText().trim()),
                    LocalTime.parse(endField.getText().trim()), event)) {
                formMessage.setText(room.getRoomName() + " is already booked at that time by another event. "
                        + "The event was not changed. Try another time or room.");
                return;
            }

            // All checks passed: apply the changes and save.
            event.setTitle(titleField.getText().trim());
            event.setDescription(descriptionField.getText().trim());
            event.setDate(datePicker.getValue());
            event.setStartTime(LocalTime.parse(startField.getText().trim()));
            event.setEndTime(LocalTime.parse(endField.getText().trim()));
            event.setCapacity(isMandatory() ? event.getCapacity() : readCapacity());
            event.setRoom(room);
            event.setGuestSpeaker(speaker);
            context.updateEventDetails(event);
            Event latest = context.findEvent(event.getEventId());
            if (latest != null) {
                editingEvent = latest;
            }

            // The success message is only shown after the database write
            // returned without an error - never for a failed save.
            formMessage.setText("Event " + event.getEventId() + " updated successfully.");
            onEventChanged.run();
        } catch (RuntimeException e) {
            // Undo every in-memory change so the screen and the database
            // agree that the event was NOT updated.
            event.setTitle(oldTitle);
            event.setDescription(oldDescription);
            event.setDate(oldDate);
            event.setStartTime(oldStart);
            event.setEndTime(oldEnd);
            event.setCapacity(oldCapacity);
            event.setRoom(oldRoom);
            event.setGuestSpeaker(oldSpeaker);
            formMessage.setText("The changes could not be saved: " + e.getMessage());
            onEventChanged.run();
        }
    }

    // ---------- validation helpers ----------

    private String validateAll() {
        if (titleField.getText().trim().isEmpty()) return "Please enter a title.";
        if (descriptionField.getText().trim().isEmpty()) return "Please enter a description.";
        if (typeCombo.getValue() == null) return "Please choose an event type.";
        if (participationCombo.getValue() == null) return "Please choose the participation type.";
        if (scopeCombo.getValue() == null) return "Please choose the audience.";

        if (!isMandatory()) {
            int capacity = readCapacity();
            if (capacity <= 0) return "Please enter a capacity of at least 1.";
        }

        String scheduleProblem = checkScheduleInput();
        if (scheduleProblem != null) return scheduleProblem;

        if (roomCombo.getValue() == null) {
            return "Please choose a room. Click \"Find available rooms\" to see free rooms.";
        }
        if (speakerCheckBox.isSelected()
                && (speakerNameField.getText().trim().isEmpty()
                || speakerOrgField.getText().trim().isEmpty()
                || speakerTopicField.getText().trim().isEmpty())) {
            return "Please fill in the speaker name, organization and topic "
                    + "(or uncheck \"This event has a guest speaker\").";
        }
        return null;
    }

    // Checks date, start time, end time and their order.
    private String checkScheduleInput() {
        if (datePicker.getValue() == null) return "Please choose a date.";
        try {
            LocalTime start = LocalTime.parse(startField.getText().trim());
            LocalTime end = LocalTime.parse(endField.getText().trim());
            if (!end.isAfter(start)) {
                return "The end time must be after the start time (" + start + ").";
            }
        } catch (DateTimeParseException e) {
            return "Invalid time. Please enter times in HH:MM format (for example 09:30).";
        }
        return null;
    }

    private int readCapacity() {
        try {
            return Integer.parseInt(capacityField.getText().trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private GuestSpeaker readSpeaker() {
        if (!speakerCheckBox.isSelected()) return null;
        String contact = speakerContactField.getText().trim();
        return new GuestSpeaker(speakerNameField.getText().trim(),
                speakerOrgField.getText().trim(), speakerTopicField.getText().trim(),
                contact.isEmpty() ? "Not provided" : contact);
    }

    // Builds the correct event subclass from the selected type.
    private Event createEventOfType(String id, Room room, GuestSpeaker speaker) {
        String title = titleField.getText().trim();
        String description = descriptionField.getText().trim();
        LocalDate date = datePicker.getValue();
        LocalTime start = LocalTime.parse(startField.getText().trim());
        LocalTime end = LocalTime.parse(endField.getText().trim());
        int capacity = isMandatory() ? countEligible() : readCapacity();
        ParticipationType participation = isMandatory()
                ? ParticipationType.MANDATORY : ParticipationType.OPTIONAL;
        EventScope scope = scopeFor(scopeCombo.getValue());
        String department = scope == EventScope.SELECTED_STUDENTS ? departmentCombo.getValue() : "";
        int year = scope == EventScope.SELECTED_STUDENTS
                ? ("Any year".equals(yearCombo.getValue()) ? 0 : Integer.parseInt(yearCombo.getValue()))
                : 0;
        ArrayList<StaffRole> roles = scope == EventScope.SELECTED_STAFF_ROLES
                || scope == EventScope.STUDENTS_AND_STAFF ? selectedRoles() : new ArrayList<>();

        String type = typeCombo.getValue();
        if (type.equals("Workshop")) {
            return new Workshop(id, title, description, date, start, end, capacity,
                    participation, scope, department, year, roles, room, speaker);
        }
        if (type.equals("Club Gathering")) {
            return new ClubGathering(id, title, description, date, start, end, capacity,
                    participation, scope, department, year, roles, room, speaker);
        }
        return new Seminar(id, title, description, date, start, end, capacity,
                participation, scope, department, year, roles, room, speaker);
    }
}
