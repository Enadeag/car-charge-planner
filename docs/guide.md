# Guide

How to use Car charge planner: set-up, the dashboard and the tray icon, Settings, how it plans, the Android app, and its commands. [Installing](install.md) says how to get it on your computer or phone. The words used here (surplus, charge window, away period and so on) are defined in [CONTEXT.md](../CONTEXT.md).

## Starting and quitting

Start the app from the Start menu (Windows), from the application menu (Linux, after the `.deb` or `.rpm` install; see [Installing](install.md)) or with `bin/car-charge-planner` in the unpacked folder (Linux, tar.gz), or from the app drawer (Android). On the desktop it runs until you choose **Quit** in the tray icon's menu, or closes with its window when it shows a window instead of a tray icon. Starting it again while it runs does not start a second copy: the running one shows its dashboard.

## First run and set-up

Until you have said where your panels are, the app knows nothing about you: it **fetches nothing** (no request leaves your computer) and there is no plan. Set-up opens by itself the first time, and the dashboard and the tray menu lead back to it until it is done.

Set-up takes a few minutes. It starts with what leaves your computer, then asks for:

- your language;
- the **place** of your panels, searched by name, or typed as coordinates under **Coordinates and time zone**;
- your panels: their **number, direction, tilt and the year they were placed**, and the power per panel if you know it (more than one array if your panels face different ways);
- your **car**;
- the **charge power at home**, which you must choose: it decides from how much solar power the car can charge;
- the forecast provider;
- optionally, when the car is away each week.

It does not ask for the house's own use: it plans with a typical household's, which you can change in Settings. Every question says where to find the answer; where you don't know a value, **I don't know: use typical values** fills in a typical one, which you can change there or later in Settings. Before Finish it checks the forecast and shows a preview of the dashboard. **Nothing is saved until Finish**: cancelled, the app stays not set up.

<p>
<picture><source media="(prefers-color-scheme: dark)" srcset="screenshots/java/setup-welcome-english-dark.png"><img alt="Set-up's welcome step: what the app does, what leaves your computer, and that a typical value, which you can change later, fills in what you are not sure of." src="screenshots/java/setup-welcome-english-light.png" width="300"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="screenshots/java/setup-location-english-dark.png"><img alt="Set-up's location step: the place chosen at the top, a search to choose another, and the coordinates and time zone folded away." src="screenshots/java/setup-location-english-light.png" width="300"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="screenshots/java/setup-preview-english-dark.png"><img alt="Set-up's preview of the dashboard, before Finish." src="screenshots/java/setup-preview-english-light.png" width="300"></picture>
</p>

When the app is started hidden at login, set-up does not open by itself; one notification offers it.

## The tray icon and the dashboard

