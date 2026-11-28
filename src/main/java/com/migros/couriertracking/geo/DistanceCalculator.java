package com.migros.couriertracking.geo;

import com.migros.couriertracking.domain.GeoPoint;

/**
 * Strategy pattern: the algorithm used to measure the distance between two
 * coordinates is pluggable (Haversine, Vincenty, equirectangular approximation...).
 */
public interface DistanceCalculator {

    /**
     * @return distance between the two points in meters
     */
    double distanceInMeters(GeoPoint from, GeoPoint to);
}
