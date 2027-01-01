package com.sitogether.gui;

import com.sitogether.app.AppContext;
import com.sitogether.enums.EventPriority;
import com.sitogether.enums.EventScope;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.ResourceCategory;
import com.sitogether.enums.StaffRole;
import com.sitogether.model.ClubGathering;
import com.sitogether.model.Event;
import com.sitogether.model.GuestSpeaker;
import com.sitogether.model.Resource;
import com.sitogether.model.ResourceRequest;
import com.sitogether.model.Room;
import com.sitogether.model.Seminar;
import com.sitogether.model.Workshop;
import com.sitogether.service.ResourceManager;
import com.sitogether.service.SchedulingManager;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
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

/**
 * The form the coordinator uses to publish a new event and to edit an
 * existing one.
 *
 * <p>The same layout is reused for both jobs: in edit mode the fields
 * are filled with the event's values and the button says "Save changes"
 * instead of "Publish event". The form covers all five sections: event
 * information, audience and participation, schedule with priority,
 * multi-room suggestions and capacity, guest speaker, and the resource
 * requests of professor's comment 1.
 *
 * <p>The form never writes to the database directly; every save goes
 * through {@link com.sitogether.app.AppContext} so all validation rules
 * (rooms, capacity, resources) are applied against the latest committed
 * state.
 */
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

    // Priority (professor's comment 2): influences the scheduling
    // suggestions, but never moves existing bookings.
    private final ComboBox<EventPriority> priorityCombo =
            new ComboBox<>(FXCollections.observableArrayList(EventPriority.values()));

    // Multi-room arrangement: the additional rooms the coordinator approved
    // from a suggestion. The main room stays selected in the roomCombo.
    private final List<Room> selectedAdditionalRooms = new ArrayList<>();
    private final Label additionalRoomsLabel = UITheme.cardHint("");
    private final ComboBox<Suggestion> suggestionsCombo = new ComboBox<>();

    // Guest speaker
    private final CheckBox speakerCheckBox = new CheckBox("This event has a guest speaker");
    private final TextField speakerNameField = new TextField();
    private final TextField speakerOrgField = new TextField();
    private final TextField speakerTopicField = new TextField();
    private final TextField speakerContactField = new TextField();

    // Resources (professor's comment 1): the requested resources of the
    // event with their quantities.
    private final ComboBox<Resource> resourceCombo = new ComboBox<>();
    private final TextField resourceQuantityField = new TextField();
    private final ObservableList<ResourceRequest> resourceRequestRows =
            FXCollections.observableArrayList();
    private final TableView<ResourceRequest> resourceRequestTable =
            new TableView<>(resourceRequestRows);
    private final Label resourceHint = UITheme.cardHint("");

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
            + "Title, description, date, time, capacity, room, priority, resources "
            + "and guest speaker stay editable.");

    /**
     * Builds the event form and puts it into create mode.
     *
     * @param context the application context used for all data access
     *                (recommendations, availability checks, saving)
     * @param onEventChanged callback run after a successful save so the
     *                       coordinator screen can refresh its tables
     */
    public EventFormPane(AppContext context, Runnable onEventChanged) {
        this.context = context;
        this.onEventChanged = onEventChanged;
        setSpacing(14);
        buildForm();
        applyAudienceVisibility();
        resetToCreateMode();
    }

    /**
     * Builds all five form sections, the buttons and the status
     * message, and wires the listeners that show and hide audience
     * fields, recompute the capacity note and update the room labels.
     */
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

        // Priority combo with readable names (Low, Normal, High, Critical).
        priorityCombo.setMaxWidth(Double.MAX_VALUE);
        priorityCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(EventPriority priority) {
                return priority == null ? null : priority.getDisplayName();
            }
            @Override public EventPriority fromString(String text) { return null; }
        });

        // The suggestion combo lists the alternatives of the SchedulingManager
        // (multi-room arrangements and alternative time slots). Selecting one
        // applies it to the form; the coordinator reviews it before saving.
        suggestionsCombo.setMaxWidth(Double.MAX_VALUE);
        suggestionsCombo.setPromptText("No suggestions needed");
        suggestionsCombo.setOnAction(e -> {
            Suggestion suggestion = suggestionsCombo.getValue();
            if (suggestion != null) {
                suggestion.action.run();
            }
        });

        // Changing the main room updates the "Extra rooms" summary, so the
        // combined capacity of a multi-room arrangement stays visible.
        roomCombo.valueProperty().addListener((obs, old, newRoom) -> updateRoomLabels());

        GridPane scheduleGrid = formGrid();
        scheduleGrid.add(UITheme.formLabel("Capacity:"), 0, 0);
        scheduleGrid.add(capacityField, 1, 0);
        scheduleGrid.add(new VBox(2, capacityNote), 2, 0);
        scheduleGrid.add(UITheme.formLabel("Date and time:"), 0, 1);
        scheduleGrid.add(timeRow, 1, 1);
        scheduleGrid.add(UITheme.formLabel("Room:"), 0, 2);
        scheduleGrid.add(roomRow, 1, 2);
        scheduleGrid.add(new VBox(2, roomHint), 2, 2);
        scheduleGrid.add(UITheme.formLabel("Priority:"), 0, 3);
        scheduleGrid.add(priorityCombo, 1, 3);
        scheduleGrid.add(new VBox(2, UITheme.cardHint(
                "High/Critical events: the search for alternative times also checks "
                        + "following days. Existing bookings are never moved automatically.")), 2, 3);
        scheduleGrid.add(UITheme.formLabel("Extra rooms:"), 0, 4);
        scheduleGrid.add(additionalRoomsLabel, 1, 4);
        scheduleGrid.add(UITheme.formLabel("Suggestions:"), 0, 5);
        scheduleGrid.add(suggestionsCombo, 1, 5);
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

        // ----- section 5: resources -----
        card.getChildren().add(UITheme.cardSectionTitle("5. Resources (optional)"));
        resourceCombo.setMaxWidth(Double.MAX_VALUE);
        resourceCombo.setPromptText("No resources in the inventory yet");
        resourceCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(Resource resource) {
                return resource == null ? null : resource.getName() + " (" + resource.getCategory().getDisplayName()
                        + ", available: " + resource.getAvailableQuantity() + ")";
            }
            @Override public Resource fromString(String text) { return null; }
        });
        resourceQuantityField.setPromptText("Quantity");
        resourceQuantityField.setPrefWidth(110);

        Button addRequestButton = UITheme.cardSecondaryButton("Add request");
        addRequestButton.setOnAction(e -> addResourceRequest());
        Button removeRequestButton = UITheme.cardSecondaryButton("Remove selected request");
        removeRequestButton.setOnAction(e -> removeResourceRequest());

        HBox resourceRow = new HBox(10);
        resourceRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(resourceCombo, Priority.ALWAYS);
        resourceRow.getChildren().addAll(resourceCombo, resourceQuantityField, addRequestButton);

        buildResourceRequestTable();
        resourceRequestTable.setPrefHeight(140);

        resourceHint.setText("Request the materials and equipment the event needs. Reusable "
                + "equipment is reserved until the event is cancelled or completed; consumable "
                + "material is deducted from the stock.");
        card.getChildren().addAll(resourceRow, resourceRequestTable, resourceHint,
                removeRequestButton);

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

    /**
     * Builds the form grid used for all sections: fixed widths for the
     * label and hint columns, the input column takes the remaining
     * space. Without these constraints the columns squeeze each other
     * and labels end up shortened with {@code "..."}.
     *
     * @return an empty three-column form grid
     */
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

    /**
     * Shows or hides the audience questions (department, year, staff
     * roles) depending on the selected scope, and updates the audience
     * hint.
     */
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

    /**
     * Updates the capacity note next to the capacity field.
     *
     * <p>For mandatory events the capacity is the number of eligible
     * participants (the same rule the console version used), so the
     * field is disabled and the note shows the computed number. In edit
     * mode the stored capacity is never silently recomputed; the note
     * only explains.
     */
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

    /**
     * Locks or unlocks the fields that define WHAT an event is and WHO
     * is invited.
     *
     * <p>They are disabled while an existing event is edited (their
     * changes are not saved by the update) and enabled again as soon as
     * the form returns to create mode. The values stay visible so the
     * coordinator can still see the settings of the published event.
     */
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

    /**
     * Enables the speaker fields when the speaker checkbox is selected
     * and disables them otherwise.
     */
    private void updateSpeakerFields() {
        boolean hasSpeaker = speakerCheckBox.isSelected();
        speakerNameField.setDisable(!hasSpeaker);
        speakerOrgField.setDisable(!hasSpeaker);
        speakerTopicField.setDisable(!hasSpeaker);
        speakerContactField.setDisable(!hasSpeaker);
    }

    /**
     * Returns whether the form currently builds a mandatory event.
     *
     * @return {@code true} when the participation combo selects the
     *         mandatory option
     */
    private boolean isMandatory() {
        String value = participationCombo.getValue();
        return value != null && value.startsWith("Mandatory");
    }

    /**
     * Counts the participants eligible for the currently selected
     * audience, using the same rules the publication will use.
     *
     * @return the number of eligible students and staff members
     */
    private int countEligible() {
        String scopeText = scopeCombo.getValue();
        EventScope scope = scopeFor(scopeText);
        String department = departmentCombo.getValue() == null ? "" : departmentCombo.getValue();
        int year = "Any year".equals(yearCombo.getValue()) || yearCombo.getValue() == null
                ? 0 : Integer.parseInt(yearCombo.getValue());
        return context.getEventManager().countEligibleStudents(scope, department, year)
                + context.getEventManager().countEligibleStaff(scope, selectedRoles());
    }

    /**
     * Maps the readable scope text of the combo back to the
     * {@link com.sitogether.enums.EventScope} value.
     *
     * @param scopeText the text selected in the scope combo
     * @return the matching event scope
     */
    private EventScope scopeFor(String scopeText) {
        if ("Selected students (department and year)".equals(scopeText)) return EventScope.SELECTED_STUDENTS;
        if ("All staff members".equals(scopeText)) return EventScope.ALL_STAFF;
        if ("Selected staff roles".equals(scopeText)) return EventScope.SELECTED_STAFF_ROLES;
        if ("Students and staff together".equals(scopeText)) return EventScope.STUDENTS_AND_STAFF;
        return EventScope.ALL_STUDENTS;
    }

    /**
     * Collects the staff roles selected in the role checkboxes.
     *
     * @return the selected roles; empty when none are selected
     */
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

    /**
     * Selects the given staff roles in the role checkboxes (used when
     * an event is loaded into the form for editing).
     *
     * @param roles the roles to select
     */
    private void selectRoles(List<StaffRole> roles) {
        int index = 0;
        for (javafx.scene.Node node : rolesPane.getChildren()) {
            ((CheckBox) node).setSelected(roles.contains(StaffRole.values()[index]));
            index++;
        }
    }

    // ---------- room search and scheduling suggestions ----------

    /**
     * Runs the room search for the entered schedule and capacity and
     * fills the room combo and the suggestion combo.
     *
     * <p>The room combo always shows the free single rooms (smallest
     * first). The SchedulingManager additionally fills the suggestions
     * with a multi-room arrangement and alternative time slots when no
     * single room fits, together with an explanation of why the big
     * rooms are blocked. Nothing is applied without the coordinator
     * selecting a suggestion.
     */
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
        LocalDate date = datePicker.getValue();
        LocalTime start = LocalTime.parse(startField.getText().trim());
        LocalTime end = LocalTime.parse(endField.getText().trim());

        List<Room> freeRooms = context.getRoomManager().recommendRooms(
                date, start, end, capacity, editingEvent);
        roomCombo.setItems(FXCollections.observableArrayList(freeRooms));

        // The SchedulingManager adds the extra options for the case that no
        // single room fits: a multi-room arrangement and alternative times.
        SchedulingManager.SchedulePlan plan = context.getSchedulingManager().planSchedule(
                date, start, end, capacity, editingEvent, priorityCombo.getValue());
        fillSuggestions(plan, capacity);

        if (!freeRooms.isEmpty()) {
            roomCombo.getSelectionModel().selectFirst();
            selectedAdditionalRooms.clear();
            updateRoomLabels();
            roomHint.setText("Recommended room: " + freeRooms.get(0).getRoomName()
                    + " (smallest suitable room first). " + freeRooms.size() + " room(s) available.");
            return;
        }

        // No single room fits: explain why and point to the suggestions.
        StringBuilder explanation = new StringBuilder(
                "No single room fits " + capacity + " participants at that time. ");
        List<SchedulingManager.BookingConflict> conflicts = plan.getConflicts();
        if (!conflicts.isEmpty()) {
            explanation.append("Big rooms are booked: ");
            for (int i = 0; i < Math.min(conflicts.size(), 2); i++) {
                if (i > 0) explanation.append("; ");
                explanation.append(conflicts.get(i).describe());
            }
            if (conflicts.size() > 2) {
                explanation.append(" (and ").append(conflicts.size() - 2).append(" more)");
            }
            explanation.append(". ");
        }
        explanation.append("See the \"Suggestions\" list below for a multi-room arrangement "
                + "or alternative times - nothing is changed without your approval.");
        roomHint.setText(explanation.toString());
    }

    /**
     * Fills the suggestion combo from the scheduling plan: a multi-room
     * arrangement (when it exists) first, then the alternative time
     * slots. Empty when nothing is suggested, so the combo stays
     * unobtrusive.
     *
     * @param plan the scheduling plan built for the requested slot
     * @param capacity the number of participants entered in the form
     */
    private void fillSuggestions(SchedulingManager.SchedulePlan plan, int capacity) {
        ObservableList<Suggestion> suggestions = FXCollections.observableArrayList();
        if (plan.hasMultiRoom()) {
            List<Room> arrangement = plan.getMultiRoomArrangement();
            StringBuilder label = new StringBuilder("MULTI-ROOM: ");
            StringBuilder names = new StringBuilder();
            for (Room room : arrangement) {
                if (names.length() > 0) names.append(" + ");
                names.append(room.getRoomName()).append(" (").append(room.getCapacity()).append(")");
            }
            label.append(names).append(" - total ").append(plan.getMultiRoomTotalCapacity())
                    .append(" seats for ").append(capacity).append(" participants");
            suggestions.add(new Suggestion(label.toString(), () -> {
                selectedAdditionalRooms.clear();
                selectedAdditionalRooms.addAll(arrangement.subList(1, arrangement.size()));
                roomCombo.setItems(FXCollections.observableArrayList(arrangement.get(0)));
                roomCombo.setValue(arrangement.get(0));
                updateRoomLabels();
            }));
        }
        for (SchedulingManager.TimeSlot slot : plan.getAlternativeSlots()) {
            suggestions.add(new Suggestion(slot.describe(), () -> {
                datePicker.setValue(slot.getDate());
                startField.setText(slot.getStart().toString());
                endField.setText(slot.getEnd().toString());
                selectedAdditionalRooms.clear();
                updateRoomLabels();
                findAvailableRooms(); // re-run the search for the chosen time
            }));
        }
        suggestionsCombo.setItems(suggestions);
        if (!suggestions.isEmpty()) {
            suggestionsCombo.setPromptText("Choose a suggestion and review it");
            suggestionsCombo.setValue(null);
        } else {
            suggestionsCombo.setPromptText("No suggestions needed");
            suggestionsCombo.setValue(null);
        }
    }

    /**
     * Shows the current room selection in the "Extra rooms" label,
     * including the additional rooms of a multi-room arrangement and
     * the combined capacity.
     */
    private void updateRoomLabels() {
        Room mainRoom = roomCombo.getValue();
        if (selectedAdditionalRooms.isEmpty()) {
            additionalRoomsLabel.setText(mainRoom == null
                    ? "None (single room)" : "None (single room " + mainRoom.getRoomName() + ")");
        } else {
            StringBuilder names = new StringBuilder();
            for (Room room : selectedAdditionalRooms) {
                if (names.length() > 0) names.append(", ");
                names.append(room.getRoomName()).append(" (").append(room.getCapacity()).append(")");
            }
            additionalRoomsLabel.setText(names.toString() + " - together with "
                    + mainRoom.getRoomName() + ": " + combinedRoomCapacity() + " seats total. "
                    + "Review the split before saving: the audience is distributed across the rooms.");
        }
    }

    /**
     * Calculates the combined capacity of the selected main room and
     * all additional rooms.
     *
     * @return the total number of seats of the selected rooms
     */
    private int combinedRoomCapacity() {
        Room mainRoom = roomCombo.getValue();
        int total = mainRoom == null ? 0 : mainRoom.getCapacity();
        for (Room room : selectedAdditionalRooms) {
            total += room.getCapacity();
        }
        return total;
    }

    /**
     * One selectable scheduling suggestion: a label for the combo and
     * the action that applies the suggestion to the form (select the
     * arrangement rooms or move the schedule to the alternative slot).
     */
    private static class Suggestion {
        private final String label;
        private final Runnable action;

        /**
         * Creates one suggestion entry.
         *
         * @param label the text shown in the suggestion combo
         * @param action the action that applies the suggestion to the form
         */
        Suggestion(String label, Runnable action) {
            this.label = label;
            this.action = action;
        }

        /**
         * Returns the suggestion label used by the combo.
         *
         * @return the label of this suggestion
         */
        @Override public String toString() { return label; }
    }

    // ---------- resource requests ----------

    private void buildResourceRequestTable() {
        TableColumn<ResourceRequest, String> resourceColumn = new TableColumn<>("Resource");
        resourceColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getResource().getName()));
        resourceColumn.setPrefWidth(160);

        TableColumn<ResourceRequest, String> categoryColumn = new TableColumn<>("Category");
        categoryColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getResource().getCategory().getDisplayName()));
        categoryColumn.setPrefWidth(160);

        TableColumn<ResourceRequest, String> requestedColumn = new TableColumn<>("Requested");
        requestedColumn.setCellValueFactory(data -> new SimpleStringProperty(
                String.valueOf(data.getValue().getRequestedQuantity())));
        requestedColumn.setPrefWidth(85);

        TableColumn<ResourceRequest, String> availableColumn = new TableColumn<>("Available now");
        availableColumn.setCellValueFactory(data -> new SimpleStringProperty(
                String.valueOf(data.getValue().getResource().getAvailableQuantity())));
        availableColumn.setPrefWidth(100);

        TableColumn<ResourceRequest, String> noteColumn = new TableColumn<>("Note");
        noteColumn.setCellValueFactory(data -> new SimpleStringProperty(
                requestNote(data.getValue())));
        noteColumn.setPrefWidth(220);
        UITheme.showFullText(noteColumn);

        resourceRequestTable.getColumns().setAll(resourceColumn, categoryColumn,
                requestedColumn, availableColumn, noteColumn);
        for (TableColumn<?, ?> column : resourceRequestTable.getColumns()) {
            column.setMinWidth(column.getPrefWidth());
        }
        resourceRequestTable.setPlaceholder(new Label(
                "No resources requested. Choose a resource above and click \"Add request\"."));
        resourceRequestTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
    }

    // The warning column: shows a shortage text when the requested
    // quantity is above the currently available stock.
    private String requestNote(ResourceRequest request) {
        int available = request.getResource().getAvailableQuantity();
        if (request.getRequestedQuantity() > available) {
            return "Shortage: only " + available + " available";
        }
        return "Available";
    }

    // Adds one resource request from the combo and the quantity field.
    private void addResourceRequest() {
        Resource resource = resourceCombo.getValue();
        if (resource == null) {
            resourceHint.setText("There is no resource selected. Add resources to the "
                    + "inventory in the \"Resources\" tab first.");
            return;
        }
        int quantity;
        try {
            quantity = Integer.parseInt(resourceQuantityField.getText().trim());
        } catch (NumberFormatException e) {
            resourceHint.setText("Please enter a whole number quantity (at least 1).");
            return;
        }
        if (quantity <= 0) {
            resourceHint.setText("The requested quantity must be at least 1.");
            return;
        }
        for (ResourceRequest existing : resourceRequestRows) {
            if (existing.getResource().getName().equalsIgnoreCase(resource.getName())) {
                resourceHint.setText(resource.getName() + " is already requested. "
                        + "Remove the request first to change the quantity.");
                return;
            }
        }
        resourceRequestRows.add(new ResourceRequest(null, resource, quantity));
        resourceQuantityField.clear();
        resourceHint.setText(requestNote(resourceRequestRows.get(
                resourceRequestRows.size() - 1)).equals("Available")
                ? resource.getName() + " x " + quantity + " added."
                : resource.getName() + " x " + quantity + " added - but there is a shortage.");
    }

    private void removeResourceRequest() {
        ResourceRequest selected = resourceRequestTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            resourceHint.setText("Select a request in the table first.");
            return;
        }
        resourceRequestRows.remove(selected);
        resourceHint.setText(selected.getResource().getName() + " request removed.");
    }

    // Reloads the resource combo from the current inventory.
    private void refreshResourceCombo() {
        List<Resource> inventory = context.getResources();
        Resource previous = resourceCombo.getValue();
        String previousName = previous == null ? null : previous.getName();
        resourceCombo.setItems(FXCollections.observableArrayList(inventory));
        if (previousName != null) {
            for (Resource resource : inventory) {
                if (resource.getName().equalsIgnoreCase(previousName)) {
                    resourceCombo.setValue(resource);
                    return;
                }
            }
        }
        resourceCombo.setValue(null);
    }

    // Fresh request objects for saving (the table rows stay reusable).
    private List<ResourceRequest> buildResourceRequests() {
        List<ResourceRequest> requests = new ArrayList<>();
        for (ResourceRequest row : resourceRequestRows) {
            requests.add(new ResourceRequest(null, row.getResource(),
                    row.getRequestedQuantity()));
        }
        return requests;
    }

    // Checks the requests against the inventory and returns the readable
    // shortage messages. Empty list = everything available right now.
    private List<String> describeShortages() {
        List<String> messages = new ArrayList<>();
        try {
            List<ResourceManager.Shortage> shortages =
                    context.getResourceManager().checkAvailability(buildResourceRequests());
            for (ResourceManager.Shortage shortage : shortages) {
                messages.add(shortage.describe());
            }
        } catch (RuntimeException e) {
            messages.add(e.getMessage());
        }
        return messages;
    }

    // Asks the coordinator what to do about shortages before saving.
    // Returns true when saving may continue (either no shortage or the
    // coordinator explicitly approved allocating the available part).
    private boolean confirmShortages() {
        List<String> shortages = describeShortages();
        if (shortages.isEmpty()) {
            return true;
        }
        StringBuilder message = new StringBuilder("Resource shortage detected:\n");
        for (String shortage : shortages) {
            message.append("- ").append(shortage).append("\n");
        }
        message.append("\nRecord the requests anyway and allocate what is available? "
                + "The shortage stays visible on the event.");
        return DialogHelper.confirm(message.toString());
    }

    // ---------- create and edit modes ----------

    /**
     * Fills the form with an existing event: edit mode.
     *
     * <p>The event's values, priority, additional rooms and resource
     * requests are loaded into the fields; the type and audience fields
     * are locked (see the note at the top of the form). What is
     * allocated for the resources is decided again at save time
     * (release and fresh allocation).
     *
     * @param event the event to edit
     */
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
        priorityCombo.setValue(event.getPriority());
        selectedAdditionalRooms.clear();
        selectedAdditionalRooms.addAll(event.getAdditionalRooms());
        updateRoomLabels();
        roomHint.setText("The event currently uses " + event.getRooms().size()
                + " room(s) with " + event.getTotalRoomCapacity() + " seats in total. "
                + "Search for available rooms to change the main room.");

        resourceRequestRows.clear();
        for (ResourceRequest request : event.getResourceRequests()) {
            // Copies with only the requested quantity: what is allocated
            // is decided again at save time (release + fresh allocation).
            resourceRequestRows.add(new ResourceRequest(null, request.getResource(),
                    request.getRequestedQuantity()));
        }
        refreshResourceCombo();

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

    /**
     * Clears the form and returns to create mode: all fields are
     * emptied, the priority falls back to {@code NORMAL}, the
     * additional rooms and resource requests are cleared and the
     * audience fields are unlocked.
     */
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
        roomCombo.setValue(null);
        roomCombo.getItems().clear();
        roomHint.setText("Enter the schedule and capacity, then click \"Find available rooms\".");
        priorityCombo.setValue(EventPriority.NORMAL);
        selectedAdditionalRooms.clear();
        suggestionsCombo.setItems(FXCollections.observableArrayList());
        suggestionsCombo.setPromptText("No suggestions needed");
        updateRoomLabels();
        resourceRequestRows.clear();
        resourceQuantityField.clear();
        refreshResourceCombo();
        speakerCheckBox.setSelected(false);
        applyAudienceVisibility();
        updateCapacityNote();
        updateSpeakerFields();
        applyTypeAndAudienceLock();
        formMessage.setText("");
    }

    /**
     * Maps an {@link com.sitogether.enums.EventScope} value back to the
     * readable text of the scope combo (used in edit mode).
     *
     * @param scope the scope of the loaded event
     * @return the matching combo text
     */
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

    /**
     * Handles the submit button: publishes a new event in create mode
     * and saves the changes in edit mode.
     */
    private void submit() {
        if (editingEvent == null) {
            publishNewEvent();
        } else {
            saveEditedEvent();
        }
    }

    /**
     * Validates the form, asks what to do about resource shortages
     * before saving, then publishes the new event with its priority,
     * additional rooms and resource requests through the context.
     * After a successful save the form is reset and a success message
     * (including any resource shortage of the committed event) is
     * shown.
     */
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
        // A resource request must never silently succeed with a shortage:
        // the coordinator sees the numbers and decides explicitly.
        if (!confirmShortages()) {
            formMessage.setText("The event was not created. Adjust the resource quantities and try again.");
            return;
        }

        try {
            Room room = roomCombo.getValue();
            GuestSpeaker speaker = readSpeaker();
            boolean mandatory = isMandatory();
            Event published = context.publishNewEvent(id -> {
                Event event = createEventOfType(id, room, speaker);
                event.setPriority(priorityCombo.getValue());
                event.setAdditionalRooms(new ArrayList<>(selectedAdditionalRooms));
                event.setResourceRequests(buildResourceRequests());
                return event;
            });
            int enrolled = published.getConfirmedCount();
            String shortageText = describeCommittedShortages(published);
            // Reset the form first, THEN show the message, so the success
            // text is not cleared by the reset.
            resetToCreateMode();
            onEventChanged.run();
            formMessage.setText("Event " + published.getEventId() + " published successfully. Confirmed rooms: "
                    + published.getRooms().size() + " with " + published.getTotalRoomCapacity()
                    + " seats total"
                    + (mandatory ? ". " + enrolled + " eligible participant(s) enrolled automatically." : "")
                    + (shortageText.isEmpty() ? "" : " " + shortageText));
        } catch (RuntimeException e) {
            formMessage.setText("The event could not be saved: " + e.getMessage());
        }
    }

    /**
     * Builds the shortage summary of an event that was just saved,
     * from its committed requests (requested vs. allocated quantities).
     *
     * @param event the committed event
     * @return the shortage text, or an empty string when every request
     *         was fulfilled
     */
    private String describeCommittedShortages(Event event) {
        StringBuilder shortages = new StringBuilder();
        for (ResourceRequest request : event.getResourceRequests()) {
            if (request.getShortageQuantity() > 0) {
                if (shortages.length() > 0) shortages.append("; ");
                shortages.append(request.getResource().getName()).append(": requested ")
                        .append(request.getRequestedQuantity()).append(", allocated ")
                        .append(request.getAllocatedQuantity()).append(" (shortage ")
                        .append(request.getShortageQuantity()).append(")");
            }
        }
        return shortages.length() > 0
                ? "Warning, resource shortage: " + shortages + "."
                : "";
    }

    /**
     * Saves the edited event: validates the form, checks the combined
     * room capacity, the availability of every selected room and the
     * resource shortages, applies the changes to the event object and
     * saves through the context. On failure every in-memory change is
     * undone so the screen and the database agree that the event was
     * not updated.
     */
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
        // A resource request must never silently succeed with a shortage.
        if (!confirmShortages()) {
            formMessage.setText("Nothing was changed. Adjust the resource quantities and try again.");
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
        com.sitogether.enums.EventPriority oldPriority = event.getPriority();
        List<Room> oldAdditionalRooms = new ArrayList<>(event.getAdditionalRooms());
        List<ResourceRequest> oldRequests = new ArrayList<>(event.getResourceRequests());

        try {
            Room room = roomCombo.getValue();
            GuestSpeaker speaker = readSpeaker();

            if (!isMandatory()) {
                int newCapacity = readCapacity();
                // The combined capacity of main + additional rooms counts.
                int combined = combinedRoomCapacity();
                if (newCapacity > combined) {
                    formMessage.setText("The selected rooms only have " + combined
                            + " seats in total. Enter a smaller capacity, add rooms "
                            + "or choose another room.");
                    return;
                }
                if (newCapacity < event.getConfirmedCount()) {
                    formMessage.setText("You already have " + event.getConfirmedCount()
                            + " confirmed participants. The capacity cannot be smaller than that.");
                    return;
                }
            }

            // Every selected room (main + additional) must be free at the
            // requested time.
            List<Room> selectedRooms = new ArrayList<>();
            selectedRooms.add(room);
            selectedRooms.addAll(selectedAdditionalRooms);
            if (!context.getRoomManager().isAvailable(selectedRooms, datePicker.getValue(),
                    LocalTime.parse(startField.getText().trim()),
                    LocalTime.parse(endField.getText().trim()), event)) {
                formMessage.setText("One of the selected rooms is already booked at that time "
                        + "by another event. The event was not changed. Try another time or room.");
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
            event.setPriority(priorityCombo.getValue());
            event.setAdditionalRooms(new ArrayList<>(selectedAdditionalRooms));
            event.setResourceRequests(buildResourceRequests());
            context.updateEventDetails(event);
            Event latest = context.findEvent(event.getEventId());
            if (latest != null) {
                editingEvent = latest;
            }

            // The success message is only shown after the database write
            // returned without an error - never for a failed save.
            String shortageText = describeCommittedShortages(event);
            formMessage.setText("Event " + event.getEventId() + " updated successfully."
                    + (shortageText.isEmpty() ? "" : " " + shortageText));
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
            event.setPriority(oldPriority);
            event.setAdditionalRooms(oldAdditionalRooms);
            event.setResourceRequests(oldRequests);
            formMessage.setText("The changes could not be saved: " + e.getMessage());
            onEventChanged.run();
        }
    }

    // ---------- validation helpers ----------

    /**
     * Validates every field of the form and returns the first problem
     * found.
     *
     * @return a readable error message, or {@code null} when the form
     *         is complete and consistent
     */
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

    /**
     * Checks the date, the start time, the end time and their order.
     *
     * @return a readable error message, or {@code null} when the
     *         schedule input is valid
     */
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

    /**
     * Reads the capacity field as a number.
     *
     * @return the entered capacity, or {@code -1} when the text is not
     *         a valid number
     */
    private int readCapacity() {
        try {
            return Integer.parseInt(capacityField.getText().trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Builds the {@link com.sitogether.model.GuestSpeaker} from the
     * speaker fields, or returns {@code null} when the speaker checkbox
     * is not selected. A missing contact is stored as "Not provided".
     *
     * @return the guest speaker, or {@code null} when there is none
     */
    private GuestSpeaker readSpeaker() {
        if (!speakerCheckBox.isSelected()) return null;
        String contact = speakerContactField.getText().trim();
        return new GuestSpeaker(speakerNameField.getText().trim(),
                speakerOrgField.getText().trim(), speakerTopicField.getText().trim(),
                contact.isEmpty() ? "Not provided" : contact);
    }

    /**
     * Builds the correct event subclass (Seminar, Workshop or Club
     * Gathering) from the selected type and the current form values.
     *
     * @param id the event ID to use
     * @param room the main room selected in the room combo
     * @param speaker the guest speaker, or {@code null} when there is none
     * @return the built event of the selected type
     */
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
