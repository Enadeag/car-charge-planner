package nl.enadeag.carchargeplanner.engine.dashboard;

import nl.enadeag.carchargeplanner.engine.plan.DayPlan;
import nl.enadeag.carchargeplanner.engine.plan.Window;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/** The days of one plan as their cards show them, in the home's time zone: the windows and their figures. */
final class DayBuilder {

    /** Less grid energy than this is shown as none: it is within the forecast's precision. */
    private static final double NO_GRID_KWH = 0.05;

    private final LocalDate today;

    DayBuilder(PlanParts parts) {
        this.today = parts.today();
    }

    /**
     * @return the day, named from today
     */
    DashboardDay day(DayPlan day, DayChart chart) {
        var name = DayName.of(day.date(), today);
        var windows = day.windows();
        if (windows.isEmpty()) {
            return new DashboardDay(name, Optional.empty(), List.of(), chart);
        }
        return new DashboardDay(name, Optional.of(main(windows.get(0))), windows.subList(1, windows.size()), chart);
    }

    private static MainCharge main(Window window) {
        double grid = window.importKwh();
        return new MainCharge(window, grid >= NO_GRID_KWH ? OptionalDouble.of(grid) : OptionalDouble.empty());
    }
}
