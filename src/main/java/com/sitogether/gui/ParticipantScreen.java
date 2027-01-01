package com.sitogether.gui;

import com.sitogether.app.SitogetherApp;
import com.sitogether.enums.EventStatus;
import com.sitogether.enums.ParticipationType;
import com.sitogether.enums.RegistrationStatus;
import com.sitogether.exception.RegistrationException;
import com.sitogether.model.Event;
import com.sitogether.model.Participant;
import com.sitogether.model.Registration;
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
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The portal screen used by students AND staff members (the console
 * version had one shared participant menu too).
 *
 * <p>It shows the upcoming events (searchable by title, sorted by
 * date), the participant's own confirmed and waitlisted events and the
 * details of the selected event, with the register and cancel actions.
 * A background auto-refresh keeps the screen in sync with other running
 * instances.
 */
public class ParticipantScreen extends BorderPane implements RefreshableScreen {

    private final SitogetherApp app;
    private final Participant participant;

    private final ObservableList<Event> shownEvents = FXCollections.observableArrayList();
    private final TableView<Event> eventsTable = new TableView<>(shownEvents);
    private final ObservableList<MyEventRow> myEventRows = FXCollections.observableArrayList();
    private final TableView<MyEventRow> myEventsTable = new TableView<>(myEventRows);
    private final VBox detailsBox = new VBox(6);
    private final TextField searchField = new TextField();
    private final Label actionStatus = new Label();
    private final Button registerButton = UITheme.primaryButton("Register for this event");
    private final Button cancelButton = UITheme.cardSecondaryButton("Cancel my place");
    private final AutoRefreshScheduler autoRefresh;

    private Event selectedEvent;
    private String selectedEventId;
    private boolean selectedInMyEvents;
    private boolean suppressSelectionUpdate;

    /**
     * Builds the participant portal for the given student or staff member.
     *
     * @param app the application used for navigation and data access
     * @param participant the logged-in student or staff member
     */
    public ParticipantScreen(SitogetherApp app, Participant participant) {
        this.app = app;
        this.participant = participant;
        setTop(buildHeader());
        setLeft(buildEventsPanel());
        setCenter(buildDetailsPanel());
        refreshAll();
        autoRefresh = new AutoRefreshScheduler(this, app.getContext(), this::refreshAll);
    }

    /**
     * Stops the background auto-refresh task of this screen. Called by
     * {@link com.sitogether.app.SitogetherApp} when navigating away.
     */
    @Override
    public void stopAutoRefresh() {
        autoRefresh.stop();
    }

    private String portalName() {
        return participant instanceof Student ? "Student Portal" : "Staff Portal";
    }

    private HBox buildHeader() {
        HBox header = new HBox(16);
        header.setPadding(new Insets(16, 28, 16, 28));
        header.setAlignment(Pos.CENTER_LEFT);
        header.setStyle("-fx-background-color: " + UITheme.TEAL + ";");

        VBox titles = new VBox(2);
        titles.getChildren().addAll(
                UITheme.headerLabel("SITogether - " + portalName()),
                UITheme.whiteText("Logged in as: " + participant.describe()));

        Button backButton = UITheme.secondaryButton("Main menu");
        backButton.setOnAction(e -> app.showWelcome());

        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(titles, spacer, backButton);
        return header;
    }

    private VBox buildEventsPanel() {
        VBox panel = new VBox(14);
        panel.setPadding(new Insets(18));
        panel.setPrefWidth(620);

        // Card with the search box and the upcoming events table.
        VBox eventsCard = UITheme.card();
        Label eventsTitle = UITheme.cardTitle("Upcoming events");

        HBox searchRow = new HBox(8);
        searchField.setPromptText("Search by event title...");
        searchField.setPrefWidth(250);
        Button searchButton = UITheme.cardSecondaryButton("Search");
        Button showAllButton = UITheme.cardSecondaryButton("Show all");
        Button refreshButton = UITheme.cardSecondaryButton("Refresh");
        searchButton.setOnAction(e -> refreshEventsTable(currentSearchKeyword()));
        showAllButton.setOnAction(e -> {
            searchField.clear();
            refreshEventsTable(null);
        });
        refreshButton.setOnAction(e -> manualRefresh());
        searchRow.getChildren().addAll(searchField, searchButton, showAllButton, refreshButton);

        VBox.setVgrow(eventsTable, Priority.ALWAYS);
        eventsTable.setPlaceholder(new Label("No upcoming events."));
        eventsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        buildEventsTableColumns();
        eventsTable.getSelectionModel().selectedItemProperty().addListener((obs, old, event) -> {
            if (suppressSelectionUpdate) return;
            selectedEvent = event;
            selectedEventId = event == null ? null : event.getEventId();
            selectedInMyEvents = false;
            refreshDetails();
        });

        eventsCard.getChildren().addAll(eventsTitle, searchRow, eventsTable);
        VBox.setVgrow(eventsCard, Priority.ALWAYS);

        // Card with the participant's own events.
        VBox myEventsCard = UITheme.card();
        myEventsCard.setPrefHeight(210);
        Label myTitle = UITheme.cardTitle("My events (confirmed and waitlisted)");
        myEventsTable.setPlaceholder(new Label("You do not have any active event places."));
        myEventsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        buildMyEventsTableColumns();
        myEventsTable.getSelectionModel().selectedItemProperty().addListener((obs, old, row) -> {
            if (suppressSelectionUpdate) return;
            if (row != null) {
                selectedEvent = row.getEvent();
                selectedEventId = selectedEvent.getEventId();
                selectedInMyEvents = true;
                suppressSelectionUpdate = true;
                try {
                    eventsTable.getSelectionModel().clearSelection();
                } finally {
                    suppressSelectionUpdate = false;
                }
                refreshDetails();
            }
        });
        myEventsCard.getChildren().addAll(myTitle, myEventsTable);

        panel.getChildren().addAll(eventsCard, myEventsCard);
        return panel;
    }

