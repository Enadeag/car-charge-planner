package nl.enadeag.carchargeplanner.engine.plan;

import nl.enadeag.carchargeplanner.engine.config.HomeSystem;
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastStep;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class WindowFinder {

    private static final double EPS = 1e-9;

    private final HomeSystem system;
    private final PlanningPreferences preferences;
    private final Duration minWindow;

    WindowFinder(HomeSystem system, PlanningPreferences preferences) {
        this.system = system;
        this.preferences = preferences;
        this.minWindow = preferences.minWindow();
    }

    /**
     * The runs from now on in which the surplus reaches the charger's minimum current and the charger is free.
     *
     * @param forecast the forecast, in any order
     * @param now the current moment; earlier time is cut off
     * @return the runs in time order
     */
    List<SurplusRun> runs(List<ForecastStep> forecast, Instant now, List<BlockedTime> unavailable) {
        var runs = new ArrayList<SurplusRun>();
        var current = new ArrayList<Segment>();
        for (var step : forecast.stream().sorted(Comparator.comparing(ForecastStep::start)).toList()) {
            var start = step.start().isAfter(now) ? step.start() : now;
            if (!step.end().isAfter(start)) {
                continue;
            }
            var segment = new Segment(start, step.end(), Charging.usableSurplusKw(step, system, preferences));
            if (canCharge(segment, unavailable)) {
                if (!current.isEmpty() && !current.get(current.size() - 1).end().equals(segment.start())) {
                    runs.add(new SurplusRun(current));
                    current.clear();
                }
                current.add(segment);
            } else if (!current.isEmpty()) {
                runs.add(new SurplusRun(current));
                current.clear();
            }
        }
        if (!current.isEmpty()) {
            runs.add(new SurplusRun(current));
        }
        return runs;
    }

    private boolean canCharge(Segment segment, List<BlockedTime> unavailable) {
        boolean free = unavailable.stream().noneMatch(time -> time.overlaps(segment.start(), segment.end()));
        return free && Charging.ampsFor(segment.usableKw(), system.charger()) >= system.charger().minAmps();
    }

    /**
     * Groups runs by day: a run belongs to the local date it starts on, even when it goes on past midnight.
     *
     * @return the runs of each date that has one, in the order they were given
     */
    static Map<LocalDate, List<SurplusRun>> byDay(List<SurplusRun> runs, ZoneId zone) {
        var days = new LinkedHashMap<LocalDate, List<SurplusRun>>();
        for (var run : runs) {
            days.computeIfAbsent(run.start().atZone(zone).toLocalDate(), ignored -> new ArrayList<>()).add(run);
        }
        return days;
    }

    /**
     * The window of each run: the stretch and current that take the most solar energy within the import tolerance and
     * last at least the shortest window, however full the car is.
     *
     * @return one window per run that has one, in time order
     */
    List<Window> windows(List<SurplusRun> runs) {
        var chosen = new ArrayList<Window>();
        for (var run : runs) {
            var candidate = bestCandidate(run);
            if (candidate != null) {
                chosen.add(window(run, candidate));
            }
        }
        chosen.sort(Comparator.comparing(Window::start));
        return chosen;
    }

    /** Charge power and stretch of segments, first and last inclusive. */
    private record Candidate(int amps, int first, int last) {
    }

    /**
     * The values a candidate is judged on, best first: solar energy used, then least import, the earliest start, the
     * most amps.
     */
    private record Score(double solar, double imported, Instant start, int amps) implements Comparable<Score> {

        private static final Comparator<Score> ORDER = Comparator.comparingDouble(Score::solar)
                .thenComparing(Comparator.comparingDouble(Score::imported).reversed())
                .thenComparing(Comparator.comparing(Score::start).reversed())
                .thenComparingInt(Score::amps);

        @Override
        public int compareTo(Score other) {
            return ORDER.compare(this, other);
        }
    }

    private Candidate bestCandidate(SurplusRun run) {
        var charger = system.charger();
        Candidate best = null;
        Score bestScore = null;
        for (int amps = charger.maxAmps(); amps >= charger.minAmps(); amps--) {
            double power = Charging.powerKw(amps, charger);
            for (int i = 0; i < run.size(); i++) {
                double solar = 0;
                double imported = 0;
                for (int j = i; j < run.size(); j++) {
                    var segment = run.get(j);
                    solar += Math.min(power, segment.usableKw()) * segment.hours();
                    imported += Math.max(0, power - segment.usableKw()) * segment.hours();
                    if (imported > preferences.importToleranceKwh() + EPS) {
                        break;
                    }
                    if (Duration.between(run.get(i).start(), segment.end()).compareTo(minWindow) < 0) {
                        continue;
                    }
                    var score = new Score(Charging.roundKwh(solar), Charging.roundKwh(imported),
                            run.get(i).start(), amps);
                    if (bestScore == null || score.compareTo(bestScore) > 0) {
                        bestScore = score;
                        best = new Candidate(amps, i, j);
                    }
                }
            }
        }
        return best;
    }

    /** The candidate as a window, with the energy it takes from the surplus and the grid. */
    private Window window(SurplusRun run, Candidate candidate) {
        double power = Charging.powerKw(candidate.amps(), system.charger());
        var segments = run.segments().subList(candidate.first(), candidate.last() + 1);
        double solar = 0;
        double imported = 0;
        for (var segment : segments) {
            solar += Math.min(power, segment.usableKw()) * segment.hours();
            imported += Math.max(0, power - segment.usableKw()) * segment.hours();
        }
        return new Window(segments.get(0).start(), segments.get(segments.size() - 1).end(), candidate.amps(), power,
                solar, imported);
    }
}
