package nl.enadeag.carchargeplanner.android.ui.home

import android.content.res.Resources
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.android.form.NumberText
import nl.enadeag.carchargeplanner.android.ui.components.clockOf
import nl.enadeag.carchargeplanner.engine.config.Percent
import nl.enadeag.carchargeplanner.engine.dashboard.BatteryLevels
import nl.enadeag.carchargeplanner.engine.dashboard.ChargeLevels
import nl.enadeag.carchargeplanner.engine.dashboard.ComingAway
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay
import nl.enadeag.carchargeplanner.engine.dashboard.DayChart
import nl.enadeag.carchargeplanner.engine.dashboard.DayName
import nl.enadeag.carchargeplanner.engine.dashboard.Footer
import nl.enadeag.carchargeplanner.engine.dashboard.GridAdviceView
import nl.enadeag.carchargeplanner.engine.dashboard.ListedTrip
import nl.enadeag.carchargeplanner.engine.dashboard.NoWindowReason
import nl.enadeag.carchargeplanner.engine.dashboard.SolarDay
import nl.enadeag.carchargeplanner.engine.dashboard.StartLevel
import nl.enadeag.carchargeplanner.engine.dashboard.TripAdviceView
import nl.enadeag.carchargeplanner.engine.dashboard.TripGridStart
import nl.enadeag.carchargeplanner.engine.dashboard.TripPlan
import nl.enadeag.carchargeplanner.engine.dashboard.TripShortfall
import nl.enadeag.carchargeplanner.engine.plan.TripAdvice
import nl.enadeag.carchargeplanner.engine.plan.TripGridCharge
import nl.enadeag.carchargeplanner.engine.plan.Window

/**
 * The dashboard's words in the app's language: days, times in the home's time zone on the phone's 12- or 24-hour
 * clock, and numbers with the language's decimal mark.
 *
 * @param zone the home's time zone, in which the times are told
 */
