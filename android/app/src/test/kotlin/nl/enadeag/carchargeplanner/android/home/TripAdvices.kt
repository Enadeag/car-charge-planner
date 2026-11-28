package nl.enadeag.carchargeplanner.android.home

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Optional
import kotlin.math.ceil
import kotlin.math.max
import nl.enadeag.carchargeplanner.engine.Outlook
import nl.enadeag.carchargeplanner.engine.config.Percent
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardView
import nl.enadeag.carchargeplanner.engine.dashboard.StartLevel
import nl.enadeag.carchargeplanner.engine.dashboard.TripAdviceView
import nl.enadeag.carchargeplanner.engine.plan.TripAdvice
import nl.enadeag.carchargeplanner.engine.plan.TripGridCharge
import nl.enadeag.carchargeplanner.engine.plan.TripGridCharge.Start
import nl.enadeag.carchargeplanner.engine.plan.Window
import nl.enadeag.carchargeplanner.engine.trip.Trip

/** The desktop's `TripAdviceMapperTest` advice, as the engine's dashboard gives it, for the tests of its words. */
internal object TripAdvices {

    val BRUSSELS: ZoneId = ZoneId.of("Europe/Brussels")

    /** A Friday. */
    val TODAY: LocalDate = LocalDate.of(2026, 7, 3)
    val TOMORROW: LocalDate = TODAY.plusDays(1)
    val MADE_AT: Instant = at(TODAY, 10, 20)

    /** Tomorrow from 08:15 to 19:00, 150 km. */
    val TRIP = Trip(at(TOMORROW, 8, 15), at(TOMORROW, 19, 0), 150.0, false)
    val SOLAR = Window(at(TODAY, 12, 0), at(TODAY, 15, 0), 8, 1.8, 5.2, 0.1)

    fun at(day: LocalDate, hour: Int, minute: Int): Instant = day.atTime(hour, minute).atZone(BRUSSELS).toInstant()

    /** A grid charge of 16 A on one phase, from a start to an hour later. */
    fun grid(start: Instant, why: Start): TripGridCharge =
        TripGridCharge(Window(start, start.plusSeconds(3600), 16, 3.7, 0.0, 3.7), why)

    fun advice(neededPct: Double, solar: List<Window>, solarPct: Double, grid: TripGridCharge?,
        departurePct: Double, kmShort: Double, trip: Trip = TRIP, limitPct: Double = ceil(neededPct)): TripAdvice =
        TripAdvice(trip, Percent(neededPct), solar, Percent(solarPct), Optional.ofNullable(grid),
            Percent(departurePct), kmShort, Percent(max(0.0, departurePct - 52)), neededPct, Percent(limitPct),
            Optional.empty())

    /** A trip that leaves short for a reason, with the levels the plan gives for that reason, as the desktop's test. */
    fun shortOf(reason: TripAdvice.Shortfall): TripAdvice {
        val grid = Optional.of(grid(at(TODAY, 21, 0), Start.PLANNED))
        return when (reason) {
            TripAdvice.Shortfall.BEYOND_A_FULL_BATTERY -> TripAdvice(TRIP, Percent(100.0), listOf(), Percent(45.0),
                grid, Percent(100.0), 111.8, Percent(6.85), 123.15, Percent(100.0), Optional.of(reason))
            TripAdvice.Shortfall.DAILY_DISTANCE_BEYOND_THE_BATTERY -> TripAdvice(TRIP, Percent(100.0), listOf(),
                Percent(45.0), grid, Percent(100.0), 109.2, Percent(46.85), 122.6, Percent(100.0), Optional.of(reason))
            TripAdvice.Shortfall.DRIVING_AFTER_THE_CHARGE -> TripAdvice(TRIP, Percent(92.82), listOf(), Percent(41.0),
                grid, Percent(91.0), 8.8, Percent(37.18), 92.82, Percent(100.0), Optional.of(reason))
            TripAdvice.Shortfall.TRIP_BEFORE_USES_THE_CHARGE -> TripAdvice(TRIP, Percent(92.1), listOf(),
                Percent(37.9), Optional.empty(), Percent(37.9), 261.8, Percent(0.0), 92.1, Percent(93.0),
                Optional.of(reason))
        }
    }

    /** The engine's dashboard of a plan made at 10:20 today from a battery level of 45%, with a target of 80%. */
    private fun dashboard(advice: List<TripAdvice>, assumed: Boolean): DashboardView =
        Outlook.Planned(MADE_AT, BRUSSELS, listOf(), Percent(45.0), assumed, Optional.empty(), advice,
            Plans.source(MADE_AT), 0.3, Percent(30.0), Percent(80.0))
            .dashboard(listOf(), listOf())

    /** As the engine's dashboard gives it, for a plan made at 10:20 today. */
    fun model(advice: TripAdvice): TripAdviceView = dashboard(listOf(advice), true).tripAdvice().single()

    /** The battery level of 45% the engine's dashboard says that plan starts from, assumed or entered. */
    fun level(assumed: Boolean = true): StartLevel = dashboard(listOf(), assumed).startLevel()
}
