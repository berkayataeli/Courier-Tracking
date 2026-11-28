package com.migros.couriertracking.domain;

import java.time.Instant;

/**
 * A single geolocation sample streamed by a courier.
 */
public record CourierLocation(String courierId, Instant time, double lat, double lng) {

    public GeoPoint point() {
        return new GeoPoint(lat, lng);
    }
}
