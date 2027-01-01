package com.sitogether.gui;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Gives every screen the same SITogether look with only the three brand
 * colors: deep teal for backgrounds, orange for important actions and
 * highlights, white for text and content cards.
 *
 * <p>Screens use these small factory methods instead of writing style
 * strings themselves, so buttons and labels look the same everywhere.
 */
public final class UITheme {

    /** The deep teal brand color used for backgrounds and text on white cards. */
    public static final String TEAL = "#021E26";

    /** The orange brand color used for important actions and highlights. */
    public static final String ORANGE = "#F15A24";

    /** The white used for text on teal backgrounds and for content cards. */
    public static final String WHITE = "#FFFFFF";

    private UITheme() {
        // no objects of this class
    }

    /**
     * Creates the orange button for the most important action of a screen.
     *
     * @param text the button label
     * @return a styled primary button
     */
    public static Button primaryButton(String text) {
        Button button = new Button(text);
        button.setStyle("-fx-background-color: " + ORANGE + "; -fx-text-fill: " + WHITE + ";"
                + "-fx-background-radius: 6; -fx-padding: 8 18; -fx-font-weight: bold; -fx-cursor: hand;");
        return button;
    }

    /**
     * Creates the transparent button with a white border, used for less
     * important actions on the teal background.
     *
     * @param text the button label
     * @return a styled secondary button
     */
    public static Button secondaryButton(String text) {
        Button button = new Button(text);
        button.setStyle("-fx-background-color: transparent; -fx-text-fill: " + WHITE + ";"
                + "-fx-border-color: " + WHITE + "; -fx-border-width: 1; -fx-border-radius: 6;"
                + "-fx-background-radius: 6; -fx-padding: 8 16; -fx-cursor: hand;");
        return button;
    }

    /**
     * Creates the small version of the secondary button for toolbars.
     *
     * @param text the button label
     * @return a styled small secondary button
     */
    public static Button smallSecondaryButton(String text) {
        Button button = new Button(text);
        button.setStyle("-fx-background-color: transparent; -fx-text-fill: " + WHITE + ";"
                + "-fx-border-color: rgba(255,255,255,0.6); -fx-border-width: 1; -fx-border-radius: 6;"
                + "-fx-background-radius: 6; -fx-padding: 4 12; -fx-cursor: hand;");
        return button;
    }

    /**
     * Creates the white button with teal text, used inside white cards
     * where the orange primary button needs to stand out next to it.
     *
     * @param text the button label
     * @return a styled card secondary button
     */
    public static Button cardSecondaryButton(String text) {
        Button button = new Button(text);
        button.setStyle("-fx-background-color: " + WHITE + "; -fx-text-fill: " + TEAL + ";"
                + "-fx-border-color: rgba(2,30,38,0.4); -fx-border-width: 1; -fx-border-radius: 6;"
                + "-fx-background-radius: 6; -fx-padding: 8 16; -fx-cursor: hand;");
        return button;
    }

    // ---------- labels ----------

    /**
     * Creates the big white title of a screen.
     *
     * @param text the title text
     * @return a styled title label
     */
    public static Label bigTitle(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + WHITE + "; -fx-font-size: 32px; -fx-font-weight: bold;");
        return label;
    }

    /**
     * Creates the white header label shown in the teal screen headers.
     *
     * @param text the header text
     * @return a styled header label
     */
    public static Label headerLabel(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + WHITE + "; -fx-font-size: 18px; -fx-font-weight: bold;");
        return label;
    }

    /**
     * Creates a white text label for teal backgrounds, with wrapping
     * enabled.
     *
     * @param text the text to show
     * @return a styled white text label
     */
    public static Label whiteText(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + WHITE + "; -fx-font-size: 13px;");
        label.setWrapText(true);
        return label;
    }

    /**
     * Creates a dimmed white hint label for teal backgrounds (used for
     * the footer line).
     *
     * @param text the hint text to show
     * @return a styled white hint label
     */
    public static Label whiteHint(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: rgba(255,255,255,0.7); -fx-font-size: 12px;");
        label.setWrapText(true);
        return label;
    }

    /**
     * Creates the bold teal title used at the top of a white card.
     *
     * @param text the title text
     * @return a styled card title label
     */
    public static Label cardTitle(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + TEAL + "; -fx-font-size: 16px; -fx-font-weight: bold;");
        return label;
    }

    /**
     * Creates the small orange section title used inside white cards.
     *
     * @param text the section title text
     * @return a styled section title label
     */
    public static Label cardSectionTitle(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + ORANGE + "; -fx-font-size: 13px; -fx-font-weight: bold;");
        return label;
    }

    /**
     * Creates a teal text label used inside white cards, with wrapping
     * enabled.
     *
     * @param text the text to show
     * @return a styled card text label
     */
    public static Label cardText(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + TEAL + "; -fx-font-size: 13px;");
        label.setWrapText(true);
        return label;
    }

    /**
     * Creates the dimmed hint label used inside white cards for
     * explanations and notes.
     *
     * @param text the hint text to show
     * @return a styled hint label
     */
    public static Label cardHint(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: rgba(2,30,38,0.6); -fx-font-size: 12px;");
        label.setWrapText(true);
        return label;
    }

    /**
     * Creates the bold teal label in front of a form input.
     *
     * @param text the label text, for example {@code "Title:"}
     * @return a styled form label
     */
    public static Label formLabel(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: " + TEAL + "; -fx-font-size: 13px; -fx-font-weight: bold;");
        return label;
    }

    // ---------- building blocks ----------

    /**
     * Creates the white rounded card used as the content container of
     * every screen.
     *
     * @return an empty white card ready to be filled
     */
    public static VBox card() {
        VBox card = new VBox(10);
        card.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 10;"
                + "-fx-background-insets: 0; -fx-effect: null;");
        card.setPadding(new Insets(18));
        return card;
    }

    /**
     * Creates the short orange accent line shown under screen titles.
     *
     * @return the accent line region
     */
    public static Region accentLine() {
        Region line = new Region();
        line.setPrefSize(150, 4);
        line.setStyle("-fx-background-color: " + ORANGE + "; -fx-background-radius: 2;");
        return line;
    }

    /**
     * Shows the full cell text as a tooltip when a table column is too
     * narrow and the text is shortened with {@code "..."}.
     *
     * @param <S> the row item type of the table
     * @param column the table column to add the tooltip behavior to
     */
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
