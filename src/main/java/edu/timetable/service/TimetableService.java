package edu.timetable.service;

import edu.timetable.dao.DataStore;
import edu.timetable.model.Dataset;
import edu.timetable.model.TextRules;
import edu.timetable.model.TimetableRun;
import edu.timetable.solver.HardConstraintValidator;
import edu.timetable.solver.Problem;
import edu.timetable.solver.Schedule;
import edu.timetable.solver.SoftConstraintEvaluator;
import edu.timetable.solver.TimetableEngine;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.logging.Logger;

/** Application use cases, tying the persistence layer to the timetable engine. */
public final class TimetableService {
    private static final Logger LOG = Logger.getLogger(TimetableService.class.getName());

    /**
     * A saved timetable re-checked against the current data, which may have changed since it
     * was generated.
     */
    public record Evaluation(List<String> hardViolations, SoftConstraintEvaluator.Breakdown breakdown,
                             int placedMeetings, int totalMeetings) {
        public boolean valid() {
            return hardViolations.isEmpty();
        }
    }

    private final DataStore store;

    public TimetableService(DataStore store) {
        this.store = store;
    }

    public DataStore store() {
        return store;
    }

    public Dataset loadDataset() {
        return store.loadDataset();
    }

    public TimetableEngine.Result generate(TimetableEngine.Options options, TimetableEngine.Listener listener,
                                           BooleanSupplier cancelled) {
        Dataset data = loadDataset();
        LOG.info("Generation started: " + data.courses().size() + " courses, " + data.batches().size() + " batches, "
                + data.faculty().size() + " faculty, " + data.rooms().size() + " rooms");
        long start = System.nanoTime();
        TimetableEngine.Result result = TimetableEngine.run(data, options, listener, cancelled);
        LOG.info("Generation finished: " + result.outcome() + " in " + (System.nanoTime() - start) / 1_000_000 + " ms");
        return result;
    }

    /** Persists a successful run together with its log. A name that is too long is cut: it must never cost a finished timetable. */
    public TimetableRun save(TimetableEngine.Result result, String label) {
        if (!result.success()) throw new IllegalArgumentException("Only successful runs can be saved");
        String name = label.length() <= TextRules.RUN_LABEL ? label : label.substring(0, TextRules.RUN_LABEL - 3) + "...";
        TimetableRun run = store.timetables().save(name, result.breakdown().total(), String.join("\n", result.log()), result.entries());
        LOG.info("Saved run #" + run.id() + " (" + result.entries().size() + " entries, soft cost " + result.breakdown().total() + ")");
        return run;
    }

    public Evaluation evaluate(Dataset data, TimetableRun run, SoftConstraintEvaluator.Weights weights) {
        Problem problem = new Problem(data);
        Schedule schedule = problem.fromEntries(run.entries());
        int placed = 0;
        for (int m = 0; m < problem.meetingCount(); m++) if (schedule.slotOf(m) >= 0) placed++;
        List<String> violations = HardConstraintValidator.violations(problem, schedule);
        SoftConstraintEvaluator.Breakdown breakdown = new SoftConstraintEvaluator(problem, weights).breakdown(schedule);
        return new Evaluation(violations, breakdown, placed, problem.meetingCount());
    }

    /** Replaces everything in the database with the sample department. */
    public void replaceWithSampleData() {
        store.clearAll();
        store.importDataset(SampleData.department());
        LOG.info("Database replaced with the sample department");
    }
}
