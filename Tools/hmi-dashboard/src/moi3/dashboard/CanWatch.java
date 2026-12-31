package moi3.dashboard;

/** Hands the power of the climate system to the trip recorder. HMI thread, once per second; the reading has its own thread. */
final class CanWatch {
    private CanWatch(){}
    /** wanted: the dashboard is open. A trip that is being recorded wants the value too. */
    static void tick(boolean wanted) {
        if(!wanted&&moi3.trip.TripFeed.snapshot().isEmpty())return;
        CanReader.need();Double watts=CanReader.climateWatts();moi3.trip.TripFeed.climate(watts==null?Double.NaN:watts);
    }
}
