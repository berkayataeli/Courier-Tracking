package com.migros.couriertracking.domain;

import java.time.Instant;

public record StoreEntrance(String courierId, String storeName, Instant time, double distanceMeters) {
}
