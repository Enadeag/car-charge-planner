package nl.enadeag.carchargeplanner.android

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import nl.enadeag.carchargeplanner.android.home.Plans
import nl.enadeag.carchargeplanner.android.store.FakeEngineAccess
import nl.enadeag.carchargeplanner.android.store.Saves
import nl.enadeag.carchargeplanner.android.store.StartState
import nl.enadeag.carchargeplanner.android.ui.notify.Notifications
import nl.enadeag.carchargeplanner.android.ui.notify.createNoticeChannels
import nl.enadeag.carchargeplanner.android.ui.text
import nl.enadeag.carchargeplanner.engine.config.EngineConfig
import nl.enadeag.carchargeplanner.engine.config.Phases
import nl.enadeag.carchargeplanner.engine.config.ProviderId
import nl.enadeag.carchargeplanner.engine.notify.Announcement
import nl.enadeag.carchargeplanner.engine.plan.Window
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** A notification's tap, as it reaches the app's activity, with an engine in memory in place of the app's own. */
@RunWith(AndroidJUnit4::class)
class MainActivityTapsTest {

    private val zone = ZoneId.of("Europe/Amsterdam")
    private val access = FakeEngineAccess(StartState.Ready(EngineConfig.setUpDraft(zone, ProviderId("open-meteo"))))
    private val app = ApplicationProvider.getApplicationContext<CarChargePlannerApp>()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private var scenario: ActivityScenario<MainActivity>? = null

    /** Puts the engine in memory into the app before the activity is made. */
    @get:Rule(order = 0)
    val engineInMemory = object : ExternalResource() {
        override fun before() {
            app.engine = access
            app.saves = Saves(access, app.scope)
        }
    }

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    @After
    fun close() {
        scenario?.close()
    }

    private fun tap() = Intent().setComponent(MainActivity.noticeTap(app)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** What any app may send: the activity the launcher starts, with a notification's data. */
    private fun forged(tag: String) = Intent(app, MainActivity::class.java).setData(MainActivity.noticeUri(tag))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun launch(intent: Intent) {
        scenario = ActivityScenario.launch(intent)
    }

    /** Gives the home its plan, as the engine's answer to its first question. */
    private fun planned() {
        compose.waitUntil(10_000) { access.outlooks.isNotEmpty() }
        access.outlooks.last().complete(Plans.planned(LocalDate.of(2026, 6, 1).atTime(9, 0).atZone(zone),
            listOf(listOf(Plans.window(zone, LocalDate.of(2026, 6, 1), 13, 15)))))
        compose.waitForIdle()
        // the chart's legend says it too
        compose.onAllNodesWithText(text(R.string.day_window)).onFirst().assertExists()
    }

    /** Announces a solar window that starts then, as the engine would, and gives back its notification. */
    private fun announced(start: Instant): Notification {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        createNoticeChannels(app)
        val window = Window(start, start.plus(Duration.ofHours(2)), 10, 2.3, 4.6, 0.0)
        Notifications(app, Clock.fixed(start.minus(Duration.ofMinutes(15)), ZoneOffset.UTC))
            .announce(Announcement(window, zone, Phases.ONE))
        return shadowOf(manager).getNotification(tagOf(start), 0)
    }

    private fun tagOf(start: Instant) = "solar_window:${start.epochSecond}"

    private fun intentOf(notification: Notification): Intent = shadowOf(notification.contentIntent).savedIntent

    @Test
    fun aTapTakesItsNotificationAwayAndNoOther() {
        val first = Instant.parse("2026-06-07T12:00:00Z")
        val second = first.plus(Duration.ofDays(1))
        val tapped = announced(first)
        announced(second)

        launch(intentOf(tapped))
        planned()

        assertThat(shadowOf(manager).getNotification(tagOf(first), 0)).isNull()
        assertThat(shadowOf(manager).getNotification(tagOf(second), 0)).isNotNull()
    }

    @Test
    fun theAppOpenedFromTheRecentAppsLeavesANewerNotificationUnderTheSameTag() {
        val start = Instant.parse("2026-06-07T12:00:00Z")
        val intent = intentOf(announced(start))

        launch(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        planned()

        assertThat(shadowOf(manager).getNotification(tagOf(start), 0)).isNotNull()
    }

    @Test
    fun anIntentWhoseDataIsNoNoticeTakesNoNotificationAway() {
        val start = Instant.parse("2026-06-07T12:00:00Z")
        announced(start)

        // the same words as a notice's tag, under another scheme
        launch(tap().setData(Uri.fromParts("other", tagOf(start), null)))
        planned()

        assertThat(shadowOf(manager).getNotification(tagOf(start), 0)).isNotNull()
    }

    @Test
    fun anIntentToTheLaunchersActivityTakesNoNotificationAway() {
        val start = Instant.parse("2026-06-07T12:00:00Z")
        announced(start)

        launch(forged(tagOf(start)))
        planned()

        assertThat(shadowOf(manager).getNotification(tagOf(start), 0)).isNotNull()
    }

    @Test
    fun aTapWhileTheHomeIsShownTakesItsNotificationAwayInTheActivityShown() {
        val start = Instant.parse("2026-06-07T12:00:00Z")
        val intent = intentOf(announced(start))
        val controller = Robolectric.buildActivity(MainActivity::class.java, tap()).setup()
        planned()

        controller.newIntent(forged(tagOf(start)))
        compose.waitForIdle()
        assertThat(shadowOf(manager).getNotification(tagOf(start), 0)).isNotNull()

        controller.newIntent(intent)
        compose.waitForIdle()
        assertThat(shadowOf(manager).getNotification(tagOf(start), 0)).isNull()
        controller.pause().stop().destroy()
    }
}
