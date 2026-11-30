package com.dom.waitmonitor;

import java.util.ArrayList;
import java.util.List;


public class Preference {

    private volatile int refreshRate = 1;
    private volatile boolean dynamicallyReset = false;

    public enum EventTypes {
        ForegroundOnly,
        BothForegroundAndBackground;
    }
    private volatile EventTypes monitoredEvents = EventTypes.ForegroundOnly;

    private List<PreferenceListener> preferenceListeners = new java.util.concurrent.CopyOnWriteArrayList<PreferenceListener>();

    public void setMonitoredEvents(Preference.EventTypes monitoredEvents) {
        this.monitoredEvents = java.util.Objects.requireNonNull(monitoredEvents);
        firePreferenceChanged();
    }

    public Preference.EventTypes getMonitoredEvents() {
        return monitoredEvents;
    }


    public Preference() {
    }

    public Preference(int refreshRate, boolean dynamicallyReset, Preference.EventTypes monitoredEvent) {
        if (refreshRate < 1 || refreshRate > 10) throw new IllegalArgumentException("Refresh rate must be between 1 and 10 seconds");
        this.refreshRate = refreshRate;
        this.dynamicallyReset = dynamicallyReset;
        this.monitoredEvents = java.util.Objects.requireNonNull(monitoredEvent);
    }

    public void setRefreshRate(int refreshRate) {
        if (refreshRate < 1 || refreshRate > 10) throw new IllegalArgumentException("Refresh rate must be between 1 and 10 seconds");
        this.refreshRate = refreshRate;
        firePreferenceChanged();
    }

    public int getRefreshRate() {
        return refreshRate * 1000;
    }

    public void setDynamicallyReset(boolean resizeIOChart) {
        this.dynamicallyReset = resizeIOChart;
        firePreferenceChanged();
    }

    public boolean isDynamicallyReset() {
        return dynamicallyReset;
    }

    public void addPreferenceListener(PreferenceListener pl) {
        preferenceListeners.add(pl);
    }

    private void firePreferenceChanged() {
        for (PreferenceListener pl : preferenceListeners) {
            pl.preferenceChanged();
        }
    }

}
