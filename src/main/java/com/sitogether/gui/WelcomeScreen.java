package com.sitogether.gui;

import com.sitogether.app.SitogetherApp;
import com.sitogether.model.Student;
import com.sitogether.model.Staff;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

/**
 * The main screen of SITogether.
 *
 * <p>It shows the branding, a short description and the four role
 * buttons. Students and staff identify themselves with their SIT ID
 * here; coordinators and administrators enter their screens directly
 * (the console version had no login for these roles either).
 */
public class WelcomeScreen extends BorderPane {

    private final SitogetherApp app;

    /**
     * Builds the welcome screen with the header, the role buttons and
     * the footer.
     *
     * @param app the application used to navigate to the other screens
     */
    public WelcomeScreen(SitogetherApp app) {
        this.app = app;
        setPadding(new Insets(40));
        setTop(buildHeader());
        setCenter(buildCenter());
        setBottom(buildFooter());
    }

    /**
     * Builds the teal header with the branding and the accent line.
     *
     * @return the header layout
     */
    private VBox buildHeader() {
        VBox header = new VBox(8);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = UITheme.bigTitle("SITogether");
        Label subtitle = UITheme.whiteText("Shaggar Institute of Technology");
        subtitle.setStyle("-fx-text-fill: rgba(255,255,255,0.85); -fx-font-size: 16px;");
        header.getChildren().addAll(title, subtitle, UITheme.accentLine());
        return header;
    }

    /**
     * Builds the centered card with the description and the four role
     * buttons (Student, Staff Member, Coordinator / Instructor,
     * Administrator).
     *
     * @return the center layout
     */
    private VBox buildCenter() {
        VBox center = new VBox();
        center.setAlignment(Pos.CENTER);

        VBox card = UITheme.card();
        card.setMaxWidth(760);
        card.setPadding(new Insets(30));

        Label headline = new Label("One central place for campus events");
        headline.setStyle("-fx-text-fill: " + UITheme.TEAL + "; -fx-font-size: 19px; -fx-font-weight: bold;");

        Label description = UITheme.cardText(
                "SITogether helps students and staff of Shaggar Institute of Technology discover "
                + "campus events, register for optional activities and take part in mandatory events "
                + "automatically. Coordinators publish and manage events, and administrators keep "
                + "the rooms, participants and records organized.");
        description.setStyle("-fx-text-fill: " + UITheme.TEAL + "; -fx-font-size: 13px; -fx-line-spacing: 2;");

        // The four roles, as in the main menu of the console version.
        GridPane buttons = new GridPane();
        buttons.setHgap(16);
        buttons.setVgap(16);
        buttons.setPadding(new Insets(16, 0, 0, 0));

        Button studentButton = UITheme.primaryButton("Student");
        Button staffButton = UITheme.primaryButton("Staff Member");
        Button coordinatorButton = UITheme.primaryButton("Coordinator / Instructor");
        Button adminButton = UITheme.primaryButton("Administrator");

        studentButton.setPrefSize(340, 52);
        staffButton.setPrefSize(340, 52);
        coordinatorButton.setPrefSize(340, 52);
        adminButton.setPrefSize(340, 52);

        studentButton.setOnAction(e -> openStudent());
        staffButton.setOnAction(e -> openStaff());
        coordinatorButton.setOnAction(e -> app.showCoordinator());
        adminButton.setOnAction(e -> app.showAdmin());

        buttons.add(studentButton, 0, 0);
        buttons.add(staffButton, 1, 0);
        buttons.add(coordinatorButton, 0, 1);
        buttons.add(adminButton, 1, 1);

        card.getChildren().addAll(headline, description, buttons);
        center.getChildren().add(card);
        return center;
    }

    /**
     * Builds the footer hint about the permanent data storage.
     *
     * @return the footer label
     */
    private Label buildFooter() {
        Label footer = UITheme.whiteHint("SITogether - Bringing SIT Campus Events Together. "
                + "All data is stored permanently in the SITogether database.");
        footer.setStyle("-fx-text-fill: rgba(255,255,255,0.6); -fx-font-size: 12px;");
        BorderPane.setMargin(footer, new Insets(16, 0, 0, 0));
        return footer;
    }

    // ---------- logins (same rules as the old console menus) ----------

