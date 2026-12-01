package com.dom.waitmonitor.ash;

import com.dom.waitmonitor.jaxb.ActiveSessionHistoryType;
import com.dom.waitmonitor.jaxb.MonitoredDatabase;
import java.util.Optional;

/** An explicit, per-monitor permission. Its absence must prohibit all ASH access. */
public final class AshAccess {
    public static final class AcknowledgementRequired extends IllegalArgumentException {
        private AcknowledgementRequired(String monitorName) {
            super("ASH is disabled: explicitly acknowledge Oracle Diagnostics Pack entitlement for monitor " + monitorName);
        }
    }
    private final String monitorName;
    private AshAccess(String monitorName) { this.monitorName=monitorName; }
    public String getMonitorName() { return monitorName; }

    public static Optional<AshAccess> forMonitor(MonitoredDatabase database) {
        ActiveSessionHistoryType settings=database.getActiveSessionHistory();
        if(settings==null || !settings.isEnabled()) return Optional.empty();
        if(!settings.isDiagnosticsPackAcknowledged()) {
            throw new AcknowledgementRequired(database.getDisplayName());
        }
        return Optional.of(new AshAccess(database.getDisplayName()));
    }
}
