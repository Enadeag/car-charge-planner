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
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.android.form.NumberText
import nl.enadeag.carchargeplanner.android.ui.components.clockOf
import nl.enadeag.carchargeplanner.engine.dashboard.ComingAway
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay
import nl.enadeag.carchargeplanner.engine.dashboard.DayChart
import nl.enadeag.carchargeplanner.engine.dashboard.DayName
import nl.enadeag.carchargeplanner.engine.dashboard.Footer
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
     * @return such as "92% solar" or "0.4 kWh from the grid"
     */
    fun figure(figure: SourceFigure): String = when (figure) {
        is SourceFigure.SolarShare -> text(R.string.day_solar_share, whole(figure.share.value()))
        is SourceFigure.FromGrid -> text(R.string.day_from_grid, decimal(figure.kwh))
    }

    /**
     * @return "Charge window" or "No charge window"
     */
    fun heading(day: DashboardDay): String =
        text(if (day.main().isPresent) R.string.day_window else R.string.day_none)

    /**
     * A day's note: its later charge windows, or that there is too little solar for one.
     *
     * @return the sentence; empty when there is none
     */
    fun note(day: DashboardDay): String {
        val later = if (day.later().isEmpty()) "" else text(R.string.day_later_windows,
            day.later().joinToString(", ") { text(R.string.day_later_window, span(it), it.amps()) })
        val because = if (day.main().isPresent) "" else text(R.string.day_too_little_solar)
        return listOf(later, because).filter { it.isNotEmpty() }.joinToString(" ")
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
