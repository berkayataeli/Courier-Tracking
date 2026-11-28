package com.migros.couriertracking.domain;

public record Store(String name, double lat, double lng) {

    public GeoPoint location() {
        return new GeoPoint(lat, lng);
    }
}
