# Translating the Android app

The words and the way the texts are written in [translating.md](translating.md) hold for the Android app too; this page adds what is the Android app's own.

The Android app's texts are Android string resources, in `android/app/src/main/res/`: `values/strings.xml` is English, which any language without its own file falls back to, and `values-nl/strings.xml` is Dutch. The names are the same in every file. `app_name` is the one text that is not translated (`translatable="false"`): it is the product's name. The debug build alone overrides it in `android/app/src/debug/res/values/strings.xml` as "Car charge planner (debug)", also untranslated, so the two builds differ in the launcher; a new language leaves it out as before.

```xml
<!-- %1$s the start time; %2$d the number of days -->
<string name="window_from">From %1$s, for %2$d days</string>
```

- **A comment above a text says what each placeholder holds**, in the English file; the translations keep to it.
- **Placeholders are always positional**: `%1$s`, `%2$d`, `%3$.1f`, never a bare `%s`. Keep every one, with the same number and type as in English, but put it where your language wants it: `%2$s` may come before `%1$s`. Numbers and times that are already written for the phone come in as `%s`; a number the app has not written yet is `%d` or `%.1f`.
- **Two numbers in a row** are kept apart by a comma in English, and by a semicolon in a language that writes numbers with a decimal comma, such as Dutch: "52,0907; 5,1214".
- **Escaping** differs from the desktop's: an apostrophe is `\'` (the desktop writes `''`), a literal percent sign is `%%`, a new line is `\n`, and a text that starts with `@` or `?` starts with `\@` or `\?`. An unescaped `'` or `"` is an error, and so is a text that is not valid XML: write `&amp;` and `&lt;`. Type `é` and `ü` as they are.
- **A text with a count is a `<plurals>`**, with the forms the language has: English and Dutch both have `one` and `other`. Give every form its own sentence, also `one` when it has no number to show ("One day"), and give both languages the same forms:

  ```xml
  <plurals name="days">
    <item quantity="one">%1$d day</item>
    <item quantity="other">%1$d days</item>
  </plurals>
  ```

  The desktop writes the same as one text, `{0,choice,1#{0} day|1<{0} days}`.
- **What the engine says about a settings file or a provider** (the "details") stays English: one text around it, such as `Details (in het Engels): %1$s`.
- **Texts must not rely on colour, symbols or position alone**, nor on a text's length for the layout: a translation can be twice as long.

**A new text goes into every language's file in the same pull request.** Lint fails the build on a text that is missing in a language or has no English one (`MissingTranslation`, `ExtraTranslation`), on a placeholder that does not match (`StringFormatMatches`, `StringFormatInvalid`, `StringFormatCount`) and on a plural without a form its language needs or with one it does not (`MissingQuantity`, `UnusedQuantity`, `ImpliedQuantity`). A text you cannot translate yourself must still be in the file: put the English text there for a translator to pick up. `StringsResourcesTest` checks the same on the files themselves, and also that every placeholder is positional, that nothing is wrongly escaped, and that the languages the app offers are English and the `values-*` folders.

**The app's language is chosen in Android's settings, not in the app**. From Android 13 the owner can give the app a language of its own there, from the list in the app's `android:localeConfig`; the build generates that list (`generateLocaleConfig`) from English and the `values-*` folders, and `localeFilters`, from the same folders, keeps the languages that libraries bring out of the app. The app has no language menu of its own; on an older phone it follows the phone's language.

## The words of the Android screens

