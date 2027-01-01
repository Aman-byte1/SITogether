package com.sitogether.gui;

import com.sitogether.app.AppContext;
import com.sitogether.enums.ResourceCategory;
import com.sitogether.exception.RegistrationException;
import com.sitogether.model.Event;
import com.sitogether.model.Resource;
import com.sitogether.model.ResourceRequest;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * The coordinator workplace for the campus resource inventory
 * (professor's comment 1). It has two cards:
 *
 * <ul>
 *   <li>{@code Inventory}: all resources with their quantities and
 *       statuses, the form to add a new resource (name, category,
 *       quantity, description) and the "Add stock" action for an
 *       existing resource.</li>
 *   <li>{@code Requested resources of an event}: the requests of a
 *       selected event with the allocated quantity, so a coordinator
 *       can see shortages.</li>
 * </ul>
 *
 * <p>Reusable equipment automatically becomes available again when an
 * event is cancelled or completed (handled by {@link
 * com.sitogether.app.AppContext}); consumable material stays deducted.
 * This pane only manages the inventory itself.
 */
public class ResourcePane extends VBox {

    private final AppContext context;

    // ----- inventory -----
    private final ObservableList<Resource> inventoryRows = FXCollections.observableArrayList();
    private final TableView<Resource> inventoryTable = new TableView<>(inventoryRows);
    private final TextField resourceNameField = new TextField();
    private final ComboBox<ResourceCategory> categoryCombo =
            new ComboBox<>(FXCollections.observableArrayList(ResourceCategory.values()));
    private final TextField quantityField = new TextField();
    private final TextField descriptionField = new TextField();
    private final Label inventoryMessage = new Label("");

    // ----- event requests -----
    private final ObservableList<Event> eventChoices = FXCollections.observableArrayList();
    private final ComboBox<Event> eventCombo = new ComboBox<>(eventChoices);
    private final ObservableList<ResourceRequest> requestRows = FXCollections.observableArrayList();
    private final TableView<ResourceRequest> requestsTable = new TableView<>(requestRows);
    private final Label requestsMessage = UITheme.cardText("");

    /**
     * Builds the resource workplace with the inventory table, the add
     * and restock form and the event request inspector, then fills the
     * inventory from the current context data.
     *
     * @param context the application context used for all data access
     */
    public ResourcePane(AppContext context) {
        this.context = context;
        setSpacing(12);

        VBox card = UITheme.card();
        VBox.setVgrow(card, Priority.ALWAYS);

        buildInventoryTable();
        buildRequestsTable();

        // ----- inventory form row -----
        resourceNameField.setPromptText("Resource name (e.g. Projector)");
        categoryCombo.setPromptText("Category");
        categoryCombo.setMaxWidth(220);
        // Show the readable category names in the dropdown.
        categoryCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(ResourceCategory category) {
                return category == null ? null : category.getDisplayName();
            }
            @Override public ResourceCategory fromString(String text) { return null; }
        });
        categoryCombo.getSelectionModel().selectFirst();
        quantityField.setPromptText("Quantity");
        descriptionField.setPromptText("Short description (optional)");

        Button addResourceButton = UITheme.primaryButton("Add to inventory");
        addResourceButton.setOnAction(e -> addResource());

        Button addStockButton = UITheme.cardSecondaryButton("Add stock to selected");
        addStockButton.setOnAction(e -> addStockToSelected());

        HBox formRow = new HBox(10);
        formRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(resourceNameField, Priority.ALWAYS);
        HBox.setHgrow(descriptionField, Priority.ALWAYS);
        formRow.getChildren().addAll(resourceNameField, categoryCombo, quantityField, addResourceButton);

        HBox stockRow = new HBox(10);
        stockRow.setAlignment(Pos.CENTER_LEFT);
        Button refreshButton = UITheme.cardSecondaryButton("Refresh");
        refreshButton.setOnAction(e -> manualRefresh());
        inventoryMessage.setWrapText(true);
        inventoryMessage.setStyle("-fx-text-fill: " + UITheme.ORANGE
                + "; -fx-font-size: 13px; -fx-font-weight: bold;");
        stockRow.getChildren().addAll(descriptionField, addStockButton, refreshButton);

        // ----- event request selection row -----
        eventCombo.setMaxWidth(560);
        eventCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(Event event) {
                return event == null ? null : event.getEventId() + " - " + event.getTitle();
            }
            @Override public Event fromString(String text) { return null; }
        });
        eventCombo.setOnAction(e -> refreshRequests());
        requestsMessage.setWrapText(true);

        VBox.setVgrow(inventoryTable, Priority.ALWAYS);
        card.getChildren().addAll(
                UITheme.cardTitle("Resource inventory"),
                UITheme.cardHint("Equipment (reusable) becomes available again when an event is "
                        + "cancelled or completed. Material (consumable) is deducted when it is "
                        + "allocated and does not come back."),
                formRow,
                stockRow,
                inventoryTable,
                inventoryMessage,
                UITheme.cardSectionTitle("Requested resources of an event"),
                eventCombo,
                requestsTable,
                requestsMessage);
        getChildren().add(card);
        refreshInventory();
    }

    /**
     * Refreshes the inventory and the request table after
     * {@link com.sitogether.app.AppContext} applied a new snapshot.
     * While the event dropdown popup is open only the inventory is
     * refreshed, so an open selection is never interrupted.
     */
    public void refreshFromSync() {
        if (eventCombo.isShowing()) {
            refreshInventoryOnly();
            return;
        }
        refreshInventory();
    }

    /**
     * Reloads the latest state from SQLite first and refreshes both
     * cards. Called by the explicit Refresh button.
     */
    public void manualRefresh() {
        try {
            context.reloadFromDatabase();
        } catch (RuntimeException e) {
            inventoryMessage.setText("Could not reload the inventory from the database: "
                    + e.getMessage());
        }
        refreshInventory();
    }

    private void refreshInventoryOnly() {
        Resource selected = inventoryTable.getSelectionModel().getSelectedItem();
        inventoryRows.setAll(context.getResources());
        if (selected != null) {
            for (Resource resource : inventoryRows) {
                if (resource.getResourceId() == selected.getResourceId()) {
                    inventoryTable.getSelectionModel().select(resource);
                    break;
                }
            }
        }
    }

    /**
     * Reloads the inventory and the event dropdown while preserving the
     * selections, then refreshes the request table.
     */
    private void refreshInventory() {
        refreshInventoryOnly();
        Event previous = eventCombo.getValue();
        String previousId = previous == null ? null : previous.getEventId();
        eventChoices.setAll(context.getEvents());
        Event match = null;
        if (previousId != null) {
            for (Event event : eventChoices) {
                if (event.getEventId().equalsIgnoreCase(previousId)) {
                    match = event;
                    break;
                }
            }
        }
        if (match == null && !eventChoices.isEmpty()) {
            match = eventChoices.get(0);
        }
        eventCombo.setValue(match);
        refreshRequests();
    }

    /**
     * Rebuilds the request table for the event selected in the
     * dropdown.
     */
    private void refreshRequests() {
        Event event = eventCombo.getValue();
        requestRows.clear();
        if (event == null) {
            requestsMessage.setText("No events have been published yet.");
            return;
        }
        Event latest = context.findEvent(event.getEventId());
        event = latest != null ? latest : event;
        if (event.getResourceRequests().isEmpty()) {
            requestsMessage.setText(event.getEventId() + " has no resource requests.");
        } else {
            requestsMessage.setText(event.getEventId() + " - " + event.getTitle());
        }
        requestRows.setAll(event.getResourceRequests());
    }

    /**
     * Adds the resource from the form to the inventory through the
     * context. Invalid input (empty name, duplicate name, negative
     * quantity) is shown as a message, never as a stack trace.
     */
    private void addResource() {
        try {
            String quantityText = quantityField.getText().trim();
            int quantity = quantityText.isEmpty() ? 0 : Integer.parseInt(quantityText);
            Resource saved = context.addResource(resourceNameField.getText(),
                    categoryCombo.getValue(), descriptionField.getText().trim(), quantity);
            inventoryMessage.setText("Resource \"" + saved.getName() + "\" added with "
                    + saved.getTotalQuantity() + " unit(s).");
            resourceNameField.clear();
            quantityField.clear();
            descriptionField.clear();
        } catch (NumberFormatException e) {
            inventoryMessage.setText("The quantity must be a whole number (0 or more).");
        } catch (RegistrationException e) {
            inventoryMessage.setText(e.getMessage());
        } catch (RuntimeException e) {
            inventoryMessage.setText("The resource could not be saved: " + e.getMessage());
        }
        refreshInventory();
    }

    /**
     * Adds the units from the quantity field as new stock to the
     * resource selected in the inventory table.
     */
    private void addStockToSelected() {
        Resource selected = inventoryTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            inventoryMessage.setText("Select a resource in the inventory table first.");
            return;
        }
        try {
            int additionalUnits = Integer.parseInt(quantityField.getText().trim());
            context.restockResource(selected, additionalUnits);
            inventoryMessage.setText("Added " + additionalUnits + " unit(s) to "
                    + selected.getName() + ". New stock: " + selected.getTotalQuantity() + ".");
            quantityField.clear();
        } catch (NumberFormatException e) {
            inventoryMessage.setText(
                    "Enter the number of new units in the quantity field (at least 1).");
        } catch (RegistrationException e) {
            inventoryMessage.setText(e.getMessage());
        } catch (RuntimeException e) {
            inventoryMessage.setText("The stock could not be added: " + e.getMessage());
        }
        refreshInventory();
    }

    // ---------- table columns ----------

    /**
     * Builds the columns of the inventory table (resource, category,
     * total, available, allocated/used, status).
     */
    private void buildInventoryTable() {
        TableColumn<Resource, String> nameColumn = new TableColumn<>("Resource");
        nameColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getName()));
        nameColumn.setPrefWidth(150);
        UITheme.showFullText(nameColumn);

        TableColumn<Resource, String> categoryColumn = new TableColumn<>("Category");
        categoryColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getCategory().getDisplayName()));
        categoryColumn.setPrefWidth(170);

        TableColumn<Resource, String> totalColumn = new TableColumn<>("Total");
        totalColumn.setCellValueFactory(data -> new SimpleStringProperty(
                String.valueOf(data.getValue().getTotalQuantity())));
        totalColumn.setPrefWidth(60);

        TableColumn<Resource, String> availableColumn = new TableColumn<>("Available");
        availableColumn.setCellValueFactory(data -> new SimpleStringProperty(
                String.valueOf(data.getValue().getAvailableQuantity())));
        availableColumn.setPrefWidth(80);

        TableColumn<Resource, String> allocatedColumn = new TableColumn<>("Allocated/Used");
        allocatedColumn.setCellValueFactory(data -> new SimpleStringProperty(
                String.valueOf(data.getValue().getAllocatedQuantity())));
        allocatedColumn.setPrefWidth(105);

        TableColumn<Resource, String> statusColumn = new TableColumn<>("Status");
        statusColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getStatus().name()));
        statusColumn.setPrefWidth(150);

        inventoryTable.getColumns().setAll(nameColumn, categoryColumn, totalColumn,
                availableColumn, allocatedColumn, statusColumn);
        for (TableColumn<?, ?> column : inventoryTable.getColumns()) {
            column.setMinWidth(column.getPrefWidth());
        }
        inventoryTable.setPlaceholder(new Label(
                "No resources in the inventory yet. Add the first resource above."));
        inventoryTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
    }

    /**
     * Builds the columns of the request table (resource, category,
     * requested, allocated, shortage, status).
     */
    private void buildRequestsTable() {
        TableColumn<ResourceRequest, String> resourceColumn = new TableColumn<>("Resource");
        resourceColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getResource().getName()));
        resourceColumn.setPrefWidth(150);

        TableColumn<ResourceRequest, String> categoryColumn = new TableColumn<>("Category");
        categoryColumn.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getResource().getCategory().getDisplayName()));
        categoryColumn.setPrefWidth(160);

        TableColumn<ResourceRequest, String> requestedColumn = new TableColumn<>("Requested");
        requestedColumn.setCellValueFactory(data -> new SimpleStringProperty(
                String.valueOf(data.getValue().getRequestedQuantity())));
        requestedColumn.setPrefWidth(85);

        TableColumn<ResourceRequest, String> allocatedColumn = new TableColumn<>("Allocated");
        allocatedColumn.setCellValueFactory(data -> new SimpleStringProperty(
                String.valueOf(data.getValue().getAllocatedQuantity())));
        allocatedColumn.setPrefWidth(85);

        TableColumn<ResourceRequest, String> shortageColumn = new TableColumn<>("Shortage");
        shortageColumn.setCellValueFactory(data -> {
            int shortage = data.getValue().getShortageQuantity();
            return new SimpleStringProperty(shortage > 0 ? String.valueOf(shortage) : "-");
        });
        shortageColumn.setPrefWidth(75);

        TableColumn<ResourceRequest, String> statusColumn = new TableColumn<>("Status");
        statusColumn.setCellValueFactory(data -> new SimpleStringProperty(
                describeAllocationStatus(data.getValue())));
        statusColumn.setPrefWidth(160);
        UITheme.showFullText(statusColumn);

        requestsTable.getColumns().setAll(resourceColumn, categoryColumn, requestedColumn,
                allocatedColumn, shortageColumn, statusColumn);
        for (TableColumn<?, ?> column : requestsTable.getColumns()) {
            column.setMinWidth(column.getPrefWidth());
        }
        requestsTable.setPlaceholder(new Label("Select an event to see its resource requests."));
        requestsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        requestsTable.setPrefHeight(180);
    }

    /**
     * Builds the readable allocation status of a request, including the
     * resource type rules (equipment is returned, consumables stay
     * deducted).
     *
     * @param request the request whose allocation status is described
     * @return the status text for the table cell
     */
    private String describeAllocationStatus(ResourceRequest request) {
        if (request.getAllocation() == null) {
            return "Nothing available";
        }
        switch (request.getAllocation().getStatus()) {
            case ALLOCATED:
                return request.getResource().getCategory() == ResourceCategory.EQUIPMENT
                        ? "Reserved for the event" : "Taken from stock";
            case RELEASED:
                return "Returned to inventory";
            case CONSUMED:
                return "Used up (not returned)";
            default:
                return request.getAllocation().getStatus().name();
        }
    }
}