    /**
     * Opens the student login.
     *
     * <p>Students log in with their student ID. A valid but unknown ID
     * opens a small form to create a new profile; after that the
     * student is enrolled in the mandatory events that match them.
     */
    private void openStudent() {
        String id = DialogHelper.askText("Student login",
                "Student ID (format SIT-ST-YYYY-NNNNN, example SIT-ST-2029-00145):");
        if (id == null || id.isEmpty()) return;
        id = id.toUpperCase();

        app.getContext().reloadIfChanged();
        Student existing = app.getContext().findStudent(id);
        if (existing != null) {
            app.showParticipant(existing);
            return;
        }

        String problem = Student.findIdProblem(id);
        if (!problem.isEmpty()) {
            DialogHelper.error("Invalid student ID: " + problem + ".\n"
                    + "Please use the format SIT-ST-YYYY-NNNNN.");
            return;
        }

        Student filledIn = askStudentProfile(id);
        if (filledIn == null) return;

        Student student = app.getContext().createStudentProfile(id,
                filledIn.getFullName(), filledIn.getDepartment(), filledIn.getYear());
        DialogHelper.info("Welcome, " + student.getFullName() + "! Your profile was created. "
                + "You were automatically enrolled in every mandatory event that matches you.");
        app.showParticipant(student);
    }

    /**
     * Opens the staff login.
     *
     * <p>Staff members log in with their staff ID. Profiles are created
     * by a coordinator or administrator, so an unknown ID is shown as
     * an error here.
     */
    private void openStaff() {
        String id = DialogHelper.askText("Staff login",
                "Staff ID (example SIT-SF-0001):");
        if (id == null || id.isEmpty()) return;
        id = id.toUpperCase();

        app.getContext().reloadIfChanged();
        Staff member = app.getContext().findStaff(id);
        if (member != null) {
            app.showParticipant(member);
            return;
        }
        DialogHelper.error("No staff member found with ID " + id + ".\n"
                + "Staff profiles are created by a coordinator or administrator.");
    }

    /**
     * Shows the small form for creating a student profile (name,
     * department, year). The create button stays disabled until all
     * fields are filled.
     *
     * @param studentId the student ID the profile is created for
     * @return an unsaved {@link com.sitogether.model.Student} with the
     *         entered values, or {@code null} when cancelled
     */
    private Student askStudentProfile(String studentId) {
        javafx.scene.control.Dialog<Student> dialog = new javafx.scene.control.Dialog<>();
        dialog.setTitle("Create your profile");
        dialog.setHeaderText("No profile found for " + studentId + ". Let's create one.");

        ButtonType createButtonType = new ButtonType("Create profile", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(createButtonType, ButtonType.CANCEL);

        TextField nameField = new TextField();
        nameField.setPromptText("Full name");
        ComboBox<String> departmentCombo = new ComboBox<>(FXCollections.observableArrayList(
                "AI", "EE", "Space Science", "Nuclear Engineering", "Biotechnology", "ME"));
        departmentCombo.setMaxWidth(Double.MAX_VALUE);
        ComboBox<Integer> yearCombo = new ComboBox<>(FXCollections.observableArrayList(1, 2, 3, 4, 5, 6, 7));
        yearCombo.setMaxWidth(Double.MAX_VALUE);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(6));
        grid.add(UITheme.formLabel("Full name:"), 0, 0);
        grid.add(nameField, 1, 0);
        grid.add(UITheme.formLabel("Department:"), 0, 1);
        grid.add(departmentCombo, 1, 1);
        grid.add(UITheme.formLabel("Academic year:"), 0, 2);
        grid.add(yearCombo, 1, 2);
        dialog.getDialogPane().setContent(grid);

        Button createButton = (Button) dialog.getDialogPane().lookupButton(createButtonType);
        createButton.setDisable(true);
        Runnable validation = () -> createButton.setDisable(
                nameField.getText().trim().isEmpty()
                || departmentCombo.getValue() == null
                || yearCombo.getValue() == null);
        nameField.textProperty().addListener((obs, old, val) -> validation.run());
        departmentCombo.valueProperty().addListener((obs, old, val) -> validation.run());
        yearCombo.valueProperty().addListener((obs, old, val) -> validation.run());

        dialog.setResultConverter(buttonType -> {
            if (buttonType != createButtonType) return null;
            return new Student(studentId, nameField.getText().trim(),
                    departmentCombo.getValue(), yearCombo.getValue());
        });

        return dialog.showAndWait().orElse(null);
    }
}
