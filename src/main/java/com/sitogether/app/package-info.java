/**
 * Root of the SITogether application: the JavaFX entry point, the
 * command-line demo data setup and the shared {@link com.sitogether.app.AppContext}.
 *
 * <p>{@link com.sitogether.app.SitogetherApp} starts the graphical
 * application, {@link com.sitogether.app.Launcher} offers a plain
 * {@code main} entry point for launchers that cannot start JavaFX
 * directly, {@link com.sitogether.app.DemoDataSetup} rebuilds the
 * presentation database from the command line, and {@link
 * com.sitogether.app.AppContext} holds everything the screens share:
 * the loaded lists, the manager classes with the business rules and
 * the DAO classes that persist everything in SQLite.
 */
package com.sitogether.app;
