package com.sitogether.gui;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

// UITheme gives every screen the same SITogether look with only the three
// brand colors: deep teal for backgrounds, orange for important actions and
// highlights, white for text and content cards.
//
// Screens use these small factory methods instead of writing style strings
// themselves, so buttons and labels look the same everywhere.
public final class UITheme {
    public static final String TEAL = "#021E26";
    public static final String ORANGE = "#F15A24";
    public static final String WHITE = "#FFFFFF";

    private UITheme() {
        // no objects of this class
    }

    // Orange button for the most important action of a screen.
    public static Button primaryButton(String text) {
        Button button = new Button(text);
        button.setStyle("-fx-background-color: " + ORANGE + "; -fx-text-fill: " + WHITE + ";"
                + "-fx-background-radius: 6; -fx-padding: 8 18; -fx-font-weight: bold; -fx-cursor: hand;");
        return button;
    }

    // Transparent button with a white border, used for less important
    // actions on the teal background.
    public static Button secondaryButton(String text) {
        Button button = new Button(text);
        button.setStyle("-fx-background-color: transparent; -fx-text-fill: " + WHITE + ";"
                + "-fx-border-color: " + WHITE + "; -fx-border-width: 1; -fx-border-radius: 6;"
                + "-fx-background-radius: 6; -fx-padding: 8 16; -fx-cursor: hand;");
        return button;
    }

    // Small version of the secondary button for toolbars and table headers.
    public static Button smallSecondaryButton(String text) {
        Button button = new Button(text);
        button.setStyle("-fx-background-color: transparent; -fx-text-fill: " + WHITE + ";"
                + "-fx-border-color: rgba(255,255,255,0.6); -fx-border-width: 1; -fx-border-radius: 6;"
                + "-fx-background-radius: 6; -fx-padding: 4 12; -fx-cursor: hand;");
        return button;
    }

    // White version of the primary button, used inside white cards where the
    // orange button needs to stand out next to it.
    public static Button cardSecondaryButton(String text) {
        Button button = new Button(text);
        button.setStyle("-fx-background-color: " + WHITE + "; -fx-text-fill: " + TEAL + ";"
                + "-fx-border-color: rgba(2,30,38,0.4); -fx-border-width: 1; -fx-border-radius: 6;"
                + "-fx-background-radius: 6; -fx-padding: 8 16; -fx-cursor: hand;");
        return button;
    }

    // ---------- labels ----------

    public static Label bigTitle(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + WHITE + "; -fx-font-size: 32px; -fx-font-weight: bold;");
        return label;
    }

    public static Label headerLabel(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + WHITE + "; -fx-font-size: 18px; -fx-font-weight: bold;");
        return label;
    }

    public static Label whiteText(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + WHITE + "; -fx-font-size: 13px;");
        label.setWrapText(true);
        return label;
    }

    public static Label whiteHint(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: rgba(255,255,255,0.7); -fx-font-size: 12px;");
        label.setWrapText(true);
        return label;
    }

    public static Label cardTitle(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + TEAL + "; -fx-font-size: 16px; -fx-font-weight: bold;");
        return label;
    }

    public static Label cardSectionTitle(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + ORANGE + "; -fx-font-size: 13px; -fx-font-weight: bold;");
        return label;
    }

    public static Label cardText(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + TEAL + "; -fx-font-size: 13px;");
        label.setWrapText(true);
        return label;
    }

    public static Label cardHint(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: rgba(2,30,38,0.6); -fx-font-size: 12px;");
        label.setWrapText(true);
        return label;
    }

    public static Label formLabel(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + TEAL + "; -fx-font-size: 13px; -fx-font-weight: bold;");
        return label;
    }

    // ---------- building blocks ----------

    // White rounded card used as the content container of every screen.
    public static VBox card() {
        VBox card = new VBox(10);
        card.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 10;"
                + "-fx-background-insets: 0; -fx-effect: null;");
        card.setPadding(new Insets(18));
        return card;
    }

    // Short orange accent line under screen titles.
    public static Region accentLine() {
        Region line = new Region();
        line.setPrefSize(150, 4);
        line.setStyle("-fx-background-color: " + ORANGE + "; -fx-background-radius: 2;");
        return line;
    }

    // Shows the full cell text as a tooltip when a table column is too
    // narrow and the text is shortened with "...".
    public static <S> void showFullText(TableColumn<S, String> column) {
        column.setCellFactory(col -> new TableCell<S, String>() {
            private final Tooltip tooltip = new Tooltip();

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
                if (empty || item == null) {
                    setTooltip(null);
                } else {
                    tooltip.setText(item);
                    setTooltip(tooltip);
                }
            }
        });
    }
}
