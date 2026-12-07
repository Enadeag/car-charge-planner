package nl.enadeag.carchargeplanner.desktop;

import javafx.geometry.Rectangle2D;

/**
 * The display scaled up, as the owner can set on Windows and Linux: JavaFX makes the whole window larger, text and
 * all, so a window's layout stays the same and only the screen holds fewer of its pixels.
 */
public enum DisplayScale {
    /** 150 %. */
    PERCENT_150(1.5),
    /** 200 %. */
    PERCENT_200(2);

    /** A common laptop screen, in device pixels. */
    private static final double WIDTH = 1920;
    private static final double HEIGHT = 1080;

    private final double factor;

    DisplayScale(double factor) {
        this.factor = factor;
    }

    /** The screen at this scale, in the window's own pixels: 960 by 540 at 200 %. */
    public Rectangle2D screen() {
        return new Rectangle2D(0, 0, WIDTH / factor, HEIGHT / factor);
    }
}
