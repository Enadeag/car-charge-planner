package nl.enadeag.carchargeplanner.android.ui.notify

import android.content.res.Resources
import java.util.Locale
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.android.notify.LockScreen
import nl.enadeag.carchargeplanner.android.notify.NoticePlan
import nl.enadeag.carchargeplanner.android.ui.home.DashboardWords
import nl.enadeag.carchargeplanner.engine.config.Phases
import nl.enadeag.carchargeplanner.engine.dashboard.DayName
import nl.enadeag.carchargeplanner.engine.notify.Announcement
import nl.enadeag.carchargeplanner.engine.notify.AnnouncementKind
import nl.enadeag.carchargeplanner.engine.notify.BatteryCheck
import nl.enadeag.carchargeplanner.engine.notify.Notice
import nl.enadeag.carchargeplanner.engine.plan.Window

/**
 * @property body its text, which may be long
 * @property publicTitle what a locked screen shows instead of both
 */
internal data class NoticeText(val title: String, val body: String, val publicTitle: String)

/**
 * The notifications' words in the app's language, with the desktop's facts: which window, and what to set in the
 * charger's app; the battery check before a departure, named by its weekday and time, as a notification may be read
 * later than it came. Times are in the home's time zone on the phone's 12- or 24-hour clock, a window's times in words
 * ("11:15 to 14:30"), as the dashboard's chart says them; numbers with the language's decimal mark.
 */
internal class NoticeWords(private val resources: Resources, private val locale: Locale,
    private val twentyFour: Boolean) {

    /**
     * @param lockScreen what a locked screen shows of it, as its [NoticePlan] says
     * @return its title, its text, and what a locked screen shows: "Charge window soon", or the title
     */
    fun of(notice: Notice, lockScreen: LockScreen): NoticeText {
        val words = DashboardWords(resources, locale, twentyFour, notice.zone())
        val (title, body) = when (notice) {
            is Announcement -> announcement(notice, words)
            is BatteryCheck -> text(R.string.notice_level_title) to text(R.string.notice_level_body,
                words.inSentence(DayName.Other(notice.departure().start().atZone(notice.zone()).toLocalDate())),
                words.time(notice.departure().start()), words.whole(notice.levelPct().value()))
        }
        val shown = when (lockScreen) {
            LockScreen.WINDOW_SOON -> text(R.string.notice_window_soon)
            LockScreen.TITLE -> title
        }
        return NoticeText(title, body, shown)
    }

    /**
     * @return "Forecast not updated" and that the app has the details; the title on a locked screen
     */
    fun problems(): NoticeText {
        val title = text(R.string.notice_problems_title)
        return NoticeText(title, text(R.string.notice_problems_body), title)
    }

    /**
     * @return "Enter battery level"
     */
    fun enterLevel(): String = text(R.string.notice_level_action)

    private fun announcement(announcement: Announcement, words: DashboardWords): Pair<String, String> {
        val window = announcement.window()
        val span = words.spanInWords(window)
        val setting = setting(window, announcement.phases(), words)
        val energy = words.decimal(window.energyKwh())
        return when (announcement.kind()) {
            AnnouncementKind.SOLAR_WINDOW -> text(R.string.notice_window_title, span) to
                "$setting ${text(R.string.notice_window_body, energy, words.whole(window.solarSharePct().value()))}"
            AnnouncementKind.GRID_CHARGE -> text(R.string.notice_grid_title, span) to
                "$setting ${gridBody(announcement, energy, words)}"
        }
    }

    /** A charge that fills the battery says so instead of the minimum it cannot keep. */
    private fun gridBody(announcement: Announcement, energy: String, words: DashboardWords): String {
        val limit = words.whole(announcement.chargeLimitPct().orElseThrow().value())
        return if (announcement.fillsBattery()) text(R.string.notice_grid_full_body, energy, limit)
            else text(R.string.notice_grid_body, energy, words.whole(announcement.minimumPct().value()), limit)
    }

    /** What to set in the charger's app: the current, per phase on three phases, and the power. */
    private fun setting(window: Window, phases: Phases, words: DashboardWords): String =
        text(if (phases == Phases.THREE) R.string.notice_set_three_phases else R.string.notice_set_one_phase,
            window.amps(), words.decimal(window.powerKw()))

    private fun text(id: Int, vararg args: Any): String = resources.getString(id, *args)
}
