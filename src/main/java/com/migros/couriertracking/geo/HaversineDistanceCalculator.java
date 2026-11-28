package com.migros.couriertracking.geo;

import com.migros.couriertracking.domain.GeoPoint;
import org.springframework.stereotype.Component;

/**
 * Great-circle distance using the Haversine formula (spherical earth model).
 * Accurate to ~0.5% which is more than enough for courier tracking.
 */
@Component
public class HaversineDistanceCalculator implements DistanceCalculator {

    static final double EARTH_RADIUS_METERS = 6_371_000d;

    @Override
    public double distanceInMeters(GeoPoint from, GeoPoint to) {
        double dLat = Math.toRadians(to.lat() - from.lat());
        double dLng = Math.toRadians(to.lng() - from.lng());
        double fromLat = Math.toRadians(from.lat());
        double toLat = Math.toRadians(to.lat());

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(fromLat) * Math.cos(toLat) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }
}
