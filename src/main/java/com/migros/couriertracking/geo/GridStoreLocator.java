package com.migros.couriertracking.geo;

import com.migros.couriertracking.config.CourierTrackingProperties;
import com.migros.couriertracking.domain.GeoPoint;
import com.migros.couriertracking.domain.NearbyStore;
import com.migros.couriertracking.domain.Store;
import com.migros.couriertracking.repository.StoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Spatial grid index over the stores.
 * <p>
 * The map is divided into cells that are at least {@code radius} meters wide in both directions.
 * A store within {@code radius} of a point can therefore only be in the point's cell or one of the
 * 8 neighbouring cells, so each lookup checks only the stores in 9 cells instead of every store.
 * <p>
 * Cell height is fixed in degrees of latitude. Because a degree of longitude shrinks towards the
 * poles (by {@code cos(latitude)}), the cell width in degrees is sized for the highest latitude
 * among the stores, which keeps the cells wide enough everywhere. A small safety factor covers
 * rounding. (Not designed for the ±180° meridian, which is irrelevant for Turkey.)
 */
@Component
@ConditionalOnProperty(prefix = "courier-tracking", name = "store-locator", havingValue = "grid", matchIfMissing = true)
public class GridStoreLocator implements StoreLocator {

    private static final Logger log = LoggerFactory.getLogger(GridStoreLocator.class);

    private static final double METERS_PER_DEGREE_LAT =
            2 * Math.PI * HaversineDistanceCalculator.EARTH_RADIUS_METERS / 360;
    private static final double SAFETY_FACTOR = 1.05;
    private static final double MAX_SUPPORTED_LAT = 85;

    private final DistanceCalculator distanceCalculator;
    private final double radiusMeters;
    private final double cellHeightDeg;
    private final double cellWidthDeg;
    private final Map<Long, List<Store>> cells;

    public GridStoreLocator(StoreRepository storeRepository,
                            DistanceCalculator distanceCalculator,
                            CourierTrackingProperties properties) {
        this.distanceCalculator = distanceCalculator;
        this.radiusMeters = properties.storeRadiusMeters();

        List<Store> stores = storeRepository.findAll();
        this.cellHeightDeg = radiusMeters / METERS_PER_DEGREE_LAT * SAFETY_FACTOR;
        double maxAbsLat = stores.stream().mapToDouble(s -> Math.abs(s.lat())).max().orElse(0) + cellHeightDeg;
        this.cellWidthDeg = cellHeightDeg / Math.cos(Math.toRadians(Math.min(maxAbsLat, MAX_SUPPORTED_LAT)));

        this.cells = stores.stream().collect(Collectors.groupingBy(
                store -> cellKey(row(store.lat()), column(store.lng()))));
        log.info("Indexed {} stores into {} grid cells ({} m radius)", stores.size(), cells.size(), radiusMeters);
    }

    @Override
    public List<NearbyStore> findStoresInRadius(GeoPoint point) {
        long row = row(point.lat());
        long column = column(point.lng());
        List<NearbyStore> result = new ArrayList<>(2);
        for (long r = row - 1; r <= row + 1; r++) {
            for (long c = column - 1; c <= column + 1; c++) {
                for (Store store : cells.getOrDefault(cellKey(r, c), List.of())) {
                    double distance = distanceCalculator.distanceInMeters(point, store.location());
                    if (distance <= radiusMeters) {
                        result.add(new NearbyStore(store, distance));
                    }
                }
            }
        }
        return result;
    }

    private long row(double lat) {
        return (long) Math.floor(lat / cellHeightDeg);
    }

    private long column(double lng) {
        return (long) Math.floor(lng / cellWidthDeg);
    }

    private static long cellKey(long row, long column) {
        return (row << 32) ^ (column & 0xFFFF_FFFFL);
    }
}
