package com.migros.couriertracking.web.dto;

public record TotalDistanceResponse(String courierId, double totalDistanceMeters, double totalDistanceKm) {

    public static TotalDistanceResponse ofMeters(String courierId, double meters) {
        return new TotalDistanceResponse(courierId, meters, meters / 1000d);
    }
}
