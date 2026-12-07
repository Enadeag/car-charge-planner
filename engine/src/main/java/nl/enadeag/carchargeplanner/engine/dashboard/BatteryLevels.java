package nl.enadeag.carchargeplanner.engine.dashboard;

import nl.enadeag.carchargeplanner.engine.config.Percent;
import java.util.Optional;

/**
 * A day's battery levels: at the start of the day and the highest after its charging, and on a day a departure with a
 * distance leaves, the level at the first such departure.
 *
 * <p>A level is shown as a whole percentage, rounded half up; within 0 to 100 a tie is an exact half, which
 * {@link Math#round(double)} rounds up too.
 *
 * @param startPct at the start of the day, never null; today's at the moment the plan was made
 * @param afterPct after the day's charging, never null: the highest level the day reaches; the start's when the day
 *     has no charging
 * @param departurePct at the day's first departure with a distance, after the solar charging before it; empty on any
 *     other day, never null
 */
public record BatteryLevels(Percent startPct, Percent afterPct, Optional<Percent> departurePct) {
}
