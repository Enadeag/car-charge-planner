package nl.enadeag.carchargeplanner.engine.dashboard;

import nl.enadeag.carchargeplanner.engine.plan.GridAdvice;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

/** The plan's grid advice as the dashboard shows it, with its days named from the day the plan was made. */
final class GridAdviceBuilder {

    private GridAdviceBuilder() {
    }

    static Optional<GridAdviceView> advice(PlanParts parts) {
        var zone = parts.zone();
        var today = parts.today();
        return parts.gridAdvice().map(advice -> new GridAdviceView(DayName.of(advice.day(), today),
                advice.energyKwh(), advice.endLevelPct(), advice.chargedEndLevelPct(), advice.leavesShort(),
                drivingExceedsBattery(parts, advice), window(advice, zone, today),
                advice.departure().map(departure -> new Deadline(
                        DayName.of(departure.deadline().atZone(zone).toLocalDate(), today), departure.deadline(),
                        advice.kmShort(), advice.shortAfterReturn().map(day -> DayName.of(day, today))))));
    }

    /** Whether the advice day's driving is more than a full battery; exactly a full battery still fits. */
    private static boolean drivingExceedsBattery(PlanParts parts, GridAdvice advice) {
        return parts.days().stream().anyMatch(day -> day.date().equals(advice.day()) && day.drivingPct() > 100);
    }

    /** The window's day is that of its start in the home's zone; the charge limit comes with the window. */
    private static Optional<GridWindow> window(GridAdvice advice, ZoneId zone, LocalDate today) {
        return advice.window().map(window -> new GridWindow(window,
                DayName.of(window.start().atZone(zone).toLocalDate(), today), advice.chargeLimitPct().orElseThrow()));
    }
}
