/**
 * JavaFX screens and building blocks of the SITogether user interface.
 *
 * <p>Each screen is a layout pane ({@link javafx.scene.layout.BorderPane}
 * or {@link javafx.scene.layout.VBox}) built with plain JavaFX controls
 * styled through the shared {@link com.sitogether.gui.UITheme} factory
 * methods, so all screens use the same SITogether look (deep teal,
 * orange, white cards). Screens never contain business rules: they read
 * data from the {@link com.sitogether.app.AppContext} lists, call the
 * manager methods and display the returned messages.
 *
 * <p>Screens that run a background auto-refresh task implement
 * {@link com.sitogether.gui.RefreshableScreen} so navigation can stop
 * their schedulers cleanly.
 */
package com.sitogether.gui;
