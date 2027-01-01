package com.sitogether.gui;

/**
 * Implemented by screens that run a background auto-refresh task, so
 * {@link com.sitogether.app.SitogetherApp} can stop scheduling cleanly
 * when navigating away or closing the application window.
 */
public interface RefreshableScreen {

    /**
     * Stops the screen's background refresh task. Must be safe to call
     * more than once and safe to call after the screen is no longer shown.
     */
    void stopAutoRefresh();
}
