package edu.timetable.model;

/**
 * Rules for the texts a user types, shared by the desktop forms and the web API. The limits are
 * the column sizes in {@code schema.sql}.
 */
public final class TextRules {
    public static final int ROOM_CODE = 32, BUILDING = 64, BATCH_NAME = 64, FACULTY_NAME = 100,
            COURSE_CODE = 32, COURSE_TITLE = 128, RUN_LABEL = 128;

    private TextRules() {
    }

    /**
     * What is wrong with a required text, in words for the user, or null if nothing is.
     *
     * @param ifEmpty what to say when it is missing, e.g. "Enter a room code."
     * @param what    how to name it when it is too long, e.g. "The room code"
     */
    public static String problem(String text, String ifEmpty, String what, int max) {
        if (text == null || text.isBlank()) return ifEmpty;
        int length = text.trim().length();
        return length <= max ? null : what + " can have at most " + max + " characters; this one has " + length + ".";
    }
}
