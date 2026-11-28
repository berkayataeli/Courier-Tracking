package com.migros.couriertracking.tracking;

import com.migros.couriertracking.domain.CourierLocation;
import com.migros.couriertracking.geo.HaversineDistanceCalculator;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class TravelDistanceTrackerTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    private final TravelDistanceTracker tracker = new TravelDistanceTracker(new HaversineDistanceCalculator());

    @Test
    void unknownCourierHasNoDistance() {
        assertThat(tracker.getTotalTravelDistance("nobody")).isEmpty();
    }

    @Test
    void singleLocationIsZeroDistance() {
        tracker.onLocation(new CourierLocation("c1", T0, 41.0, 29.0));
        assertThat(tracker.getTotalTravelDistance("c1")).contains(0d);
    }

    @Test
    void sumsDistanceBetweenConsecutiveLocations() {
        tracker.onLocation(new CourierLocation("c1", T0, 41.000, 29.0));
        tracker.onLocation(new CourierLocation("c1", T0.plusSeconds(10), 41.001, 29.0));
        tracker.onLocation(new CourierLocation("c1", T0.plusSeconds(20), 41.000, 29.0));

        // there and back: 2 x ~111.19 m
        assertThat(tracker.getTotalTravelDistance("c1")).hasValueSatisfying(
                d -> assertThat(d).isCloseTo(222.39, within(0.2)));
    }

    @Test
    void couriersAreTrackedIndependently() {
        tracker.onLocation(new CourierLocation("c1", T0, 41.000, 29.0));
        tracker.onLocation(new CourierLocation("c1", T0.plusSeconds(10), 41.001, 29.0));
        tracker.onLocation(new CourierLocation("c2", T0, 41.000, 29.0));

        assertThat(tracker.getTotalTravelDistance("c1").orElseThrow()).isGreaterThan(100);
        assertThat(tracker.getTotalTravelDistance("c2")).contains(0d);
    }
}
