package nl.enadeag.carchargeplanner.desktop.system;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Optional;

/**
 * The tray icon: the app icon's amber sun over its green plug, with a {@link StatusDot} at the bottom right. One look
 * for every panel and taskbar: the app icon's own colours read on a light one and on a dark one alike. It is drawn
 * here, at the exact size asked for, so every size is sharp without a set of image files per size and dot. The shapes
 * are those of {@code src/packaging/icons/car-charge-planner-symbolic.svg} on its 64 by 64 grid, bolder than the app
 * icon's for the small sizes of a tray.
 */
public final class StatusIcon {

    private static final double GRID = 64;
    private static final double DOT_CENTRE = 52;
    private static final double DOT_RADIUS = 12;
    /** The dot's radius plus the clear ring that keeps it apart from the shapes it covers. */
    private static final double GAP_RADIUS = 15;
    private static final float STROKE = 5;
    /** The colours of {@code src/packaging/icons/car-charge-planner.svg}. */
    private static final Color SUN = Color.decode("#e39a0b");
    private static final Color PLUG = Color.decode("#1f8f5c");

    /** Makes the icon; it keeps nothing between drawings. */
    public StatusIcon() {
        // every drawing stands on its own
    }

    /**
     * The icon as pixels, for AWT and for the panel.
     *
     * @param dot the dot to draw; {@link StatusDot#NONE} draws none
     * @param size the width and height in pixels, 16 or more; the shapes are drawn for this size, not scaled from
     *     another
     * @return a new image of {@code size} by {@code size} pixels, transparent around the shapes
     * @throws IllegalArgumentException when the size is below 16, where the dot would hide the plug
     */
    public BufferedImage image(StatusDot dot, int size) {
        if (size < 16) {
            throw new IllegalArgumentException("a tray icon of " + size + " px is too small");
        }
        var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.scale(size / GRID, size / GRID);
            drawShapes(g);
            dotColour(dot).ifPresent(colour -> drawDot(g, colour));
        } finally {
            g.dispose();
        }
        return image;
    }

    /** One amber, blue and red for every panel: bright enough on a dark one, saturated enough on a light one. */
    private static Optional<Color> dotColour(StatusDot dot) {
        return switch (dot) {
            case SOLAR -> Optional.of(SUN);
            case GRID -> Optional.of(Color.decode("#3b82f6"));
            case ACTION -> Optional.of(Color.decode("#e5484d"));
            case NONE -> Optional.empty();
        };
    }

    private static void drawShapes(Graphics2D g) {
        g.setStroke(new BasicStroke(STROKE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(SUN);
        // M12 34a20 20 0 0 1 40 0Z: the upper half of a circle around (32, 34) with radius 20
        g.fill(new Arc2D.Double(12, 14, 40, 40, 0, 180, Arc2D.CHORD));
        g.draw(lines(new double[][] {{32, 5, 32, 11}, {12, 12, 16, 16}, {52, 12, 48, 16}}));
        g.setColor(PLUG);
        g.fill(new RoundRectangle2D.Double(22, 43, 20, 13, 8, 8));
        g.draw(lines(new double[][] {{6, 38, 58, 38}, {27, 44, 27, 39}, {37, 44, 37, 39}, {32, 56, 32, 62}}));
    }

    /** The sun's rays, or the ground line, the prongs and the cable. */
    private static Shape lines(double[][] lines) {
        var path = new Path2D.Double();
        for (var line : lines) {
            path.moveTo(line[0], line[1]);
            path.lineTo(line[2], line[3]);
        }
        return path;
    }

    private static void drawDot(Graphics2D g, Color colour) {
        g.setComposite(AlphaComposite.Clear);
        g.fill(circle(GAP_RADIUS));
        g.setComposite(AlphaComposite.SrcOver);
        g.setColor(colour);
        g.fill(circle(DOT_RADIUS));
    }

    private static Shape circle(double radius) {
        return new Ellipse2D.Double(DOT_CENTRE - radius, DOT_CENTRE - radius, 2 * radius, 2 * radius);
    }
}
