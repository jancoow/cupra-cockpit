# Cupra Cockpit: the driving page

Technical notes. Features, installation and support are in the [main readme](../../.github/README.md).

## The kW figure

This is the car's own momentary electric consumption. The dashboard asks for it four times per second, with a read every second when
nothing comes. Without a fresh value there is no kW figure. The kWh of a trip always come from the trip computer.

## Rules

- The parking and camera screen of the car always comes first: `GiveWay` hides the dashboard for every new view request.
- A request to the car follows only from a tap, once. Reading never sends anything.
- One failure switches off this module, not HMI+.
- `CanReader` opens the memory of a factory process read-only and only for the exact builds it knows.

## Files on the car

In `/vw/moi3-hmi-trips`: `layout`, `settings`, `prices`, `theme` and the trips. In `/vw/moi3-hmi-observations`: a small log about the Android Auto picture. The trip
recorder copies them to a USB stick that has a folder `HMI+ Trips`. They contain routes: do not publish them.

## Build

```sh
JAVAC=/path/to/javac ./build.sh HMI_DIR MAIN_JAR DSI_JAR OSGI_JAR TRIP_JAR OUTPUT
```

`HMI_DIR` is `HMI+/system/hmi` of a release package; the factory jars come from your own head unit and are not included. The script
compiles for Java 8, runs all tests, checks the module with the HMI+ loader and writes `OUTPUT/modules/dashboard.jar`. The classes in
`preview` draw the pages to PNG files without a car.

## Keeping up with HMI+

`main` is an exact copy of the original repository. The branch `dashboard` holds this module and changes no HMI+ source. Only the
readme in `.github` and the issue form are its own. For a new HMI+ release: update `main`, merge it into `dashboard`, build against the new release package, run the
tests, try it in a car, and only then publish.
