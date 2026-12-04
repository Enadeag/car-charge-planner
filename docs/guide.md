# Guide

How to use Car charge planner: set-up, the dashboard and the tray icon, Settings, how it plans, the Android app, and its commands. [Installing](install.md) says how to get it on your computer or phone. The words used here (surplus, charge window, away period and so on) are defined in [CONTEXT.md](../CONTEXT.md).

## Starting and quitting

Start the app from the Start menu (Windows), from the application menu (Linux, after the `.deb` or `.rpm` install; see [Installing](install.md)) or with `bin/car-charge-planner` in the unpacked folder (Linux, tar.gz), or from the app drawer (Android). On the desktop it runs until you choose **Quit** in the tray icon's menu, or closes with its window when it shows a window instead of a tray icon. Starting it again while it runs does not start a second copy: the running one shows its dashboard.

## First run and set-up

Until you have said where your panels are, the app knows nothing about you: it **fetches nothing** (no request leaves your computer) and there is no plan. Set-up opens by itself the first time, and the dashboard and the tray menu lead back to it until it is done.

Set-up takes a few minutes. It starts with what leaves your computer, then asks for:

- your language and units;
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
- A day without a charge window says why. **Charging not needed**: the battery already shows the level the plan charges to, your target charge level or more before a trip. **No charge window** with "There is too little solar power while the car is home.": the car could use a charge, but the sun is gone for the day, the car is away in the sunny hours, no stretch is long or strong enough for the charger, or the forecast is weak. A day a grid charge starts on says only **No charge window**, with the battery levels, and leaves the rest to the advice beside it. The Car battery card below shows the levels on every day.
- When a forecast provider refuses its API key, a warning above the day says so ("Open-Meteo refused the API key. Check it under Forecast in Settings."), also while another provider's or an older forecast gives the plan, and above **No forecast** when there is none. A new key under **Forecast** in Settings ends it.
- **Update** on the battery card is where you enter the level the car shows. Until you do, the plan assumes 50% and says so.
- **Add** on the Car away card marks the car away on the day you are looking at, all day or from a time to a time; the card lists the coming ones, each with **Remove**. The plan changes at once. Weekly away periods are in Settings, which the footer's **Away** button opens.
- **Add trip** on the Trips card enters a drive from home and back; each day's tab lists the trips the car is away for that day. [Trips](#trips) says how.
- Right-click the icon for **Open dashboard**, **Settings…** (**Set up…** until the app is set up), **About…** and **Quit**.
- A desktop notification comes 15 minutes before each charge window by default (the notification lead time is a setting under Planning, and "At the start" tells you at the start, or when the app first sees the window running), once per window; trips have their own [notifications](#notifications-for-trips). Clicking it opens the dashboard. On Linux notifications go straight to the desktop's notification service over D-Bus, so they work with or without a tray; on Windows they come from the tray icon.

<picture><source media="(prefers-color-scheme: dark)" srcset="screenshots/java/dashboard-trip-dark.png"><img alt="Two dashboards on a day with a trip: the advice for the trip, with its solar and grid parts, the start and the charge limit, and the trip with its choices; and a new trip being entered." src="screenshots/java/dashboard-trip-light.png" width="600"></picture>

## Trips

A **trip** is a drive from home and back that needs more than the battery holds on an ordinary day, such as a day out at 150 km. Enter it, and the plan makes sure the battery is full enough at the **departure**; the short drives you do every day are not trips (see [Daily distance and the trip surcharge](#daily-distance-and-the-trip-surcharge)).

### Entering a trip

On the dashboard, **Add trip** on the Trips card (below the battery card) opens a form for a trip that leaves on the day you are looking at:

- the day and time of the **departure** and of the **return**,
- the **distance there and back**,
- **I can charge at the destination**: tick it when you can charge where you are going. The plan then counts on half the distance having to come from your battery.

Each day's tab lists the trips the car is away for that day, each with **Change** and **Remove**, and a second choice that is easy to miss:

- **Not with this car** keeps the trip in the list, but the plan ignores it: the car stays home and is charged as on any other day. Untick it again when the car goes after all. Use it for a trip you take in another car, instead of removing it.

A trip is kept until a day after its return, then it is dropped. The plan changes at once after you add, change or remove one. The picture above shows a day with a trip, the advice for it and **Add trip** open.

### How the plan treats a trip

- **The trip comes first.** The plan works out the energy the trip needs (the distance, the car's consumption and the [trip surcharge](#daily-distance-and-the-trip-surcharge)), adds the daily distance of the days it is away and your minimum charge level, and makes sure the battery holds that at the departure.
- **Solar first, the grid for the rest.** The plan charges from solar power before the departure as far as it can, and asks the grid only for what is still missing.
- **Above the target level for a trip.** Your target charge level (80% by default) holds for every other day, but for a trip the plan charges higher, up to 100%, when the trip needs it. It does so as late as possible, so the battery stays at the higher level for as short a time as it can.
- **The grid part is done an hour before the departure**, and it starts as late as the [charging hours](#charging-hours) allow, so the battery is not full for long. When there is no stretch left that would bring enough, it says to start now.
- **Trips close together are charged for together.** When there is no time or sun to charge between two trips, the first charge also covers the second; at most 100% fits, so the last trip can still come out short.
- **Km short.** When the battery leaves with more than a point less than the trip needs, your minimum charge level included, the advice says how many kilometres it is short and to plan a charging stop on the way; the notification names the kilometres short. Before that the advice says why, unless the reason is too little time to charge or the car not being home:
  - the trip needs more than a full battery, or your daily distance alone takes more than the battery holds above your minimum charge level;
  - the driving between a grid charge on an earlier day and the departure would need that charge to end above a full battery;
  - the trip before it uses the charge.

### The trip advice

Each trip with something to do has a **trip advice** card below the day card, on today's tab and always on the day of the departure. It names the trip ("Trip Sunday at 08:30, 150 km there and back") and shows:

- the level to charge to, the solar part and the grid part with the time to start, and the charge limit to set;
- when the battery leaves short, how many kilometres are missing and, where the plan can tell, [why](#how-the-plan-treats-a-trip);
- which battery level it assumes, with an **Adjust** button that opens the entry of today's battery level: a trip is where a wrong level costs most, so enter the one the car shows.

When the plan already charges enough, the card says so.

The day card of the day a trip leaves shows the battery level at the start of the day, and then, depending on when the plan charges:

| The plan charges | The card shows | Example |
| --- | --- | --- |
| not on that day | the start, and the level at the end of the day, after the trip | "Battery 50 → 39% after the trip" |
| before you leave | the start, the level you leave with, and the level after the trip | "Battery 50 → 80%, 61% after the trip" |
| after you are back | the start, which you leave with, and the highest level after the return | "Battery 50%, 80% after the return" |
| both | the start, the level you leave with, and the highest level after the return | "Battery 50 → 60%, 80% after the return" |

- The level after the return is the highest of the day, which can be above the next day's start, as the daily driving comes after it. A charge after the return that stays at or below the level you left with is not named.
- With two trips on one day, the level you leave with is the first departure's, and charging between the trips counts as after the return.
- On the days the car is away on a trip, the card says that the car is away.
- A day before a trip on which the plan charges above the target says **No charge window** when no solar window comes and the battery is below what the trip needs.
- A day on which a grid charge starts, for a trip or for grid advice about a later day, says only **No charge window**, with the battery levels, as the day a trip leaves does: the advice beside it says what to charge. It never says **Charging not needed** there, as the day's own driving can take the battery below what is needed before the charge.

### Charging hours

**Start charging between** (Settings, Planning; 07:00 to 22:00 unless you change it) are the hours in which you can start a charge. The hours may span midnight, such as 20:00 to 02:00.

- Every grid charge, for a trip or not, starts within them, and may run on after them: a charge that starts at 21:00 can go on through the night.
- So grid advice starts at 07:00 rather than in the middle of the night, and a charge for an early trip starts the evening before.
- Grid advice that has to come after the day's driving starts as late as these hours allow; [Grid advice in detail](#grid-advice-in-detail) says more.
- When it is too late to wait for the hours to begin, the advice says to start now.

### Setting the charge limit

The app does not control your charger or your car. For a grid charge, the advice names a **charge limit**, such as "Set 10 A (2.3 kW), and a charge limit of 94% in the car or the charger": the battery level at which charging should stop, so that it brings the battery to what the plan needs and not further. Set it in the car's charging settings or in your charger's app, whichever you have, and the charge current as well. The notifications name it too.

For a grid charge on a day before the departure, such as the evening before a day you are away, the limit also covers the daily distance of the days in between, at most 100%; [the trip rules](design/trips/decisions.md#the-charge-limit-and-a-trip-that-leaves-short) have the details.

### Daily distance and the trip surcharge

Two settings on the Car and house page of Settings belong to trips:

- **Daily distance** is how far you drive on a normal day, for example for shopping, school or sport; trips you enter separately do not count. It was called Other driving per day. The plan takes it off the battery every day, and trips come on top of it.
- **Trip surcharge** (15% unless you change it), under **More settings**, is added to the car's consumption for the energy of a trip: long drives on motorways, and drives in winter, use more than the average. Raise it when the plan keeps leaving you short, lower it for a car that is frugal on long drives. Set-up does not ask for it.

### Notifications for trips

Only when a trip asks for it, and never for a trip that is not with this car:

- **Start charging**: the notification lead time before a trip's grid charge begins, with the time and the charge limit to set. When little time is left it says to start now.
- **Check the battery level**: the plan assumes a level until you enter one. For a trip that needs a grid charge, or has little to spare, it asks whether that level is right, unless you entered one recently. It asks within the charging hours, from the day before the departure, and again only if the trip comes to need much more from the grid. The button (**Enter battery level**) opens the entry of the level; a click on the notification does the same. [The battery check](design/trips/decisions.md#the-battery-check) has the exact rules.
- **Plan a charging stop**: from the evening before a trip the battery cannot make, with the number of kilometres short.

Each comes once per trip; only the battery check can come again, as above. Like the notifications for charge windows, none comes while the forecast is out of date (more than 6 hours old, or due for a refresh that failed), as the plan may then be wrong. [Trip notices](design/trips/decisions.md#trip-notices) has the exact rules.

## Settings

Open **Settings…** from the tray menu or the dashboard. Settings is a window with a page per category: Solar panels, Location, Car and house, Charger, Forecast, Away, Planning, App and About.

| Page | What it holds |
| --- | --- |
| Solar panels | The panel arrays: of each the number of panels, direction, tilt, year placed and power per panel, with the peak power they give together, and under **More settings** the losses and the name. The forecast is the sum of the arrays. |
| Location | The place you chose ("Chosen place: …", or "No place chosen yet"), a place search to choose another, and the latitude, longitude and time zone folded under **Coordinates and time zone**, which opens by itself without a place or when a coordinate has a problem. The place's name is kept with the coordinates and goes when you type other ones. With a forecast provider that has no place search, only the coordinates and the time zone. |
| Car and house | The car's usable battery capacity, consumption and daily distance; under **More settings** the trip surcharge and the **household use**: what the house uses in kWh per day, without charging the car, as your energy supplier shows it per day (12 kWh, a typical household, until you enter yours). |
| Charger | The **charge power at home**: 3.7 kW, 7.4 kW, 11 kW, 22 kW or **Other**, the lower of what the charger and the car can take. Under **More settings**: one or three phases, minimum and maximum charge current, voltage and charging efficiency, with "I don't know" for the last three. |
| Forecast | Which forecast provider to use, an optional fallback, and each one's settings, with a **Test** button. A provider's optional settings are folded under **API key and server** (Open-Meteo) or **API key** (Forecast.Solar): the free services need neither. The fold is open when you stored a key or a server address of your own, or while the keychain is locked, and stays closed while you have Settings open once you close it. API keys are kept in the system keychain. |
| Away | The weekly away periods: when the car is not at home every week. |
| Planning | Minimum and target charge level, the hours you can start charging and the notification lead time, chosen from at the start or 5, 10, 15, 30 or 60 minutes ahead (a lead saved before that is none of these stays as it is until you choose another); under **More settings** the planning margin, the import tolerance and the minimum charge window length. |
| App | Language, light or dark, units (metric or imperial), whether the app shows a tray icon or a window, and start at login. Set-up can be run again from here. |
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

**Times** follow your system's 12- or 24-hour clock, such as "7:30 pm" in English and "7:30 p.m." in Dutch, on the dashboard, in the tray icon's tooltip, in the notifications and in every time field:

- Windows: the time format (Settings, Time and language, Language and region); a change applies at once.
- GNOME: the clock format (Settings, System, Date and time); a change applies at once.
- KDE Plasma and other desktops: the time format of your region (`LC_TIME`) as it was when the app started; a change applies from the app's next start.
- Without a setting the app can read, times are written the language's way, on a 24-hour clock in English and Dutch.

A time field reads either clock whatever the setting: "19:30", "7:30 pm", "7:30PM" and "7:30 p.m." are the same time, "7:30" without am or pm is in the morning, "12 am" is midnight and "12 pm" noon. The chart's time axis keeps its hours 00 to 24, and the settings file and the log keep times on a 24-hour clock.

## How it plans, briefly

1. Surplus per step = the forecast provider's expected solar power minus the house's own use, scaled by a planning margin (85% by default) so it errs towards too little power rather than grid draw.
2. A step counts only if the surplus covers at least your charger's minimum charge current (6 A by default: about 1.4 kW on a single-phase 230 V charger, about 4.1 kW on a three-phase one).
3. Within the hours the car is home, it picks the window and power that bring in the most solar for the energy the car needs, up to your target charge level (80% by default).
4. It projects the battery day by day, subtracting your daily distance (what you drive on a normal day, trips apart). When a day would end under your minimum charge level, or its driving would run the battery empty, it adds **grid advice**: when to charge from the grid and the charge limit to set, with one charge for several such days where it can ([Grid advice in detail](#grid-advice-in-detail)). A [trip](#how-the-plan-treats-a-trip) is planned first, with its own energy.
5. A window you have been notified about is kept as announced while it runs, so the power on screen matches what you set.

### Grid advice in detail

- **One advice at a time.** When several days would dip, there is one advice, with its window on or before the first of them whenever one fits there, so one charge lifts them all. A charge counts only as far as the battery keeps it: never above a full battery, and not past a day whose sun reaches your target charge level. Later days are advised once the earlier ones are behind.
- **Before or after the day's driving.** The charge comes before the day's driving when the battery has room for it then. Otherwise it comes after it: in the evening, after the day's last away period, as late as the charging hours allow. When the evening is too short for the whole charge, it runs on into the night, at the highest current so it is done early, until you leave or the sun takes over the next day. A full battery whose day's driving takes it under your minimum is charged that evening, not in the morning. With hours that end in the morning, such as 07:00 to 09:00, and no away period that day, it starts at 09:00, which may be before you drive.
- **A low charge limit.** A charge after the driving has as its charge limit the level the day ends at plus the charge, which can be close to your minimum, lower than some cars let you set. The app does not know your car: set the lowest your car allows.
- **When one charge is not enough.** When no one window can take the whole charge, as the battery has no room for it or the car is not home long enough, the advice is the most one can, and says so when the day still ends more than a point below your minimum. For a day whose driving runs the battery empty, it charges at most what the battery can take before that day's driving, with a charge limit of 100% when it takes all of it, and says when even that is not enough ("Even with it, the battery runs empty today."), adding that the day's driving is more than a full battery holds when it is; its notification then says it is as much as can be charged for that day.
- **No advice when it cannot help.** When the battery is full, or less than a point from it, on that day and the days before it, a grid charge cannot help and there is no advice.

[The plan's rules](design/engine/plan.md#the-grid-advice-which-day) have the full detail.

## Limits to know about

- **The plan is forecast-only.** It uses a weather forecast and the values you enter, not measured data: no smart-meter, inverter or car readings. The more accurate your panel, battery and consumption values, the better the plan.
- **You enter the battery level by hand**, and the times the car is away and your trips: weekly away periods in Settings, the rest on the dashboard. There is no calendar sync and no connection to the car.

## The Android app

The Android app makes the same plan as the desktop app, from the same engine, and everything above about the plan holds for it: the [dashboard's cards](#the-tray-icon-and-the-dashboard), [trips](#trips), [charging hours](#charging-hours), the [charge limit](#setting-the-charge-limit) and [how it plans](#how-it-plans-briefly). [Installing](install.md#android) says how to get it. This part says only where the phone differs. The app is in English and Dutch, in the phone's language (English when the phone's language is another), in the phone's light or dark look, with the phone's 12- or 24-hour clock, and it shows distances in kilometres only.

### Set-up on the phone

Set-up opens by itself the first time, in seven steps: Welcome, Location, Panels, Car, Charger, Away periods and Check; **Next** and **Back** move between them, and **Back** on Welcome closes the app. It does not ask for your language or units, as the phone's are used, and not for the forecast provider: it asks Open-Meteo, the default, and Settings has the other provider and the API keys. Welcome says what leaves your phone, including that the app asks the provider about once an hour while it is closed.

- **Location:** type a place or postcode under **Place or postcode** and choose **Search** (never per keystroke; at most 8 places are shown), or open **Coordinates and time zone** to type the coordinates.
- **Use the phone's location**, on the same step and on the Location page in Settings, fills in the coordinates roughly from where the phone is, as if you typed them. Android asks you for the approximate location on each press until you allow it, or until it stops asking after you refused; you can refuse and search or type instead. A line under the button says what was filled in, or why nothing was. See the [privacy page](privacy.md) for what happens with the location, and the [decisions](design/android/setup.md#place-search) for the details.
- **Panels:** one array, with its number of panels, **Direction**, **Tilt**, **Year placed** and **Power per panel**; panels that face another way are added in Settings, Solar panels, with **Add an array**. There is no **I don't know: use typical values** here.
- **Car** and **Charger** ask what the desktop's set-up asks, each with **I don't know: use typical values**; the charge power at home must be chosen. **Away periods** are the weekly ones, added with **Add period**, each time chosen on Material's time picker.
- **Check the forecast** asks for one forecast with what you entered, so you know it works. If it fails you can still finish: the dashboard asks again when it opens. **Nothing is saved until Finish**, as on the desktop.

### The dashboard on the phone

The dashboard is the home of the app. There is no tray icon: **Settings** (the gear) and **Refresh** are in the top bar, and a pull down the page refreshes too. A tab per day, **Today** first, runs across the top, and you can swipe between the days. The plan is made again when you come back to the app after more than 15 minutes, and at once after a change in Settings.

Each day's page scrolls and holds, in this order, the warnings and the card that asks for notifications (on the day in view), the day card, a trip advice card for each trip, the grid advice, the chart of the expected solar power, the **Car battery** card, the **Trips** card, **Car away** and the footer with the forecast provider's credit and the age of the forecast.

- **Update battery level** on today's Car battery card opens a field that starts empty, so you read the car rather than accept the assumed level: type a whole number from 0 to 100. Until you do, the plan assumes the level and says so.
- **Add** in the **Car away** row marks the car away on the day you are looking at, **All day** or **Part of the day** with the times chosen on Material's time picker (**Keyboard** types them instead); each coming one has **Remove**, with **Undo** in the message after it.
- **Add** in the Trips card's heading enters a trip, and **Change** beside a trip changes it. [Entering a trip](#entering-a-trip) holds, with a few differences: the entry opens over the page, with **Close** and **Save** at the top; its days are chosen on Material's date picker, from today up to 20 days ahead; the distance is in km; and **Not with this car** is ticked in the Trips card, **I can charge at the destination** there or in the entry; a tick in the card is saved at once. **Remove** takes a trip away at once, with **Undo**. **Adjust** on a trip's advice card goes to today and opens the entry of the battery level.

### Settings on the phone

**Settings** (the gear in the top bar) lists the desktop's pages, Solar panels, Location, Car and house, Charger, Forecast, Away and Planning, then **Notifications**, **Battery optimisation** and **Open source licences**. There are no App and About pages: language, look and units follow the phone (see above), and there is no tray icon or start at login to set. The licences row shows the licence of the app and of the libraries it brings, read in the app, without a network. Each page has its own **Save** and stays open after it; **Back** with unsaved changes asks "Discard changes?".

- **Forecast** has **Check connection to** the provider where the desktop has **Test**, and the API keys are masked until you choose **Show**. A server address must start with https://, as the phone connects over https only; an address saved earlier with http:// must be changed before the page can be saved while that provider is chosen. The phone allows no screenshot of the page while it is open. **Wi-Fi only** is a switch that applies at once, without **Save**: the hourly update while the app is closed then waits for Wi-Fi, or another network without a data limit; off, any network will do.
- **Notifications** opens Android's own settings for the app, where you can set its three channels, **Charge windows**, **Battery and trip checks** and **Problems**.
- **Battery optimisation** says whether Android leaves the app out of its battery saving, and opens Android's list of apps. Choose all apps if the list shows only some, find Car charge planner and turn optimisation off for it, so Android does not stop its notices. The wording differs per phone maker.
- A settings file the app cannot use shows "Settings file cannot be used", with the details in English and **Set up again**, which keeps the file aside under another name and starts set-up; a file of a newer version shows "Update the app" and is left as it is.

### Notices on the phone

The notices are the ones the desktop shows, charge windows, grid charges and the [trip notices](#notifications-for-trips), worded for the phone: you tap one instead of clicking it, and a tap opens the dashboard. The battery check's tap, or its **Enter battery level** button, opens the entry of the level. The lead time is in Settings, Planning, as on the desktop. Android asks your permission before the app may show notices; [Installing](install.md#notifications) says how, and how the notices keep coming while the app is closed, which needs the app to ask the forecast provider about once an hour and an alarm that Android may deliver late.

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