The set-up screens, the screen of a settings file the app cannot use, the dashboard, Settings and the notifications use these words beside the terms in [translating.md](translating.md#the-words), in every language the same way. The buttons and headings are short, as on a phone; the desktop's wording of the same step may differ.

| English | Dutch | Note |
| --- | --- | --- |
| Next | Volgende | set-up's button to the next step |
| Back | Vorige | set-up's button to the step before |
| Finish | Voltooien | set-up's last button, which saves |
| Step 3 of 7 | Stap 3 van 7 | shown above each step's heading |
| I don't know: use typical values | Weet ik niet: gangbare waarden gebruiken | fills in typical values, which no field then marks; not on the panels' step or page |
| Chosen place: Utrecht, Netherlands | Gekozen plaats: Utrecht, Nederland | the Location page's top line, as on the desktop |
| No place chosen yet | Nog geen plaats gekozen | the same line while the settings hold no place name |
| Search to choose another place | Zoek om een andere plaats te kiezen | under the place search while a place is chosen, above "Searching sends it to Open-Meteo, …" |
| Coordinates and time zone | Coördinaten en tijdzone | the fold with the latitude, the longitude and "Time zone: Europe/Amsterdam" ("Tijdzone: Europe/Amsterdam") |
| 52.0907, 5.1214 | 52,0907; 5,1214 | the line under Location in Settings while no place is chosen; a language that writes numbers with a decimal comma puts a semicolon between the latitude and the longitude |
| Use the phone's location | Locatie van de telefoon gebruiken | the Location page's outlined button under the place search, which fills the coordinates; "Finding location…" ("Locatie zoeken…") while it looks, and the dialog's title, with a question mark, when Android wants the app to say why it asks, with "Continue" ("Doorgaan") and "Cancel" |
| Phone's location filled in: 52.09, 5.12 | Locatie van de telefoon ingevuld: 52,09; 5,12 | the line under that button after a fix, with the semicolon as in the line above; otherwise why nothing was filled in, such as "Location is off on the phone. Turn it on and try again." ("Locatie staat uit op de telefoon. Zet die aan en probeer het opnieuw.") |
| Open app settings | App-instellingen openen | that line's button after a refusal Android no longer asks about, which opens the app's own page of Android's settings; "app-instellingen" are Android's settings for the app here |
| Check again | Opnieuw controleren | asks the forecast provider once more |
| Try again | Opnieuw proberen | repeats what failed |
| Set up again | Opnieuw instellen | for an unusable config |
| Update the app | Werk de app bij | for a settings file of a newer version |
| Settings file cannot be used | Niet ingesteld | the heading of the screen for an unusable config |
| Away until, period 2 | Afwezig tot, afwezigheid 2 | a weekly away period's time, named with the period's number: a button with the time under it, which opens the time picker, and the picker's title |
| Add period | Afwezigheid toevoegen | adds a weekly away period |
| Today, Tomorrow | Vandaag, Morgen | a day's tab and title; the other days by their weekday |
| Refresh | Vernieuwen | makes the plan again; the top app bar's action |
| Charge window, No charge window | Laadvenster, Geen laadvenster | what a day holds, under its name |
| Charging not needed | Laden niet nodig | what a day without a window holds when the car needs no charging; nothing stands under it but, on today, the note of an assumed battery level |
| Grid charge needed | Laden uit het net nodig | a day without a window that the grid advice is about |
| Set 10 A (2.3 kW) | Stel 10 A in (2,3 kW) | what to set for a day's charge window |
| about 7.9 kWh | ongeveer 7,9 kWh | what the window charges |
| 92% solar, 0.4 kWh from the grid | 92% zonnestroom, 0,4 kWh uit het net | a day's figures by source, each in its colour |
| Battery 50 → 74% | Accu 50 → 74% | the battery level at the start of the day and after charging |
| Solar power is not enough to stay above the minimum: see the grid advice on Today. | Zonnestroom is niet genoeg om boven het minimum te blijven: zie het advies over laden uit het net bij Vandaag. | why a day the grid advice is about has no charge window; "Today" is today's tab |
| There is too little solar power while the car is home. | Er is te weinig zonnestroom terwijl de auto thuis is. | why a day has no charge window when the car could use a charge |
| Also 16:00 – 17:00 at 6 A, 18:00 – 19:00 at 8 A. | Ook 16:00 – 17:00 met 6 A, 18:00 – 19:00 met 8 A. | a day's later charge windows, in its note |
| Grid advice | Advies: laden uit het net | the heading of today's grid advice |
| Charge 8.4 kWh from the grid: Sunday 09:00 – 15:10. | Laad 8,4 kWh uit het net: zondag 09:00 – 15:10. | the grid advice's title; "before Sunday" when no day has room |
| Without it the battery ends Sunday at 17%, below the minimum of 30%. | Anders eindigt de accu zondag op 17%, onder het minimum van 30%. | why the grid advice; "runs empty" when it would end at 0% or below |
| Even with it, the battery ends today at 28%, below the minimum of 30%. | Ook dan eindigt de accu vandaag op 28%, onder het minimum van 30%. | after the why when the battery cannot take what the day needs; when the day runs empty and its driving is more than a full battery holds: "Even with it, the battery runs empty today: that day's driving is more than a full battery holds." ("Ook dan raakt de accu vandaag leeg: het rijden van die dag is meer dan een volle accu aankan."); when it runs empty for another reason, see the next row |
| Even with it, the battery runs empty today. | Ook dan raakt de accu vandaag leeg. | after the why when the day runs empty and its driving is not more than a full battery holds, as the charge is short for another reason such as the room before it |
| Set 16 A (3.7 kW), and a charge limit of 80% in the car or the charger. | Stel 16 A in (3,7 kW), en een laadlimiet van 80% in de auto of de laadpaal. | what to set for the grid charge; otherwise "No day before it has room for a grid charge." |
| Solar, House, Charge window | Zonnestroom, Huis, Laadvenster | the solar chart's legend; "House" is the legend's short word for the baseload, as on the desktop, not "House use" |
| now | nu | on the chart's line at the moment the plan was made, today only |
| Today, expected solar power: peak 4.2 kW around 13:00; the house uses about 0.4 kW. Charging: 13:00 to 15:00. Now 09:00. | Vandaag, verwachte zonnestroom: piek 4,2 kW rond 13:00; het huis gebruikt ongeveer 0,4 kW. Laden: 13:00 tot 15:00. Nu 09:00. | the solar chart in words, the line under it, with each charge window's times in words ("13:00 to 15:00", "13:00 tot 15:00"); "expected solar power: none." on a day without sun |
| Car battery | Accu van de auto | the heading of the battery bar |
| min 30%, target 80% | min. 30%, doel 80% | the marks on the battery bar |
| The plan assumes the battery is at 40%. Use Update battery level under Car battery. | De planning gaat ervan uit dat de accu op 40% staat. Gebruik Accuniveau bijwerken onder Accu van de auto. | today's note while the level is assumed; "Update battery level" is the button on the card headed "Car battery" |
| Update battery level | Accuniveau bijwerken | today's battery card's button, which opens the entry of the level |
| Battery level, Battery level in percent | Accuniveau, Accuniveau in procent | the entry's title and its field's label |
| A whole number from 0 to 100, such as 64. | Een heel getal van 0 tot 100, zoals 64. | the hint under the entry's field; a decimal gets "Type a whole number, without decimals.", a number outside the range "Type a level from 0 to 100." |
| Type a level from 0 to 100. | Typ een niveau van 0 tot 100. | under the entry's field after Save, for a whole number below 0 or above 100 |
| Battery level saved. | Accuniveau opgeslagen. | after the entry's Save, in a snackbar |
| Not saved: the battery level could not be written. | Niet opgeslagen: het accuniveau kon niet worden geschreven. | in a snackbar after the entry's Save could not be stored, with Edit, and under the field of the entry Edit opened again; above the English details |
| The battery level you typed is not saved yet. | Het accuniveau dat je typte is nog niet opgeslagen. | under "Discard changes?", asked by Back with a level typed |
| Car away | Afwezig | the heading of the one-off away periods |
| None entered for the coming days. | Niets ingevuld voor de komende dagen. | no one-off away period to come |
| Add | Toevoegen | the button in the "Car away" heading row, which opens the entry of a one-off away period on the page's day |
| Remove | Verwijderen | a one-off away period's button |
| Car away on Thursday, November 5 | Afwezig op donderdag 5 november | the entry's title, with the day's weekday and date as the phone writes them in a sentence |
| All day, Part of the day | Hele dag, Deel van de dag | the entry's choice |
| Away from, Away until | Afwezig vanaf, Afwezig tot | part of the day's two times, each a button that opens the time picker, and the picker's title |
| OK | OK | confirms the time picker's time |
| Keyboard, Clock | Toetsenbord, Klok | the time picker's button under the dial or the typed time, named for what it switches to: typing the time, or the dial; the same on every time picker of the app, also those of the weekly away periods and the charging hours |
| The end must be after the start. | Het einde moet na het begin liggen. | under the end time after Save |
| That time has passed already. | Die tijd is al voorbij. | under the end time, or the choice for all day, after Save |
| Saved: Tomorrow, all day. | Opgeslagen: Morgen, hele dag. | in a snackbar after the entry's Save or Undo |
| Removed: Tomorrow, all day. | Verwijderd: Morgen, hele dag. | in a snackbar after Remove, with Undo |
| Undo | Ongedaan maken | the snackbar's action after Remove, which adds the period back |
| Edit | Bewerken | the action of the snackbar that says an entry's store failed; opens the entry again on what was entered |
| Not saved: the away time could not be written. | Niet opgeslagen: de afwezige tijd kon niet worden geschreven. | in a snackbar after the entry's Save could not be stored, with Edit, and after Undo failed; also under the end time, or the choice for all day, in the entry Edit opened again; with the English details; a one-off period is "afwezig", never "afwezigheid" |
| Not removed: the away time could not be written. | Niet verwijderd: de afwezige tijd kon niet worden geschreven. | in a snackbar after Remove failed, with the English details |
| The away time you entered is not saved yet. | De afwezige tijd die je invulde is nog niet opgeslagen. | under "Discard changes?", asked by Back in the entry with the choice or a time changed |
| Trips | Ritten | the heading of each day's Trips card, the desktop's |
| No trip entered for this day. | Geen rit ingevuld voor deze dag. | a day without a trip, the desktop's |
| Away 07:30 – 18:00 · 300 km there and back | Afwezig 07:30 – 18:00 · 300 km heen en terug | a trip in the list, the desktop's; over more days "Away Tomorrow 20:00 – Wed, Jun 3 09:00 · …" ("Afwezig Morgen 20:00 – Wo 3 jun 09:00 · …"), the day as in the "Car away" list |
| Not with this car, I can charge at the destination | Niet met deze auto, Ik kan laden op de bestemming | a trip's two checkboxes, the desktop's |
| Remove | Verwijderen | a trip's button |
| Saved: Away 07:30 – 18:00 · 300 km there and back. | Opgeslagen: Afwezig 07:30 – 18:00 · 300 km heen en terug. | in a snackbar after the trip entry's Save, or Undo of a removed trip |
| Removed: Away 07:30 – 18:00 · 300 km there and back. | Verwijderd: Afwezig 07:30 – 18:00 · 300 km heen en terug. | in a snackbar after Remove, with Undo |
| Not saved: the trip could not be written. | Niet opgeslagen: de rit kon niet worden geschreven. | in a snackbar after a choice or an Undo failed, or after the trip entry's Save could not be stored, with Edit, and at the top of the trip entry Edit opened again, with the English details; a trip is a "rit" |
| Not removed: the trip could not be written. | Niet verwijderd: de rit kon niet worden geschreven. | in a snackbar after Remove failed, with the English details |
| Add | Toevoegen | the button in the Trips card's heading row, which opens the entry of a new trip on the page's day |
| Change | Wijzigen | a trip's button beside Remove, which opens the entry on that trip |
| Add trip, Change trip | Rit toevoegen, Rit wijzigen | the trip entry's title in its top app bar, the desktop's "Add trip" for a new trip |
| Departure day, Departure time, Return day, Return time | Vertrekdag, Vertrektijd, Terugkomstdag, Terugkomsttijd | the trip entry's four buttons, each with its day ("Today", "Tomorrow", "Wed, Jun 3") or time under it, and the title of the picker each opens; shorter than the desktop's "Day of departure" ("Dag van vertrek") |
| Distance there and back | Afstand heen en terug | the trip entry's distance field's label, with "km" after what is typed, the desktop's |
| The return must be after the departure. | De terugkomst moet na het vertrek liggen. | under the return's buttons after Save, the desktop's; also "That trip is over already." ("Die rit is al voorbij."), which also shows for a departure before 1970, and "A trip can last at most 366 days." ("Een rit kan hoogstens 366 dagen duren."), a `<plurals>` for the limit in days |
| Type the distance as a number, such as 120. | Typ de afstand als een getal, zoals 120. | under the distance after Save, the desktop's; also "The distance must be more than 0." ("De afstand moet meer dan 0 zijn.") and "The distance must be at most 20000 km." ("De afstand mag hoogstens 20000 km zijn."), the limit written as the app writes numbers |
| The trip you entered is not saved yet. | De rit die je invulde is nog niet opgeslagen. | under "Discard changes?", asked by Back or Close in the trip entry with something changed |
| Trip advice | Advies voor de rit | the heading of a trip's advice, in the colours of where its charge comes from, the desktop's; not the grid advice's "Advies: laden uit het net" |
| Trip tomorrow at 08:15, 150 km there and back. | Rit morgen om 08:15, 150 km heen en terug. | the advice's title, the desktop's; on today's tab "today", "tonight", "tomorrow" or the weekday, on another tab always the weekday ("Trip Saturday at 08:15, …"), in lower case in Dutch ("zaterdag") |
| The plan charges enough for it: the battery is at 75% when you leave. | De planning laadt genoeg voor deze rit: bij vertrek staat de accu op 75%. | a trip that needs nothing more, the desktop's |
| Charge to 94% on solar power: today 12:00 – 15:00, tomorrow 06:30 – 07:15. | Laad tot 94% op zonnestroom: vandaag 12:00 – 15:00, morgen 06:30 – 07:15. | solar windows above the target, each day named once, the desktop's; also "Charge to 85%: on solar power …, then from the grid." ("Laad tot 85%: op zonnestroom …, daarna uit het net."), "Charge to 90% from the grid." ("Laad tot 90% uit het net.") and "The battery is at 60% when you leave." ("Bij vertrek staat de accu op 60%.") |
| Start tonight at 21:00. | Start het laden vanavond om 21:00. | when to start a trip's grid charge, the desktop's; also "Start now: little time is left before the departure." ("Start het laden nu: er is weinig tijd tot het vertrek.") and "…, although that is outside your charging hours: waiting for them would leave too little time." ("…, ook al is dat buiten je laaduren: wachten laat te weinig tijd over."); then the grid advice's "Set 16 A (3.7 kW), and a charge limit of …" |
| This trip cannot be done on one charge: with the minimum of 30% it needs 123%, and a full battery holds 100%. | Deze rit kan niet op één lading: met het minimum van 30% vraagt hij 123% en een volle accu heeft 100%. | why a trip leaves short, before the km short, the desktop's; also "Your daily distance alone is more than the battery gives above the minimum of 30%, so no trip can be done on one charge." ("Je dagelijkse afstand is alleen al meer dan de accu boven het minimum van 30% geeft, dus geen rit lukt op één lading."), "The driving before the departure comes after this charge, so the battery is at 91% when you leave, under the 93% the trip needs." ("Het rijden vóór het vertrek komt na deze lading, dus bij vertrek staat de accu op 91%, onder de 93% die de rit vraagt.") and "The trip before it uses the charge, so the battery is at 38% when you leave, under the 92% this trip needs." ("De rit ervoor gebruikt de lading, dus bij vertrek staat de accu op 38%, onder de 92% die deze rit vraagt."); these two name the level, so the plan's own "The battery is at 60% when you leave." is left out before them |
| The battery is 41 km short for the trip: plan a charging stop. | De accu komt 41 km tekort voor de rit: plan een laadstop. | after the plan when the battery leaves short, the desktop's |
| Assuming a battery level of 45%., Based on the battery level of 45% you entered. | Uitgaande van een accuniveau van 45%., Uitgaande van het accuniveau van 45% dat je invulde. | the battery level the advice starts from, the desktop's |
| Adjust | Aanpassen | the button under the advice, which opens the entry of today's battery level |
| The car is away on a trip, or there is too little solar power while it is home. | De auto is weg voor een rit, of er is te weinig zonnestroom terwijl hij thuis is. | why a day without a charge window has none, on a day the car is away on a trip, the desktop's |
| 50 → 74%, 70% after the trip | 50 → 74%, 70% na de rit | the battery's levels on the day a trip leaves, and the day card's chip "Battery 50 → 74%, 70% after the trip" ("Accu …"), the desktop's; without a charge before the trip or after the return "50 → 30% after the trip"; with a charge after the return "50%, 80% after the return" ("50%, 80% na terugkomst"), and with a charge before the trip as well "50 → 60%, 80% after the return" ("50 → 60%, 80% na terugkomst") |
| Keyboard, Calendar | Toetsenbord, Kalender | the date picker's button under the calendar or the typed date, named for what it switches to, as the time picker's "Keyboard, Clock" |
| updated 10:51, not refreshed since 10:51 | bijgewerkt om 10:51, niet vernieuwd sinds 10:51 | the footer, after the provider's credit, which stays as it is |
| provider busy until 11:30 | dienst weer beschikbaar om 11:30 | the footer, during a cool-down |
| The forecast was not refreshed since 10:51. The plan uses that forecast. | De voorspelling is niet vernieuwd sinds 10:51. De planning gebruikt die voorspelling. | the warning above a plan on a stale forecast |
| Open-Meteo refused the API key. Check it under Forecast in Settings. | Open-Meteo weigert de API-sleutel. Controleer de sleutel bij Voorspelling in Instellingen. | the warning in the same place when a provider refused its API key, also while another forecast is used and above "No forecast" when there is no plan; "Forecast" is the Settings page |
| Get a notice before each charge window | Krijg een melding vóór elk laadvenster | the title of the dashboard's card while notifications are not allowed; under it "The app tells you shortly before a charge window starts, so you can set your charger in time. You can change this later under Notifications in Settings." ("De app meldt het kort voordat een laadvenster begint, zodat je je laadpaal op tijd kunt instellen. Dat kun je later wijzigen bij Meldingen in Instellingen.") |
| Turn on notifications | Meldingen aanzetten | the card's button, which asks Android |
| Open notification settings | Instellingen voor meldingen openen | the card's button after a refusal, with "Android does not ask again. Turn notifications on there." ("Android vraagt het niet nog een keer. Zet meldingen daar aan."); not "Meldingsinstellingen openen", a word too long for a narrow phone at 200%, where it breaks in two |
| No forecast | Geen voorspelling | the heading when there is no plan |
| Settings | Instellingen | the home's top app bar action, and the list's title |
| Solar panels | Zonnepanelen | a Settings page: every panel array |
| Location | Locatie | a Settings page |
| Car and house | Auto en huis | a Settings page |
| Charger | Laadpaal | a Settings page |
| Forecast | Voorspelling | a Settings page: the providers and API keys; also a day's solar chart |
| Away | Afwezigheid | a Settings page: the weekly away periods only |
| Planning | Planning | a Settings page: the planning preferences |
| Save | Opslaan | a page's Save, in its top app bar |
| Saved. | Opgeslagen. | after a page's Save, in a snackbar |
| Not saved. | Niet opgeslagen. | under the top app bar after a page's Save failed; why is at the top of the page |
| Back | Terug | the name of the top app bar's Up arrow (set-up's own button stays Vorige) |
| Saving… | Opslaan… | Save while it saves, on a Settings page |
| Discard changes? | Wijzigingen weggooien? | asked by Back or Up on a Settings page with edits, and by Back, or a tap beside it, in the battery level's entry with a level typed and in the one-off away period's entry with something changed |
| Keep editing | Verder bewerken | stays on the page, or in the entry |
| Discard | Weggooien | throws the page's edits, or the typed level, away |
| Close | Sluiten | closes a save's outcome shown on the home, the notification card's ×, and the close button of a failure or Undo snackbar, also of the failure snackbar with Edit, which forgets what was entered |
| Array 2, east roof | Panelengroep 2, oostdak | a panel array's heading, by place and name |
| Tilt, array 2 | Helling, panelengroep 2 | a panel array's field or button, named with its place; "More settings, array 2" ("Meer instellingen, panelengroep 2") its fold |
| Number of panels, Direction, Tilt, Year placed, Power per panel | Aantal panelen, Richting, Helling, Jaar van plaatsing, Vermogen per paneel | a panel array's fields, in this order, in set-up and Settings; the direction and the tilt are drop-downs, with the choices in [translating.md](translating.md#the-words) |
| Wp, as on the invoice or the panel. You may leave it empty: the app then counts on 360 Wp, usual for 2021. | Wp, staat op de factuur of het paneel. Leeg laten mag: dan rekent de app met 360 Wp, gangbaar voor 2021. | under the power per panel while it is empty and a year is typed; otherwise only its first sentence |
| Choose… | Kies… | a drop-down before a choice, such as a new array's direction |
| More settings | Meer instellingen | the fold under an array's fields, with its losses and name; on the Car step the fold with the trip surcharge, on the Car and house page with the trip surcharge and the household use; on the Charger page the fold with the phases, the currents, the voltage, the efficiency and I don't know; on the Planning page the fold with the planning margin, the import tolerance and the minimum charge window |
| Charge power at home | Laadvermogen thuis | the Charger step's and page's drop-down, "Choose…" in set-up until chosen: 3.7 kW, 7.4 kW, 11 kW, 22 kW, Other (3,7 kW, 7,4 kW, 11 kW, 22 kW, Anders), each one text of its own; its hint "The power the car charges with at home: the lower of what the charger and the car can take." ("Het vermogen waarmee de auto thuis laadt: het laagste van wat de laadpaal en de auto aankunnen."); the line under Charger in Settings is the power, such as "11 kW", and for Other "One phase, 6 to 16 A" ("Eén fase, 6 tot 16 A") |
| Daily distance | Dagelijkse afstand | the car's field, with "km" after what is typed; its hint as in [translating.md](translating.md#the-words), without a unit |
| Start charging from, Start charging no later than | Laden starten vanaf, Laden starten uiterlijk om | the charging hours on the Planning page: each a button with its time under it, which opens the time picker, and the picker's title |
| Notification lead time | Melding vooraf | the Planning page's drop-down: At the start, 5 minutes ahead, … 60 minutes ahead (Bij het begin, 5 minuten ervoor, … 60 minuten ervoor), a plural per number of minutes, also for a stored lead that is none of them, such as "20 minutes ahead" |
| Household use | Verbruik van het huis | the baseload's field, under More settings on the Car and house page; its hint "kWh per day, without charging the car. Your energy supplier shows your use per day." ("kWh per dag, zonder het laden van de auto. Je energieleverancier laat je verbruik per dag zien."); never "basisverbruik" |
| Battery 60.0 kWh | Accu 60,0 kWh | the line under Car and house in Settings: the battery only |
| Add an array | Panelengroep toevoegen | |
| A system needs at least one panel array | Een systeem heeft minstens één panelengroep nodig | why the last array's Remove is off |
| Check connection to Open-Meteo | Verbinding met Open-Meteo testen | asks the provider once, with what was typed |
| Show, Hide | Tonen, Verbergen | an API key's mask |
| API key and server, API key | API-sleutel en server, API-sleutel | on the Forecast page, the fold under a provider with its optional server address and API key, or with its optional API key alone (the same text as the field); "More settings" for other optional settings. |
| None | Geen | no fallback provider; no weekly away period |
| Notifications | Meldingen | Settings' row after the pages, "Opens Android's settings for this app" ("Opent de instellingen van Android voor deze app"); a notification is a "melding" everywhere, as the announcement is |
| Battery optimisation | Batterijoptimalisatie | Settings' row after Notifications; "batterij" is the phone's battery, "accu" stays the car's. Under it "Android may stop the app's notices. Tap to exempt the app." ("Android kan de meldingen van de app stoppen. Tik om de app uit te zonderen.") or, when exempt, "The app is exempt: Android does not stop its notices." ("De app is uitgezonderd: Android stopt de meldingen niet.") |
| Wi-Fi only | Alleen wifi | the Forecast page's switch for the hourly update while the app is closed; Dutch writes "wifi" in lower case, as the Groene Boekje does, and the hint says "or another network without a data limit" ("of een ander netwerk zonder datalimiet") |
| Open source licences | Opensourcelicenties | Settings' last row, and the title of the read-only screen it opens; the licence texts and their titles stay English |
| Source code: … | Broncode: … | the repository's address on that screen, as plain text |
| Reading the licences… | De licenties worden gelezen… | while a licence text, or the list of them, is read |
| This text could not be read. | Deze tekst kon niet worden gelezen. | a licence text that is missing |
| The licences could not be read. | De licenties konden niet worden gelezen. | the list of the licences that is missing |

