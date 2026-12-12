package nl.enadeag.carchargeplanner.platform.windows;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.desktop.system.StatusDot;
import nl.enadeag.carchargeplanner.desktop.system.StatusIcon;
import nl.enadeag.carchargeplanner.desktop.system.TrayStatus;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class TrayLookTest {

    private final StatusIcon icon = new StatusIcon();
    private final TrayLook look = new TrayLook(icon, "Car charge planner");

    @Test
    void withoutASentenceTheTooltipIsTheTitle() {
        assertThat(look.tooltip(new TrayStatus(StatusDot.NONE, ""))).isEqualTo("Car charge planner");
    }

    @Test
    void theStatusSentenceIsTheTooltipsSecondLine() {
        assertThat(look.tooltip(new TrayStatus(StatusDot.SOLAR, "Charge on solar now, until 14:30, at 10 A.")))
                .isEqualTo("Car charge planner\nCharge on solar now, until 14:30, at 10 A.");
    }

    @Test
    void aTooLongTooltipIsCutToWhatWindowsShowsWithAnEllipsis() {
        var tooltip = look.tooltip(new TrayStatus(StatusDot.SOLAR, "x".repeat(200)));

        assertThat(tooltip).hasSize(TrayLook.TOOLTIP_MAX)
                .isEqualTo("Car charge planner\n" + "x".repeat(TrayLook.TOOLTIP_MAX - 20) + "…");
    }

    @Test
    void theIconComesInEveryNotificationAreaSize() {
        var images = look.images(new TrayStatus(StatusDot.SOLAR, ""));

        assertThat(images).extracting(BufferedImage::getWidth).containsExactlyElementsOf(TrayLook.SIZES);
        assertThat(images).extracting(BufferedImage::getHeight).containsExactlyElementsOf(TrayLook.SIZES);
    }
}
