package nl.enadeag.carchargeplanner.engine.dashboard;

import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * What the dashboard shows of a plan, as numbers, hours and flags; each client writes the words and draws it.
 *
 * @param madeAt when the plan was made, never null; its day in {@code zone} is today
 * @param zone the home's time zone, never null, in which the days and times are meant
 * @param days the plan's days, today first, in the plan's order; may be empty
 * @param footer the forecast behind the plan, never null
 * @param away the stored one-off away periods that had not ended when the plan was made, in the stored order, never
 *     null; may be empty
 */
public record DashboardView(Instant madeAt, ZoneId zone, List<DashboardDay> days, Footer footer,
        List<ComingAway> away) {

    /** Keeps copies of the lists. */
    public DashboardView {
        days = List.copyOf(days);
        away = List.copyOf(away);
    }

    /**
     * A one-off away period by kind, with its days named from the day the plan was made, also one that ended or one
     * not stored.
     *
     * @param period the period, never null
     * @return it as {@link ComingAway#describe} gives it in the home's time zone
     */
    public ComingAway describe(OneOffAwayPeriod period) {
        return ComingAway.describe(period, zone, today());
    }

    /**
     * The dashboard of a plan, from its parts. Clients use {@code Outlook.Planned.dashboard}; this is the engine's own
     * seam. Nothing reads the clock: "now" is the moment the plan was made.
     *
     * @param parts the plan's parts, never null
     * @return one dashboard day per plan day, in the same order, its footer and the coming one-off away periods
     */
    public static DashboardView of(PlanParts parts) {
        var charts = new ChartBuilder(parts);
        var cards = new DayBuilder(parts);
        return new DashboardView(parts.madeAt(), parts.zone(),
                parts.days().stream().map(day -> cards.day(day, charts.chart(day))).toList(),
                Footer.of(parts.forecastSource(), parts.madeAt()), ListBuilder.away(parts));
    }

    private LocalDate today() {
        return madeAt.atZone(zone).toLocalDate();
    }
}