## The words of the notifications

The notifications say the desktop's facts in the dashboard's words, with "Tap" ("Tik") where the desktop says "Click", a window's times in words, as the chart's sentence has them ("11:15 to 14:30", "11:15 tot 14:30"), and a trip by the weekday and time of its departure.

| English | Dutch | Note |
| --- | --- | --- |
| Charge window 11:15 to 14:30 | Laadvenster 11:15 tot 14:30 | a solar window's title; its text starts with what to set ("Set the charge current to 10 A (2.3 kW) in your charger's app.", "Stel in de app van je laadpaal de laadstroom in op 10 A (2,3 kW).") and ends "About 7.9 kWh, 92% solar." ("Ongeveer 7,9 kWh, 92% zonnestroom.") |
| Grid charge window 09:00 to 15:10 | Laden uit het net 09:00 tot 15:10 | the grid charge's title, also a trip's planned grid charge's; the grid advice's text ends "About 8.4 kWh, needed to stay above 30%. Set the charge limit in the car or the charger to 80%." ("Ongeveer 8,4 kWh, nodig om boven 30% te blijven. Stel de laadlimiet in de auto of de laadpaal in op 80%."), or, when the battery or the free time cannot take what the day needs, "About 55.6 kWh, as much as can be charged for that day. Set the charge limit in the car or the charger to 100%." ("Ongeveer 55,6 kWh, zoveel als er voor die dag kan. Stel de laadlimiet in de auto of de laadpaal in op 100%.") |
| Start charging now | Start nu met laden | a trip's grid charge that cannot wait |
| Check the battery level | Controleer het accuniveau | the battery check's title; its text ends "Tap to enter the level the car shows." ("Tik om het accuniveau in te vullen dat de auto aangeeft.") |
| Enter battery level | Accuniveau invullen | the battery check's one action, which opens the entry of the level; a notification's word only, as the dashboard's button is Update battery level (Accuniveau bijwerken) |
| Plan a charging stop | Plan een laadstop | a short trip's title; the distance in km, "12 km short" ("12 km tekort") |
| Forecast not updated | Voorspelling niet vernieuwd | the Problems notification's title, over "The forecast could not be updated. Open the app for details." ("De voorspelling kon niet worden vernieuwd. Open de app voor details.") |
| Charge window soon | Laadvenster binnenkort | what a locked screen shows of a charge window's, a grid charge's and a trip's planned grid charge's notification; the others show their title, also Start charging now |
| Charge windows, Battery and trip checks, Problems | Laadvensters, Controles van accuniveau en ritten, Problemen | the channels' names in Android's settings, each with a description of one sentence |

