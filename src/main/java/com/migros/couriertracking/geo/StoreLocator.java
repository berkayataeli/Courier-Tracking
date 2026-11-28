package com.migros.couriertracking.geo;

import com.migros.couriertracking.domain.GeoPoint;
import com.migros.couriertracking.domain.NearbyStore;

import java.util.List;

/**
 * Strategy pattern: how stores within the configured radius of a point are found.
 * <ul>
 *     <li>{@link LinearStoreLocator}: checks every store, O(number of stores) per location.</li>
 *     <li>{@link GridStoreLocator} (default): spatial grid index, checks only the stores in the
 *     neighbouring cells, ~O(1) per location regardless of the number of stores.</li>
 * </ul>
 * Selected with {@code courier-tracking.store-locator=grid|linear}.
 */
public interface StoreLocator {

    /**
     * @return stores whose distance to the point is within the configured radius
     */
    List<NearbyStore> findStoresInRadius(GeoPoint point);
}
