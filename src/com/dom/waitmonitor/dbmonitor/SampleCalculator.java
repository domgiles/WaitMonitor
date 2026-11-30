package com.dom.waitmonitor.dbmonitor;

import java.util.*;

/** Single-writer calculation over complete raw counter readings. Times are centiseconds. */
public final class SampleCalculator {
    public static final class Counter {
        public final String name, waitClass;
        public final long waits, time;
        public Counter(String name, String waitClass, long waits, long time) {
            this.name=name; this.waitClass=waitClass; this.waits=waits; this.time=time;
        }
    }
    private Map<String,Counter> previous;
    private double previousCpu;
    private long previousNanos;
    private long sequence;

    public void reset() { previous=null; }

    public SampleSnapshot sample(List<Counter> counters, double cpu, long nanos, long timestamp, int cores) {
        Map<String,Counter> current = new HashMap<>();
        for (Counter counter : counters) current.put(counter.name,counter);
        double seconds = (nanos-previousNanos)/1_000_000_000d;
        boolean baseline = previous==null || seconds<=0 || cpu<previousCpu;
        if (!baseline) {
            for (Counter counter : counters) {
                Counter old=previous.get(counter.name);
                if (old!=null && (counter.waits<old.waits || counter.time<old.time)) baseline=true;
            }
        }
        List<WaitEvent> events=new ArrayList<>();
        Map<String,WaitEvent> classes=new HashMap<>();
        Map<String,double[]> totals=new HashMap<>();
        for (Counter counter : counters) {
            Counter old=previous==null ? null : previous.get(counter.name);
            long waits=baseline || old==null ? 0 : Math.round((counter.waits-old.waits)/seconds);
            long time=baseline || old==null ? 0 : Math.round((counter.time-old.time)/seconds);
            WaitEvent event=new WaitEvent(counter.name,0,0,counter.waitClass);
            event.setDelta(waits,time);
            if (waits != 0 || time != 0) events.add(event);
            double[] total=totals.computeIfAbsent(counter.waitClass, name -> new double[2]);
            if (!baseline && old!=null) {
                total[0]+=(counter.waits-old.waits)/seconds;
                total[1]+=(counter.time-old.time)/seconds;
            }
        }
        WaitEvent cpuEvent=new WaitEvent("CPU Time",0,0,"CPU");
        cpuEvent.setDelta(0,baseline ? 0 : Math.round((cpu-previousCpu)/seconds));
        Comparator<WaitEvent> order=Comparator.comparingLong(WaitEvent::getTimeWaited).reversed().thenComparing(WaitEvent::getEvent);
        events.sort(order);
        events=new ArrayList<>(events.subList(0,Math.min(9,events.size())));
        if (cpuEvent.getTimeWaited() != 0) events.add(cpuEvent);
        percentages(events);
        events.sort(order);
        totals.forEach((name,total) -> {
            WaitEvent aggregate=new WaitEvent(name,0,0,name);
            aggregate.setDelta(Math.round(total[0]),Math.round(total[1]));
            classes.put(name,aggregate);
        });
        // Independent CPU instance: class and event percentages have different denominators.
        WaitEvent classCpu=new WaitEvent("CPU Time",0,0,"CPU");
        classCpu.setDelta(0,cpuEvent.getTimeWaited());
        classes.put("CPU Time",classCpu);
        percentages(classes.values());
        previous=current;
        previousCpu=cpu;
        previousNanos=nanos;
        return new SampleSnapshot(++sequence,timestamp,cores,events,classes);
    }
    private void percentages(Collection<WaitEvent> events) {
        double total=events.stream().mapToDouble(WaitEvent::getTimeWaited).sum();
        for (WaitEvent event : events) event.setPercentageCallTime(total==0 ? 0 : Math.round(event.getTimeWaited()/total*10000d)/100d);
    }
}
