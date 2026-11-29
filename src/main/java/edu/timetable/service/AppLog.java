package edu.timetable.service;

import edu.timetable.dao.Database;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Application log (java.util.logging). Every class logs through a logger named after itself,
 * under the {@code edu.timetable} parent configured here. {@link #init()} sends those records to
 * a rotating file, {@code ~/.timetable/slotwise0.log} (three files of up to 1 MB), so the
 * terminal stays readable. Without {@code init()} (tests, IDE runs of single classes) records
 * go to the default console handler.
 */
public final class AppLog {
    private static final Logger ROOT = Logger.getLogger("edu.timetable");
    private static Path file;

    private AppLog() {
    }

    /** Sets up the log file once; safe to call again. Returns the file, or null if it could not be opened. */
    public static synchronized Path init() {
        if (file != null) return file;
        // One line per record: 2026-11-29 14:05:31 INFO    edu.timetable.dao.Database  Connected to ...
        System.setProperty("java.util.logging.SimpleFormatter.format",
                "%1$tF %1$tT %4$-7s %3$s  %5$s%6$s%n");
        try {
            Files.createDirectories(Database.userDirectory());
            FileHandler handler = new FileHandler(Database.userDirectory().resolve("slotwise%g.log").toString(),
                    1_000_000, 3, true);
            handler.setFormatter(new SimpleFormatter());
            handler.setLevel(Level.FINE);
            ROOT.addHandler(handler);
            ROOT.setLevel(Level.FINE);
            ROOT.setUseParentHandlers(false);
            file = Database.userDirectory().resolve("slotwise0.log");
            ROOT.info("SlotWise started (Java " + System.getProperty("java.version") + ")");
        } catch (IOException | SecurityException e) {
            // Logging must never stop the application: keep the console handler instead.
            ROOT.log(Level.WARNING, "Cannot open the log file; logging to the console", e);
        }
        return file;
    }
}
