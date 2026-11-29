package edu.timetable.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Handler;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppLogTest {

    @Test
    void writesApplicationEventsToARotatingFileUnderTheUserDirectory(@TempDir Path home) throws Exception {
        String realHome = System.getProperty("user.home");
        System.setProperty("user.home", home.toString());
        try {
            Path file = AppLog.init();
            assertNotNull(file, "the log file should open");
            assertEquals(file, AppLog.init(), "a second init must reuse the same file");

            Logger.getLogger(TimetableService.class.getName()).info("Generation finished: SUCCESS in 5 ms");
            for (Handler h : Logger.getLogger("edu.timetable").getHandlers()) h.flush();

            String text = Files.readString(file);
            assertTrue(text.contains("SlotWise started"), text);
            assertTrue(text.contains("INFO    edu.timetable.service.TimetableService  Generation finished: SUCCESS in 5 ms"), text);
        } finally {
            System.setProperty("user.home", realHome);
        }
    }
}
