package nl.enadeag.carchargeplanner.desktop.dashboard.outlook;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.desktop.dashboard.Models;
import nl.enadeag.carchargeplanner.desktop.dashboard.PlannedDays;
import nl.enadeag.carchargeplanner.desktop.dashboard.away.OneOffAwayModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.day.DayModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.parts.ChipModel;
import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.engine.Outlook;
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.ConfigProblem;
import nl.enadeag.carchargeplanner.engine.config.ProviderId;
import nl.enadeag.carchargeplanner.engine.dashboard.EnergySource;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastSource;
import nl.enadeag.carchargeplanner.engine.forecast.Freshness;
import nl.enadeag.carchargeplanner.engine.forecast.ProviderRole;
import nl.enadeag.carchargeplanner.engine.plan.DayPlan;
import nl.enadeag.carchargeplanner.engine.plan.Window;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class OutlookMapperTest {

    private static final ZoneId BRUSSELS = ZoneId.of("Europe/Brussels");
    /** A Friday. */
    private static final LocalDate TODAY = LocalDate.of(2026, 7, 3);
    private static final OutlookMapper MAPPER = new OutlookMapper(new Messages(Language.ENGLISH), Models.PROVIDERS);
    private static final OutlookMapper DUTCH = new OutlookMapper(new Messages(Language.DUTCH), Models.PROVIDERS);
    private static final String CREDIT = "Weather data: Open-Meteo.com (CC BY 4.0)";

    private static Instant at(LocalDate day, int hour, int minute) {
        return day.atTime(hour, minute).atZone(BRUSSELS).toInstant();
    }

    private static Window window(LocalDate day, int startHour, int endHour, double importKwh) {
        return new Window(at(day, startHour, 15), at(day, endHour, 30), 10, 2.3, 7.3, importKwh);
    }

    private static DayPlan day(LocalDate date, Window... windows) {
        return new DayPlan(date, List.of(windows), List.of());
    }

    /** Fetched at 07:45 from the primary provider, Open-Meteo. */
    private static ForecastSource fresh() {
        return new ForecastSource(new ProviderId("open-meteo"), "Open-Meteo", CREDIT, at(TODAY, 7, 45), Freshness.FRESH,
                ProviderRole.PRIMARY, "", Optional.empty(), List.of(), Optional.empty());
    }

    private static Outlook.Planned planned(DayPlan... days) {
        return new Outlook.Planned(at(TODAY, 8, 12), BRUSSELS, List.of(days), fresh(), 0.4);
    }

    private static Outlook.Planned planned(ForecastSource source) {
        return new Outlook.Planned(at(TODAY, 8, 12), BRUSSELS, List.of(day(TODAY)), source, 0.4);
    }

    private static DashboardModel.Plan plan(DayPlan... days) {
        return (DashboardModel.Plan) MAPPER.map(planned(days));
    }

    @Test
    void aConfigFileOfANewerVersionIsShownAsAnInvalidOne() {
        var detail = "written by a newer version of the app (file version 2; this version reads up to 1)";
        var newer = new Outlook.ConfigUnusable(ConfigProblem.Kind.NEWER_VERSION, Path.of("/home/owner/engine.json"),
                detail);
        var invalid = new Outlook.ConfigUnusable(ConfigProblem.Kind.INVALID, Path.of("/home/owner/engine.json"),
                detail);

        assertThat(OutlookMapper.whatToFix(newer, new Messages(Language.ENGLISH)))
                .isEqualTo("Fix engine.json: " + detail)
                .isEqualTo(OutlookMapper.whatToFix(invalid, new Messages(Language.ENGLISH)));
    }

    @Test
    void anUnusableConfigIsHeadedByTheSettingsFileThatCannotBeUsedAndNotByNotSetUp() {
        var unusable = new Outlook.ConfigUnusable(ConfigProblem.Kind.INVALID, Path.of("/home/owner/engine.json"),
                "system: is required");

        var english = (DashboardModel.NoPlan) MAPPER.map(unusable);
        var dutch = (DashboardModel.NoPlan) DUTCH.map(unusable);

        assertThat(english.headline()).isEqualTo("Settings file cannot be used");
        assertThat(english.detail()).isEqualTo("Fix engine.json: system: is required");
        assertThat(dutch.headline()).isEqualTo("Niet ingesteld");
    }

    @Test
    void withoutAConfigFileTheHeadlineIsNotSetUp() {
        var none = new Outlook.NotSetUp(Path.of("/home/owner/engine.json"));

        assertThat(((DashboardModel.NoPlan) MAPPER.map(none)).headline()).isEqualTo("Not set up");
        assertThat(((DashboardModel.NoPlan) DUTCH.map(none)).headline()).isEqualTo("Niet ingesteld");
    }

    @Test
    void aDayWithAWindowShowsItInTheHomesTimeZoneWithWhatToSet() {
        var today = plan(day(TODAY, window(TODAY, 11, 14, 0))).days().getFirst();

        assertThat(today.hasWindow()).isTrue();
        assertThat(today.hero()).isEqualTo("11:15 – 14:30");
        assertThat(today.facts()).containsExactly("Set 10 A (2.3 kW)", "about 7.3 kWh");
    }

    @Test
    void theTabsStartWithTodayAndNameTheOtherDays() {
        var days = plan(day(TODAY), day(TODAY.plusDays(1)), day(TODAY.plusDays(2))).days();

        assertThat(days).extracting(DayModel::tab).containsExactly("Today", "Sat", "Sun");
        assertThat(days).extracting(DayModel::title).containsExactly("Today", "Tomorrow", "Sunday");
    }

    @Test
    void aDayWithoutAWindowSaysSoAndShowsNoTimes() {
        var tomorrow = plan(day(TODAY), day(TODAY.plusDays(1))).days().get(1);

        assertThat(tomorrow.hasWindow()).isFalse();
        assertThat(tomorrow.hero()).isEmpty();
        assertThat(tomorrow.heading()).isEqualTo("No charge window");
        assertThat(tomorrow.chips()).isEmpty();
        assertThat(tomorrow.note()).isEqualTo("There is too little solar power while the car is home.");
    }

    @Test
    void theChipsShowSunShareAndGridOnlyWhenTheWindowTakesFromIt() {
        var withoutGrid = plan(day(TODAY, window(TODAY, 11, 14, 0.04))).days().getFirst().chips();
        var withGrid = plan(day(TODAY, window(TODAY, 11, 14, 0.6))).days().getFirst().chips();

        assertThat(withoutGrid).extracting(ChipModel::source).containsExactly(EnergySource.SOLAR);
        assertThat(withGrid).containsExactly(
                new ChipModel(EnergySource.SOLAR, "92% solar"), new ChipModel(EnergySource.GRID, "0.6 kWh from the grid"));
    }

    @Test
    void laterWindowsOfTheSameDayAreNamedInTheNote() {
        var today = plan(day(TODAY, window(TODAY, 9, 10, 0), window(TODAY, 13, 15, 0))).days().getFirst();

        assertThat(today.hero()).isEqualTo("09:15 – 10:30");
        assertThat(today.note()).isEqualTo("Also 13:15 – 15:30 at 10 A.");
    }

    @Test
    void theFooterCreditsTheProviderAsItsTermsAskAndSaysWhenTheForecastWasFetched() {
        assertThat(plan(day(TODAY)).footer()).isEqualTo(CREDIT + " · updated 07:45");
    }

    @Test
    void aForecastFromTheCacheThatIsNotDueForARefreshIsCalledUpdatedAsWell() {
        var cached = new ForecastSource(new ProviderId("open-meteo"), "Open-Meteo", CREDIT, at(TODAY, 7, 45), Freshness.CACHED,
                ProviderRole.PRIMARY, "", Optional.empty(), List.of(), Optional.empty());

        assertThat(((DashboardModel.Plan) MAPPER.map(planned(cached))).footer()).isEqualTo(CREDIT + " · updated 07:45");
    }

    @Test
    void aFallbackForecastSaysWhichProviderItStandsInFor() {
        var fallback = new ForecastSource(new ProviderId("forecast-solar"), "Forecast.Solar", "Solar forecast: Forecast.Solar",
                at(TODAY, 7, 45), Freshness.FRESH, ProviderRole.FALLBACK, "Open-Meteo", Optional.empty(), List.of(),
                Optional.empty());

        assertThat(((DashboardModel.Plan) MAPPER.map(planned(fallback))).footer())
                .isEqualTo("Solar forecast: Forecast.Solar · Open-Meteo unavailable · updated 07:45");
    }

    @Test
    void aStaleForecastAndARateLimitAreNamedUntilTheLimitEnds() {
        var limited = new ForecastSource(new ProviderId("open-meteo"), "Open-Meteo", CREDIT, at(TODAY, 5, 30), Freshness.STALE,
                ProviderRole.PRIMARY, "", Optional.of(at(TODAY, 9, 0)), List.of(), Optional.empty());

        assertThat(((DashboardModel.Plan) MAPPER.map(planned(limited))).footer())
                .isEqualTo(CREDIT + " · not refreshed since 05:30 · provider busy until 09:00");
    }

    @Test
    void aStaleForecastSaysWhyTheRefreshFailedWhenTheEngineKnows() {
        var stale = new ForecastSource(new ProviderId("open-meteo"), "Open-Meteo", CREDIT, at(TODAY, 5, 30),
                Freshness.STALE, ProviderRole.PRIMARY, "", Optional.empty(), List.of(),
                Optional.of("Open-Meteo: could not be reached"));

        assertThat(((DashboardModel.Plan) MAPPER.map(planned(stale))).footer())
                .isEqualTo(CREDIT + " · not refreshed since 05:30 (Open-Meteo: could not be reached)");
    }

    @Test
    void aStaleForecastWithoutAKnownReasonSaysOnlySinceWhen() {
        var stale = new ForecastSource(new ProviderId("open-meteo"), "Open-Meteo", CREDIT, at(TODAY, 5, 30),
                Freshness.STALE, ProviderRole.PRIMARY, "", Optional.empty(), List.of(), Optional.empty());

        assertThat(((DashboardModel.Plan) MAPPER.map(planned(stale))).footer())
                .isEqualTo(CREDIT + " · not refreshed since 05:30");
    }

    @Test
    void numbersFollowTheChosenLanguageNotTheSystems() {
        var before = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
        try {
            assertThat(plan(day(TODAY, window(TODAY, 11, 14, 0))).days().getFirst().facts())
                    .contains("Set 10 A (2.3 kW)");
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void inDutchADayHasADecimalCommaA24HourClockAndDutchDayNames() {
        var days = ((DashboardModel.Plan) DUTCH.map(planned(day(TODAY, window(TODAY, 13, 14, 0.6)),
                day(TODAY.plusDays(1)), day(TODAY.plusDays(2))))).days();

        assertThat(days).extracting(DayModel::tab).containsExactly("Vandaag", "Za", "Zo");
        assertThat(days).extracting(DayModel::title).containsExactly("Vandaag", "Morgen", "Zondag");
        assertThat(days.getFirst().hero()).isEqualTo("13:15 – 14:30");
        assertThat(days.getFirst().facts()).containsExactly("Stel 10 A in (2,3 kW)", "ongeveer 7,9 kWh");
    }

    @Test
    void inDutchADayWithoutAWindowSaysThereIsTooLittleSolarPower() {
        var dutch = ((DashboardModel.Plan) DUTCH.map(planned(day(TODAY), day(TODAY.plusDays(1))))).days().get(1);

        assertThat(dutch.heading()).isEqualTo("Geen laadvenster");
        assertThat(dutch.note()).isEqualTo("Er is te weinig zonnestroom terwijl de auto thuis is.");
    }

    @Test
    void withoutAPlanTheReasonIsShown() {
        var message = (DashboardModel.NoPlan) MAPPER.map(new Outlook.NoForecast("Could not reach Open-Meteo"));

        assertThat(message.headline()).isEqualTo("No forecast");
        assertThat(message.detail()).endsWith("Could not reach Open-Meteo");
        assertThat(message.footer()).isEmpty(); // there is no forecast to credit
    }

    @Test
    void aPlanWithoutDaysIsShownAsNoForecast() {
        assertThat(MAPPER.map(planned())).isInstanceOf(DashboardModel.NoPlan.class);
    }

    @Test
    void aPlanWithoutDaysHasTheFooterOfItsForecast() {
        assertThat(MAPPER.map(planned()).footer()).isEqualTo(CREDIT + " · updated 07:45");
    }

    private static final ProviderId OPEN_METEO = new ProviderId("open-meteo");
    private static final ProviderId FORECAST_SOLAR = new ProviderId("forecast-solar");
    private static final String FORECAST_SOLAR_REFUSED =
            "Forecast.Solar refused the API key. Check it under Forecast in Settings.";

    /** Forecast.Solar's forecast standing in for Open-Meteo, after these providers refused their key. */
    private static ForecastSource fallbackAfterRefused(ProviderId... refused) {
        return new ForecastSource(FORECAST_SOLAR, "Forecast.Solar", "Solar forecast: Forecast.Solar", at(TODAY, 7, 45),
                Freshness.FRESH, ProviderRole.FALLBACK, "Open-Meteo", Optional.empty(), List.of(refused),
                Optional.empty());
    }

    @Test
    void aPlanWarnsOfAProviderThatRefusedItsKeyWhileAFallbackGivesThePlan() {
        var plan = (DashboardModel.Plan) MAPPER.map(planned(fallbackAfterRefused(OPEN_METEO)));

        assertThat(plan.keyRefused()).containsExactly(Models.OPEN_METEO_REFUSED);
        assertThat(plan.days()).hasSize(1);
    }

    @Test
    void aPlanFromAnOlderForecastWarnsOfEveryProviderThatRefusedItsKeyInTheOrderTheyWereAsked() {
        // Forecast.Solar was asked first here, so it comes first, although the app offers Open-Meteo first
        var stale = new ForecastSource(FORECAST_SOLAR, "Forecast.Solar", "Solar forecast: Forecast.Solar",
                at(TODAY, 5, 30), Freshness.STALE, ProviderRole.PRIMARY, "", Optional.empty(),
                List.of(FORECAST_SOLAR, OPEN_METEO), Optional.empty());

        var plan = (DashboardModel.Plan) MAPPER.map(planned(stale));

        assertThat(plan.keyRefused()).containsExactly(FORECAST_SOLAR_REFUSED, Models.OPEN_METEO_REFUSED);
    }

    @Test
    void aPlanWhoseProvidersTookTheirKeysHasNoWarning() {
        assertThat(MAPPER.map(planned(fresh())).keyRefused()).isEmpty();
    }

    @Test
    void withoutAForecastEveryProviderThatRefusedItsKeyIsWarnedOfAndTheReasonStays() {
        var reason = "Forecast.Solar refused the request (status 401); Open-Meteo refused the request (status 403)";

        var message = (DashboardModel.NoPlan) MAPPER.map(
                new Outlook.NoForecast(reason, List.of(FORECAST_SOLAR, OPEN_METEO)));

        assertThat(message.keyRefused()).containsExactly(FORECAST_SOLAR_REFUSED, Models.OPEN_METEO_REFUSED);
        assertThat(message.headline()).isEqualTo("No forecast");
        assertThat(message.detail()).endsWith(reason);
    }

    @Test
    void withoutAForecastForAnotherReasonThereIsNoWarning() {
        assertThat(MAPPER.map(new Outlook.NoForecast("Could not reach Open-Meteo")).keyRefused()).isEmpty();
    }

    @Test
    void aPlanWithoutDaysWarnsOfAProviderThatRefusedItsKey() {
        var none = new Outlook.Planned(at(TODAY, 8, 12), BRUSSELS, List.of(), fallbackAfterRefused(OPEN_METEO), 0.4);

        var message = (DashboardModel.NoPlan) MAPPER.map(none);

        assertThat(message.keyRefused()).containsExactly(Models.OPEN_METEO_REFUSED);
        assertThat(message.detail()).isEqualTo("The forecast has no days to plan.");
    }

    @Test
    void beforeTheFirstPlanAndWithoutAUsableSetUpThereIsNoWarning() {
        var unusable = new Outlook.ConfigUnusable(ConfigProblem.Kind.INVALID, Path.of("/home/owner/engine.json"),
                "system: is required");

        assertThat(List.of(MAPPER.loading(), MAPPER.map(new Outlook.NotSetUp(Path.of("/home/owner/engine.json"))),
                MAPPER.map(unusable))).allSatisfy(model -> assertThat(model.keyRefused()).isEmpty());
    }

    @Test
    void aProviderThisVersionDoesNotKnowIsNamedByItsId() {
        var message = MAPPER.map(new Outlook.NoForecast("refused", List.of(new ProviderId("example-solar"))));

        assertThat(message.keyRefused())
                .containsExactly("example-solar refused the API key. Check it under Forecast in Settings.");
    }

    @Test
    void theWarningIsInTheOwnersLanguage() {
        var message = DUTCH.map(new Outlook.NoForecast("refused", List.of(FORECAST_SOLAR, OPEN_METEO)));

        assertThat(message.keyRefused()).containsExactly(
                "Forecast.Solar weigert de API-sleutel. Controleer de sleutel bij Voorspelling in Instellingen.",
                "Open-Meteo weigert de API-sleutel. Controleer de sleutel bij Voorspelling in Instellingen.");
    }

    @Test
    void theComingAwayPeriodsAreTheEnginesInTheirWords() {
        var ended = new OneOffAwayPeriod(at(TODAY, 6, 0), at(TODAY, 8, 0));
        var tomorrow = OneOffAwayPeriod.allDay(TODAY.plusDays(1), BRUSSELS);

        var plan = (DashboardModel.Plan) MAPPER.map(planned(day(TODAY)), List.of(ended, tomorrow));

        assertThat(plan.away().coming()).containsExactly(
                new OneOffAwayModel.Listed(tomorrow, "Tomorrow, all day"));
        assertThat(plan.away().zone()).isEqualTo(BRUSSELS);
    }

    @Test
    void theDayModelsCarryTheirCharts() {
        var plan = (DashboardModel.Plan) MAPPER.map(PlannedDays.TWO_DAYS);

        assertThat(plan.days()).extracting(day -> day.curve().chart().now().isPresent()).containsExactly(true, false);
    }
}
