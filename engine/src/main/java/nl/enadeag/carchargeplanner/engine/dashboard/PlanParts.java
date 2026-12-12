package nl.enadeag.carchargeplanner.engine.dashboard;

import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastSource;
import nl.enadeag.carchargeplanner.engine.plan.DayPlan;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * The parts of a plan that the dashboard is made from, with the stored one-off away periods.
 * {@code Outlook.Planned} hands them over, since {@code engine.dashboard} does not reach up into the engine's root
 * package.
 *
 * @param madeAt when the plan was made, never null; its day in {@code zone} is today, and on today's chart it is "now"
 * @param zone the home's time zone, never null, in which the days and times are meant
 * @param days the plan of each day, today first, never null; may be empty
 * @param baseloadKw the baseload in kW, 0 or more
 * @param away the stored one-off away periods, also those that ended, never null; may be empty
 * @param forecastSource where the plan's forecast came from, never null
 */
public record PlanParts(
        Instant madeAt,
        ZoneId zone,
        List<DayPlan> days,
        double baseloadKw,
        List<OneOffAwayPeriod> away,
        ForecastSource forecastSource) {

    /** Keeps copies of the lists. */
    public PlanParts {
        days = List.copyOf(days);
        away = List.copyOf(away);
    }

    /**
     * Today in the home's time zone: the day of {@code madeAt} in {@code zone}. The dashboard names its days, cards and
     * windows against this day, so every part of it agrees on which day is today, also around midnight in UTC.
     *
     * @return the day the plan was made on in the home's time zone, never null
     */
    public LocalDate today() {
        return madeAt.atZone(zone).toLocalDate();
    }
}
