package nl.enadeag.carchargeplanner.android.notify

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import nl.enadeag.carchargeplanner.engine.config.Phases
import nl.enadeag.carchargeplanner.engine.notify.Announcement
import nl.enadeag.carchargeplanner.engine.plan.Window
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class NoticePlanTest {

    private val zone = ZoneId.of("Europe/Amsterdam")
    private val start = Instant.parse("2026-06-07T09:15:00Z")
    private val end = Instant.parse("2026-06-07T12:30:00Z")
    private val window = Window(start, end, 10, 2.3, 7.3, 0.6)

    private fun solar() = Announcement(window, zone, Phases.ONE)

    @Test
    fun aSolarWindowIsTaggedByItsStartInTheChargeWindowsUntilItsEndAndAlertsOnce() {
        assertThat(NoticePlan.of(solar())).isEqualTo(NoticePlan("solar_window:${start.epochSecond}",
            NoticeChannel.CHARGE_WINDOWS, end, LockScreen.WINDOW_SOON, Tap.DASHBOARD, true))
    }

    @Test
    fun aWindowThatMovedIsANotificationOfItsOwn() {
        val moved = Announcement(Window(start.plusSeconds(900), end, 10, 2.3, 7.0, 0.0), zone, Phases.ONE)

        assertThat(NoticePlan.of(moved).tag).isNotEqualTo(NoticePlan.of(solar()).tag)
    }

    @Test
    fun theKindAloneNamesANoticeInTheLog() {
        assertThat(NoticePlan.of(solar()).kind).isEqualTo("solar_window")
    }

    @Test
    fun aNoticeStaysUntilItsTimeout() {
        val plan = NoticePlan.of(solar())

        assertThat(plan.stayFrom(start.minus(Duration.ofMinutes(15)))).isEqualTo(Duration.ofMinutes(210))
        assertThat(plan.stayFrom(end.minusMillis(1))).isEqualTo(Duration.ofMillis(1))
    }

    @Test
    fun aNoticeWhoseTimeoutCameIsNotPosted() {
        val plan = NoticePlan.of(solar())

        assertThat(plan.stayFrom(end)).isNull()
        assertThat(plan.stayFrom(end.plusSeconds(1))).isNull()
    }

    @Test
    fun theChannelsIdsAreFixedAndOnlyProblemsIsQuiet() {
        assertThat(NoticeChannel.entries.map { it.id to it.quiet }).containsExactly("charge_windows" to false,
            "problems" to true)
    }
}
