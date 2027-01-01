package com.sitogether.gui;

import com.sitogether.app.SitogetherApp;
import com.sitogether.enums.EventStatus;
import com.sitogether.model.Event;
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

/**
 * The workplace for coordinators and instructors.
 *
 * <p>It has four tabs:
 * <ul>
 *   <li>{@code Events}: the event list with full details and the cancel
 *       action,</li>
 *   <li>{@code Create / Edit Event}: the event form (also used for
 *       editing),</li>
 *   <li>{@code Participants & Attendance}: participant lists, FIFO
 *       waitlist, attendance recording,</li>
 *   <li>{@code Resources}: the campus resource inventory and the
 *       resource requests of the events (professor's comment 1).</li>
 * </ul>
 *
 * <p>A background auto-refresh keeps all tabs in sync with other
 * running instances while preserving unsaved form inputs.
 */
public class CoordinatorScreen extends BorderPane implements RefreshableScreen {

    private final SitogetherApp app;
    private final ObservableList<Event> eventRows = FXCollections.observableArrayList();
    private final TableView<Event> eventsTable = new TableView<>(eventRows);
    private final VBox detailsBox = new VBox(6);
    private final EventFormPane eventForm;
    private final ParticipantsPane participantsPane;
    private final ResourcePane resourcePane;
    private final Label actionStatus = new Label("");
    private final AutoRefreshScheduler autoRefresh;
    private Event selectedEvent;
    private String selectedEventId;
    private boolean suppressSelectionUpdate;

    /**
     * Builds the coordinator workplace with all four tabs, fills the
     * event table and starts the background auto-refresh.
     *
     * @param app the application used for navigation and data access
     */
    public CoordinatorScreen(SitogetherApp app) {
        this.app = app;
        eventForm = new EventFormPane(app.getContext(), this::refreshAll);
        participantsPane = new ParticipantsPane(app.getContext());
        resourcePane = new ResourcePane(app.getContext());
        setTop(buildHeader());
        setCenter(buildTabs());
        refreshAll();
        autoRefresh = new AutoRefreshScheduler(this, app.getContext(), this::refreshFromSync);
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
                UITheme.headerLabel("SITogether - Coordinator / Instructor"),
                UITheme.whiteText("Publish events, manage schedules, rooms and participants."));