    private VBox buildDetailsPanel() {
        VBox panel = new VBox(14);
        panel.setPadding(new Insets(18, 18, 18, 0));
        VBox.setVgrow(panel, Priority.ALWAYS);

        VBox card = UITheme.card();
        VBox.setVgrow(card, Priority.ALWAYS);
        Label detailsTitle = UITheme.cardTitle("Event details");
        detailsBox.getChildren().add(UITheme.cardHint("Select an event to see the details."));

        ScrollPane detailsScroll = new ScrollPane(detailsBox);
        detailsScroll.setFitToWidth(true);
        detailsScroll.setStyle("-fx-background-color: transparent;");
        VBox.setVgrow(detailsScroll, Priority.ALWAYS);

        actionStatus.setWrapText(true);
        actionStatus.setStyle("-fx-text-fill: " + UITheme.ORANGE + "; -fx-font-size: 13px; -fx-font-weight: bold;");

        HBox buttonRow = new HBox(12);
        registerButton.setOnAction(e -> registerForSelectedEvent());
        cancelButton.setOnAction(e -> cancelSelectedEvent());
        buttonRow.getChildren().addAll(registerButton, cancelButton);

        card.getChildren().addAll(detailsTitle, detailsScroll, actionStatus, buttonRow);
        panel.getChildren().add(card);
        return panel;
    }

    // ---------- table columns ----------

