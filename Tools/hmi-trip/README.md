# Trip log

A read-only HMI+ module that records trips once per second and adds up the energy they used.

**Status:** runs in a Cupra Formentor e-Hybrid with firmware H42.325.153. Distance, route, kWh and litres have been recorded there.

## Where the energy use comes from

The live consumption channels stayed empty on the tested car, and `TileFeed` can hold on to an old value for hours. `DirectCar` therefore
reads the factory interfaces itself, and `BoardMeter` takes the use from the three trip memories of the car's board computer: distance
times average consumption, compared with the start of the trip. The car's figure is probably use minus recovery.

## What it records

One row per second in `/vw/moi3-hmi-trips/trip-<start>.tsv`; a `.properties` file next to it holds the totals. A trip starts when the car
moves and ends after 10 minutes at a standstill, or when the head unit shuts down. The first row names the columns:

| Columns | Meaning |
| --- | --- |
| `speed_kmh`, `rpm`, `gear`, `throttle_pct`, `brake_bar`, `torque_nm`, `braking`, `accel_*_g` | Driving |
| `from`, `to` (in the properties) | Town of departure and arrival, from the car's navigation |
| `lat`, `lon` | Position, only when the car marks it valid |
| `used_kwh`, `used_l` | Use since the start of the trip, from the board computer |
| `soc_pct`, `volt_12`, `battery_kwh`, `fuel_l`, `oil_c`, `coolant_c`, `gearbox_c` | State of the car |
| `limit_kmh`, `signs` | Recognised speed limit, and every sign as `sign:value:extra` |
| `flow_*` | Engine, motor and air conditioning: 1 active, 0 not |
| `power_kw`, `fuel_lph`, `elec_*`, `fuel_raw`, `fuel_unit`, `alt_*`, `comfort*`, `avg_*`, `recovered_raw`, `can` | Other sources for comparison, unconverted where the name says so |

An unavailable reading stays blank and never counts as zero. `coverage_*` in the properties gives the share of the trip that had data.
`TripFeed.snapshot()` provides the running totals to other modules.

## Still to verify on a car

- Recovered energy, traffic signs and the towns of a trip: no values seen yet.
- Whether the totals agree with the car's own trip display.

## Storage and privacy

Trips contain routes. They stay on the head unit unless a USB stick has a folder named `HMI+ Trips` in its root. New trips are then copied there within about 15 seconds, together with any Data Monitor observation files. The module never deletes files from the stick.

Rows are written every 30 seconds. The oldest trips are removed above 100 MB, and recording stops below 200 MB of free space. A file named `DISABLE` in `/vw/moi3-hmi-trips` turns the module off at the next start.

## Build and install

`build.sh` compiles the module, runs the tests and checks discovery with the released modules. See the [build guide](../../BUILD.md) for the input files.

To install, copy `trip-log.jar` to `HMI+/modules/` on a complete HMI+ USB package and run the installation or update.
