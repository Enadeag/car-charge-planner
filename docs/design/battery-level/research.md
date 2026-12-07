# Research: the battery level with less hand work

Research for #422, dated 2026-12-07. Nothing is built. The question: what is the cheapest way to make the battery level need less hand work? Words such as *battery level*, *assumed battery level* and *battery check* are defined in `CONTEXT.md`.

Home Assistant is out of scope: ADR 0006 keeps it an optional integration, never a basis or a fallback.

## How the level works today

- The owner types a whole percentage. The engine stores it with the moment it was entered, in `battery.json` (`BatteryFile`, `BatteryReading`: `levelPct` and `enteredAt`).
- Every plan starts from the stored level **as the level now**, however old it is (`Engine.planned`: the reading's level goes to `Planner.planWithDepartures` as "the battery level now"). The `enteredAt` moment is only used by the battery check, which skips a departure when a level was entered on the day it asks ([engine/rounds-and-notices.md](../engine/rounds-and-notices.md#notices)).
- Without any entry the plan starts from an assumed 50 % and says so (`Engine.ASSUMED_BATTERY_PCT`).
- So a level typed on Monday is still Monday's level on Thursday. The plan in between has charged and driven the car several times in its own projection, but the next round forgets that and starts from Monday's number again.

## Option 1: carry the level forward with the plan

**What it gives.** Between two entries the app would start each plan from the level the previous plan expected for this moment, instead of from the last entry unchanged. No device, account or network is involved, and it works the same on the desktop and on Android.

**How the engine would do it.** The planner already projects the level day by day "assuming the owner follows the plan" ([plan.md](../engine/plan.md#a-days-levels); `Planner.planWithDepartures`). It takes the daily distance off at the end of each day (today only the share of the day still ahead), takes a drive's energy off at its departure, and adds each solar window's and grid charge's energy through the charger's efficiency and the usable battery size. Two ways to carry the level:

- *Replay:* plan again from the entry moment to now, with the forecast that was used then. The forecast cache keeps only the last forecast per provider (`ForecastCache`), so the past hours may no longer be there; whether providers keep the hours before now in their answer was not checked.
- *Keep the projection:* each round stores the level its plan expects at a few moments ahead (for example each hour of today and tomorrow), and the next round reads the level for "now" from it. This needs one small new file or a field beside `battery.json`, and no change to the planner.

**How the error grows.** The projection is only as good as three guesses, and they add up:

- *Driving.* The plan uses one daily distance for every day. With the usual numbers of a 60 kWh battery, 17 kWh per 100 km and 40 km a day, a day's driving is about 11 points. A day driven twice as far, or not at all, is 11 points off, and nothing in the app notices.
- *Whether the owner charged.* The projection assumes every window was taken. A window missed because the car was not plugged in, or the car's limit was set lower, makes the level too high by everything that window would have charged: often 10 to 30 points in one day. This is the largest risk, and it errs on the dangerous side (the app thinks the battery is fuller than it is).
- *The sun.* A solar window charges the forecast surplus, not the real one. A cloudier day than forecast gives less.

Random day-to-day differences partly cancel, but a missed window or a habit of driving more than the daily distance only adds up. A fair reading: one day carries well, two days is about the limit, and after that the number is a guess. These figures are worked out from the engine's model, not measured on a real car.

**How to show it is an estimate.** `CONTEXT.md` already tells us to avoid "estimated level" for the assumed level, so this needs its own term, such as *projected battery level*. The dashboard would show it with "about" and since when ("about 62 %, projected since Monday 18:00"), with the same **Update** button. It would stop projecting after a set time (for example 48 hours) and fall back to asking. The battery check would treat a projected level as not entered, so a tight departure still asks.

**Cost.** None.
**Risk.** Technical: low, the model exists. Legal and privacy: none, nothing leaves the device. Maintenance: low. Product risk: a confident wrong number. It must never read as a measured level, and a missed charge makes it too high.
**Effort.** Small to medium: one stored projection, one new term, the dashboard's wording in both apps, the battery check's rule, tests.

## Option 2: the charger reports it

**What it gives.** Most wallboxes measure the energy they deliver. That replaces the plan's guess of what a window charged with a measured number, which removes the "did the owner charge" risk of option 1. Driving still has to be guessed. Very few home chargers report the car's own battery level.

**The car's level over a cable.** On a normal AC charge the car and the wallbox talk only through the control pilot signal of IEC 61851, which carries the allowed current and the plug state, not the battery level. The level travels over ISO 15118 (or DIN 70121), which DC chargers use; in ISO 15118-2 and DIN 70121 it is only sent during a DC session, and only ISO 15118-20 can send it during an AC charge ([WARP charger: ISO 15118 details](https://docs.warp-charger.com/en/docs/tutorials/iso15118_details)). One wallbox maker reads it by opening a short "DC" session that ends before any power flows, then charging over AC ([same page](https://docs.warp-charger.com/en/docs/tutorials/iso15118_details)); that is one vendor's trick, not something to count on. How many cars and home wallboxes support ISO 15118-20 AC today was not found.

**OCPP.** OCPP is the protocol between a charger and a charging management system; 1.6 (2015) is still common, 2.0.1 (2020) adds ISO 15118 support and 2.1 (2025) adds ISO 15118-20 ([Open Charge Alliance](https://www.openchargealliance.org/protocols/open-charge-point-protocol/)). OCPP 1.6 does not carry ISO 15118 messages itself ([OCA note on ISO 15118 with OCPP 1.6](https://openchargealliance.org/wp-content/uploads/2023/11/ocpp_1_6_ISO_15118_v10.pdf)). Its meter values include an `SoC` measurand ([Microchip OCPP 1.6 reference](https://onlinedocs.microchip.com/oxy/GUID-E86BE3A2-EA6C-4470-909F-DDDE5C698911-en-US-1/GUID-8303F38E-BEBD-44FD-957E-E23134B92DD4.html)), but a charger can only fill it when the car told it. To use OCPP the app would have to be the charger's backend, a server the charger connects to. Not verified across makers, but a charger normally has one backend address, so the owner would give up the maker's own cloud or their energy supplier's.

**Common wallboxes in Europe** (a sample, not complete):

| Charger | Route | Energy delivered | Car's level |
| --- | --- | --- | --- |
| go-e | Local HTTP API v2 and MQTT, or the cloud API ([go-e API v2](https://github.com/goecharger/go-eCharger-API-v2)) | Yes: `wh` since the car was connected, `eto` in total; `car` gives the charging state | No such key in the API key list |
| Easee | Cloud API: a sign-in with the account, or OAuth 2.0 with a device flow for partners ([Easee developers](https://developer.easee.com/)) | Charge sessions, limited to 10 requests per hour on those endpoints | Not found |
| Zaptec | Cloud API with the owner's account; third parties must use Zaptec's onboarding flow and must not store passwords; 10 requests a second per account ([Zaptec fair use](https://docs.zaptec.com/docs/api-fair-use-policy)) | Not checked in the API reference | Not found |
| WARP (Tinkerforge) | Local API (not checked in detail) | Not checked | Only by the DC trick above; the page names the WARP4 Charger |

Others (Alfen, KEBA, Wallbox, Tesla Wall Connector) were not checked for this report.

**Cost.** None for local APIs; cloud APIs are free to the owner but each has its own terms and limits.
**Risk.** Technical: medium, a different API per maker, cloud APIs change. Legal: low for documented APIs; Zaptec forbids undocumented calls. Privacy: local APIs keep everything at home; a cloud API means the app talks to the maker with the owner's token, which the privacy page must name. Maintenance: one integration per maker, each **Untested** until an owner confirms it (ADR 0006).
**Effort.** Medium per charger, and it sits after the shared integration core (#11) and the abilities (#12) in ADR 0006's order. It does not give the level by itself; it only makes option 1 more accurate.

## Option 3: the car maker's official route

**What it gives.** The car's own level, read through a route the maker allows (ADR 0006's table, researched in October 2026). This is the only option that knows about driving.

**Per route, rechecked on 2026-12-07 where possible:**

- **Škoda:** an API key the owner makes in the MyŠkoda app; free, 20 requests an hour per car, personal use only (ADR 0006, [evcc](https://docs.evcc.io/en/vehicles/skoda-myskoda-public-api)). Not reconfirmed: `go.skoda.eu/api-keys` now redirects to a general MyŠkoda app page that does not mention the API, and evcc's page states neither the limit nor the terms.
- **BMW, Mini (CarData):** the owner makes a client id in the CarData portal and signs in with a device flow; the REST API allows 50 requests a day per account and one streaming connection per account ([evcc: BMW CarData](https://docs.evcc.io/en/vehicles/bmw-cardata)). BMW's own documentation page did not render for this research, so the limits rest on evcc.
- **Hyundai/Kia, Volvo, Polestar, Ford:** each needs a developer app of the owner's own; Volvo asks to sign in again every 7 days (ADR 0006). Not rechecked.
- **Tesla (Fleet API):** a payment method is required and an app without one is disabled; individual developers get a $10 discount a month; commands cost about $0.001 each; 60 data requests a minute per car ([Tesla: billing and limits](https://developer.tesla.com/docs/fleet-api/billing-and-limits)). A key on a domain of the owner's own is also needed (ADR 0006; not rechecked).
- **Volkswagen, Audi, Cupra, Mercedes, Stellantis, Renault, Toyota and others:** no usable official route (ADR 0006).

**Aggregators:**

- **Smartcar:** a free plan for one connected car, one application, limited signals, aimed at "individuals exploring" the API; paid plans from $1.99 per car per month ([Smartcar pricing](https://smartcar.com/pricing)). The client secret must stay on a server and token exchanges should not be made in the app ([Smartcar dashboard configuration](https://smartcar.com/docs/connect/dashboard-config), [iOS tutorial](https://smartcar.com/docs/getting-started/tutorials/ios)). So each owner would need their own Smartcar account and application, or the project would need a server, which it does not have. The per-car v2.0 sign-in flow is to be retired by the end of 2026 in favour of application-level tokens ([Smartcar: auth code exchange](https://smartcar.com/docs/api-reference/authorization/auth-code-exchange)); the effect on a one-car owner account was not checked.
- **High Mobility:** no platform fee, but a €99 monthly minimum, and live data needs registered company details, a privacy policy and terms ([High Mobility pricing](https://www.high-mobility.com/pricing)). Not for a free app.
- **Enode:** no public prices; the sales form asks for a company name ([Enode pricing](https://enode.com/pricing)). Business to business.

**What the privacy page would have to say.** Today it says the battery level never leaves the computer or phone ([privacy.md](../../privacy.md)). With a car route it would add, per route: which host the app contacts (the maker's or the aggregator's), what it sends (the owner's key or token) and receives (the level, and whatever else the API returns, often position and mileage), how often, where the key is kept (the system keychain, as for API keys now), and that the maker's own privacy terms apply to that data.

**Cost.** Free for Škoda and BMW; Tesla needs a card; aggregators need an account per owner or a business contract.
**Risk.** Technical: medium; each route has its own sign-in and tight limits (50 a day for BMW), and makers change them. Legal: the routes are allowed for personal use; "personal use only" fits an app the owner runs for their own car. Privacy: the first data that leaves the device about the car itself. Maintenance: high for one person; each route needs an owner of that car to test it, and none of the routes was ever tried (ADR 0006).
**Effort.** Large for the first one (it brings the shared core #11 and abilities #12), medium for each one after it. It helps only owners of those few brands.

## Option 4: Android, without an account

**What the phone can know.**

- **Android Auto.** The Car App Library has `CarInfo.addEnergyLevelListener`, whose `EnergyLevel` gives the battery percentage and the range; on Android Auto it needs the permission `com.google.android.gms.permission.CAR_FUEL` ([Car hardware APIs](https://developer.android.com/training/cars/apps/library/car-hardware-api), [EnergyLevel](https://developer.android.com/reference/androidx/car/app/hardware/info/EnergyLevel)). The docs say not to assume the data is always there. It only works while the phone is connected to the car and the app's car screen is running.
- **Which apps may use it.** Only a car app (a `CarAppService` built with the Car App Library) can ask, and Android Auto only runs apps in the supported categories: media, communication, navigation, point of interest (which names parking, charging and fuel apps), IoT, weather and games ([Android for Cars](https://developer.android.com/training/cars)). A charge planner is none of these. The closest is point of interest, which is about finding places such as charging stations; whether Google's review would accept a planner there is not known. Every car app is reviewed against the car app quality guidelines before it is listed ([car app quality](https://developer.android.com/docs/quality-guidelines/car-app-quality)).
- **Android Automotive OS** gives the same data with `android.car.permission.CAR_ENERGY`, but that is an app installed in the car, not on the phone, which the issue excludes.
- **The car maker's app.** These apps offer no public way for another app to read their data. Reading their notifications or screen would be fragile and is the same kind of unofficial route ADR 0006 rules out.
- **Health Connect** is for health and fitness data only (activity, body, sleep, vitals and so on); it has no data type for a car ([Health Connect data types](https://developer.android.com/health-and-fitness/guides/health-connect/plan/data-types)).

**Cost.** None in money.
**Risk.** Technical: the level is only read while the car is connected, so it would arrive after a drive, not after a charge at home, when it matters most; not every car sends it, and this was not measured. Legal: the category rule may keep the app off Android Auto. Privacy: low, it stays on the phone. Maintenance: a second user interface for the car screen, and a review by Google on every update of it.
**Effort.** Large for an uncertain gain, on Android only.

## Comparison

| | 1. Carry forward | 2. Charger | 3. Car route | 4. Android Auto |
| --- | --- | --- | --- | --- |
| Gives | A projected level, for 1 to 2 days | Energy delivered; the car's level almost never | The car's real level | The car's level, only while connected |
| Who gains | Every owner, both apps | Owners of a supported charger | Owners of Škoda, BMW, Mini, a few more | Android Auto users, if Google accepts the app |
| Cost | None | None to low | Free to paid; aggregators not fit | None |
| Technical risk | Low | Medium | Medium to high | High |
| Legal or policy risk | None | Low | Low (personal use) | Category rule |
| Privacy change | None | None locally; a host per cloud API | New: data leaves the device | None |
| Maintenance | Low | One integration per maker | High, needs owners to test | A second interface, Google review |
| Effort | Small to medium | Medium each, after #11 and #12 | Large first, then medium | Large |

## Recommendation

**Build option 1: carry the entered level forward with the plan, shown as a projected level for at most about 48 hours.** It is the only option that helps every owner on both apps at once, costs nothing, sends nothing anywhere, and builds on a projection the engine already makes. It also fixes a real flaw: today a level entered days ago is planned with as if it were the level now.

It does not remove the hand entry, it makes the entry needed less often. Options 2 and 3 stay on ADR 0006's road: a charger's measured energy can later replace the plan's guess of what a window charged, and a car route can later replace the projection with the real level. Option 4 is not worth pursuing while a planner fits no Android Auto category.

## What a follow-up issue would contain

- **Goal:** between two entries, plan from the level the previous plan expected for now, not from the old entry.
- **New term** in `CONTEXT.md`: *projected battery level*, distinct from the assumed and the entered level.
- **Engine:** keep the expected level at moments ahead after each round (a small file or a field beside `battery.json`, with a version); read the level for now from it; fall back to the entered level when there is none, and to asking after the limit. Decide the limit (48 hours is a start) and whether the projection may raise the level above the last entry (a missed window makes that the risky direction; a cautious choice is to count driving but only charging the owner was told about, or none).
- **Battery check:** a projected level counts as not entered, so a tight departure still asks.
- **Both dashboards:** "about 62 %, projected since Monday 18:00" with the **Update** button; the guide and the Android guide say what it means.
- **Tests:** the level after one day of driving and a taken window; the fall-back after the limit; a new entry replacing the projection; the battery check with a projected level.
- **Not in scope:** chargers, car routes and Android Auto.

## Not confirmed

- Škoda's limit of 20 requests an hour and its "personal use only" term: only in ADR 0006 and the evcc page, which no longer states them; Škoda's own page did not show them.
- BMW CarData's 50 requests a day: from evcc; BMW's own documentation did not render.
- Whether forecast providers return the hours before now (matters only for the replay way of option 1).
- How many cars send their battery level to Android Auto, and whether a planner would pass Google's category review.
- How many cars and home wallboxes support ISO 15118-20 on AC.
- Whether OCPP chargers can talk to two backends at once (per maker).
- The error figures in option 1 are worked out from the model with example numbers, not measured.
