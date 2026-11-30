package com.dom.waitmonitor;

import com.dom.waitmonitor.dbmonitor.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class SampleCalculatorTest {
    private List<SampleCalculator.Counter> reading(long waits,long time) {
        return Collections.singletonList(new SampleCalculator.Counter("read","User I/O",waits,time));
    }
    @Test void elapsedTimeNotRequestedRefreshDeterminesRates() {
        SampleCalculator calculator=new SampleCalculator();
        calculator.sample(reading(100,100),100,0,0,2);
        SampleSnapshot sample=calculator.sample(reading(120,160),120,2_000_000_000L,1000,2);
        assertEquals(30,sample.getClasses().get("User I/O").getTimeWaited());
        assertEquals(10,sample.getClasses().get("CPU Time").getTimeWaited());
        assertEquals(75,sample.getClasses().get("User I/O").getPercentageCallTime());
    }
    @Test void idleAndInitialSamplesHaveFiniteZeroPercentages() {
        SampleCalculator calculator=new SampleCalculator();
        for(int i=0;i<2;i++) {
            SampleSnapshot sample=calculator.sample(reading(100,100),100,i*1_000_000_000L,0,1);
            assertTrue(sample.getEvents().isEmpty());
            for(WaitEvent event:sample.getClasses().values()) assertEquals(0,event.getPercentageCallTime());
        }
    }
    @Test void counterDecreaseAndExplicitResetEstablishNewBaseline() {
        SampleCalculator calculator=new SampleCalculator();
        calculator.sample(reading(100,100),100,0,0,1);
        SampleSnapshot reset=calculator.sample(reading(1,1),1,1_000_000_000L,0,1);
        assertEquals(0,reset.getClasses().get("CPU Time").getTimeWaited());
        assertEquals(0,reset.getClasses().get("User I/O").getTimeWaited());
        calculator.reset();
        assertEquals(0,calculator.sample(reading(1000,1000),1000,2_000_000_000L,0,1).getClasses().get("CPU Time").getTimeWaited());
    }
    @Test void snapshotsCannotBeChangedByReadersOrLaterSamples() {
        SampleCalculator calculator=new SampleCalculator();
        calculator.sample(reading(100,100),100,0,0,2);
        SampleSnapshot first=calculator.sample(reading(110,110),110,1_000_000_000L,42,2);
        first.getClasses().get("User I/O").setDelta(999,999);
        assertThrows(UnsupportedOperationException.class,()->first.getEvents().clear());
        calculator.sample(reading(500,500),500,2_000_000_000L,43,2);
        assertEquals(10,first.getClasses().get("User I/O").getTimeWaited());
        assertEquals(42,first.getTimestampMillis());
        assertEquals(2,first.getSequence());
    }
    @Test void classAggregationRoundsAfterSummingRatherThanEachEvent() {
        SampleCalculator calculator=new SampleCalculator();
        List<SampleCalculator.Counter> first=Arrays.asList(new SampleCalculator.Counter("a","Other",0,0),new SampleCalculator.Counter("b","Other",0,0));
        List<SampleCalculator.Counter> next=Arrays.asList(new SampleCalculator.Counter("a","Other",1,1),new SampleCalculator.Counter("b","Other",1,1));
        calculator.sample(first,0,0,0,1);
        assertEquals(1,calculator.sample(next,0,2_000_000_000L,0,1).getClasses().get("Other").getTimeWaited());
    }

    @Test void tableRetainsCountOnlyAndTimeOnlyEventsButNotInactiveEntries() {
        SampleCalculator calculator=new SampleCalculator();
        List<SampleCalculator.Counter> first=new ArrayList<>();
        List<SampleCalculator.Counter> next=new ArrayList<>();
        for(int i=0;i<12;i++) {
            first.add(new SampleCalculator.Counter("A idle "+i,"Other",100,100));
            next.add(new SampleCalculator.Counter("A idle "+i,"Other",100,100));
        }
        first.add(new SampleCalculator.Counter("Z count only","Other",100,100));
        first.add(new SampleCalculator.Counter("Z time only","Other",100,100));
        next.add(new SampleCalculator.Counter("Z count only","Other",102,100));
        next.add(new SampleCalculator.Counter("Z time only","Other",100,110));
        calculator.sample(first,100,0,0,2);
        SampleSnapshot active=calculator.sample(next,100,1_000_000_000L,1,2);
        assertEquals(2,active.getEvents().size());
        assertEquals("Z time only",active.getEvents().get(0).getEvent());
        assertEquals("Z count only",active.getEvents().get(1).getEvent());
        assertEquals(2,active.getEvents().get(1).getTotalWaits());
        assertEquals(0,active.getEvents().get(1).getTimeWaited());
        assertEquals(10,active.getClasses().get("Other").getTimeWaited());
        assertTrue(active.getClasses().containsKey("CPU Time"),"CPU data must remain available to chart and CSV");
        SampleSnapshot idle=calculator.sample(next,100,2_000_000_000L,2,2);
        assertTrue(idle.getEvents().isEmpty(),"Previously active events should disappear when idle");
    }

    @Test void activeCpuIsVisibleWithoutZeroWaitRows() {
        SampleCalculator calculator=new SampleCalculator();
        calculator.sample(reading(100,100),100,0,0,1);
        SampleSnapshot active=calculator.sample(reading(100,100),110,1_000_000_000L,1,1);
        assertEquals(1,active.getEvents().size());
        assertEquals("CPU Time",active.getEvents().get(0).getEvent());
        assertEquals(100,active.getEvents().get(0).getPercentageCallTime());
    }

    @Test void preferencesRejectInvalidIntervals() {
        Preference preference=new Preference();
        assertThrows(IllegalArgumentException.class,()->preference.setRefreshRate(0));
        assertThrows(IllegalArgumentException.class,()->new Preference(11,true,Preference.EventTypes.ForegroundOnly));
    }
}
