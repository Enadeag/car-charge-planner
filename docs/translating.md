# Translating

For everyone who writes or changes the app's texts. The desktop app and the Android app keep their texts apart, as their screens and sentences differ, but they use the same words and write them the same way. What each term means is in [CONTEXT.md](../CONTEXT.md).

## Where the texts are

| App | English | Dutch |
| --- | --- | --- |
| Desktop | `desktop/src/main/resources/nl/enadeag/carchargeplanner/desktop/text/messages_en.properties` | `messages_nl.properties` beside it |
| Android | `android/app/src/main/res/values/strings.xml` | `android/app/src/main/res/values-nl/strings.xml` |

The desktop files are Java resource bundles; the keys are the constants of `TextKey.java`, which says what each `{0}`, `{1}` holds. The Android files are string resources; a comment above a text in the English file says what each placeholder holds. Both are UTF-8: type `é` and `ü` as they are. On Android, `app_name` is not translated, and `place_search_language` is the file's own language code (`en`, `nl`), so the place search answers in the language the app shows.

**A new text goes into every language's file in the same pull request**, in both apps. A text you cannot translate yourself may stay English there for a translator to pick up, but it must be in every file.

## The words

Each term has one word per language, used everywhere the app shows it, so the dashboard, Settings, set-up and notifications agree.

For every other text, the Dutch files themselves (`messages_nl.properties` and `values-nl/strings.xml`) are the reference.

| English term | Dutch |
| --- | --- |
| Owner | je (the texts speak to the owner) |
| Feed-in | teruglevering |
| Self-consumption | eigen verbruik |
| Charge window | laadvenster (never a bare venster) |
| Charge current / charge power | laadstroom / laadvermogen |
| Surplus | overschot |
| Solar share | zonnestroom, as in "92% zonnestroom" |
| Baseload | verbruik van het huis, shown as "Household use"; never "basisverbruik" |
| Weekly away period | wekelijkse afwezigheid |
| One-off away period | afwezig, never afwezigheid; with an optional distance (afstand heen en terug) |
| Departure | vertrek |
| Daily distance | dagelijkse afstand |
| Charging hours | laaduren |
| Notification lead time | melding vooraf |
| Charge limit | laadlimiet |
| Battery level / assumed battery level | accuniveau / aangenomen accuniveau |
| Minimum charge level / target charge level | minimaal laadniveau / doelniveau |
| Planning margin | planningsmarge |
| Import tolerance | toegestane netstroom |
| Announcement, notice | melding |
| Battery check | controle van het accuniveau |
| Grid advice | advies: laden uit het net |
| Set-up | instelhulp |
| Not set up, unusable config | niet ingesteld |
| Settings file | instellingenbestand |
| Panel array | panelengroep |
| Typical value | gangbare waarde |
| Planning preferences / app settings | planning / app-instellingen |
| Place search / place name | zoeken / plaatsnaam |
| Charger phases | fasen |
| Forecast provider / fallback provider | voorspellingsdienst / reservedienst |
| Forecast freshness | bijgewerkt, niet vernieuwd |
| Cool-down | dienst weer beschikbaar om |
| API key / refused key | API-sleutel / weigert de API-sleutel |
| Keychain | sleutelbos |
| Start at login | starten bij aanmelden |
| Hourly update | de update elk uur |
| Desktop app | de app |
| Integration | koppeling |
| Wi-Fi only | Alleen wifi (lower case in Dutch) |

On Android, "batterij" is the phone's battery and "accu" stays the car's. Engine, client, outlook, round, ability and official route are not shown in the app.

## How the texts are written

- **Numbers, times and day names come in already written** in the language's own way. Only the words around them are the translator's, including the unit and the space before it: `{0} kW`, but `{0}%`.
- **Placeholders**: keep every one, but put it wherever your language wants it. On the desktop they are `{0}`, `{1}`. On Android they are always positional, `%1$s`, `%2$d`, never a bare `%s`, with the same number and type as in English.
- **Escaping**: the desktop texts are `MessageFormat` patterns, so an apostrophe is written twice (`charger''s`), also in a text without `{0}`; a single one hides the text after it. On Android an apostrophe is `\'`, a percent sign `%%`, a new line `\n`, a leading `@` or `?` is `\@` or `\?`, and the text must be valid XML (`&amp;`, `&lt;`).
- **Plurals**: the desktop writes one text with a `choice` place, `{0,choice,1#{0} day|1<{0} days}`. Android uses `<plurals>` with the forms the language has (`one` and `other` for English and Dutch), each its own sentence, also `one` without a number ("One day"). A language with more plural forms would need ICU4J on the desktop, which the app does not use yet.
- **Two numbers in a row** on Android are kept apart by a comma, or by a semicolon in a language with a decimal comma: "52,0907; 5,1214".
- **Product and provider names** and the provider's credit stay as they are.
- **What the engine says** about a settings file or a provider (the "details") stays English, like its log messages; the sentence around it says so: "Details (in het Engels): {0}".
- **Texts must not rely on colour, symbols, position or length**: a translation can be twice as long.

## Checking

- Desktop: `./mvnw verify` runs `MessagesBundleTest`, which fails on a missing or extra key, other `{n}` places than English, or a single apostrophe.
- Android: `cd android && ./gradlew check` runs Lint (missing or extra translations, placeholders, plural forms) and `StringsResourcesTest` (the same on the files, plus positional placeholders, escaping, and the offered languages).
- Try it. The desktop follows the system's language, or `{"language": "nl"}` in `app.json` beside `engine.json`, or the choice in Settings (App):

  ```bash
  LANGUAGE=nl ./mvnw -pl :car-charge-planner-desktop -am compile exec:exec -Dapp.args="--config=docs/example-engine.json"
  ```

  The Android app has no language menu: choose the language in Android's settings for the app (Android 13 and later) or as the phone's language. The debug build also offers the pseudo-locales `en-XA` (accents and extra length; an English text without accents is written into the code, not a resource) and `ar-XB` (right to left). Long words are the usual trouble.

## Adding a language

A language needs both apps, or one of them shows English.

1. **Desktop:** add a constant to `desktop/text/Language.java` with the ISO 639 code, the locale for numbers and dates, and the language's own name, such as `GERMAN("de", Locale.GERMANY, "Deutsch")`. Add the code to `--include-locales` in `src/packaging/jlink.args`, so the packaged app has its day names. Copy `messages_en.properties` to `messages_<code>.properties` and translate it.
2. **Android:** copy `values/strings.xml` to `values-<code>/strings.xml` and translate it, keeping the English comments, leaving `app_name` out and setting `place_search_language`. Nothing else lists the language: the build takes the app's language list from the `values-*` folders. Use a two-letter code Java knows (`values-he`, not `values-iw`); regional variants are not supported yet.
3. Check, try, and open one pull request with both.
