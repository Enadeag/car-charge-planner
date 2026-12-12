package nl.enadeag.carchargeplanner.desktop.dashboard.parts;

import nl.enadeag.carchargeplanner.engine.dashboard.EnergySource;
import java.util.Locale;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/** Small 16 px pictures beside figures and on the day tabs; dashboard.css colours them after their source. */
public final class Glyphs {

    private static final double SIZE = 16;

    private Glyphs() {
    }

    /**
     * The glyph of a source: a sun for solar energy, a bolt for the grid, a battery for the car.
     *
     * @param source the source to draw
     * @return a new 16 px glyph, coloured by dashboard.css
     */
    static Node of(EnergySource source) {
        return switch (source) {
            case SOLAR -> glyph("solar", sun());
            case GRID -> glyph("grid", bolt());
            case CAR -> glyph("car", battery());
        };
    }

    /**
     * The glyph on a day's tab: a sun, or a hollow circle for a day without a charge window.
     *
     * @param hasWindow true when the day has a charge window
     * @return a new 16 px glyph, coloured by dashboard.css
     */
    public static Node ofDay(boolean hasWindow) {
        return hasWindow ? of(EnergySource.SOLAR) : glyph("none", ring());
    }

    /**
     * A box with an arrow out of it, for the button that opens the popup as a window of its own.
     *
     * @return a new 16 px glyph, in the muted text colour
     */
    public static Node detach() {
        var box = outlined(new Rectangle(1.5, 3.5, 11, 11));
        box.setArcWidth(3);
        box.setArcHeight(3);
        return glyph("neutral", box, stroke(7, 9, 14.5, 1.5), stroke(9.5, 1.5, 14.5, 1.5), stroke(14.5, 1.5, 14.5, 6.5));
    }

    /**
     * A triangle with an exclamation mark, beside a warning whose words say what is wrong.
     *
     * @return a new 16 px glyph, in the warning colour
     */
    public static Node warning() {
        var triangle = outlined(new Polygon(8, 1.5, 15, 14, 1, 14));
        triangle.setStrokeLineJoin(StrokeLineJoin.ROUND);
        var dot = new Circle(8, 11.6, 0.9);
        dot.getStyleClass().add("glyph-fill");
        return glyph("warning", triangle, stroke(8, 6, 8, 9), dot);
    }

    /**
     * The CSS class of a source.
     *
     * @param source the source
     * @return its name in lower case: "solar", "grid", "car"
     */
    public static String styleClass(EnergySource source) {
        return source.name().toLowerCase(Locale.ROOT);
    }

    /**
     * The CSS class of a day's card.
     *
     * @param hasWindow true when the day has a charge window
     * @return "solar" for a day with a charge window, "none" for one without
     */
    public static String dayStyleClass(boolean hasWindow) {
        return hasWindow ? "solar" : "none";
    }

    /** Every glyph takes the full 16 px square, so glyphs of different shapes line up. */
    private static Node glyph(String styleClass, Node... shapes) {
        var square = new Rectangle(SIZE, SIZE);
        square.getStyleClass().add("glyph-outline");
        var glyph = new Group(square);
        glyph.getChildren().addAll(shapes);
        glyph.getStyleClass().addAll("glyph", styleClass);
        return glyph;
    }

    private static Node[] sun() {
        var parts = new Node[9];
        var disc = new Circle(8, 8, 3.6);
        disc.getStyleClass().add("glyph-fill");
        parts[0] = disc;
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * i / 4;
            parts[i + 1] = stroke(8 + Math.cos(angle) * 5.6, 8 + Math.sin(angle) * 5.6,
                    8 + Math.cos(angle) * 7.6, 8 + Math.sin(angle) * 7.6);
        }
        return parts;
    }

    private static Node[] battery() {
        var body = outlined(new Rectangle(1, 4, 12, 8));
        body.setArcWidth(3);
        body.setArcHeight(3);
        var level = new Rectangle(3, 6, 6, 4);
        level.getStyleClass().add("glyph-fill");
        var tip = new Rectangle(13.5, 6.5, 1.8, 3);
        tip.getStyleClass().add("glyph-fill");
        return new Node[] {body, level, tip};
    }

    private static Node[] bolt() {
        var bolt = new Polygon(9, 1, 3, 9, 7.5, 9, 6, 15, 12.5, 6.5, 8, 6.5);
        bolt.getStyleClass().add("glyph-fill");
        return new Node[] {bolt};
    }

    /** A hollow circle: a day without a charge window. */
    private static Node[] ring() {
        return new Node[] {outlined(new Circle(8, 8, 4.5))};
    }

    private static Line stroke(double startX, double startY, double endX, double endY) {
        var line = new Line(startX, startY, endX, endY);
        line.setStrokeWidth(1.5);
        line.setStrokeLineCap(StrokeLineCap.ROUND);
        line.getStyleClass().add("glyph-stroke");
        return line;
    }

    private static <T extends Shape> T outlined(T shape) {
        shape.setStrokeWidth(1.5);
        shape.getStyleClass().addAll("glyph-stroke", "glyph-outline");
        return shape;
    }
}
