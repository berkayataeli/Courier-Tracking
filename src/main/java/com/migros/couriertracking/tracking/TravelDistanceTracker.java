package com.migros.couriertracking.tracking;

import com.migros.couriertracking.domain.CourierLocation;
import com.migros.couriertracking.event.CourierLocationListener;
import com.migros.couriertracking.geo.DistanceCalculator;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Accumulates the total distance travelled by each courier by summing the distance
 * between consecutive location samples.
 */
@Component
public class TravelDistanceTracker implements CourierLocationListener {

    private final DistanceCalculator distanceCalculator;
    private final Map<String, TravelState> travelStates = new ConcurrentHashMap<>();

    public TravelDistanceTracker(DistanceCalculator distanceCalculator) {
        this.distanceCalculator = distanceCalculator;
    }

    @Override
    public void onLocation(CourierLocation location) {
        travelStates.merge(location.courierId(), new TravelState(location, 0d),
                (previous, ignored) -> new TravelState(location, previous.totalMeters()
                        + distanceCalculator.distanceInMeters(previous.lastLocation().point(), location.point())));
    }

    /**
     * @return total travelled distance in meters, or empty if the courier has never been seen
     */
    public Optional<Double> getTotalTravelDistance(String courierId) {
        return Optional.ofNullable(travelStates.get(courierId)).map(TravelState::totalMeters);
    }

    private record TravelState(CourierLocation lastLocation, double totalMeters) {
    }
}
