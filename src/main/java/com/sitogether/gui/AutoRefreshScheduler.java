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

// AutoRefreshScheduler polls SQLite on a single daemon background thread
// every 2.5 seconds (only while the owning screen's window is showing).
//
// It checks SQLite's PRAGMA data_version first so idle instances do NOT
// run full table scans or touch the UI. When external changes exist, it
// loads a fresh snapshot off the JavaFX thread and applies it safely via
// Platform.runLater(...).
public final class AutoRefreshScheduler {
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

    public AutoRefreshScheduler(Node owner, AppContext context, Runnable onDataRefreshed) {
        this(owner, context, onDataRefreshed, DEFAULT_INTERVAL_MS);
    }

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

    public boolean isStopped() {
        return stopped.get();
    }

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
