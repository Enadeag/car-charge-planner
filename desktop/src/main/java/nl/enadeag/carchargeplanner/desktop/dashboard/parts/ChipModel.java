package nl.enadeag.carchargeplanner.desktop.dashboard.parts;

import nl.enadeag.carchargeplanner.engine.dashboard.EnergySource;

/**
 * A short figure about one source of energy, as a {@link Chip} shows it: "92% solar".
 *
 * @param source where the energy in the figure comes from or goes to
 * @param text the figure in words, such as "92% solar" or "0.3 kWh from the grid"
 */
public record ChipModel(EnergySource source, String text) {
}
