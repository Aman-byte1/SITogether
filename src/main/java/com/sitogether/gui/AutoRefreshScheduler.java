package com.sitogether.gui;

import com.sitogether.app.AppContext;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Window;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Polls SQLite on a single daemon background thread every 2.5 seconds,
 * but only while the owning screen's window is showing.
 *
 * <p>It checks SQLite's {@code PRAGMA data_version} first, so idle
 * instances do NOT run full table scans or touch the UI. When external
 * changes exist, it loads a fresh snapshot off the JavaFX thread and
 * applies it safely on the JavaFX Application Thread via
 * {@code Platform.runLater(...)}. This is what keeps several running
 * SITogether instances in sync automatically.
 */
public final class AutoRefreshScheduler {

    /** The default polling interval in milliseconds. */
    public static final long DEFAULT_INTERVAL_MS = 2500L;

    private final Node owner;
    private final AppContext context;
    private final Runnable onDataRefreshed;
    private final AtomicBoolean refreshInFlight = new AtomicBoolean(false);
    private final AtomicBoolean stopped = new AtomicBoolean(false);
    private volatile boolean ownerShowing;
    private final ScheduledExecutorService executor;

    private Window observedWindow;
    private final ChangeListener<Boolean> windowShowingListener = (obs, wasShowing, isShowing) ->
            ownerShowing = Boolean.TRUE.equals(isShowing);
    private final ChangeListener<Window> sceneWindowListener = (obs, oldWindow, newWindow) ->
            bindWindow(newWindow);
    private final ChangeListener<Scene> ownerSceneListener = (obs, oldScene, newScene) ->
            bindScene(newScene);

    /**
     * Creates the scheduler with the default interval of 2.5 seconds.
     *
     * @param owner the node of the screen owning this scheduler
     * @param context the application context polled for changes
     * @param onDataRefreshed the callback run on the JavaFX thread
     *                        after a new snapshot was applied
     */
    public AutoRefreshScheduler(Node owner, AppContext context, Runnable onDataRefreshed) {
        this(owner, context, onDataRefreshed, DEFAULT_INTERVAL_MS);
    }

    /**
     * Creates the scheduler with a custom polling interval.
     *
     * @param owner the node of the screen owning this scheduler
     * @param context the application context polled for changes
     * @param onDataRefreshed the callback run on the JavaFX thread
     *                        after a new snapshot was applied
     * @param intervalMs the polling interval in milliseconds
     */
    public AutoRefreshScheduler(Node owner, AppContext context,
                                Runnable onDataRefreshed, long intervalMs) {
        this.owner = owner;
        this.context = context;
        this.onDataRefreshed = onDataRefreshed;
        this.owner.sceneProperty().addListener(ownerSceneListener);
        bindScene(owner.getScene());

        this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "sitogether-auto-refresh");
            thread.setDaemon(true);
            return thread;
        });
        this.executor.scheduleWithFixedDelay(
                this::pollDatabase, intervalMs, intervalMs, TimeUnit.MILLISECONDS);
    }

    /**
     * Follows the window changes of the owner's scene and tracks whether
     * the window is currently showing, so polling pauses while the
     * screen is not visible.
     *
     * @param scene the current scene of the owner, may be {@code null}
     */
    private void bindScene(Scene scene) {
        if (observedWindow != null) {
            observedWindow.showingProperty().removeListener(windowShowingListener);
            observedWindow = null;
        }
        if (scene != null) {
            scene.windowProperty().removeListener(sceneWindowListener);
            scene.windowProperty().addListener(sceneWindowListener);
            bindWindow(scene.getWindow());
        } else {
            ownerShowing = false;
        }
    }

    /**
     * Listens to the showing state of the window so the background
     * thread knows whether the screen is visible.
     *
     * @param window the window of the owner's scene, may be {@code null}
     */
    private void bindWindow(Window window) {
        if (observedWindow != null) {
            observedWindow.showingProperty().removeListener(windowShowingListener);
        }
        observedWindow = window;
        if (window != null) {
            window.showingProperty().addListener(windowShowingListener);
            ownerShowing = window.isShowing();
        } else {
            ownerShowing = false;
        }
    }

    /**
     * One polling step on the background thread: checks the data
     * version, loads a snapshot when another instance committed
     * changes, and applies it on the JavaFX thread. Never blocks the UI
     * thread.
     */
    private void pollDatabase() {
        if (stopped.get() || !ownerShowing) {
            return;
        }
        if (!refreshInFlight.compareAndSet(false, true)) {
            return;
        }
        boolean dispatchedToFx = false;
        try {
            AppContext.DatabaseSnapshot snapshot = context.loadSnapshotIfChanged();
            if (snapshot == null || stopped.get()) {
                return;
            }
            dispatchedToFx = true;
            Platform.runLater(() -> {
                try {
                    if (!stopped.get() && ownerShowing) {
                        context.applySnapshot(snapshot);
                        onDataRefreshed.run();
                    }
                } finally {
                    refreshInFlight.set(false);
                }
            });
        } catch (IllegalStateException toolkitShuttingDown) {
            // JavaFX toolkit is exiting; stop quietly.
            stop();
        } catch (RuntimeException e) {
            System.err.println("Warning: background refresh skipped: " + e.getMessage());
        } finally {
            if (!dispatchedToFx) {
                refreshInFlight.set(false);
            }
        }
    }

    /**
     * Returns whether this scheduler has been stopped.
     *
     * @return {@code true} when {@link #stop()} was called
     */
    public boolean isStopped() {
        return stopped.get();
    }

    /**
     * Stops the background polling and detaches all listeners. Safe to
     * call from any thread and safe to call more than once; the
     * listener detach is moved onto the JavaFX thread when needed.
     */
    public void stop() {
        if (!stopped.compareAndSet(false, true)) {
            return;
        }
        executor.shutdownNow();
        Runnable detach = () -> {
            owner.sceneProperty().removeListener(ownerSceneListener);
            Scene scene = owner.getScene();
            if (scene != null) {
                scene.windowProperty().removeListener(sceneWindowListener);
            }
            if (observedWindow != null) {
                observedWindow.showingProperty().removeListener(windowShowingListener);
                observedWindow = null;
            }
        };
        if (Platform.isFxApplicationThread()) {
            detach.run();
        } else {
            try {
                Platform.runLater(detach);
            } catch (IllegalStateException ignored) {
                // Toolkit already shut down.
            }
        }
    }
}
