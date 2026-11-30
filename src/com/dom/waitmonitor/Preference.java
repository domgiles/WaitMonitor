package com.dom.waitmonitor;

import java.util.ArrayList;
import java.util.List;


public class Preference {

    private int refreshRate = 1;
    private boolean dynamicallyReset = false;

    public enum EventTypes {
        ForegroundOnly,
        BothForegroundAndBackground;
    }
    private EventTypes monitoredEvents = EventTypes.ForegroundOnly;

    private List<PreferenceListener> preferenceListeners = new ArrayList<PreferenceListener>();

    public void setMonitoredEvents(Preference.EventTypes monitoredEvents) {
        this.monitoredEvents = monitoredEvents;
        firePreferenceChanged();
    }

    public Preference.EventTypes getMonitoredEvents() {
        return monitoredEvents;
    }


    public Preference() {
    }

    public Preference(int refreshRate, boolean dynamicallyReset, Preference.EventTypes monitoredEvent) {
        this.refreshRate = refreshRate;
        this.dynamicallyReset = dynamicallyReset;
        this.monitoredEvents = monitoredEvent;
    }

    public void setRefreshRate(int refreshRate) {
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