- The tray icon's dot shows the state of the plan, with the plan in its tooltip. Click it for the **dashboard**: a tab per day with that day's charge window, grid advice, the expected solar power against the house's use, and the car battery. The dashboard also opens in a window of its own.
- A day without a charge window says why. **Charging not needed**: the battery already shows the level the plan charges to, your target charge level or more before a departure. **No charge window** with "There is too little solar power while the car is home.": the car could use a charge, but the sun is gone for the day, the car is away in the sunny hours, no stretch is long or strong enough for the charger, or the forecast is weak. A day a grid charge starts on says only **No charge window**, with the battery levels, and leaves the rest to the advice beside it. The Car battery card below shows the levels on every day.
- When a forecast provider refuses its API key, a warning above the day says so ("Open-Meteo refused the API key. Check it under Forecast in Settings."), also while another provider's or an older forecast gives the plan, and above **No forecast** when there is none. A new key under **Forecast** in Settings ends it.
- When a battery level or away time could not be stored, a card above the day says so and why, until you close it with **Close**.
- **Update** on the battery card is where you enter the level the car shows. Until you do, the plan assumes 50% and says so.
- **Add** on the Car away card marks the car away on the day you are looking at, all day or from a time to a time, with an optional distance there and back; the card lists the coming ones, each with **Remove**. The plan changes at once. Weekly away periods are in Settings, which the footer's **Away** button opens.
- Right-click the icon for **Open dashboard**, **Settings…** (**Set up…** until the app is set up), **About…** and **Quit**.
- A desktop notification comes 15 minutes before each charge window by default (the notification lead time is a setting under Planning, and "At the start" tells you at the start, or when the app first sees the window running), once per window; a departure with a distance has its own [battery check](#an-away-period-with-a-distance). Clicking it opens the dashboard. On Linux notifications go straight to the desktop's notification service over D-Bus, so they work with or without a tray; on Windows they come from the tray icon.

## An away period with a distance

Type a distance in **Distance there and back (km)** when you add an away time, as a whole number from 1 to 20000; leave it empty for an away time without a drive. To change a distance, remove the away time and add it again. Trips entered in an older version were converted once, the first time the app started; a trip marked **Not with this car** was dropped, as the car stays at home and charges.

- The plan makes sure the battery holds the drive when you leave: the drive with a fixed 15% extra, as long drives use more than the average, the daily distance of the days you are away, and your minimum charge level. Solar power may charge above your target level on the day you leave and the day before, and grid advice charges the rest, starting within the [charging hours](#charging-hours).
- On the day you leave, the battery card has one more line, such as "85% at the departure".
- The grid advice names the deadline, an hour before you leave: leaving Friday at 08:00 gives "Charge to 85% before Friday 07:00". When even a full battery is not enough, it says how many km the drive is short and to plan a charging stop. When a day after you are back still ends below your minimum, it says so, such as "Once you are back, the car needs another charge for Friday."; that charge is advised once you have left.
- After you leave, the plan takes the drive off the battery level you entered before it, so it knows the car comes back low; enter the level when you are back for a plan from the real one.
- On the evening before, from 19:00, a notification asks you to check the battery level, unless you entered one that day. **Enter battery level** opens the entry; a click on the notification does the same.

## Charging hours

**Start charging between** (Settings, Planning; 07:00 to 22:00 unless you change it) are the hours in which you can start a charge. The hours may span midnight, such as 20:00 to 02:00.

- Every grid charge starts within them, and may run on after them: a charge that starts at 21:00 can go on through the night.
- So grid advice starts at 07:00 rather than in the middle of the night, and a charge for an early departure starts the evening before.
- Grid advice that has to come after the day's driving starts as late as these hours allow; [Grid advice in detail](#grid-advice-in-detail) says more.
- When it is too late to wait for the hours to begin, the advice says to start now.

## Setting the charge limit

The app does not control your charger or your car. For a grid charge, the advice names a **charge limit**, such as "Set 10 A (2.3 kW), and a charge limit of 94% in the car or the charger": the battery level at which charging should stop, so that it brings the battery to what the plan needs and not further. Set it in the car's charging settings or in your charger's app, whichever you have, and the charge current as well. The notifications name it too.

For a grid charge on a day before the departure, such as the evening before a day you are away, the limit also covers the daily distance of the days in between, at most 100%.

## Daily distance

**Daily distance** (Settings, Car and house) is how far you drive on a normal day, for example for shopping, school or sport. It was called Other driving per day. The plan takes it off the battery every day, away or not.

## Settings

Open **Settings…** from the tray menu or the dashboard. Settings is a window with a page per category: Solar panels, Location, Car and house, Charger, Forecast, Away, Planning, App and About.

| Page | What it holds |
| --- | --- |
| Solar panels | The panel arrays: of each the number of panels, direction, tilt, year placed and power per panel, with the peak power they give together, and under **More settings** the losses and the name. The forecast is the sum of the arrays. |
| Location | The place you chose ("Chosen place: …", or "No place chosen yet"), a place search to choose another, and the latitude, longitude and time zone folded under **Coordinates and time zone**, which opens by itself without a place or when a coordinate has a problem. The place's name is kept with the coordinates and goes when you type other ones. With a forecast provider that has no place search, only the coordinates and the time zone. |
| Car and house | The car's usable battery capacity, consumption and daily distance; under **More settings** the **household use**: what the house uses in kWh per day, without charging the car, as your energy supplier shows it per day (12 kWh, a typical household, until you enter yours). |
| Charger | The **charge power at home**: 3.7 kW, 7.4 kW, 11 kW, 22 kW or **Other**, the lower of what the charger and the car can take. Under **More settings**: one or three phases, minimum and maximum charge current, voltage and charging efficiency, with "I don't know" for the last three. |
| Forecast | Which forecast provider to use, an optional fallback, and each one's settings, with a **Test** button. A provider's optional settings are folded under **API key and server** (Open-Meteo) or **API key** (Forecast.Solar): the free services need neither. The fold is open when you stored a key or a server address of your own, and stays closed while you have Settings open once you close it. API keys are kept in the system keychain. |
| Away | The weekly away periods: when the car is not at home every week. |
| Planning | Minimum and target charge level, the hours you can start charging and the notification lead time, chosen from at the start or 5, 10, 15, 30 or 60 minutes ahead (a lead saved before that is none of these stays as it is until you choose another); under **More settings** the planning margin, the import tolerance and the minimum charge window length. |
| App | Language, light or dark, whether the app shows a tray icon or a window, and start at login. Set-up can be run again from here. |
| About | The version, the licence, the source, and where your files are kept. |

The power per panel (Wp) is on the invoice or the panel itself. Left empty, the app counts on the usual power of a panel placed in that year, from 220 Wp up to 2010 to 430 Wp from 2024, which may be 30 to 40 Wp off; the field shows it in grey. An array entered in an older version as a size in kWp says "Now set: … kWp" and keeps that size until you enter its number of panels. A tilt or direction entered in degrees shows as the nearest choice and stays as it is until you choose.

A charge power fills in the phases and the maximum charge current at 230 V; the minimum current and the efficiency stay as they are:

| Charge power | Phases | Maximum current |
| --- | --- | --- |
| 3.7 kW | one | 16 A |
| 7.4 kW | one | 32 A |
| 11 kW | three | 16 A |
| 22 kW | three | 32 A |

The field always shows the power the settings under **More settings** give, and **Other** when they give none of the four, such as at 240 V or 25 A; **Other** opens those settings and changes nothing. If your charger has three phases but your car charges on one, choose 3.7 or 7.4 kW: that sets one phase, which is what the plan needs, as the car then charges from about 1.4 kW of solar power instead of 4.1 kW.

**Save** checks everything together. If something is wrong, it says what and writes nothing; otherwise the change applies at once. How the app shows itself (tray icon or window) applies the next time it starts.

**Times** are on the 12- or 24-hour clock of your region's format, such as "7:30 pm" in English and "7:30 p.m." in Dutch for the United States, on the dashboard, in the tray icon's tooltip, in the notifications and in every time field. On Windows that is the regional format (Settings, Time and language, Language and region); on Linux the time locale (`LC_TIME`, which KDE Plasma sets from the region's time format). The app reads it when it starts, so a change applies from its next start. A clock you set apart from the region, such as Windows' own time format or GNOME's clock format, is not followed. Without a region the app can read, times are written the language's way, on a 24-hour clock in English and Dutch.

A time field reads either clock whatever the setting: "19:30", "7:30 pm", "7:30PM" and "7:30 p.m." are the same time, "7:30" without am or pm is in the morning, "12 am" is midnight and "12 pm" noon. The chart's time axis keeps its hours 00 to 24, and the settings file and the log keep times on a 24-hour clock.

## How it plans, briefly

1. Surplus per step = the forecast provider's expected solar power minus the house's own use, scaled by a planning margin (85% by default) so it errs towards too little power rather than grid draw.
2. A step counts only if the surplus covers at least your charger's minimum charge current (6 A by default: about 1.4 kW on a single-phase 230 V charger, about 4.1 kW on a three-phase one).
3. Within the hours the car is home, it picks the window and power that bring in the most solar for the energy the car needs, up to your target charge level (80% by default).
4. It projects the battery day by day, subtracting your daily distance (what you drive on a normal day). When a day would end under your minimum charge level, or its driving would run the battery empty, it adds **grid advice**: when to charge from the grid and the charge limit to set, with one charge for several such days where it can ([Grid advice in detail](#grid-advice-in-detail)).
5. A window you have been notified about is kept as announced while it runs, so the power on screen matches what you set.

### Grid advice in detail

- **One advice at a time.** When several days would dip, there is one advice, with its window on or before the first of them whenever one fits there, so one charge lifts them all. A charge counts only as far as the battery keeps it: never above a full battery, and not past a day whose sun reaches your target charge level. Later days are advised once the earlier ones are behind.
- **Before or after the day's driving.** The charge comes before the day's driving when the battery has room for it then; otherwise after it, in the evening after the day's last away period, as late as the charging hours allow, into the night if need be. A full battery whose day's driving takes it under your minimum is charged that evening, not in the morning. With hours that end in the morning, such as 07:00 to 09:00, and no away period that day, it starts at 09:00, which may be before you drive.
- **A low charge limit.** A charge after the driving has as its charge limit the level the day ends at plus the charge, which can be close to your minimum, lower than some cars let you set. The app does not know your car: set the lowest your car allows.
- **When one charge is not enough.** When no one window can take the whole charge, the advice is the most one can, and says so when the day still ends more than a point below your minimum. For a day whose driving runs the battery empty, it charges at most what the battery can take before that day's driving, with a charge limit of 100% when it takes all of it, and says when even that is not enough ("Even with it, the battery runs empty today."), adding that the day's driving is more than a full battery holds when it is; its notification then says it is as much as can be charged for that day.
- **No advice when it cannot help.** When the battery is full, or less than a point from it, on that day and the days before it, a grid charge cannot help and there is no advice.

[The plan's rules](design/engine/plan.md#the-grid-advice-which-day) have the full detail.

## Limits to know about

- **The plan is forecast-only.** It uses a weather forecast and the values you enter, not measured data: no smart-meter, inverter or car readings. The more accurate your panel, battery and consumption values, the better the plan.
- **You enter the battery level by hand**, and the times the car is away: weekly away periods in Settings, the rest on the dashboard. There is no calendar sync and no connection to the car.

## The Android app

The Android app makes the same plan as the desktop app, from the same engine, and everything above about the plan holds for it: the [dashboard's cards](#the-tray-icon-and-the-dashboard), [away periods with a distance](#an-away-period-with-a-distance), [charging hours](#charging-hours), the [charge limit](#setting-the-charge-limit) and [how it plans](#how-it-plans-briefly). [Installing](install.md#android) says how to get it. This part says only where the phone differs. The app is in English and Dutch, in the phone's language (English when the phone's language is another), in the phone's light or dark look, and with the phone's 12- or 24-hour clock.

### Set-up on the phone

Set-up opens by itself the first time, in seven steps: Welcome, Location, Panels, Car, Charger, Away periods and Check; **Next** and **Back** move between them, and **Back** on Welcome closes the app. It does not ask for your language, as the phone's is used, and not for the forecast provider: it asks Open-Meteo, the default, and Settings has the other provider and the API keys. Welcome says what leaves your phone, including that the app asks the provider about once an hour while it is closed.

- **Location:** type a place or postcode under **Place or postcode** and choose **Search** (never per keystroke; at most 8 places are shown), or open **Coordinates and time zone** to type the coordinates.
- **Use the phone's location**, on the same step and on the Location page in Settings, fills in the coordinates roughly from where the phone is, as if you typed them. Android asks you for the approximate location on each press until you allow it, or until it stops asking after you refused; you can refuse and search or type instead. A line under the button says what was filled in, or why nothing was. See the [privacy page](privacy.md) for what happens with the location, and the [decisions](design/android/setup.md#place-search) for the details.
- **Panels:** one array, with its number of panels, **Direction**, **Tilt**, **Year placed** and **Power per panel**; panels that face another way are added in Settings, Solar panels, with **Add an array**. There is no **I don't know: use typical values** here.
- **Car** and **Charger** ask what the desktop's set-up asks, each with **I don't know: use typical values**; the charge power at home must be chosen. **Away periods** are the weekly ones, added with **Add period**, each time chosen on Material's time picker.
- **Check the forecast** asks for one forecast with what you entered, so you know it works. If it fails you can still finish: the dashboard asks again when it opens. **Nothing is saved until Finish**, as on the desktop.

### The dashboard on the phone

The dashboard is the home of the app. There is no tray icon: **Settings** (the gear) and **Refresh** are in the top bar, and a pull down the page refreshes too: both ask the forecast provider again at once, unless it asked the app to wait. A tab per day, **Today** first, runs across the top, and you can swipe between the days. The plan is made again when you come back to the app after more than 15 minutes, and at once after a change in Settings.

Each day's page scrolls and holds, in this order, the warnings and the card that asks for notifications (on the day in view), the day card, the grid advice, the chart of the expected solar power, the **Car battery** card, **Car away** and the footer with the forecast provider's credit and the age of the forecast.

- **Update battery level** on today's Car battery card opens a field that starts empty, so you read the car rather than accept the assumed level: type a whole number from 0 to 100. Until you do, the plan assumes the level and says so.
- **Add** in the **Car away** row marks the car away on the day you are looking at, **All day** or **Part of the day** with the times chosen on Material's time picker (**Keyboard** types them instead); each coming one has **Remove**, with **Undo** in the message after it.

### Settings on the phone

**Settings** (the gear in the top bar) lists the desktop's pages, Solar panels, Location, Car and house, Charger, Forecast, Away and Planning, then **Notifications**, **Battery optimisation** and **Open source licences**. There are no App and About pages: language and look follow the phone (see above), and there is no tray icon or start at login to set. The licences row shows the licence of the app and of the libraries it brings, read in the app, without a network. Each page has its own **Save** and stays open after it; **Back** with unsaved changes asks "Discard changes?".

- **Forecast** has **Check connection to** the provider where the desktop has **Test**, and the API keys are masked until you choose **Show**. A server address must start with https://, as the phone connects over https only; an address saved earlier with http:// must be changed before the page can be saved while that provider is chosen. The phone allows no screenshot of the page while it is open. **Wi-Fi only** is a switch that applies at once, without **Save**: the hourly update while the app is closed then waits for Wi-Fi, or another network without a data limit; off, any network will do.
- **Notifications** opens Android's own settings for the app, where you can set its three channels, **Charge windows**, **Battery checks** and **Problems**.
- **Battery optimisation** says whether Android leaves the app out of its battery saving, and opens Android's list of apps. Choose all apps if the list shows only some, find Car charge planner and turn optimisation off for it, so Android does not stop its notices. The wording differs per phone maker.
- A settings file the app cannot use shows "Settings file cannot be used", with the details in English and **Set up again**, which keeps the file aside under another name and starts set-up; a file of a newer version shows "Update the app" and is left as it is.

### Notices on the phone

The notices are the ones the desktop shows, charge windows, grid charges and the [battery check](#an-away-period-with-a-distance), worded for the phone: you tap one instead of clicking it, and a tap opens the dashboard. The battery check's tap, or its **Enter battery level** button, opens the entry of the level. The lead time is in Settings, Planning, as on the desktop. Android asks your permission before the app may show notices; [Installing](install.md#notifications) says how, and how the notices keep coming while the app is closed, which needs the app to ask the forecast provider about once an hour and an alarm that Android may deliver late.

## The command line

The program also takes a few commands:

| Command | What it does |
| --- | --- |
| `car-charge-planner quit` | Asks the running app to quit. It ends with exit code 3 when the app runs but cannot be reached. |
| `car-charge-planner test-notification` | Asks the running app to show a test notification, to check that notifications reach you and that clicking one opens the dashboard. Nothing is planned or recorded for it. It ends with exit code 4 when the app does not run, and with exit code 3 when it runs but cannot be reached. |
| `car-charge-planner start-at-login on` | Starts the app at login, hidden in the tray. The same as the switch in Settings, App. |
| `car-charge-planner start-at-login off` | Stops starting it at login. |
| `car-charge-planner install-launcher` | Linux only: adds the app to the application menu, with its icons. Run it again after moving the folder. Installed from the `.deb` or `.rpm`, the app is in the menu already, and this says so. |
| `car-charge-planner uninstall-launcher` | Linux only: removes what `install-launcher` wrote. |
| `--config=path/to/engine.json` | Plans with another settings file, such as `docs/example-engine.json`. |

## The files and the log

The app keeps its settings, your entries, a forecast cache and a log of what it did in files on your computer; [What is kept, and where](privacy.md#what-is-kept-and-where) lists them per system.

[`docs/example-engine.json`](example-engine.json) shows every setting of `engine.json`, for a made-up place. The app reads the files when it starts and writes them whole when you save; edit one by hand only while the app is closed. Delete the data folder to reset your entries and the cache.

- **Versions.** Each file says which version of its shape it holds, such as `"version": 2` in `engine.json`, which a panel array's number of panels and the place's name (`placeName`) need. One without it, from before, is read as version 1, and one written by a newer version of the app is not used, so a settings file saved by this version cannot be read by 0.6.0 or older.
- **A damaged file**, or another the app cannot use, is never overwritten: before it saves, the app renames it to `<name>.damaged-<date>-<time>` (UTC) and logs that, so you can still recover what it held.
- **A file written by a newer version** of the app is never overwritten, renamed or removed: saving then fails, until you update the app.