`place_search_language` is no sentence: it is the two-letter code of the file's own language (`en`, `nl`), which the place search is asked to answer in, so the names of places come in the language the app shows.

## Trying the pseudo-locales

The debug build has two made-up languages, `en-XA` (English with accents and extra length, to see where a text is cut off or a screen has a fixed size) and `ar-XB` (mirrored, right to left, to see the layout flip). An English text that shows without accents in `en-XA` is not a resource but written into the code. They are never in the release build, which offers English and the `values-*` languages only. To pick one on Android 13 and later, open the app's own language (Settings, Apps, Car charge planner, Language): a debug build lists the pseudo-locales there. On an older phone, turn on Developer options and pick one as the phone's language; Android lists them there only with Developer options on. Always try a language on a debug build. (These steps are not yet tried on a device.)

## Adding a language to the Android app

1. **Start the file.** Create `android/app/src/main/res/values-<code>/strings.xml` with the language's two-letter ISO 639 code (`values-de`), copying `values/strings.xml` and translating every text (the comments above the texts stay in English, for the next translator), following the rules above and the words in the tables. Leave `app_name` out, and set `place_search_language` to the language's code.

2. **Nothing else lists the language.** The app's language list (what Android offers as the app's own language from Android 13) and the languages kept from libraries come from the `values-*` folders, in `android/app/build.gradle.kts`. Only a folder named after a two-letter code that Java knows counts: use the current codes (`values-id`, `values-he`, `values-yi`, not Android's old `values-in`, `values-iw`, `values-ji`). A regional variant (`values-pt-rBR`) or a language with only a three-letter code is not supported yet: its texts would not be offered.

3. **Check it.** `cd android && ./gradlew check` runs Lint and `StringsResourcesTest`.

4. **Try it.** On a debug build, choose the language in Android's settings for the app (Android 13 and later: Settings, Apps, the app, Language) or as the phone's language, and look at every screen: long words are the usual trouble. The app has no language menu of its own.

5. **Send it.** Commit the `values-<code>` folder, and open a pull request. A language needs the desktop's texts too, see [Adding a language to the desktop app](translating.md#adding-a-language-to-the-desktop-app), or the other app shows English.
