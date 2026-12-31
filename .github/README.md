# Cupra Cockpit

**Shows what your car is really doing, in a Cupra-style dashboard.**

Live power, trips in real kWh and litres, climate and Android Auto, together on one full screen. It runs on the car's own display, without
a phone app or an OBD adapter.

Cupra Cockpit is an unofficial add-on for [HMI+](https://github.com/jilleb/lg-moi3-hmi-plus).

![Accelerating, cruising and recovering](../images/dashboard/driving.gif)

> [!WARNING]
> **This is a beta and you use it at your own risk.** It changes the software of your car. I have tried it on one car: a Cupra Formentor
> e-Hybrid with firmware H42.325.153 (1988). See [No responsibility](#no-responsibility).

[How it fits in](#a-separate-app-not-a-replacement) · [Features](#features) · [Install](#install) · [Update](#update) · [Remove](#remove) · [Problems and ideas](#problems-and-ideas) · [Credits](#credits-and-licence)

## A separate app, not a replacement

Cupra Cockpit runs as its own app next to everything your car already has. **The rest of the system stays usable as before.**

- You open it from the main menu, and **Close** takes you back to the normal Home screen
- Navigation, radio, phone, climate, car settings and the HMI+ features stay where they are
- Cockpit steps aside when the car shows the parking camera
- It opens by itself when the car starts only if you turn that on in Settings
- If Cockpit runs into an error, it is made to switch itself off and leave the rest running

## Features

### Driving
- Speed, gear, engine speed, pedals and G-force
- Live electric power in kW, as the car reports it: blue when you use it, green when you recover it
- Climate, seat heating, recirculation, driving profile and E-mode or hybrid, each with one tap
- Each temperature shows whether that side is being heated or cooled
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
- Start and end town. A stop of less than ten minutes belongs to the same trip, and trips under one kilometre are not listed
- Automatic copies on a USB stick, if you want them

![Trip graph](../images/dashboard/trips-graph.png)
![Trip route](../images/dashboard/trips-map.png)

### When you switch off
- A summary of the trip: distance, time, average speed, kWh, litres and cost
- When the car will be charged, and buttons to charge now or on the timer when the car offers that

![Trip summary](../images/dashboard/goodbye.png)

### Looks and themes
- Three looks: **Sport**, **Modern** and **Zen**
- Seven colour themes: Copper, Calm, Classic, Red, Day, Night and Graphite
- Its own buttons in the main menu and the bottom bar, and it can open together with the car
- English and Dutch, following the language of the car

![Looks and themes](../images/dashboard/looks.gif)

![Settings](../images/dashboard/settings.png)

Not every car sends every value. A missing value is hidden or shown as `-`.

## Install

There are two downloads on the [releases page](https://github.com/jancoow/cupra-cockpit/releases):

| Download | For whom |
| --- | --- |
| **`cupra-cockpit-complete-usb.zip`** | You do not have HMI+ yet, or want everything on one stick. HMI+ v1.3 and Cupra Cockpit together |
| **`cupra-cockpit-addon.zip`** | You already have HMI+ v1.3. Only the two files of Cupra Cockpit |

For a SEAT or CUPRA that [HMI+ supports](https://github.com/jilleb/lg-moi3-hmi-plus#readme). **Not for Volkswagen, Škoda or Audi.** Park with the
engine off, disconnect your phone and keep the infotainment on until it is done.

### Complete USB package

1. Extract the zip to the root of an empty **FAT32** USB stick. `Data`, `Meta`, `fix_hw_partnumber.sh` and `HMI+` should sit side by side.
2. Insert the stick, hold **MENU** and select **Software update/versions**. Follow the prompts. If you already have HMI+, use step 3 of the
   add-on below instead.
3. Leave the stick in until the installation is finished. `HMI+/result.txt` on the stick says whether it worked.
4. Let the infotainment restart once, or restart it yourself, and give it two minutes.
5. Open **Cockpit** in the main menu.

### Add-on only

1. Take the stick with the complete HMI+ v1.3 package.
2. Extract the zip to its root and let it merge with the folder `HMI+`. You should now have `HMI+/modules/dashboard.jar` and
   `HMI+/modules/trip-log.jar`.
3. Insert the stick and open **System settings > HMI+ > Updates & information > Check USB update**. It should say that `dashboard` and
   `trip-log` are added.
4. Choose **Install**, wait until the unit restarts, and give it two minutes.
5. Open **Cockpit** in the main menu.

**Copies of your trips:** make a folder `HMI+ Trips` in the root of the stick, if you want them. Small log files for finding problems are
copied along with them. Without that folder everything stays in the car, and nothing is sent over the internet.

## Update

- **New Cupra Cockpit:** put the new add-on on your stick and follow the steps for the add-on.
- **New HMI+:** first check here whether there is a Cupra Cockpit for that version. HMI+ keeps the add-on when it updates, and stops before
  it changes the car if it finds that the add-on does not fit.

## Remove

- **One step back:** **HMI+ > Updates & information > Roll back HMI+** brings back what you had before the last installation.
- **Everything:** follow the [HMI+ uninstall steps](https://github.com/jilleb/lg-moi3-hmi-plus#uninstalling), and install HMI+ again without
  the two files. Installing HMI+ over it is not enough, because HMI+ keeps add-ons.

## Problems and ideas

| What | Where to go |
| --- | --- |
| Something in Cupra Cockpit: the driving page, the trips, the trip summary | [Bug report](https://github.com/jancoow/cupra-cockpit/issues/new?template=1-bug.yml) |
| An idea for Cupra Cockpit | [Feature request](https://github.com/jancoow/cupra-cockpit/issues/new?template=2-feature.yml) |
| It works in your car, or not | [Tell others](https://github.com/jancoow/cupra-cockpit/issues/new?template=3-car.yml) |
| HMI+ itself: installing it, its tiles, its settings, or anything that also happens **without** Cupra Cockpit | [The HMI+ repository](https://github.com/jilleb/lg-moi3-hmi-plus/issues) |

Not sure? Remove Cupra Cockpit and try again. If the problem stays, it belongs with HMI+. Please do not ask the makers of HMI+ for help with
this add-on: they did not make it.

The forms ask for your car, year and versions. **Do not post your trip files**, because they show where you drive.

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
