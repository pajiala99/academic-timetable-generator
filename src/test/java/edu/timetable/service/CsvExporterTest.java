package edu.timetable.service;

import edu.timetable.model.Dataset;
import edu.timetable.solver.TimetableEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvExporterTest {

    @Test
    void escapesSpecialCharacters() {
        assertEquals("plain", CsvExporter.escape("plain"));
        assertEquals("\"a,b\"", CsvExporter.escape("a,b"));
        assertEquals("\"say \"\"hi\"\"\"", CsvExporter.escape("say \"hi\""));
        assertEquals("", CsvExporter.escape(null));
    }

    @Test
    void writesOneRowPerMeetingAndAGridPerSubject(@TempDir Path dir) throws Exception {
        Dataset data = SampleData.department();
        TimetableEngine.Result r = TimetableEngine.run(data, TimetableEngine.Options.defaults(), null, null);

        Path flat = dir.resolve("all.csv");
        CsvExporter.writeEntries(flat, data, r.entries());
        List<String> lines = Files.readAllLines(flat);
        // Without the mark Excel reads the file in an old encoding and garbles names; "1-2" it would turn into a date.
        assertEquals("\uFEFFBatch,Day,Period,Course,Title,Faculty,Room,Building,Type,Shared with", lines.get(0));
        // One row per meeting and attending batch: combined classes appear under each batch.
        int expected = data.courses().stream().mapToInt(c -> c.meetingsPerWeek() * c.batchIds().size()).sum();
        assertEquals(1 + expected, lines.size());
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("CSE-1A,") && l.contains("HS102") && l.endsWith(",CSE-1B")));
        assertTrue(lines.stream().skip(1).allMatch(l -> l.split(",")[2].matches("P\\d+(-P\\d+)?")), lines.toString());
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("CSE-1A G1,") && l.matches("[^,]+,\\w+,P\\d+-P\\d+,.*")));

        TimetableGrid.Subject batch = TimetableGrid.subjects(data, TimetableGrid.Perspective.BATCH).stream()
                .filter(x -> x.name().equals("CSE-1A G1")).findFirst().orElseThrow();
        TimetableGrid grid = TimetableGrid.build(data, r.entries(), TimetableGrid.Perspective.BATCH, batch);
        Path view = dir.resolve("view.csv");
        CsvExporter.writeGrid(view, grid);
        List<String> rows = Files.readAllLines(view);
        assertEquals(1 + data.config().days(), rows.size());
        assertTrue(rows.get(0).startsWith("\uFEFFBatch: " + batch.name() + ",P1,"));
        // Lab group G1 sits through CSE-1A's 18 lecture periods (HS102 included) and its own two double-period labs.
        assertEquals(22, grid.occupiedCells());
    }
}