    private void buildEventsTableColumns() {
        TableColumn<Event, String> idColumn = new TableColumn<>("ID");
        idColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getEventId()));
        idColumn.setPrefWidth(40);

        TableColumn<Event, String> titleColumn = new TableColumn<>("Event");
        titleColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getTitle()));
        titleColumn.setPrefWidth(195);
        UITheme.showFullText(titleColumn);

        TableColumn<Event, String> typeColumn = new TableColumn<>("Type");
        typeColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getEventType()));
        typeColumn.setPrefWidth(110);

        TableColumn<Event, String> dateColumn = new TableColumn<>("Date");
        dateColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getDate().toString()));
        dateColumn.setPrefWidth(95);

        TableColumn<Event, String> seatsColumn = new TableColumn<>("Seats");
        seatsColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getParticipationType() == ParticipationType.OPTIONAL
                        ? String.valueOf(data.getValue().getAvailableSeats())
                        : "-"));
        seatsColumn.setPrefWidth(60);

        eventsTable.getColumns().setAll(idColumn, titleColumn, typeColumn, dateColumn, seatsColumn);
        // columns may only become wider than their preferred size, never narrower
        for (TableColumn<?, ?> column : eventsTable.getColumns()) {
            column.setMinWidth(column.getPrefWidth());
        }
    }

    private void buildMyEventsTableColumns() {
        TableColumn<MyEventRow, String> titleColumn = new TableColumn<>("Event");
        titleColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getEvent().getTitle()));

        TableColumn<MyEventRow, String> statusColumn = new TableColumn<>("My status");
        statusColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getStatusText()));

        myEventsTable.getColumns().setAll(titleColumn, statusColumn);
    }

    /**
     * One row of the "My events" table: the event plus the
     * participant's own registration, from which the status text
     * (confirmed, waitlisted with position, cancelled) is derived.
     */
    private static class MyEventRow {
        private final Event event;
        private final Registration registration;

        MyEventRow(Event event, Registration registration) {
            this.event = event;
            this.registration = registration;
        }

        Event getEvent() { return event; }

        String getStatusText() {
            if (registration.getStatus() == RegistrationStatus.WAITLISTED) {
                return "Waitlisted (position "
                        + event.getWaitlistPosition(registration.getParticipant().getParticipantId()) + ")";
            }
            return registration.getStatus() == RegistrationStatus.CONFIRMED
                    ? "Confirmed" : "Cancelled";
        }
    }

    // ---------- data refresh ----------

    private String currentSearchKeyword() {
        String text = searchField.getText();
        return text == null || text.trim().isEmpty() ? null : text.trim();
    }

    private void manualRefresh() {
        try {
            app.getContext().reloadFromDatabase();
            refreshAll();
        } catch (RuntimeException e) {
            actionStatus.setText("Could not reload events from the database: " + e.getMessage());
        }
    }

    // Preserves the current search box text, selection by event ID, and
    // actionStatus message during both manual and automatic refresh.
    private void refreshAll() {
        suppressSelectionUpdate = true;
        try {
            refreshEventsTable(currentSearchKeyword());
            refreshMyEvents();

            Event restored = null;
            if (selectedEventId != null) {
                if (selectedInMyEvents) {
                    for (MyEventRow row : myEventRows) {
                        if (row.getEvent().getEventId().equalsIgnoreCase(selectedEventId)) {
                            myEventsTable.getSelectionModel().select(row);
                            restored = row.getEvent();
                            break;
                        }
                    }
                }
                if (restored == null) {
                    for (Event event : shownEvents) {
                        if (event.getEventId().equalsIgnoreCase(selectedEventId)) {
                            eventsTable.getSelectionModel().select(event);
                            selectedInMyEvents = false;
                            restored = event;
                            break;
                        }
                    }
                }
                if (restored == null) {
                    restored = app.getContext().findEvent(selectedEventId);
                }
            }
            selectedEvent = restored;
            if (restored == null) {
                selectedEventId = null;
                eventsTable.getSelectionModel().clearSelection();
                myEventsTable.getSelectionModel().clearSelection();
            }
        } finally {
            suppressSelectionUpdate = false;
        }
        refreshDetails();
    }

    // Fills the upcoming events table.
    // 1. The (partial) title search is a generic linear search: the manager
    //    method uses CollectionSearchUtil.findAll with a Predicate<Event>.
    // 2. A UPCOMING status alone is not enough: an event whose date is
    //    already over must not be presented as upcoming, even when its
    //    status was never changed from UPCOMING.
    // 3. The shown list is sorted by date with Comparator<Event>, so the
    //    nearest event appears first.
    private void refreshEventsTable(String keyword) {
        // Build the filtered upcoming list, then replace the table content
        // with the date-sorted copy (nearest event first).
        List<Event> upcoming = new ArrayList<>();
        for (Event event : app.getContext().getEventManager().searchEventsByTitle(keyword)) {
            if (event.getStatus() != EventStatus.UPCOMING) continue;
            if (event.getDate().isBefore(LocalDate.now())) continue;
            upcoming.add(event);
        }
        shownEvents.setAll(CollectionSortUtil.eventsSortedByDate(upcoming));
    }

    private void refreshMyEvents() {
        myEventRows.clear();
        for (Event event : app.getContext().getEvents()) {
            Registration registration = event.findRegistration(participant.getParticipantId());
            if (registration != null) {
                myEventRows.add(new MyEventRow(event, registration));
            }
        }
    }

    private void refreshDetails() {
        detailsBox.getChildren().clear();
        if (selectedEvent == null) {
            detailsBox.getChildren().add(UITheme.cardHint("Select an event to see the details."));
        } else {
            detailsBox.getChildren().add(EventDetails.forParticipant(selectedEvent, participant));
        }
        updateButtons();
    }

    private void updateButtons() {
        if (selectedEvent == null) {
            registerButton.setDisable(true);
            cancelButton.setDisable(true);
            return;
        }
        Event event = selectedEvent;
        Registration registration = event.findRegistration(participant.getParticipantId());
        boolean hasPlace = registration != null;

        boolean canRegister = event.getStatus() == EventStatus.UPCOMING
                && !event.getDate().isBefore(LocalDate.now())
                && event.getParticipationType() == ParticipationType.OPTIONAL
                && !hasPlace
                && participant.isEligibleFor(event);
        registerButton.setDisable(!canRegister);
        cancelButton.setDisable(!hasPlace);
    }

    // ---------- actions ----------

    private void registerForSelectedEvent() {
        if (selectedEvent == null) return;
        try {
            String message = app.getContext()
                    .registerForEvent(selectedEvent, participant);
            actionStatus.setText(message);
        } catch (RegistrationException e) {
            // A rule of the registration (duplicate, audience, closed event):
            // shown as a normal message in the status line.
            actionStatus.setText(e.getMessage());
        } catch (RuntimeException e) {
            // An unknown event (EventNotFoundException) or a technical
            // failure (DatabaseException): clear error dialog without a
            // stack trace. Both are subclasses of RuntimeException, and
            // the registration rules were already handled above.
            DialogHelper.error("The registration could not be saved: " + e.getMessage());
        }
        refreshAll();
    }

    private void cancelSelectedEvent() {
        if (selectedEvent == null) return;
        if (!DialogHelper.confirm("Cancel your place or waitlist position for \""
                + selectedEvent.getTitle() + "\"?")) {
            return;
        }
        try {
            String message = app.getContext()
                    .cancelRegistration(selectedEvent, participant);
            actionStatus.setText(message);
        } catch (RegistrationException e) {
            actionStatus.setText(e.getMessage());
        } catch (RuntimeException e) {
            // EventNotFoundException or DatabaseException: clear error
            // dialog without a stack trace.
            DialogHelper.error("The cancellation could not be saved: " + e.getMessage());
        }
        refreshAll();
    }
}
