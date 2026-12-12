package nl.enadeag.carchargeplanner.desktop.dashboard.day;

import nl.enadeag.carchargeplanner.desktop.dashboard.parts.Glyphs;
import java.util.List;
import java.util.function.IntConsumer;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;

/**
 * The strip of day tabs, today first, each with a glyph of where its charge comes from. Left and Right move between
 * them. The tabs hold no content: the dashboard shows the selected day below them, where its height can follow the
 * width (a TabPane sizes its content without it, which cuts off wrapped text).
 */
public final class DayTabs extends TabPane {

    /** True while {@link #show} swaps the tabs, which passes through other tabs on the way. */
    private boolean replacing;

    /**
     * Makes the strip, empty.
     *
     * @param selected called with the index of the day tab that gets selected, from 0 for today
     */
    public DayTabs(IntConsumer selected) {
        setTabClosingPolicy(TabClosingPolicy.UNAVAILABLE);
        getStyleClass().add("day-tabs");
        getSelectionModel().selectedIndexProperty().subscribe(index -> {
            if (index.intValue() >= 0 && !replacing) {
                selected.accept(index.intValue());
            }
        });
    }

    /**
     * Shows these days, keeping the selected tab where it was; without days the strip is hidden. Nothing is reported
     * as selected meanwhile: the caller shows the day it wants once this returns.
     *
     * @param days the days to show a tab for, today first; may be empty
     */
    public void show(List<DayModel> days) {
        int selected = Math.max(0, getSelectionModel().getSelectedIndex());
        setVisible(!days.isEmpty());
        setManaged(!days.isEmpty());
        replacing = true;
        try {
            getTabs().setAll(days.stream().map(DayTabs::tab).toList());
            if (!days.isEmpty()) {
                getSelectionModel().select(Math.min(selected, days.size() - 1));
            }
        } finally {
            replacing = false;
        }
    }

    private static Tab tab(DayModel day) {
        var tab = new Tab(day.tab());
        tab.setGraphic(Glyphs.ofDay(day.hasWindow()));
        return tab;
    }
}
