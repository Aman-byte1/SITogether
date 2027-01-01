package com.sitogether.gui;

import com.sitogether.app.AppContext;
import com.sitogether.enums.StaffRole;
import com.sitogether.model.Staff;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextField;
import javafx.scene.control.Alert;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.GridPane;

import java.util.Optional;

/**
 * Creates the small popup windows used by all screens: information and
 * error messages, yes/no questions and the forms for entering single
 * values (for example a login ID or a new staff member).
 */
public final class DialogHelper {

    private DialogHelper() {
        // no objects of this class
    }

    /**
     * Shows an information popup with an OK button.
     *
     * @param message the message shown to the user
     */
    public static void info(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("SITogether");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    /**
     * Shows an error popup with an OK button.
     *
     * @param message the error message shown to the user
     */
    public static void error(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("SITogether");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    /**
     * Shows a yes/no question popup and waits for the answer.
     *
     * @param question the question shown to the user
     * @return {@code true} when the user clicked Yes
     */
    public static boolean confirm(String question) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("SITogether");
        alert.setHeaderText(null);
        alert.setContentText(question);
        alert.getButtonTypes().setAll(ButtonType.YES, ButtonType.NO);
        Optional<ButtonType> answer = alert.showAndWait();
        return answer.isPresent() && answer.get() == ButtonType.YES;
    }

    /**
     * Shows a popup that asks for one text value (used for the student
     * and staff login).
     *
     * @param title the window title of the popup
     * @param message the explanation shown above the input field
     * @return the entered and trimmed text, or {@code null} when the
     *         user pressed Cancel
     */
    public static String askText(String title, String message) {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle(title);
        dialog.setHeaderText(null);
        dialog.setContentText(message);
        Optional<String> answer = dialog.showAndWait();
        return answer.map(String::trim).orElse(null);
    }

    /**
     * Shows the form for registering a new staff member (used by the
     * coordinator and administrator screens).
     *
     * <p>The form checks the SIT staff ID format and that the ID is not
     * used yet; invalid input keeps the dialog open with an error
     * message.
     *
     * @param context the application context used for the ID checks
     * @return the new staff member, or {@code null} when the dialog was
     *         cancelled or the values were not valid
     */
    public static Staff askNewStaff(AppContext context) {
        Dialog<Staff> dialog = new Dialog<>();
        dialog.setTitle("Register staff member");
        dialog.setHeaderText("Create a new staff profile. "
                + "The ID format is SIT-SF-NNNN (example: SIT-SF-0007).");

        ButtonType saveButtonType = new ButtonType("Save profile", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveButtonType, ButtonType.CANCEL);

        TextField idField = new TextField();
        idField.setPromptText("SIT-SF-0007");
        TextField nameField = new TextField();
        nameField.setPromptText("Full name");
        ComboBox<StaffRole> roleCombo = new ComboBox<>(FXCollections.observableArrayList(StaffRole.values()));
        roleCombo.setMaxWidth(Double.MAX_VALUE);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(6));
        grid.add(UITheme.formLabel("Staff ID:"), 0, 0);
        grid.add(idField, 1, 0);
        grid.add(UITheme.formLabel("Full name:"), 0, 1);
        grid.add(nameField, 1, 1);
        grid.add(UITheme.formLabel("Staff role:"), 0, 2);
        grid.add(roleCombo, 1, 2);
        dialog.getDialogPane().setContent(grid);

        // The Save button stays disabled until all three fields are filled.
        Button saveButton = (Button) dialog.getDialogPane().lookupButton(saveButtonType);
        saveButton.setDisable(true);
        Runnable validation = () -> saveButton.setDisable(
                idField.getText().trim().isEmpty()
                || nameField.getText().trim().isEmpty()
                || roleCombo.getValue() == null);
        idField.textProperty().addListener((obs, old, val) -> validation.run());
        nameField.textProperty().addListener((obs, old, val) -> validation.run());
        roleCombo.valueProperty().addListener((obs, old, val) -> validation.run());

        // When the input is not valid the button click is "consumed", so
        // the dialog stays open and shows what the problem is.
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            String id = idField.getText().trim().toUpperCase();
            String problem = Staff.findIdProblem(id);
            if (!problem.isEmpty()) {
                event.consume();
                DialogHelper.error("Invalid staff ID: " + problem + ".");
                return;
            }
            if (context.findStaff(id) != null) {
                event.consume();
                DialogHelper.error("A staff member with ID " + id + " already exists. Use a different ID.");
            }
        });

        dialog.setResultConverter(buttonType -> {
            if (buttonType != saveButtonType) return null;
            return new Staff(idField.getText().trim().toUpperCase(),
                    nameField.getText().trim(), roleCombo.getValue());
        });

        Optional<Staff> answer = dialog.showAndWait();
        return answer.orElse(null);
    }
}
