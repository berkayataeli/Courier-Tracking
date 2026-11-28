package com.migros.couriertracking.tracking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.migros.couriertracking.config.CourierTrackingProperties;
import com.migros.couriertracking.domain.CourierLocation;
import com.migros.couriertracking.domain.StoreEntrance;
import com.migros.couriertracking.geo.GridStoreLocator;
import com.migros.couriertracking.geo.HaversineDistanceCalculator;
import com.migros.couriertracking.geo.LinearStoreLocator;
import com.migros.couriertracking.geo.StoreLocator;
import com.migros.couriertracking.repository.StoreEntranceRepository;
import com.migros.couriertracking.repository.StoreRepository;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ByteArrayResource;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Stores closer than 200 m to each other have overlapping radii: one location can enter several stores.
 */
class OverlappingStoresTest {

    // "Near" is ~30 m north of the point, "Far" ~80 m south, "Out" ~150 m east: only Near and Far are within 100 m
    private static final String STORES = """
            [
              {"name": "Far",  "lat": 40.99928, "lng": 29.0},
              {"name": "Out",  "lat": 41.0,     "lng": 29.00178},
              {"name": "Near", "lat": 41.00027, "lng": 29.0}
            ]
            """;

    @ParameterizedTest
    @ValueSource(strings = {"grid", "linear"})
    void entersAllOverlappingStoresClosestFirst(String locatorType) {
        CourierTrackingProperties properties = new CourierTrackingProperties(
                new ByteArrayResource(STORES.getBytes(StandardCharsets.UTF_8)), 100, Duration.ofMinutes(1));
        StoreRepository stores = new StoreRepository(properties, new ObjectMapper());
        HaversineDistanceCalculator calculator = new HaversineDistanceCalculator();
        StoreLocator locator = locatorType.equals("grid")
                ? new GridStoreLocator(stores, calculator, properties)
                : new LinearStoreLocator(stores, calculator, properties);
        StoreEntranceRepository entrances = new StoreEntranceRepository();
        StoreEntranceTracker tracker = new StoreEntranceTracker(locator, entrances, properties);

        tracker.onLocation(new CourierLocation("c1", Instant.parse("2026-01-01T10:00:00Z"), 41.0, 29.0));

        assertThat(entrances.findByCourierId("c1")).extracting(StoreEntrance::storeName)
                .containsExactly("Near", "Far");
    }
}
