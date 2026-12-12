package nl.enadeag.carchargeplanner.android.ui.notify

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import nl.enadeag.carchargeplanner.android.MainActivity
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.engine.config.Phases
import nl.enadeag.carchargeplanner.engine.notify.Announcement
import nl.enadeag.carchargeplanner.engine.plan.Window
import org.assertj.core.api.Assertions.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The notifications as Android gets them, on Robolectric's notification manager. */
@RunWith(AndroidJUnit4::class)
class NotificationsTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val amsterdam = ZoneId.of("Europe/Amsterdam")
    private val start = Instant.parse("2026-06-07T09:15:00Z")
    private val end = Instant.parse("2026-06-07T12:30:00Z")
    private val window = Window(start, end, 10, 2.3, 7.3, 0.6)

    /** Fifteen minutes before the window starts. */
    private val now = start.minus(Duration.ofMinutes(15))
    private val notifications = Notifications(app, Clock.fixed(now, ZoneOffset.UTC))

    private val solar = Announcement(window, amsterdam, Phases.ONE)

    /** The same window a day later. */
    private val tomorrow = Announcement(Window(start.plus(Duration.ofDays(1)), end.plus(Duration.ofDays(1)), 10, 2.3,
        7.3, 0.6), amsterdam, Phases.ONE)

    @Before
    fun allowNotificationsOnA24HourClock() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        createNoticeChannels(app)
    }

    private fun posted(tag: String): Notification = shadowOf(manager).getNotification(tag, 0)

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    /** What a tap on the notification starts. */
    private fun started(notification: Notification): Intent {
        val shadow = shadowOf(notification.contentIntent)
        assertThat(shadow.isActivity).isTrue()
        assertThat(shadow.isImmutable).isTrue()
        return shadow.savedIntent
    }

    @Test
    fun aWindowIsPostedUnderItsTagInItsChannelWithItsWords() {
        notifications.announce(solar)

        val posted = posted("solar_window:${start.epochSecond}")
        assertThat(posted.channelId).isEqualTo("charge_windows")
        assertThat(posted.title()).isEqualTo("Charge window 11:15 to 14:30")
        assertThat(posted.text()).startsWith("Set the charge current to 10 A (2.3 kW)")
        assertThat(posted.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()).isEqualTo(posted.text())
        assertThat(posted.category).isEqualTo(Notification.CATEGORY_REMINDER)
        assertThat(posted.smallIcon.resId).isEqualTo(R.drawable.ic_stat_charge)
        assertThat(shadowOf(manager).allNotifications).hasSize(1)
    }

    @Test
    fun aWindowTimesOutAtItsEndAlertsOnceAndGoesWhenTapped() {
        notifications.announce(solar)

        val posted = posted("solar_window:${start.epochSecond}")
        assertThat(posted.timeoutAfter).isEqualTo(Duration.between(now, end).toMillis())
        assertThat(posted.flags and Notification.FLAG_ONLY_ALERT_ONCE).isNotZero()
        assertThat(posted.flags and Notification.FLAG_AUTO_CANCEL).isNotZero()
    }

    @Test
    fun theLockScreenShowsOnlyThatAChargeWindowComesSoon() {
        notifications.announce(solar)

        val posted = posted("solar_window:${start.epochSecond}")
        assertThat(posted.visibility).isEqualTo(Notification.VISIBILITY_PRIVATE)
        assertThat(posted.publicVersion.title()).isEqualTo("Charge window soon")
        assertThat(posted.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT)).isNull()
    }

    @Test
    fun aTapOpensTheAppsActivityStraightThroughItsAliasThatNoOtherAppCanStartAndAsksForNothingMore() {
        notifications.announce(solar)

        val intent = started(posted("solar_window:${start.epochSecond}"))
        assertThat(intent.component).isEqualTo(MainActivity.noticeTap(app))
        assertThat(intent.component?.packageName).isEqualTo(app.packageName)
        val alias = app.packageManager.getActivityInfo(intent.component!!, 0)
        assertThat(alias.targetActivity).isEqualTo(MainActivity::class.java.name)
        assertThat(alias.exported).isFalse()
        assertThat(intent.action).isNull()
    }

    @Test
    fun twoWindowsKeepTheirOwnIntentsEachNamingItsNotification() {
        notifications.announce(solar)
        notifications.announce(tomorrow)

        val first = posted("solar_window:${start.epochSecond}")
        val second = posted("solar_window:${tomorrow.window().start().epochSecond}")
        assertThat(first.contentIntent).isNotEqualTo(second.contentIntent)
        assertThat(started(first).data).isEqualTo(MainActivity.noticeUri("solar_window:${start.epochSecond}"))
        assertThat(started(second).data).isEqualTo(MainActivity.noticeUri(
            "solar_window:${tomorrow.window().start().epochSecond}"))
    }

    @Test
    fun theProblemsNotificationsTapNamesIt() {
        notifications.show()

        assertThat(started(posted("problems")).data).isEqualTo(MainActivity.noticeUri("problems"))
    }

    @Test
    fun aNoticeWhoseWindowEndedIsNotPosted() {
        Notifications(app, Clock.fixed(end, ZoneOffset.UTC)).announce(solar)

        assertThat(shadowOf(manager).allNotifications).isEmpty()
    }

    @Test
    fun withoutAndroid13sPermissionNothingIsPosted() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        notifications.announce(solar)
        notifications.show()

        assertThat(shadowOf(manager).allNotifications).isEmpty()
    }

    @Test
    fun whileNotificationsAreBlockedNothingIsPosted() {
        shadowOf(manager).setNotificationsEnabled(false)

        notifications.announce(solar)
        notifications.show()

        assertThat(shadowOf(manager).allNotifications).isEmpty()
    }

    @Test
    fun beforeAndroid13OnlyTheBlockCountsAsThereIsNoPermissionToAsk() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        assertThat(allowed(app, Build.VERSION_CODES.S_V2)).isTrue()

        shadowOf(manager).setNotificationsEnabled(false)

        assertThat(allowed(app, Build.VERSION_CODES.S_V2)).isFalse()
    }

    @Test
    fun fromAndroid13ThePermissionIsNeededAsWell() {
        assertThat(allowed(app, Build.VERSION_CODES.TIRAMISU)).isTrue()

        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        assertThat(allowed(app, Build.VERSION_CODES.TIRAMISU)).isFalse()
        assertThat(allowed(app, Build.VERSION_CODES.BAKLAVA)).isFalse()
    }

    @Test
    fun aNotificationThatCannotBeMadeIsNotThrown() {
        val broken = object : ContextWrapper(app) {
            override fun getResources(): Resources = throw IllegalStateException("no resources")
            override fun getApplicationContext(): Context = this
        }

        Notifications(broken, Clock.fixed(now, ZoneOffset.UTC)).announce(solar)

        assertThat(shadowOf(manager).allNotifications).isEmpty()
    }

    @Test
    fun theWordsAreInTheAppsLanguageWhenPosted() {
        val dutch = app.createConfigurationContext(Configuration(app.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("nl"))
        })

        Notifications(dutch, Clock.fixed(now, ZoneOffset.UTC)).announce(solar)

        assertThat(posted("solar_window:${start.epochSecond}").title()).isEqualTo("Laadvenster 11:15 tot 14:30")
    }

    @Test
    fun thePhonesClockIsReadWhenANoticeIsPosted() {
        notifications.announce(solar)
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "12")

        notifications.announce(tomorrow)

        assertThat(posted("solar_window:${start.epochSecond}").title()).isEqualTo("Charge window 11:15 to 14:30")
        assertThat(posted("solar_window:${tomorrow.window().start().epochSecond}").title().replace('\u202f', ' '))
            .contains("2:30 PM")
    }

    @Test
    fun theProblemsNotificationIsOneQuietErrorThatOpensTheDashboardUntilItIsTakenAway() {
        notifications.show()

        val posted = posted("problems")
        assertThat(posted.channelId).isEqualTo("problems")
        assertThat(posted.category).isEqualTo(Notification.CATEGORY_ERROR)
        assertThat(posted.title()).isEqualTo("Forecast not updated")
        assertThat(posted.text()).isEqualTo("The forecast could not be updated. Open the app for details.")
        assertThat(posted.timeoutAfter).isZero()
        assertThat(posted.visibility).isEqualTo(Notification.VISIBILITY_PRIVATE)
        assertThat(started(posted).action).isNull()

        notifications.remove()

        assertThat(shadowOf(manager).allNotifications).isEmpty()
    }

    @Test
    fun theChannelsHaveTheirNamesDescriptionsAndImportance() {
        val channels = manager.notificationChannels.associateBy { it.id }

        assertThat(channels.keys).containsExactlyInAnyOrder("charge_windows", "problems")
        assertThat(channels.getValue("charge_windows").name).isEqualTo("Charge windows")
        assertThat(channels.getValue("charge_windows").importance).isEqualTo(NotificationManager.IMPORTANCE_DEFAULT)
        assertThat(channels.getValue("charge_windows").description).startsWith("A notice shortly before")
        assertThat(channels.getValue("problems").name).isEqualTo("Problems")
        assertThat(channels.getValue("problems").importance).isEqualTo(NotificationManager.IMPORTANCE_LOW)
        assertThat(channels.getValue("problems").sound).isNull()
    }

    @Test
    fun theBatteryChecksChannelOfAnOlderVersionGoesWhenTheChannelsAreMade() {
        manager.createNotificationChannel(NotificationChannel("battery_trip_checks", "Battery checks",
            NotificationManager.IMPORTANCE_DEFAULT))

        createNoticeChannels(app)

        assertThat(manager.notificationChannels.map { it.id }).containsExactlyInAnyOrder("charge_windows", "problems")
    }

    @Test
    @Config(qualifiers = "nl")
    fun theChannelsNamesFollowTheAppsLanguageWhenTheAppStartsAgain() {
        createNoticeChannels(app)

        assertThat(manager.notificationChannels.map { it.name.toString() })
            .containsExactlyInAnyOrder("Laadvensters", "Problemen")
        val descriptions = manager.notificationChannels.associate { it.id to it.description }
        assertThat(descriptions).containsExactlyInAnyOrderEntriesOf(mapOf(
            "charge_windows" to "Een melding kort voordat een laadvenster begint, met wat je in de app van je " +
                "laadpaal instelt.",
            "problems" to "Meldt wanneer de voorspelling niet vernieuwd kan worden en alleen jij dat kunt oplossen."))
    }

    @Test
    fun theSettingsOfTheAppsNotificationsOpenForThisApp() {
        openNotificationSettings(app.let { context ->
            object : ContextWrapper(context) {
                override fun startActivity(intent: Intent) = context.startActivity(intent
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        })

        val intent = shadowOf(app).nextStartedActivity
        assertThat(intent.action).isEqualTo(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        assertThat(intent.getStringExtra(Settings.EXTRA_APP_PACKAGE)).isEqualTo(app.packageName)
    }

    /** A context whose activities are all missing but those [handled] says it has. */
    private fun withoutActivities(handled: (Intent) -> Boolean) = object : ContextWrapper(app) {
        override fun startActivity(intent: Intent) {
            if (!handled(intent)) {
                throw ActivityNotFoundException()
            }
            app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    @Test
    fun theBatteryOptimisationListOpensAndAPhoneWithoutItGetsTheAppsOwnPage() {
        openBatteryOptimisationSettings(withoutActivities { true })
        assertThat(shadowOf(app).nextStartedActivity.action)
            .isEqualTo(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

        openBatteryOptimisationSettings(withoutActivities {
            it.action != Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
        })

        val page = shadowOf(app).nextStartedActivity
        assertThat(page.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(page.data).isEqualTo(Uri.fromParts("package", app.packageName, null))
    }

    @Test
    fun aPhoneWhoseListRefusesTheAppGetsTheAppsOwnPage() {
        openBatteryOptimisationSettings(object : ContextWrapper(app) {
            override fun startActivity(intent: Intent) {
                if (intent.action == Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) {
                    throw SecurityException("not exported")
                }
                app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        })

        assertThat(shadowOf(app).nextStartedActivity.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }

    @Test
    fun aPhoneWithNeitherPageDoesNothing() {
        openBatteryOptimisationSettings(withoutActivities { false })

        assertThat(shadowOf(app).nextStartedActivity).isNull()
    }
}