        Button backButton = UITheme.secondaryButton("Main menu");
        backButton.setOnAction(e -> app.showWelcome());

        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(titles, spacer, backButton);
        return header;
    }

    /**
     * Builds the four tabs of the coordinator workplace. Selecting the
     * participants or resources tab reloads the latest data first.
     *
     * @return the tab pane with all tabs
     */
    private TabPane buildTabs() {
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        Tab eventsTab = new Tab("Events", buildEventsView());
        Tab formTab = new Tab("Create / Edit Event", buildFormView());
        Tab participantsTab = new Tab("Participants & Attendance", participantsPane);
        Tab resourcesTab = new Tab("Resources", resourcePane);

        tabs.getTabs().addAll(eventsTab, formTab, participantsTab, resourcesTab);

        // Keep the participants list up to date when the tab becomes visible.
        participantsTab.setOnSelectionChanged(e -> {
            if (participantsTab.isSelected()) {
                try {
                    app.getContext().reloadIfChanged();
                } catch (RuntimeException ignored) {
                    // Fall back to current loaded state.
                }
                participantsPane.refreshFromSync();
            }
        });
        // Same for the resource inventory tab.
        resourcesTab.setOnSelectionChanged(e -> {
            if (resourcesTab.isSelected()) {
                try {
                    app.getContext().reloadIfChanged();
                } catch (RuntimeException ignored) {
                    // Fall back to current loaded state.
                }
                resourcePane.refreshFromSync();
            }
        });
        return tabs;
    }

    /**
     * Builds the events tab with the toolbar (create, edit, participants,
     * cancel, refresh), the events table and the details panel.
     *
     * @return the events tab layout
     */
    private VBox buildEventsView() {
        VBox view = new VBox(14);
        view.setPadding(new Insets(18));

        HBox toolbar = new HBox(12);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        Button newEventButton = UITheme.primaryButton("Create new event");
        newEventButton.setOnAction(e -> {
            eventForm.resetToCreateMode();
            switchToTab("Create / Edit Event");
        });
        Button editButton = UITheme.cardSecondaryButton("Edit selected event");
        editButton.setOnAction(e -> {
            if (selectedEvent == null) {
                actionStatus.setText("Select an event in the table first.");
                return;
            }
            eventForm.editEvent(selectedEvent);
            switchToTab("Create / Edit Event");
        });
        Button participantsButton = UITheme.cardSecondaryButton("View participants & attendance");
        participantsButton.setOnAction(e -> {
            if (selectedEvent == null) {
                actionStatus.setText("Select an event in the table first.");
                return;
            }
            participantsPane.showEvent(selectedEvent);
            switchToTab("Participants & Attendance");
        });
        Button cancelEventButton = UITheme.cardSecondaryButton("Cancel selected event");
        cancelEventButton.setOnAction(e -> cancelSelectedEvent());
        Button refreshButton = UITheme.smallSecondaryButton("Refresh");
        refreshButton.setOnAction(e -> manualRefresh());
        toolbar.getChildren().addAll(newEventButton, editButton, participantsButton, cancelEventButton, refreshButton);

        HBox content = new HBox(16);
        VBox.setVgrow(content, Priority.ALWAYS);

        buildEventsTableColumns();
        eventsTable.setPlaceholder(new Label("No events have been published yet."));
        eventsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        eventsTable.setPrefWidth(620);
        eventsTable.getSelectionModel().selectedItemProperty().addListener((obs, old, event) -> {
            if (suppressSelectionUpdate) return;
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
        detailsTitle = UITheme.cardTitle("Event details");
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

    private Label detailsTitle;

    /**
     * Builds the tab that embeds the scrollable {@link EventFormPane}.
     *
     * @return the event form tab layout
     */
    private VBox buildFormView() {
        VBox view = new VBox();
        view.setPadding(new Insets(18));
        ScrollPane formScroll = new ScrollPane(eventForm);
        formScroll.setFitToWidth(true);
        formScroll.setStyle("-fx-background-color: transparent;");
        VBox.setVgrow(formScroll, Priority.ALWAYS);
        view.getChildren().add(formScroll);
        return view;
    }

    /**
     * Selects the tab with the given name, used by the toolbar buttons
     * to jump to the form or the participants tab.
     *
     * @param tabName the exact name of the tab to select
     */
    private void switchToTab(String tabName) {
        TabPane tabs = (TabPane) getCenter();
        for (Tab tab : tabs.getTabs()) {
            if (tab.getText().equals(tabName)) {
                tabs.getSelectionModel().select(tab);
                return;
            }
        }
    }

    // ---------- event table ----------

    /**
     * Builds the columns of the events table (ID, event, participation,
     * status, date, confirmed count).
     */
    private void buildEventsTableColumns() {
        TableColumn<Event, String> idColumn = new TableColumn<>("ID");
        idColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getEventId()));
        idColumn.setPrefWidth(45);

        TableColumn<Event, String> titleColumn = new TableColumn<>("Event");
        titleColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getTitle()));
        titleColumn.setPrefWidth(215);
        UITheme.showFullText(titleColumn);

        TableColumn<Event, String> participationColumn = new TableColumn<>("Participation");
        participationColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getParticipationType().name()));
        participationColumn.setPrefWidth(105);

        TableColumn<Event, String> statusColumn = new TableColumn<>("Status");
        statusColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getStatus().name()));
        statusColumn.setPrefWidth(85);

        TableColumn<Event, String> dateColumn = new TableColumn<>("Date");
        dateColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getDate().toString()));
        dateColumn.setPrefWidth(90);

        TableColumn<Event, String> confirmedColumn = new TableColumn<>("Conf.");
        confirmedColumn.setCellValueFactory(data -> new SimpleStringProperty(
                String.valueOf(data.getValue().getConfirmedCount())));
        confirmedColumn.setPrefWidth(55);

        eventsTable.getColumns().setAll(idColumn, titleColumn, participationColumn,
                statusColumn, dateColumn, confirmedColumn);
        // columns may only become wider than their preferred size, never narrower
        for (TableColumn<?, ?> column : eventsTable.getColumns()) {
            column.setMinWidth(column.getPrefWidth());
        }
    }

    /**
     * Reloads everything from the database on the explicit Refresh
     * button and updates all tabs.
     */
    private void manualRefresh() {
        try {
            app.getContext().reloadFromDatabase();
            refreshFromSync();
        } catch (RuntimeException e) {
            actionStatus.setText("Could not reload data from the database: " + e.getMessage());
        }
    }

    /**
     * Updates all tabs after a background auto-refresh. The sync never
     * touches the {@link EventFormPane}, so unsaved inputs are
     * preserved.
     */
    private void refreshFromSync() {
        refreshAll();
        participantsPane.refreshFromSync();
        resourcePane.refreshFromSync();
    }

    /**
     * Refreshes the events table from the current context data while
     * preserving the selected event (matched by ID).
     */
    private void refreshAll() {
        suppressSelectionUpdate = true;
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
            suppressSelectionUpdate = false;
        }
        refreshDetails();
    }

    /**
     * Rebuilds the details panel for the currently selected event.
     */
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
     * Cancels the selected event after a confirmation dialog. The
     * shared context releases the event's reusable equipment and the
     * FIFO waitlist is not promoted (cancelled events never promote).
     */
    private void cancelSelectedEvent() {
        if (selectedEvent == null) {
            actionStatus.setText("Select an event in the table first.");
            return;
        }
        Event event = selectedEvent;
        if (event.getStatus() == EventStatus.CANCELLED) {
            actionStatus.setText("This event is already cancelled.");
            return;
        }
        if (!DialogHelper.confirm("Cancel \"" + event.getTitle() + "\"? "
                + "It will no longer be visible to participants and frees its room slot.")) {
            return;
        }
        try {
            app.getContext().changeEventStatus(event, EventStatus.CANCELLED);
            actionStatus.setText("Event " + event.getEventId()
                    + " cancelled. It is no longer visible to participants or open for registration.");
        } catch (RuntimeException e) {
            DialogHelper.error("The cancellation could not be saved: " + e.getMessage());
        }
        refreshFromSync();
    }
}
