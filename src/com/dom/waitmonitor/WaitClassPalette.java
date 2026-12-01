package com.dom.waitmonitor;

import java.awt.Color;
import java.util.*;

/** Shared colours and metric order, independent of either user interface. */
final class WaitClassPalette {
    private WaitClassPalette() { }
    static final List<String> METRICS=List.of("CPU Time","Scheduler","User I/O","System I/O","Concurrency","Application","Commit","Configuration","Administrative","Network","Queuing","Other");
    static final Map<String,Color> COLOURS;
    static {
        Map<String,Color> colours=new LinkedHashMap<>();
            colours.put("Other", new Color(240, 110, 170)); // Other : Pink
            colours.put("Queuing", new Color(196, 182, 156)); // Queuing : Light Gray Brown
            colours.put("Network", new Color(162, 147, 116)); // Network : Gray Brown
            colours.put("Administrative", new Color(115, 116, 85)); // Administrative : Light Brown
            colours.put("Configuration", new Color(91, 69, 9)); // Configuration : Brown
            colours.put("Commit", new Color(226, 105, 0)); // Commit : Orange
            colours.put("Application", new Color(192, 41, 2)); // Application : Red
            colours.put("Concurrency", new Color(142, 26, 3)); // Concurrency : Dark Red
            colours.put("System I/O", new Color(0, 143, 234)); // System I/O : Cyan
            colours.put("User I/O", new Color(0, 74, 231)); // User I/O : Blue
            colours.put("Scheduler", new Color(204, 255, 207)); // Scheduler : Light Green
            colours.put("CPU", new Color(4, 203, 0)); // CPU : Green
        COLOURS=Collections.unmodifiableMap(colours);
    }
}
