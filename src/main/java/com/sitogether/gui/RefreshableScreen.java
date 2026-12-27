package com.sitogether.gui;

// Implemented by screens that run a background auto-refresh task so
// SitogetherApp can stop scheduling cleanly when navigating away or
// closing the application window.
public interface RefreshableScreen {
    void stopAutoRefresh();
}
