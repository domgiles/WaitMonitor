package com.dom.waitmonitor;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ApplicationShutdownTest {
    @Test void cleanupCompletesBeforeExitAndRepeatedShutdownIsIgnored() {
        List<String> events=new ArrayList<>();
        ApplicationShutdown shutdown=new ApplicationShutdown(()->events.add("cleanup"),()->events.add("exit"));
        shutdown.run(); shutdown.run();
        assertEquals(List.of("cleanup","exit"),events);
    }
    @Test void cleanupFailureStillRequestsExit() {
        List<String> events=new ArrayList<>();
        ApplicationShutdown shutdown=new ApplicationShutdown(()->{ events.add("cleanup"); throw new IllegalStateException("failure"); },()->events.add("exit"));
        assertThrows(IllegalStateException.class,shutdown::run);
        assertEquals(List.of("cleanup","exit"),events);
    }
}
