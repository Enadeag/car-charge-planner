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
import java.time.temporal.ChronoUnit
import java.util.Locale
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.android.form.NumberText
import nl.enadeag.carchargeplanner.android.ui.components.clockOf
import nl.enadeag.carchargeplanner.engine.dashboard.BatteryLevels
import nl.enadeag.carchargeplanner.engine.dashboard.ChargeLevels
import nl.enadeag.carchargeplanner.engine.dashboard.ComingAway
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay
import nl.enadeag.carchargeplanner.engine.dashboard.DayChart
import nl.enadeag.carchargeplanner.engine.dashboard.DayName
import nl.enadeag.carchargeplanner.engine.dashboard.Deadline
import nl.enadeag.carchargeplanner.engine.dashboard.Footer
import nl.enadeag.carchargeplanner.engine.dashboard.GridAdviceView
import nl.enadeag.carchargeplanner.engine.dashboard.NoWindowReason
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
     * @return such as "92% solar", "Battery 50 → 74%" or "0.4 kWh from the grid"
     */
    fun figure(figure: SourceFigure): String = when (figure) {
        is SourceFigure.SolarShare -> text(R.string.day_solar_share, whole(figure.share.value()))
        is SourceFigure.Battery -> battery(figure.levels, R.string.day_battery)
        is SourceFigure.FromGrid -> text(R.string.day_from_grid, decimal(figure.kwh))
    }

    /** The battery levels at the start and after charging. */
    private fun battery(levels: BatteryLevels, words: Int): String =
        text(words, whole(levels.startPct().value()), whole(levels.afterPct().value()))

    /**
     * @return "Charge window", "Grid charge needed", "Charging not needed" or "No charge window"
     */
    fun heading(day: DashboardDay): String = text(when (day.noWindow().orElse(null)) {
        null -> R.string.day_window
        NoWindowReason.GRID -> R.string.day_grid
        NoWindowReason.NOT_NEEDED -> R.string.day_not_needed
        NoWindowReason.GRID_CHARGE_STARTS, NoWindowReason.TOO_LITTLE_SOLAR -> R.string.day_none
    })

    /**
     * A day's note: its later charge windows, why it has none, and the battery level the plan assumed with how to
     * enter the one the car shows.
     *
     * @param day the day, with why it has no charge window; a day a grid charge starts on and a day that needs no
     *     charging say nothing of that
     * @return the sentences, joined; empty when there are none
     */
    fun note(day: DashboardDay): String {
        val later = if (day.later().isEmpty()) "" else text(R.string.day_later_windows,
            day.later().joinToString(", ") { text(R.string.day_later_window, span(it), it.amps()) })
        val because = when (day.noWindow().orElse(null)) {
            null, NoWindowReason.GRID_CHARGE_STARTS, NoWindowReason.NOT_NEEDED -> ""
            NoWindowReason.GRID -> text(R.string.day_grid_why)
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
        advice.deadline().orElse(null)?.let { return deadlineTitle(advice, it) }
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
     * @param today the day the plan was made, from which a day a week or more ahead is dated
     * @return such as "Without it the battery ends Sunday at 17%, below the minimum of 30%. Set 16 A (3.7 kW), …",
     *     with what the charge cannot fix between them when the battery cannot take what the day needs
     */
    fun adviceDetail(advice: GridAdviceView, levels: ChargeLevels, today: LocalDate): String {
        advice.deadline().orElse(null)?.let { return deadlineDetail(advice, it, today) }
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

    /** "Charge to 85% before Friday 07:00.", or without a window that nothing fits before the deadline. */
    private fun deadlineTitle(advice: GridAdviceView, deadline: Deadline): String {
        val day = inSentence(deadline.day())
        val by = time(deadline.by())
        val window = advice.window().orElse(null)
            ?: return text(R.string.advice_deadline_title_nothing, day, by)
        return text(R.string.advice_deadline_title, whole(window.chargeLimitPct().value()), day, by)
    }

    /**
     * The window's energy and what to set, the km the drive is short, and the day after the return that needs another
     * charge, as the desktop's. Without a window nothing is charged, whatever little energy the engine leaves.
     */
    private fun deadlineDetail(advice: GridAdviceView, deadline: Deadline, today: LocalDate): String {
        val window = advice.window().orElse(null)
        val charge = if (window == null) emptyList() else listOf(
            text(R.string.advice_deadline_window, decimal(advice.energyKwh()), inSentence(window.day()),
                span(window.window())),
            text(R.string.advice_set, window.window().amps(), decimal(window.window().powerKw()),
                whole(window.chargeLimitPct().value())))
        val kmShort = Math.ceil(deadline.kmShort())
        val short = if (kmShort <= 0) emptyList() else listOf(text(
            if (window != null) R.string.advice_deadline_short else R.string.advice_deadline_short_no_window,
            whole(kmShort)))
        // a day a week or more ahead is dated, as its weekday alone could be this week's
        val again = deadline.shortAfterReturn().map { text(R.string.advice_deadline_after_return,
            if (ChronoUnit.DAYS.between(today, it.date()) >= 7) day(it.date()) else inSentence(it)) }.orElse(null)
        return (charge + short + listOfNotNull(again)).joinToString(" ")
    }

    /**
     * @return such as "Tomorrow, all day" or "Sat, Oct 17, 10:00 – 16:30", with " · 300 km there and back" after it
     *     for a period with a distance
     */
    fun away(away: ComingAway): String {
        val times = when (away) {
            is ComingAway.AllDay -> text(R.string.one_off_all_day, date(away.day()))
            is ComingAway.PartOfDay -> text(R.string.one_off_part, date(away.day()),
                text(R.string.time_span, time(away.start()), time(away.end())))
            is ComingAway.Days -> text(R.string.one_off_days, date(away.startDay()), time(away.start()),
                date(away.endDay()), time(away.end()))
        }
        val km = away.period().distanceKm()
        return if (km.isPresent) text(R.string.one_off_listed_with_distance, times, whole(km.asInt.toDouble()))
            else times
    }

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
     * @return such as "50 → 74%"
     */
    fun batteryLevels(battery: BatteryLevels): String = battery(battery, R.string.battery_levels)

    /**
     * @return such as "85% at the departure"; empty on a day without a departure with a distance
     */
    fun departure(battery: BatteryLevels): String =
        battery.departurePct().orElse(null)?.let { text(R.string.battery_departure, whole(it.value())) }.orEmpty()

    /**
     * @return such as "min 30%"
     */
    fun minimum(levels: ChargeLevels): String = text(R.string.battery_minimum, whole(levels.minimumPct().value()))

    /**
     * @return such as "target 80%"
     */
    fun target(levels: ChargeLevels): String = text(R.string.battery_target, whole(levels.targetPct().value()))

    private fun weekday(date: LocalDate, style: TextStyle): String = date.dayOfWeek.getDisplayName(style, locale)

    private fun capitalised(text: String) = text.replaceFirstChar { it.titlecase(locale) }

    private fun text(id: Int, vararg args: Any): String = resources.getString(id, *args)
}

/** The dashboard's words in the app's language and the phone's clock, with the times in this zone. */
@Composable
internal fun dashboardWords(zone: ZoneId): DashboardWords {
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val twentyFour = DateFormat.is24HourFormat(LocalContext.current)
    return remember(resources, locale, twentyFour, zone) { DashboardWords(resources, locale, twentyFour, zone) }
}
