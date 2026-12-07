package nl.enadeag.carchargeplanner.desktop.settings.car;

import nl.enadeag.carchargeplanner.desktop.settings.field.FieldRow;
import nl.enadeag.carchargeplanner.desktop.settings.field.Input;
import nl.enadeag.carchargeplanner.desktop.settings.field.NumberInput;
import nl.enadeag.carchargeplanner.desktop.settings.form.Limit;
import nl.enadeag.carchargeplanner.desktop.settings.form.NumberRange;
import nl.enadeag.carchargeplanner.desktop.settings.form.TypicalMarks;
import nl.enadeag.carchargeplanner.desktop.settings.page.CardView;
import nl.enadeag.carchargeplanner.desktop.settings.page.ConfigPart;
import nl.enadeag.carchargeplanner.desktop.settings.page.ProblemRows;
import nl.enadeag.carchargeplanner.desktop.settings.page.TypicalButton;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.config.Car;
import nl.enadeag.carchargeplanner.engine.config.EngineConfig;
import nl.enadeag.carchargeplanner.engine.config.TypicalValues;
import nl.enadeag.carchargeplanner.engine.setting.ConfigSetting;
import nl.enadeag.carchargeplanner.engine.setting.InvalidSetting;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The car: its usable battery, its consumption and its daily distance, with typical values on request.
 */
public final class CarCard implements ConfigPart {

    private final Messages messages;
    private final NumberInput battery;
    private final NumberInput consumption;
    private final NumberInput distance;
    private final ProblemRows problems;
    private final TypicalMarks typical;
    private final CardView card;

    /**
     * Makes the card, empty until {@link #load(EngineConfig)}.
     *
     * @param messages the texts, in the owner's language
     */
    public CarCard(Messages messages) {
        this.messages = messages;
        battery = new NumberInput(NumberRange.of(Limit.of(ConfigSetting.CAR_BATTERY), 1, 1), "kWh", messages);
        consumption = new NumberInput(NumberRange.of(Limit.of(ConfigSetting.CAR_CONSUMPTION), 0.5, 1), "kWh/100 km",
                messages);
        distance = new NumberInput(NumberRange.of(Limit.of(ConfigSetting.CAR_DAILY_DISTANCE), 5, 0), "km", messages);
        problems = new ProblemRows(messages);
        typical = new TypicalMarks();
        card = new CardView(messages.text(TextKey.CARD_CAR), messages.text(TextKey.CARD_CAR_HINT),
                row(ConfigSetting.CAR_BATTERY, TextKey.FIELD_CAR_BATTERY, TextKey.FIELD_CAR_BATTERY_HINT, battery),
                row(ConfigSetting.CAR_CONSUMPTION, TextKey.FIELD_CAR_CONSUMPTION, TextKey.FIELD_CAR_CONSUMPTION_HINT,
                        consumption),
                row(ConfigSetting.CAR_DAILY_DISTANCE, TextKey.FIELD_CAR_DAILY_DISTANCE,
                        TextKey.FIELD_CAR_DAILY_DISTANCE_HINT, distance),
                TypicalButton.line(this::useTypical, messages));
    }

    /**
     * The card itself: the battery, the consumption, the daily distance and the typical values' button.
     *
     * @return the same card every time
     */
    public CardView view() {
        return card;
    }

    @Override
    public void load(EngineConfig config) {
        var car = config.system().car();
        typical.load(config.typical().system(), () -> {
            battery.load(car.usableBatteryKwh());
            consumption.load(car.consumptionKwhPer100km());
            distance.load(car.kmPerDay());
        });
        problems.clear();
    }

    @Override
    public Optional<EngineConfig> read(EngineConfig config) {
        if (!isChanged()) {
            return Optional.of(config);
        }
        if (problems.typingIsWrong()) {
            return Optional.empty();
        }
        var system = config.system();
        return car(_ -> { }).map(car -> {
            return config.withSystem(system.withHouseAndCar(system.house(), car),
                    new TypicalValues(typical.appliedTo(config.typical().system()), config.typical().panels()));
        });
    }

    @Override
    public boolean showProblems() {
        problems.clear();
        if (!isChanged()) {
            return false;
        }
        inputs().forEach(Input::commitTyped);
        return problems.showTyping() || car(problems::show).isEmpty();
    }

    @Override
    public void onChange(Runnable action) {
        inputs().forEach(input -> input.onChange(action));
    }

    @Override
    public boolean isChanged() {
        return typical.isChanged() || inputs().stream().anyMatch(Input::isChanged);
    }

    /**
     * The car as entered, after its record checked it; a refused value goes to {@code refused}.
     *
     */
    private Optional<Car> car(Consumer<InvalidSetting> refused) {
        try {
            return Optional.of(new Car(battery.value(), consumption.value(), distance.value()));
        } catch (InvalidSetting e) {
            refused.accept(e);
            return Optional.empty();
        }
    }

    private void useTypical() {
        typical.useTypical(() -> {
            battery.set(Car.TYPICAL.usableBatteryKwh());
            consumption.set(Car.TYPICAL.consumptionKwhPer100km());
            distance.set(Car.TYPICAL.kmPerDay());
        });
    }

    private List<Input> inputs() {
        return List.of(battery, consumption, distance);
    }

    private FieldRow row(ConfigSetting setting, TextKey name, TextKey hint, Input input) {
        var row = problems.add(setting, FieldRow.of(messages, name, hint, input));
        typical.follow(setting);
        input.onChange(() -> typical.edited(setting));
        return row;
    }
}
