package nl.enadeag.carchargeplanner.desktop.notify;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.desktop.system.NotificationTarget;
import nl.enadeag.carchargeplanner.desktop.system.NotificationText;
import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.desktop.text.LanguageChoice;
import nl.enadeag.carchargeplanner.engine.config.Phases;
import nl.enadeag.carchargeplanner.engine.notify.Announcement;
import nl.enadeag.carchargeplanner.engine.plan.Window;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** What a notification says: what to set on the charger, and when. */
class AnnouncementTextsTest {

    private static final ZoneId BRUSSELS = ZoneId.of("Europe/Brussels");
    private static final LocalDate DAY = LocalDate.of(2026, 7, 3);

    private static Window window(int startHour, int endHour, int amps, double powerKw, double solarKwh, double importKwh) {
        return new Window(DAY.atTime(startHour, 0).atZone(BRUSSELS).toInstant(),
                DAY.atTime(endHour, 0).atZone(BRUSSELS).toInstant(), amps, powerKw, solarKwh, importKwh);
    }

    private AnnouncementTexts english() {
        return new AnnouncementTexts(new LanguageChoice(Language.ENGLISH));
    }

    private AnnouncementTexts dutch() {
        return new AnnouncementTexts(new LanguageChoice(Language.DUTCH));
    }

    private NotificationText text(Window window, Phases phases) {
        return english().notification(new Announcement(window, BRUSSELS, phases));
    }

    @Test
    void aChargeWindowSaysWhenWhatToSetAndHowMuchIsSolar() {
        var text = text(window(10, 15, 7, 1.6, 7.5, 0.1), Phases.ONE);

        assertThat(text.title()).isEqualTo("Charge window 10:00 – 15:00");
        assertThat(text.body())
                .isEqualTo("Set the charge current to 7 A (1.6 kW) in your charger's app. About 7.6 kWh, 99% solar.");
    }

    @Test
    void inDutchTheNotificationSaysTheSameWithADecimalComma() {
        var announcement = new Announcement(window(10, 15, 7, 1.6, 7.5, 0.1), BRUSSELS, Phases.ONE);

        var text = dutch().notification(announcement);

        assertThat(text.title()).isEqualTo("Laadvenster 10:00 – 15:00");
        assertThat(text.body()).isEqualTo(
                "Stel in de app van je laadpaal de laadstroom in op 7 A (1,6 kW). Ongeveer 7,6 kWh, 99% zonnestroom.");
    }

    @Test
    void theNextNotificationSpeaksTheLanguageChosenSince() {
        var language = new LanguageChoice(Language.ENGLISH);
        var texts = new AnnouncementTexts(language);
        var announcement = new Announcement(window(10, 15, 7, 1.6, 7.5, 0.1), BRUSSELS, Phases.ONE);
        assertThat(texts.notification(announcement).title()).isEqualTo("Charge window 10:00 – 15:00");

        language.choose(Language.DUTCH);

        assertThat(texts.notification(announcement).title()).isEqualTo("Laadvenster 10:00 – 15:00");
    }

    @Test
    void onThreePhasesTheCurrentIsPerPhase() {
        var text = text(window(10, 15, 7, 4.8, 20, 0), Phases.THREE);

        assertThat(text.body()).startsWith("Set the charge current to 7 A per phase (4.8 kW) in your charger's app.");
    }

    @Test
    void theTestNotificationSaysItIsATestInTheLanguageSpokenNow() {
        var language = new LanguageChoice(Language.ENGLISH);
        var texts = new AnnouncementTexts(language);
        assertThat(texts.testNotification("Car charge planner")).isEqualTo(new NotificationText("Test notification",
                "This is how Car charge planner tells you a charge window starts soon. Click it to open the dashboard."));

        language.choose(Language.DUTCH);

        assertThat(texts.testNotification("Car charge planner")).isEqualTo(new NotificationText("Testmelding",
                "Zo vertelt Car charge planner je dat een laadvenster bijna begint. Klik erop om het dashboard te openen."));
    }

    @Test
    void anAnnouncementOpensTheDashboard() {
        assertThat(text(window(21, 23, 13, 3.0, 0, 6.0), Phases.ONE).opens())
                .isEqualTo(NotificationTarget.DASHBOARD);
    }
}
