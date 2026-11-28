package com.migros.couriertracking.geo;

import com.migros.couriertracking.config.CourierTrackingProperties;
import com.migros.couriertracking.domain.GeoPoint;
import com.migros.couriertracking.domain.NearbyStore;
import com.migros.couriertracking.domain.Store;
import com.migros.couriertracking.repository.StoreRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Brute force: computes the distance to every store. Simple and fine for a handful of stores.
 */
@Component
@ConditionalOnProperty(prefix = "courier-tracking", name = "store-locator", havingValue = "linear")
public class LinearStoreLocator implements StoreLocator {

    private final List<Store> stores;
    private final DistanceCalculator distanceCalculator;
    private final double radiusMeters;

    public LinearStoreLocator(StoreRepository storeRepository,
                              DistanceCalculator distanceCalculator,
                              CourierTrackingProperties properties) {
        this.stores = storeRepository.findAll();
        this.distanceCalculator = distanceCalculator;
        this.radiusMeters = properties.storeRadiusMeters();
    }

    @Override
    public List<NearbyStore> findStoresInRadius(GeoPoint point) {
        return stores.stream()
                .map(store -> new NearbyStore(store, distanceCalculator.distanceInMeters(point, store.location())))
                .filter(nearby -> nearby.distanceMeters() <= radiusMeters)
                .toList();
    }
}
