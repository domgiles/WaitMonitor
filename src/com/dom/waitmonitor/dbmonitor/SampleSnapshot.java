package com.dom.waitmonitor.dbmonitor;

import java.util.*;

/** A completed sample. Mutable legacy event objects never escape its ownership. */
public final class SampleSnapshot {
    private final long sequence;
    private final long timestampMillis;
    private final int cpuCount;
    private final List<WaitEvent> events;
    private final Map<String, WaitEvent> classes;

    SampleSnapshot(long sequence, long timestampMillis, int cpuCount, List<WaitEvent> events, Map<String, WaitEvent> classes) {
        this.sequence = sequence;
        this.timestampMillis = timestampMillis;
        this.cpuCount = cpuCount;
        this.events = copyEvents(events);
        this.classes = copyClasses(classes);
    }
    public static SampleSnapshot empty() { return new SampleSnapshot(0,0,0,Collections.emptyList(),Collections.emptyMap()); }
    public long getSequence() { return sequence; }
    public long getTimestampMillis() { return timestampMillis; }
    public int getCpuCount() { return cpuCount; }
    public List<WaitEvent> getEvents() { return Collections.unmodifiableList(copyEvents(events)); }
    public Map<String, WaitEvent> getClasses() { return Collections.unmodifiableMap(copyClasses(classes)); }
    private static WaitEvent copy(WaitEvent event) {
        WaitEvent result = new WaitEvent(event.getEvent(), 0, 0, event.getEventClass());
        result.setDelta(event.getTotalWaits(), event.getTimeWaited());
        result.setPercentageCallTime(event.getPercentageCallTime());
        return result;
    }
    private static List<WaitEvent> copyEvents(List<WaitEvent> source) {
        List<WaitEvent> result = new ArrayList<>();
        for (WaitEvent event : source) result.add(copy(event));
        return result;
    }
    private static Map<String, WaitEvent> copyClasses(Map<String, WaitEvent> source) {
        Map<String, WaitEvent> result = new HashMap<>();
        source.forEach((name,event) -> result.put(name,copy(event)));
        return result;
    }
}
