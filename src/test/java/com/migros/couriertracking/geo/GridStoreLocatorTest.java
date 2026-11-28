package com.migros.couriertracking.geo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.migros.couriertracking.config.CourierTrackingProperties;
import com.migros.couriertracking.domain.GeoPoint;
import com.migros.couriertracking.domain.NearbyStore;
import com.migros.couriertracking.domain.Store;
import com.migros.couriertracking.repository.StoreRepository;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The grid index must return exactly what a brute-force scan returns.
 */
class GridStoreLocatorTest {

    private final DistanceCalculator calculator = new HaversineDistanceCalculator();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void findsStoreFromStoresJson() {
        CourierTrackingProperties properties = properties(new ClassPathResource("stores.json"));
        StoreLocator grid = new GridStoreLocator(new StoreRepository(properties, objectMapper), calculator, properties);

        List<NearbyStore> nearby = grid.findStoresInRadius(new GeoPoint(40.9927807, 29.1244229));

        assertThat(nearby).extracting(n -> n.store().name()).containsExactly("Ataşehir MMM Migros");
        assertThat(nearby.get(0).distanceMeters()).isBetween(45.0, 55.0);
    }

    @Test
    void matchesLinearScanForThousandsOfStoresInIstanbul() throws Exception {
        assertGridMatchesLinear(generateStores(2_000, 40.80, 41.20, 28.50, 29.40, 1L));
    }

    @Test
    void matchesLinearScanAtHighLatitude() throws Exception {
        // longitude degrees are much shorter near the poles; the grid must still be correct there
        assertGridMatchesLinear(generateStores(500, 69.60, 69.70, 18.80, 19.10, 2L));
    }

    private void assertGridMatchesLinear(List<Store> stores) throws Exception {
        CourierTrackingProperties properties =
                properties(new ByteArrayResource(objectMapper.writeValueAsBytes(stores)));
        StoreRepository repository = new StoreRepository(properties, objectMapper);
        StoreLocator grid = new GridStoreLocator(repository, calculator, properties);
        StoreLocator linear = new LinearStoreLocator(repository, calculator, properties);

        Random random = new Random(42);
        int pointsWithStores = 0;
        for (int i = 0; i < 20_000; i++) {
            // points close to a random store (within ~250 m), so many are inside a radius and many just outside
            Store base = stores.get(random.nextInt(stores.size()));
            GeoPoint point = new GeoPoint(
                    base.lat() + (random.nextDouble() - 0.5) * 0.0045,
                    base.lng() + (random.nextDouble() - 0.5) * 0.0045);

            Set<String> expected = names(linear.findStoresInRadius(point));
            assertThat(names(grid.findStoresInRadius(point))).as("point %s", point).isEqualTo(expected);
            if (!expected.isEmpty()) {
                pointsWithStores++;
            }
        }
        assertThat(pointsWithStores).as("test must exercise hits").isGreaterThan(1_000);
    }

    private static List<Store> generateStores(int count, double minLat, double maxLat,
                                              double minLng, double maxLng, long seed) {
        Random random = new Random(seed);
        List<Store> stores = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            stores.add(new Store("store-" + i,
                    minLat + random.nextDouble() * (maxLat - minLat),
                    minLng + random.nextDouble() * (maxLng - minLng)));
        }
        return stores;
    }

    private static Set<String> names(List<NearbyStore> stores) {
        return stores.stream().map(n -> n.store().name()).collect(Collectors.toSet());
    }

    private static CourierTrackingProperties properties(org.springframework.core.io.Resource storesFile) {
        return new CourierTrackingProperties(storesFile, 100, Duration.ofMinutes(1));
    }
}
