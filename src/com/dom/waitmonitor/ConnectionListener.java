package com.dom.waitmonitor;

public interface ConnectionListener {

    public void connectingToEventOccured(String hostname);

    public void connectionEventOccured(int percentageConnected);

}