internal class DashboardWords(private val resources: Resources, private val locale: Locale, twentyFour: Boolean,
    private val zone: ZoneId) {

    private val clock = clockOf(twentyFour, locale).withZone(zone)
    private val hour = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale,
        if (twentyFour) "H" else "h"), locale).withZone(zone)
    private val shortDate = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale)
    private val longDate = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale)
    private val numbers = NumberText(locale)

    /**
     * @return "Today", or the weekday's short name, such as "Tue"
     */
    fun tab(day: DashboardDay): String = if (day.name() is DayName.Today) text(R.string.day_today)
        else capitalised(weekday(day.name().date(), TextStyle.SHORT))

    /**
     * A day's name as a title.
     *
     * @return "Today", "Tomorrow", or the weekday, such as "Sunday"
     */
    fun title(day: DayName): String = when (day) {
        is DayName.Today -> text(R.string.day_today)
        is DayName.Tomorrow -> text(R.string.day_tomorrow)
        is DayName.Other -> capitalised(weekday(day.date(), TextStyle.FULL))
    }

    /**
     * @return "today", "tomorrow", or the weekday as the language writes it there: "Sunday", "zondag"
     */
    fun inSentence(day: DayName): String = when (day) {
        is DayName.Today -> text(R.string.day_today_in_sentence)
        is DayName.Tomorrow -> text(R.string.day_tomorrow_in_sentence)
        is DayName.Other -> weekday(day.date(), TextStyle.FULL)
    }

    /**
     * A day's name in a list that may reach beyond the coming week.
     *
     * @return "Today", "Tomorrow", or the short weekday and date as the phone writes them, such as "Sat, Oct 17"
     */
    fun date(day: DayName): String = when (day) {
        is DayName.Today, is DayName.Tomorrow -> title(day)
        is DayName.Other -> capitalised(shortDate.format(day.date()))
    }

    /**
     * A day by its weekday and date, in the middle of a sentence, as the one-off away entry's title names it.
     *
     * @return such as "Thursday, November 5" or "donderdag 5 november", as the phone writes them
     */
    fun day(date: LocalDate): String = longDate.format(date)

    /**
     * @return such as "09:00" or "9:00 AM"
     */
    fun time(time: LocalTime): String = clock.format(time)

    /**
     * A moment as a clock time in the home's time zone.
     *
     * @return such as "13:05" or "1:05 PM"
     */
    fun time(moment: Instant): String = clock.format(moment)

    /**
     * @return such as "11:15 – 14:30"
     */
    fun span(window: Window): String = text(R.string.time_span, time(window.start()), time(window.end()))

    /**
     * A charge window's times in words, for a sentence.
     *
     * @return such as "11:15 to 14:30"
     */
    fun spanInWords(window: Window): String =
        text(R.string.time_span_words, time(window.start()), time(window.end()))

    /**
     * A number with one decimal, such as a power or an energy.
     *
     * @return such as "2.3" or "2,3"
     */
    fun decimal(value: Double): String = numbers.write(value, 1)

    /**
     * A number rounded to a whole one, such as a percentage.
     *
     * @return such as "92"
     */
    fun whole(value: Double): String = numbers.write(value, 0)

    /**
     * @return such as "92% solar", "Battery 50 → 74%", on the day a trip leaves "Battery 50 → 74%, 70% after the
     *     trip" or "Battery 50%, 80% after the return", or "0.4 kWh from the grid"
     */
    fun figure(figure: SourceFigure): String = when (figure) {
        is SourceFigure.SolarShare -> text(R.string.day_solar_share, whole(figure.share.value()))
        is SourceFigure.Battery -> battery(figure.levels, CHIP)
        is SourceFigure.FromGrid -> text(R.string.day_from_grid, decimal(figure.kwh))
    }

    /**
     * The battery levels in the wording of the day's charging: the start and after charging; on the day a trip leaves,
     * the start, the departure when the day charges before it, and the end of the day after the trip, or the highest
     * level when the day charges after the return.
     */
    private fun battery(levels: BatteryLevels, texts: BatteryTexts): String {
        val start = whole(levels.startPct().value())
        val after = whole(levels.afterPct().value())
        return when (levels.charging()) {
            BatteryLevels.Charging.NO_DEPARTURE -> text(texts.plain, start, after)
            BatteryLevels.Charging.NONE -> text(texts.trip, start, end(levels))
            BatteryLevels.Charging.BEFORE_TRIP -> text(texts.chargeTrip, start, departure(levels), end(levels))
            BatteryLevels.Charging.AFTER_RETURN -> text(texts.afterReturn, start, after)
            BatteryLevels.Charging.BEFORE_TRIP_AND_AFTER_RETURN ->
                text(texts.chargeReturn, start, departure(levels), after)
        }
    }

    private fun departure(levels: BatteryLevels): String = whole(levels.departurePct().orElseThrow().value())

    private fun end(levels: BatteryLevels): String = whole(levels.afterTripPct().orElseThrow().value())

    /**
     * @return "Charge window", "Grid charge needed", "Charging not needed" or "No charge window"
     */
    fun heading(day: DashboardDay): String = text(when (day.noWindow().orElse(null)) {
        null -> R.string.day_window
        NoWindowReason.GRID -> R.string.day_grid
        NoWindowReason.NOT_NEEDED -> R.string.day_not_needed
        NoWindowReason.DEPARTURE, NoWindowReason.AWAY, NoWindowReason.GRID_CHARGE_STARTS,
        NoWindowReason.TOO_LITTLE_SOLAR -> R.string.day_none
    })

    /**
     * A day's note: its later charge windows, why it has none, and the battery level the plan assumed with how to
     * enter the one the car shows.
     *
     * @param day the day, with why it has no charge window; the day a trip leaves, a day a grid charge starts on and a
     *     day that needs no charging say nothing of that
     * @return the sentences, joined; empty when there are none
     */
    fun note(day: DashboardDay): String {
        val later = if (day.later().isEmpty()) "" else text(R.string.day_later_windows,
            day.later().joinToString(", ") { text(R.string.day_later_window, span(it), it.amps()) })
        val because = when (day.noWindow().orElse(null)) {
            null, NoWindowReason.DEPARTURE, NoWindowReason.GRID_CHARGE_STARTS, NoWindowReason.NOT_NEEDED -> ""
            NoWindowReason.GRID -> text(R.string.day_grid_why)
            NoWindowReason.AWAY -> text(R.string.day_none_trip)
            NoWindowReason.TOO_LITTLE_SOLAR -> text(R.string.day_too_little_solar)
        }
        val assumed = day.assumedLevel().orElse(null)?.let { text(R.string.day_battery_assumed, whole(it.value())) }
            .orEmpty()
        return listOf(later, because, assumed).filter { it.isNotEmpty() }.joinToString(" ")
    }

    /**
     * @return such as "Charge 8.4 kWh from the grid: Sunday 09:00 – 15:10."
     */
    fun adviceTitle(advice: GridAdviceView): String {
        val energy = decimal(advice.energyKwh())
        val window = advice.window().orElse(null)
        return if (window != null) {
            text(R.string.advice_title_window, energy, inSentence(window.day()), span(window.window()))
        } else {
            text(R.string.advice_title_no_window, energy, inSentence(advice.day()))
        }
    }

    /**
     * @param levels the plan's charge levels, whose minimum the advice's end levels are told against
     * @return such as "Without it the battery ends Sunday at 17%, below the minimum of 30%. Set 16 A (3.7 kW), …",
     *     with what the charge cannot fix between them when the battery cannot take what the day needs
     */
    fun adviceDetail(advice: GridAdviceView, levels: ChargeLevels): String {
        val minimum = whole(levels.minimumPct().value())
        val day = inSentence(advice.day())
        val why = if (advice.runsEmpty()) text(R.string.advice_runs_empty, day, minimum)
            else text(R.string.advice_ends_low, day, whole(advice.endLevelPct()), minimum)
        val still = when {
            !advice.leavesShort() -> null
            advice.runsEmptyCharged() && advice.drivingExceedsBattery() -> text(R.string.advice_still_runs_empty, day)
            advice.runsEmptyCharged() -> text(R.string.advice_still_runs_empty_no_reason, day)
            else -> text(R.string.advice_still_ends_low, day, whole(advice.chargedEndLevelPct()), minimum)
        }
        val window = advice.window().orElse(null)
        val settings = if (window != null) text(R.string.advice_set, window.window().amps(),
            decimal(window.window().powerKw()), whole(window.chargeLimitPct().value()))
            else text(R.string.advice_no_room)
        return listOfNotNull(why, still, settings).joinToString(" ")
    }

    /**
     * @return such as "Tomorrow, all day" or "Sat, Oct 17, 10:00 – 16:30"
     */
    fun away(away: ComingAway): String = when (away) {
        is ComingAway.AllDay -> text(R.string.one_off_all_day, date(away.day()))
        is ComingAway.PartOfDay -> text(R.string.one_off_part, date(away.day()),
            text(R.string.time_span, time(away.start()), time(away.end())))
        is ComingAway.Days -> text(R.string.one_off_days, date(away.startDay()), time(away.start()),
            date(away.endDay()), time(away.end()))
    }

    /**
     * A trip in a list, as the desktop's: its times alone when it returns on the day it leaves, otherwise each with
     * its day, and its distance in whole km.
     *
     * @return such as "Away 07:30 – 18:00 · 300 km there and back" or "Away Tomorrow 07:30 – Wed, Jun 3 18:00 · …"
     */
    fun trip(trip: ListedTrip): String = text(R.string.trip_line, if (trip.sameDay()) {
        text(R.string.time_span, time(trip.trip().departure()), time(trip.trip().returnTime()))
    } else {
        text(R.string.trip_days, date(trip.departureDay()), time(trip.trip().departure()), date(trip.returnDay()),
            time(trip.trip().returnTime()))
    }, tripDistance(trip))

    private fun tripDistance(trip: ListedTrip) = text(R.string.trip_distance, whole(trip.trip().distanceKm()))

    /**
     * The footer's line, as the desktop's: the provider's credit, the fallback, updated or stale, busy.
     *
     * @return such as "Weather data: Open-Meteo.com (CC BY 4.0) · updated 10:51"
     */
    fun footer(footer: Footer): String {
        val fallback = when (val standIn = footer.fallback()) {
            is Footer.Fallback.None -> null
            is Footer.Fallback.ForUnknown -> text(R.string.footer_fallback_unknown)
            is Footer.Fallback.For -> text(R.string.footer_fallback, standIn.primaryName())
        }
        val fresh = text(if (footer.stale()) R.string.footer_stale else R.string.footer_updated,
            time(footer.fetchedAt()))
        val busy = footer.busyUntil().orElse(null)?.let { text(R.string.footer_busy, time(it)) }
        return listOfNotNull(footer.credit(), fallback, fresh, busy).joinToString(" · ")
    }

    /**
     * A tick's label on the chart's time axis: the hour alone, on the phone's clock.
     *
     * @return such as "15" or "3 PM"
     */
    fun tick(tick: DayChart.Tick): String = hour.format(tick.at())

    /**
     * @param kw the power in kW
     * @return such as "4 kW"
     */
    fun scale(kw: Double): String = text(R.string.chart_scale, whole(kw))

    /**
     * A day's chart in words, as the desktop's: its peak and the baseload, its charge windows and, today, now. It
     * shows under the chart, so the windows and now are told in words as well as in colour.
     *
     * @return such as "Today, expected solar power: peak 4.2 kW around 13:00; the house uses about 0.4 kW. Charging:
     *     13:00 to 15:00. Now 09:00."; for a day without sun only that it has none
     */
    fun chart(day: DashboardDay): String {
        val title = title(day.name())
        val peak = day.chart().peak().orElse(null) ?: return text(R.string.chart_sentence_no_solar, title)
        val solar = text(R.string.chart_sentence, title, decimal(peak.kw()), time(peak.at()),
            decimal(day.chart().baseloadKw()))
        val windows = listOfNotNull(day.main().orElse(null)?.window()) + day.later()
        val charging = if (windows.isEmpty()) "" else text(R.string.chart_sentence_windows,
            windows.joinToString(", ") { spanInWords(it) })
        val now = day.chart().now().orElse(null)?.let { text(R.string.chart_sentence_now, time(it.at())) }.orEmpty()
        return listOf(solar, charging, now).filter { it.isNotEmpty() }.joinToString(" ")
    }

    /**
     * @return such as "50 → 74%", or on the day a trip leaves "50 → 74%, 70% after the trip" or "50%, 80% after the
     *     return"
     */
    fun batteryLevels(battery: BatteryLevels): String = battery(battery, LEVELS)

    /**
     * @return such as "min 30%"
     */
    fun minimum(levels: ChargeLevels): String = text(R.string.battery_minimum, whole(levels.minimumPct().value()))

    /**
     * @return such as "target 80%"
     */
    fun target(levels: ChargeLevels): String = text(R.string.battery_target, whole(levels.targetPct().value()))

    /**
     * A day in the middle of a trip advice's sentence, as the desktop names it: on today's tab "today", "tomorrow" or
     * the weekday, as they mean what they say there; on any other tab always the weekday, where "tomorrow" would read
     * as the day after that tab.
     *
     * @param day the day to name, named from the day the plan was made
     * @return such as "tomorrow", "Saturday" or "zaterdag"
     */
    fun adviceDay(day: DayName, onToday: Boolean): String = if (onToday) inSentence(day) else weekday(day.date())

    /**
     * @return such as "Saturday" in English and "zaterdag" in Dutch
     */
    fun weekday(date: LocalDate): String = weekday(date, TextStyle.FULL)

    /**
     * A trip's advice in words, as the desktop's: its title, its plan and the battery level it starts from.
     *
     * @param tab the name of the day whose tab it shows on, which names its days as [adviceDay] does
     */
    fun tripAdvice(advice: TripAdviceView, tab: DayName, level: StartLevel): TripAdviceText {
        val onToday = tab is DayName.Today
        val day = { name: DayName -> adviceDay(name, onToday) }
        val trip = advice.trip()
        val title = text(R.string.trip_advice_title, day(advice.departureDay()), time(trip.departure()),
            whole(trip.distanceKm()))
        val plan = planText(advice, day, onToday)
        val from = text(if (level.assumed()) R.string.trip_advice_assumed else R.string.trip_advice_entered,
            whole(level.levelPct().value()))
        return TripAdviceText(text(R.string.trip_advice_label), title, plan, from)
    }

    /** What to charge and when, and why and how far the battery falls short. */
    private fun planText(advice: TripAdviceView, day: (DayName) -> String, onToday: Boolean): String {
        val sentences = when (val plan = advice.plan()) {
            is TripPlan.Enough ->
                listOf(text(R.string.trip_advice_enough, whole(plan.departureLevelPct().value())))
            is TripPlan.Solar -> listOf(text(R.string.trip_advice_solar, whole(plan.chargeLimitPct().value()),
                windows(plan.days(), day)))
            is TripPlan.SolarThenGrid -> listOf(text(R.string.trip_advice_solar_grid,
                whole(plan.chargeLimitPct().value()), windows(plan.days(), day))) +
                grid(plan.grid(), plan.chargeLimitPct(), day, onToday)
            is TripPlan.Grid -> listOf(text(R.string.trip_advice_grid, whole(plan.chargeLimitPct().value()))) +
                grid(plan.grid(), plan.chargeLimitPct(), day, onToday)
            is TripPlan.Leaves -> if (namesTheDepartureLevel(advice.shortfall().orElse(null))) {
                listOf()
            } else {
                listOf(text(R.string.trip_advice_leaves, whole(plan.departureLevelPct().value())))
            }
        }
        // rounded up here, in whole km: each platform rounds up in its own unit (decision 13), so the engine gives
        // the km as they are
        val short = if (advice.shortKm().isPresent) {
            text(R.string.trip_advice_short, ceil(advice.shortKm().asDouble).toInt().toString())
        } else {
            null
        }
        val why = advice.shortfall().orElse(null)?.let { shortfall(it) }
        return (sentences + listOfNotNull(why, short)).joinToString(" ")
    }

    /** Whether the reason already says the level the battery leaves with, so the plan need not. */
    private fun namesTheDepartureLevel(shortfall: TripShortfall?) = when (shortfall?.reason()) {
        TripAdvice.Shortfall.DRIVING_AFTER_THE_CHARGE, TripAdvice.Shortfall.TRIP_BEFORE_USES_THE_CHARGE -> true
        else -> false
    }

    /** Why the battery leaves short, with the levels that say it. */
    private fun shortfall(shortfall: TripShortfall): String {
        val departure = whole(shortfall.departureLevelPct().value())
        val required = whole(shortfall.requiredPct())
        val minimum = whole(shortfall.minimumPct().value())
        return when (shortfall.reason()) {
            TripAdvice.Shortfall.BEYOND_A_FULL_BATTERY ->
                text(R.string.trip_advice_beyond_battery, minimum, required, whole(Percent.MAX.toDouble()))
            TripAdvice.Shortfall.DAILY_DISTANCE_BEYOND_THE_BATTERY ->
                text(R.string.trip_advice_daily_beyond_battery, minimum)
            TripAdvice.Shortfall.DRIVING_AFTER_THE_CHARGE ->
                text(R.string.trip_advice_driving_after_charge, departure, required)
            TripAdvice.Shortfall.TRIP_BEFORE_USES_THE_CHARGE ->
                text(R.string.trip_advice_trip_before, departure, required)
        }
    }

    /** When to start the grid charge, and what to set for it. */
    private fun grid(grid: TripGridStart, limit: Percent, day: (DayName) -> String, onToday: Boolean): List<String> {
        val start = grid.window().start()
        val at = when {
            grid.startsNow() -> text(R.string.trip_advice_now)
            // "tonight" means what it says only on today's tab
            onToday && grid.tonight() -> text(R.string.trip_advice_at, text(R.string.trip_advice_tonight), time(start))
            else -> text(R.string.trip_advice_at, day(grid.day()), time(start))
        }
        val starts = text(when (grid.start()) {
            TripGridCharge.Start.PLANNED -> R.string.trip_advice_start_planned
            TripGridCharge.Start.NOW -> R.string.trip_advice_start_now
            TripGridCharge.Start.NOW_OUTSIDE_CHARGING_HOURS -> R.string.trip_advice_start_outside
        }, at)
        return listOf(starts, text(R.string.advice_set, grid.window().amps(), decimal(grid.window().powerKw()),
            whole(limit.value())))
    }

    /**
     * The solar windows grouped by their day, each day named once: "today 12:00 – 13:30, 14:00 – 15:00, tomorrow …".
     */
    private fun windows(days: List<SolarDay>, day: (DayName) -> String): String = days.joinToString(", ") { inDay ->
        day(inDay.day()) + " " + inDay.windows().joinToString(", ") { unbrokenSpan(it) }
    }

    /**
     * A window's span with no break around its dash: the span's own spaces become no-break ones, not those a 12-hour
     * clock's times may hold before their AM or PM.
     */
    private fun unbrokenSpan(window: Window): String =
        resources.getString(R.string.time_span).replace(' ', NO_BREAK).format(locale, time(window.start()),
            time(window.end()))

    private fun weekday(date: LocalDate, style: TextStyle): String = date.dayOfWeek.getDisplayName(style, locale)

    private fun capitalised(text: String) = text.replaceFirstChar { it.titlecase(locale) }

    private fun text(id: Int, vararg args: Any): String = resources.getString(id, *args)

    /** The string resources of one place's battery wordings, one for each of the day's charging. */
    private class BatteryTexts(val plain: Int, val trip: Int, val chargeTrip: Int, val afterReturn: Int,
        val chargeReturn: Int)

    private companion object {
        /** Keeps a window's times together on one line. */
        const val NO_BREAK = '\u00A0'

        val CHIP = BatteryTexts(R.string.day_battery, R.string.day_battery_trip, R.string.day_battery_charge_trip,
            R.string.day_battery_return, R.string.day_battery_charge_return)
        val LEVELS = BatteryTexts(R.string.battery_levels, R.string.battery_levels_trip,
            R.string.battery_levels_charge_trip, R.string.battery_levels_return, R.string.battery_levels_charge_return)
    }
}

/**
 * @property label its heading: "Trip advice"
 * @property title the trip: "Trip tomorrow at 08:15, 150 km there and back."
 * @property plan what to charge and when: "Charge to 85%: on solar power today 12:00 – 15:00, then from the grid. …"
 * @property level the battery level it starts from: "Assuming a battery level of 45%."
 */
internal data class TripAdviceText(val label: String, val title: String, val plan: String, val level: String)

/** The dashboard's words in the app's language and the phone's clock, with the times in this zone. */
@Composable
internal fun dashboardWords(zone: ZoneId): DashboardWords {
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val twentyFour = DateFormat.is24HourFormat(LocalContext.current)
    return remember(resources, locale, twentyFour, zone) { DashboardWords(resources, locale, twentyFour, zone) }
}
