package nl.enadeag.carchargeplanner.desktop.dashboard;

import static nl.enadeag.carchargeplanner.desktop.theme.Labels.paragraph;

import nl.enadeag.carchargeplanner.desktop.dashboard.parts.Glyphs;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** The warning at the top of the dashboard that a change could not be stored, with why, until the owner closes it. */
final class UnsavedChangeCard extends HBox {

    /**
     * @param closed called on the JavaFX thread when the owner presses Close
     */
    UnsavedChangeCard(UnsavedChange change, Messages messages, Runnable closed) {
        var text = new VBox(paragraph(messages.text(sentence(change.kind())), "warning-text"),
                paragraph(messages.text(TextKey.UNSAVED_DETAIL, change.reason(messages)), "warning-text"));
        text.getStyleClass().add("warning-lines");
        HBox.setHgrow(text, Priority.ALWAYS);
        var close = new Button(messages.text(TextKey.UNSAVED_CLOSE));
        close.getStyleClass().addAll("flat", "small");
        close.setMinWidth(USE_PREF_SIZE);
        close.setOnAction(_ -> closed.run());
        setAlignment(Pos.TOP_LEFT);
        getChildren().setAll(Glyphs.warning(), text, close);
        getStyleClass().addAll("card", "warning-card");
    }

    private static TextKey sentence(UnsavedChange.Kind kind) {
        return switch (kind) {
            case BATTERY_LEVEL -> TextKey.NOT_SAVED_BATTERY_LEVEL;
            case AWAY_PERIOD -> TextKey.NOT_SAVED_AWAY_PERIOD;
            case AWAY_PERIOD_REMOVAL -> TextKey.NOT_REMOVED_AWAY_PERIOD;
            case TRIP -> TextKey.NOT_SAVED_TRIP;
            case TRIP_REMOVAL -> TextKey.NOT_REMOVED_TRIP;
        };
    }
}
