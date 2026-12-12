package nl.enadeag.carchargeplanner.desktop.settings.car;

import nl.enadeag.carchargeplanner.desktop.settings.page.Category;
import nl.enadeag.carchargeplanner.desktop.settings.page.ConfigPage;
import nl.enadeag.carchargeplanner.desktop.settings.page.NoConfigCard;
import nl.enadeag.carchargeplanner.desktop.settings.page.PageView;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.engine.config.EngineConfig;
import java.util.Optional;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** The house's own use, with a typical value on request. */
public final class CarHousePage implements ConfigPage {

    private final Messages messages;
    private final PageView view;
    private final HouseCard house;
    private final VBox houseCard;

    /**
     * Makes the page, empty until {@link #load(EngineConfig)}.
     *
     * @param messages the texts, in the owner's language
     */
    public CarHousePage(Messages messages) {
        this.messages = messages;
        this.view = new PageView(messages.text(Category.CAR_HOUSE.title()));
        house = new HouseCard(messages);
        houseCard = new VBox(house.rows().toArray(Node[]::new));
        houseCard.getStyleClass().addAll("card", "settings-card");
    }

    @Override
    public Category category() {
        return Category.CAR_HOUSE;
    }

    @Override
    public Region view() {
        return view;
    }

    @Override
    public void onChange(Runnable action) {
        house.onChange(action);
    }

    @Override
    public boolean isChanged() {
        return house.isChanged();
    }

    @Override
    public void load(EngineConfig config) {
        house.load(config);
        view.show(houseCard);
    }

    @Override
    public void showUnavailable(String reason) {
        view.show(NoConfigCard.card(reason, messages));
    }

    @Override
    public Optional<EngineConfig> read(EngineConfig config) {
        return house.read(config);
    }

    @Override
    public boolean showProblems() {
        return house.showProblems();
    }
}
