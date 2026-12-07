package nl.enadeag.carchargeplanner.desktop.dashboard.advice;

import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.dashboard.ChargeLevels;
import nl.enadeag.carchargeplanner.engine.dashboard.Deadline;
import nl.enadeag.carchargeplanner.engine.dashboard.GridAdviceView;
import java.time.ZoneId;
import java.util.StringJoiner;

/** The engine's grid advice in words, with the days named as the tabs name them. */
public final class GridAdviceMapper {

    private final Messages messages;
    private final ZoneId zone;
    private final ChargeLevels levels;

    /**
     * Makes the mapper for one home: its zone, the plan's levels and the texts.
     *
     * @param zone the home's time zone, in which the window's times are told; never null
     * @param levels the plan's charge levels, whose minimum the advice's end level is told against; never null
     * @param messages the texts, in the owner's language; never null
     */
    public GridAdviceMapper(ZoneId zone, ChargeLevels levels, Messages messages) {
        this.messages = messages;
        this.zone = zone;
        this.levels = levels;
    }

    /**
     * The advice in words: how much, when, at what current and charge limit, and why.
     *
     * @param advice the engine's advice, as its dashboard shows it; its window may be empty when no day has room for
     *     the charge; never null
     * @return the advice's label, its title (how much and when) and its detail (why, what the charge cannot fix when
     *     the battery cannot take what the day needs, and what to set)
     */
    public GridAdviceModel map(GridAdviceView advice) {
        return advice.deadline().map(deadline -> deadline(advice, deadline)).orElseGet(() -> day(advice));
    }

    /**
     * The advice for a departure with a distance: the level to charge to and the deadline, what that takes and when,
     * and the km the drive is still short when even a full battery is not enough.
     */
    private GridAdviceModel deadline(GridAdviceView advice, Deadline deadline) {
        var day = messages.inSentence(deadline.day());
        var time = messages.time(deadline.by(), zone);
        var energy = messages.decimal(advice.energyKwh());
        var title = advice.window()
                .map(window -> messages.text(TextKey.ADVICE_DEADLINE_TITLE,
                        messages.whole(window.chargeLimitPct().value()), day, time))
                .orElseGet(() -> advice.energyKwh() > 0
                        ? messages.text(TextKey.ADVICE_DEADLINE_TITLE_NO_WINDOW, energy, day, time)
                        : messages.text(TextKey.ADVICE_DEADLINE_TITLE_NOTHING, day, time));
        var detail = new StringJoiner(" ");
        advice.window().ifPresent(window -> {
            detail.add(messages.text(TextKey.ADVICE_DEADLINE_WINDOW, energy, messages.inSentence(window.day()),
                    messages.span(window.window().start(), window.window().end(), zone)));
            detail.add(messages.text(TextKey.ADVICE_SET, window.window().amps(),
                    messages.decimal(window.window().powerKw()), messages.whole(window.chargeLimitPct().value())));
        });
        if (advice.window().isEmpty() && advice.energyKwh() > 0) {
            detail.add(messages.text(TextKey.ADVICE_NO_ROOM));
        }
        double kmShort = Math.ceil(deadline.kmShort());
        if (kmShort > 0) {
            detail.add(messages.text(TextKey.ADVICE_DEADLINE_SHORT, messages.whole(kmShort)));
        }
        return new GridAdviceModel(messages.text(TextKey.ADVICE_LABEL), title, detail.toString());
    }

    private GridAdviceModel day(GridAdviceView advice) {
        var energy = messages.decimal(advice.energyKwh());
        var title = advice.window()
                .map(window -> messages.text(TextKey.ADVICE_TITLE_WINDOW, energy, messages.inSentence(window.day()),
                        messages.span(window.window().start(), window.window().end(), zone)))
                .orElseGet(() -> messages.text(TextKey.ADVICE_TITLE_NO_WINDOW, energy,
                        messages.inSentence(advice.day())));
        var settings = advice.window()
                .map(window -> messages.text(TextKey.ADVICE_SET, window.window().amps(),
                        messages.decimal(window.window().powerKw()), messages.whole(window.chargeLimitPct().value())))
                .orElseGet(() -> messages.text(TextKey.ADVICE_NO_ROOM));
        return new GridAdviceModel(messages.text(TextKey.ADVICE_LABEL), title, why(advice) + still(advice) + " "
                + settings);
    }

    private String why(GridAdviceView advice) {
        var day = messages.inSentence(advice.day());
        var minimum = messages.whole(levels.minimumPct().value());
        if (advice.runsEmpty()) {
            return messages.text(TextKey.ADVICE_RUNS_EMPTY, day, minimum);
        }
        return messages.text(TextKey.ADVICE_ENDS_LOW, day, messages.whole(advice.endLevelPct()), minimum);
    }

    /** What the charge cannot fix, with a space before it; empty when it brings the day up to the minimum. */
    private String still(GridAdviceView advice) {
        if (!advice.leavesShort()) {
            return "";
        }
        var day = messages.inSentence(advice.day());
        if (advice.runsEmptyCharged()) {
            return " " + messages.text(advice.drivingExceedsBattery() ? TextKey.ADVICE_STILL_RUNS_EMPTY
                    : TextKey.ADVICE_STILL_RUNS_EMPTY_NO_REASON, day);
        }
        return " " + messages.text(TextKey.ADVICE_STILL_ENDS_LOW, day, messages.whole(advice.chargedEndLevelPct()),
                messages.whole(levels.minimumPct().value()));
    }
}
