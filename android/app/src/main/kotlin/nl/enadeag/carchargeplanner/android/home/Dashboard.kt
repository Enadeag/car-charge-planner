package nl.enadeag.carchargeplanner.android.home

import java.time.Instant
import java.time.ZoneId
import nl.enadeag.carchargeplanner.engine.Outlook
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod
import nl.enadeag.carchargeplanner.engine.config.ProviderId
import nl.enadeag.carchargeplanner.engine.dashboard.ChargeLevels
import nl.enadeag.carchargeplanner.engine.dashboard.ComingAway
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardView
import nl.enadeag.carchargeplanner.engine.dashboard.Footer
import nl.enadeag.carchargeplanner.engine.dashboard.GridAdviceView
import nl.enadeag.carchargeplanner.engine.dashboard.StartLevel

/**
 * What the dashboard shows of a plan with days: the engine's dashboard, made once from the plan with the stored
 * one-off away periods, with its days, today first, and charge levels; today's grid advice, the coming one-off away
 * periods and the footer.
 *
 * @property planned the plan the dashboard is made from, kept so a change of the away periods can make the engine's
 *     dashboard again at once
 * @property storedAway the stored one-off away periods, in order of their start, also those that ended
 * @property keyRefusedBy the names of the providers that refused their API key, in the order they were asked, also
 *     while another forecast is used; empty when none did
 * @throws IllegalArgumentException when [planned] has no days, which shows as no forecast instead
 */
data class Dashboard(val planned: Outlook.Planned, val storedAway: List<OneOffAwayPeriod>,
    val keyRefusedBy: List<String>) {

    /** The engine's dashboard of [planned] with [storedAway]. */
    val view: DashboardView = planned.dashboard(storedAway)

    init {
        if (view.days().isEmpty()) {
            throw IllegalArgumentException("a dashboard has days; a plan without them shows as no forecast")
        }
    }

    /** The home's time zone, in which the days and times are meant. */
    val zone: ZoneId get() = view.zone()

    /** When the plan was made, whose day in [zone] is today. */
    val madeAt: Instant get() = view.madeAt()

    /** The plan's days, today first; never empty. */
    val days: List<DashboardDay> get() = view.days()

    /** The minimum and target charge levels, which every day's battery bar marks. */
    val levels: ChargeLevels get() = view.levels()

    /** The battery level the plan starts from, and whether it is assumed. */
    val startLevel: StartLevel get() = view.startLevel()

    /** The plan's grid advice; null when there is none. */
    val gridAdvice: GridAdviceView? get() = view.gridAdvice().orElse(null)

    /** The one-off away periods that had not ended when the plan was made, in their stored order. */
    val away: List<ComingAway> get() = view.away()

    /** The forecast's credit, source and freshness. */
    val footer: Footer get() = view.footer()

    /**
     * The grid advice a day's tab shows, as the engine's dashboard says.
     *
     * @param day one of [days]
     * @return the grid advice on today's tab; null on any other, or when there is none
     */
    fun adviceOn(day: DashboardDay): GridAdviceView? = view.gridAdviceOn(day).orElse(null)

    /**
     * The same dashboard with the one-off away periods as they are stored now, such as after the owner added or
     * removed one: the engine's dashboard is made again from the kept plan.
     *
     * @param periods the stored one-off away periods, in order of their start, also those that ended
     * @return the dashboard with those periods
     */
    fun withAway(periods: List<OneOffAwayPeriod>): Dashboard = copy(storedAway = periods)

    /**
     * A one-off away period as this dashboard tells it, such as one just added or removed.
     *
     * @param period the period
     * @return it by kind, its days named from the day the plan was made
     */
    fun describe(period: OneOffAwayPeriod): ComingAway = view.describe(period)

    companion object {

        /**
         * The dashboard of a plan.
         *
         * @param planned the engine's plan, with at least one day
         * @param away the stored one-off away periods, in order of their start, also those that ended
         * @param names a provider's name by its id, for those that refused their API key; its id by default
         * @return the dashboard
         * @throws IllegalArgumentException when the plan has no days
         */
        fun of(planned: Outlook.Planned, away: List<OneOffAwayPeriod>,
            names: (ProviderId) -> String = ProviderId::value): Dashboard =
            Dashboard(planned, away, planned.footer().keyRefusedBy().map(names))
    }
}
