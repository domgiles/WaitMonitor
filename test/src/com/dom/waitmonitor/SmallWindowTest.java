package com.dom.waitmonitor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.awt.*;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class SmallWindowTest {
    private static Object small(String... arguments) throws Exception { return WaitMonitorMain.parseCommandLine(arguments).get(WaitMonitorMain.CommandLineOptions.SMALL); }

    @Test void theOptionTakesACornerOrDefaultsToBottomRight() throws Exception {
        assertNull(small()); assertEquals("bottom-right",small("--small")); assertEquals("top-left",small("--small","top-left"));
        var both=WaitMonitorMain.parseCommandLine(new String[]{"--small","-c","other.xml"});
        assertEquals("bottom-right",both.get(WaitMonitorMain.CommandLineOptions.SMALL)); assertEquals("other.xml",both.get(WaitMonitorMain.CommandLineOptions.CONFIGFILE));
        assertEquals(WaitMonitorFrame.Corner.TOP_LEFT,WaitMonitorFrame.Corner.named("top-left"));
        assertTrue(assertThrows(ConfigurationException.class,()->WaitMonitorFrame.Corner.named("middle")).getMessage().contains("top-right"));
    }
    @Test void itSitsInsideTheUsableAreaOfItsScreen() {
        Rectangle second=new Rectangle(-1920,25,1920,1000);
        assertEquals(new Rectangle(-772,613,760,400),WaitMonitorFrame.place(second,new Dimension(760,400),WaitMonitorFrame.Corner.BOTTOM_RIGHT));
        assertEquals(new Rectangle(-1908,37,760,400),WaitMonitorFrame.place(second,new Dimension(760,400),WaitMonitorFrame.Corner.TOP_LEFT));
        assertTrue(second.contains(WaitMonitorFrame.place(second,new Dimension(4000,4000),WaitMonitorFrame.Corner.TOP_RIGHT)));
    }
    @Test void theAppearanceIsRememberedAndABadFileMeansTheDefault(@TempDir Path directory) throws Exception {
        Path file=directory.resolve("state/preferences.properties");
        assertEquals(Theme.Appearance.SYSTEM,new AppSettings(file).appearance());
        new AppSettings(file).setAppearance(Theme.Appearance.BLACK); assertEquals(Theme.Appearance.BLACK,new AppSettings(file).appearance());
        Files.writeString(file,"appearance=PLAID"); assertEquals(Theme.Appearance.SYSTEM,new AppSettings(file).appearance());
    }
}
