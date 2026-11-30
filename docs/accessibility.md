# Accessibility

The dashboard, Settings and set-up are made to be used with a keyboard only (on the desktop), with large fonts and scaling, and in light and dark. This page says what the app offers.

**Screen readers are not supported.** Earlier versions were built and checked for Narrator, NVDA and TalkBack. That is no longer kept up: screens are not made or checked for a screen reader. What was built only for screen readers was removed from the desktop app and the Android app in [#435](https://github.com/Enadeag/car-charge-planner/issues/435): the sentences a screen reader read for the cards and the charts, the names, headings and help only it read, the announcements of what changed on screen, and the moves of the focus only it needed. On Linux, Orca never could read the app, as JavaFX, the toolkit the app is built with, has no AT-SPI support.

## What the app offers

- **Large fonts and scaling.** The app follows the system's display scaling on Linux and Windows. At 150 and 200% nothing is cut off; Settings and set-up are never larger than the screen, and their pages scroll. On Windows the app also follows **Text size** (Settings, Accessibility): the text in every window grows by as much, also when you change it while the app runs; Settings and set-up open as much larger. On Linux, GNOME's **Large Text** (text scaling factor) and KDE's forced font DPI reach the app through the screen's DPI, which makes the whole window larger, as display scaling does. On Android the app follows the system's font size up to its largest: nothing is cut off at 200%, also with the keyboard open.
- **Contrast.** Every text reaches WCAG AA (4.5:1), and every glyph, chart line and focus ring 3:1, in light and in dark.
- **Colour is never the only sign.** The source colours always come with a glyph or a word, a warning has a sign and a sentence as well as its colour, and a category of Settings with a refused value has a "!" beside its dot.
- **A label on every control.** Every button, field and choice has a visible label or words of its own; the one button that shows only a sign, the dashboard's **Open in a window**, says what it does in its tooltip.
- **Keyboard on the desktop.** Tab and Shift+Tab reach every control in reading order, and the control with the focus has a ring around it. Tab passes by what only shows something, such as the day's card, the advice and the battery bar; the solar chart is a stop, for its arrow keys. A refused value takes the focus to its field, or in Settings to its category; after a Save that works the focus stays where it was. Enter saves or goes on (Save, Next, an entry's Save), Escape cancels or closes (Close, Cancel, an entry's Cancel, the popup); while Settings or set-up asks whether to throw away your changes, Escape keeps them. The arrow keys move between the day tabs, the categories of Settings, and along the solar chart. On Windows, Win+B and the arrow keys reach the tray icon: Enter opens the dashboard, and the menu key opens its menu.

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="screenshots/java/dashboard-200-dark.png"><img alt="The dashboard at 200%, with the focus ring on the battery's Update button." src="screenshots/java/dashboard-200-light.png" width="300"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="screenshots/java/settings-200-dark.png"><img alt="Settings at 200%, on the Charger page, with the focus ring on the Charge power at home field." src="screenshots/java/settings-200-light.png" width="500"></picture>
</p>

## Android

Every control is drawn at least 48 by 48 dp, buttons too, which Material draws at 40 dp, and each row of Settings' list at least 56 dp high. Each screen is one column of at most about 600 dp that scrolls, and a top app bar's title wraps onto more lines with the bar growing, so nothing is cut off at 200% font size. On the dashboard each day's page scrolls under the tabs, and the solar chart takes the column's width, with fewer hours on its time axis when the text is large or the phone is narrow, so its labels never overlap. The chart and the battery bar are drawn in fixed colours on a ground of their own, whatever the wallpaper's: their lines and marks reach 3:1 and their words 4.5:1 on it, in light and in dark, and each sign has its word in the legend or beside it; a sentence under the chart tells its charge windows and, today, now in words. The tests of the screens check on every pull request, at twice the font size, that every control is drawn at least 48 dp in both directions and can be scrolled to, and that every page scrolls far enough to show its last control whole.

Before each Android release the maintainer also checks the app on a real phone, in light and dark, at the largest font size and with a keyboard, by [a list for developers](dev/ci-and-releasing.md#check-on-a-phone-before-an-android-release).

If something this page promises does not work for you, please open an issue with your system.
