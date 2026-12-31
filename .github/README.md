# Cupra Cockpit

**An unofficial add-on for [HMI+](https://github.com/jilleb/lg-moi3-hmi-plus).** It adds a full-screen driving page to the infotainment
screen of your car: live power, trips in real kWh and litres, climate, and Android Auto in the middle of it.

I made it because I wanted my Formentor to show what it is really doing. It runs on the car's own screen, without a phone app or an OBD
adapter.

![Accelerating, cruising and recovering](../images/dashboard/driving.gif)

*The pictures on this page are drawn on a computer with example values. The Android Auto screen in them is an example too.*

> [!WARNING]
> **This is a beta and you use it at your own risk.** It changes the software of your car. I have tried it on one car: a Cupra Formentor
> e-Hybrid with firmware H42.325.153 (1988). See [No responsibility](#no-responsibility).

[How it fits in](#a-separate-app-not-a-replacement) · [Features](#features) · [Install](#install) · [Update](#update) · [Remove](#remove) · [Problems](#problems) · [Credits](#credits-and-licence)

## A separate app, not a replacement

Cupra Cockpit runs as its own app next to everything your car already has. **The rest of the system stays usable as before.**

- You open it from the main menu, and **Close** takes you back to the normal Home screen
- Navigation, radio, phone, climate, car settings and the HMI+ features stay where they are
- The parking and reversing camera is meant to come first: Cockpit steps aside when the car wants to show it
- It opens by itself when the car starts only if you turn that on in Settings
- If Cockpit runs into an error, it is made to switch itself off and leave the rest running

## Features

### Driving
- Speed, gear, engine speed, pedals and G-force
- Live electric power in kW, as the car reports it: blue when you use it, green when you recover it
- Climate, seat heating, recirculation, driving profile and E-mode or hybrid, each with one tap
- Power used by the heating and air conditioning

### Side views
Swipe the left or right side for another subject. The page remembers your choice.

- **Driving:** speed, gear, range, G-force
- **Battery:** charge, electric range, energy, 12 V, charging
- **Engine:** oil, coolant and gearbox temperature, range on petrol, tank
- **Trip:** distance, time, consumption, cost
- **Music:** the current song with its cover
- **Empty:** only the climate buttons

![The side views](../images/dashboard/views.gif)

### Android Auto
- Android Auto inside the page, with touch, or only its map
- Enlarge it and keep just the climate and driving modes beside it

![Switching to Android Auto and enlarging it](../images/dashboard/android-auto.gif)

### Trips
- kWh and litres of every trip, from the car's own trip computer
- What a trip costs, with your own prices for electricity and petrol. This is an estimate, without charging losses
- Graphs, and the route on a map, coloured by electric and petrol or by another reading
- Start and end town. Trips under one kilometre are not listed
- Automatic copies on a USB stick, if you want them

![Trip graph](../images/dashboard/trips-graph.png)
![Trip route](../images/dashboard/trips-map.png)

### When you switch off
- A summary of the trip: distance, time, average speed, kWh, litres and cost
- When the car will be charged, and a button to charge now instead

![Trip summary](../images/dashboard/goodbye.png)

### Looks and themes
- Three looks: **Sport**, **Modern** and **Zen**
- Seven colour themes: Copper, Calm, Classic, Red, Day, Night and Graphite
- Its own buttons in the main menu and the bottom bar, and it can open together with the car
- English and Dutch, following the language of the car

![Looks and themes](../images/dashboard/looks.gif)

![Settings](../images/dashboard/settings.png)

### What works so far

| Seen working in the car | Only tested on a computer |
| --- | --- |
| The driving page, live kW, climate, driving modes, Android Auto, side views, trips with kWh and litres, looks and themes, menu buttons | Towns of a trip, the engine view, outside temperature, the next charge and Charge now |

Not every car sends every value. A missing value is hidden or shown as `-`. Voltage, current and health of the high-voltage battery are
not available on my car.

## Install

You install HMI+ first, and then add two files.

**You need**
- A SEAT or CUPRA that HMI+ supports. **Not for Volkswagen, Škoda or Audi.**
- **HMI+ v1.3**, installed and working. Follow the [HMI+ instructions](https://github.com/jilleb/lg-moi3-hmi-plus#installation), and use it
  for a day before you add anything.
- The USB stick with the complete HMI+ v1.3 package on it.

**Steps**
1. Download `cupra-cockpit-beta.zip` from [Releases](https://github.com/jancoow/cupra-cockpit/releases). The release notes say which HMI+ version it is built for.
2. Extract it to the root of the HMI+ stick and let it merge with the folder `HMI+`. You should now have:

   ```
   HMI+/modules/dashboard.jar
   HMI+/modules/trip-log.jar
   ```

3. Optional: make a folder `HMI+ Trips` in the root of the stick to get copies of your trips.
4. Park with the engine off, disconnect your phone and insert the stick.
5. Open **System settings > HMI+ > Updates & information > Check USB update**. It should say that `dashboard` and `trip-log` are added.
6. Choose **Install**, wait until the unit restarts, and give it two minutes.
7. Open **Cockpit** in the main menu.

**First check, while parked:** open Android Auto in Cockpit and select reverse. The camera must appear at once. If it does not, roll back
and report it here.

## Update

- **New Cupra Cockpit:** replace the two files on the stick and repeat steps 4 to 6.
- **New HMI+:** first check here whether there is a Cupra Cockpit for that version. HMI+ keeps the add-on when it updates, and stops before
  it changes the car if it finds that the add-on does not fit.

## Remove

- **One step back:** **HMI+ > Updates & information > Roll back HMI+** brings back what you had before the last installation.
- **Everything:** follow the [HMI+ uninstall steps](https://github.com/jilleb/lg-moi3-hmi-plus#uninstalling), and install HMI+ again without
  the two files. Installing HMI+ over it is not enough, because HMI+ keeps add-ons.

## Problems

| What goes wrong | Where to go |
| --- | --- |
| Something in Cupra Cockpit: the driving page, the trips, the trip summary | [Report it here](https://github.com/jancoow/cupra-cockpit/issues) |
| HMI+ itself: installing it, its tiles, its settings, or anything that also happens **without** Cupra Cockpit | [The HMI+ repository](https://github.com/jilleb/lg-moi3-hmi-plus/issues) |

Not sure? Remove Cupra Cockpit and try again. If the problem stays, it belongs with HMI+. Please do not ask the makers of HMI+ for help with
this add-on: they did not make it.

Mention your car, its firmware and your HMI+ version. **Do not post your trip files**, because they show where you drive.

## No responsibility

You install this at your own risk. It comes as it is, without any warranty. I am not responsible for a broken screen, a broken car, lost
data, a lost warranty, repair costs or anything else that follows from using it. If you are not comfortable with that, do not install it.

Set it up while parked, and keep your eyes on the road.

## Credits and licence

- **[HMI+](https://github.com/jilleb/lg-moi3-hmi-plus) is made by [jilleb](https://github.com/jilleb) and contributors.** Without it, this
  add-on would not exist. If you like it, support the original.
- This is a fork of that repository, and its [licence](../LICENSE.MD) applies: free, non-commercial, and published on GitHub only.
  Copyright (c) 2026 jilleb for HMI+.
- Not made, approved or supported by HMI+, SEAT or CUPRA. Their names and trademarks belong to their owners.

For developers: [the driving page](../Tools/hmi-dashboard/README.md) and [the trip recorder](../Tools/hmi-trip/README.md).
