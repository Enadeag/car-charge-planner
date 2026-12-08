package nl.enadeag.carchargeplanner.desktop.system;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class StatusIconTest {

    private static final StatusIcon ICON = new StatusIcon();

    /** Where the pixel lies in an icon of this size, given on the 64 by 64 grid of the drawing. */
    private static Color pixel(BufferedImage image, double x, double y) {
        double scale = image.getWidth() / 64.0;
        return new Color(image.getRGB((int) (x * scale), (int) (y * scale)), true);
    }

    @ParameterizedTest
    @ValueSource(ints = {16, 20, 22, 24, 32, 48, 64})
    void theIconIsDrawnAtTheSizeAskedForAndTransparentAroundTheShapes(int size) {
        var image = ICON.image(StatusDot.NONE, size);

        assertThat(image.getWidth()).isEqualTo(size);
        assertThat(image.getHeight()).isEqualTo(size);
        assertThat(pixel(image, 1, 1).getAlpha()).isZero();
    }

    @Test
    void theIconHasTheAppIconsColoursForEveryPanel() {
        var icon = ICON.image(StatusDot.NONE, 32);

        assertThat(pixel(icon, 32, 26)).as("the middle of the sun").isEqualTo(Color.decode("#e39a0b"));
        assertThat(pixel(icon, 32, 50)).as("the middle of the plug").isEqualTo(Color.decode("#1f8f5c"));
    }

    @ParameterizedTest
    @EnumSource(value = StatusDot.class, names = {"SOLAR", "GRID", "ACTION"})
    void theDotIsSetApartFromTheShapesByAClearRing(StatusDot dot) {
        var image = ICON.image(dot, 64);

        assertThat(pixel(image, 52, 52).getAlpha()).as("the dot").isEqualTo(255);
        // on the ground line, which runs under the ring
        assertThat(pixel(image, 52, 38).getAlpha()).as("the ring").isZero();
        assertThat(pixel(ICON.image(StatusDot.NONE, 64), 52, 38).getAlpha())
                .as("the ground line without a dot").isEqualTo(255);
    }

    @Test
    void eachDotHasAColourOfItsOwnAndNoDotLeavesTheCornerEmpty() {
        var sun = pixel(ICON.image(StatusDot.SOLAR, 32), 52, 52);
        var grid = pixel(ICON.image(StatusDot.GRID, 32), 52, 52);
        var action = pixel(ICON.image(StatusDot.ACTION, 32), 52, 52);

        assertThat(sun.getRed()).as("amber").isGreaterThan(sun.getBlue() + 100);
        assertThat(grid.getBlue()).as("blue").isGreaterThan(grid.getRed() + 100);
        assertThat(action.getRed()).as("red").isGreaterThan(action.getGreen() + 100);
        assertThat(pixel(ICON.image(StatusDot.NONE, 32), 52, 52).getAlpha()).isZero();
    }

    @Test
    void anIconTooSmallForItsDotIsRefused() {
        assertThatThrownBy(() -> ICON.image(StatusDot.SOLAR, 12))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
