package com.migros.couriertracking.tracking;

import com.migros.couriertracking.config.CourierTrackingProperties;
import com.migros.couriertracking.domain.CourierLocation;
import com.migros.couriertracking.domain.NearbyStore;
import com.migros.couriertracking.domain.Store;
import com.migros.couriertracking.domain.StoreEntrance;
import com.migros.couriertracking.event.CourierLocationListener;
import com.migros.couriertracking.geo.StoreLocator;
import com.migros.couriertracking.repository.StoreEntranceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Detects and logs when a courier enters the radius of a store.
 * <ul>
 *     <li>An entrance is a transition from outside to inside the radius; consecutive samples
 *     while the courier stays inside do not create new entrances.</li>
 *     <li>A re-entry to the same store within the cooldown (1 minute by default) of the last
 *     counted entrance is not counted.</li>
 * </ul>
 * Memory: state is kept only for "active" stores of a courier, i.e. stores the courier is inside of
 * or entered less than a cooldown ago. Everything else is dropped, so the state per courier stays
 * at a few entries no matter how many stores exist, and idle couriers hold no state at all.
 * <p>
 * The publisher guarantees per-courier ordering, so a courier's state is never mutated concurrently.
 */
@Component
public class StoreEntranceTracker implements CourierLocationListener {

    private static final Logger log = LoggerFactory.getLogger(StoreEntranceTracker.class);

    private final StoreLocator storeLocator;
    private final StoreEntranceRepository entranceRepository;
    private final Duration reentryCooldown;

    /** courierId -> active store -> visit state */
    private final Map<String, Map<Store, VisitState>> activeVisits = new ConcurrentHashMap<>();

    public StoreEntranceTracker(StoreLocator storeLocator,
                                StoreEntranceRepository entranceRepository,
                                CourierTrackingProperties properties) {
        this.storeLocator = storeLocator;
        this.entranceRepository = entranceRepository;
        this.reentryCooldown = properties.reentryCooldown();
    }

    @Override
    public void onLocation(CourierLocation location) {
        Map<Store, VisitState> visits = activeVisits.computeIfAbsent(location.courierId(), id -> new ConcurrentHashMap<>());
        // closest store first, so entrances entered with the same location are recorded in a deterministic order
        List<NearbyStore> storesInRadius = storeLocator.findStoresInRadius(location.point()).stream()
                .sorted(Comparator.comparingDouble(NearbyStore::distanceMeters))
                .toList();

        for (NearbyStore nearby : storesInRadius) {
            VisitState previous = visits.get(nearby.store());
            if (previous == null || !previous.inside()) {
                Instant lastEntrance = previous == null ? null : previous.lastEntranceTime();
                visits.put(nearby.store(), new VisitState(true, handleEntry(location, nearby, lastEntrance)));
            }
        }
        markExitsAndPrune(visits, storesInRadius.stream().map(NearbyStore::store).collect(Collectors.toSet()),
                location.time());

        if (visits.isEmpty()) {
            activeVisits.remove(location.courierId());
        }
    }

    /**
     * @return the time of the last counted entrance after handling this entry
     */
    private Instant handleEntry(CourierLocation location, NearbyStore nearby, Instant lastEntrance) {
        if (isCooldownOver(lastEntrance, location.time())) {
            entranceRepository.save(new StoreEntrance(
                    location.courierId(), nearby.store().name(), location.time(), nearby.distanceMeters()));
            log.info("Courier {} entered store '{}' at {} ({} m from store)",
                    location.courierId(), nearby.store().name(), location.time(), Math.round(nearby.distanceMeters()));
            return location.time();
        }
        log.info("Courier {} re-entered store '{}' within {} of last entrance; not counted",
                location.courierId(), nearby.store().name(), reentryCooldown);
        return lastEntrance;
    }

    /**
     * Stores the courier is no longer inside are marked as exited; once their cooldown is over
     * they are forgotten, since a new entry would be counted anyway.
     */
    private void markExitsAndPrune(Map<Store, VisitState> visits, Set<Store> storesInRadius, Instant now) {
        Iterator<Map.Entry<Store, VisitState>> iterator = visits.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Store, VisitState> entry = iterator.next();
            if (storesInRadius.contains(entry.getKey())) {
                continue;
            }
            if (isCooldownOver(entry.getValue().lastEntranceTime(), now)) {
                iterator.remove();
            } else if (entry.getValue().inside()) {
                entry.setValue(new VisitState(false, entry.getValue().lastEntranceTime()));
            }
        }
    }

    private boolean isCooldownOver(Instant lastEntranceTime, Instant now) {
        return lastEntranceTime == null
                || Duration.between(lastEntranceTime, now).compareTo(reentryCooldown) >= 0;
    }

    /** Visible for tests: number of stores for which state is kept for the courier. */
    int activeStoreCount(String courierId) {
        return activeVisits.getOrDefault(courierId, Map.of()).size();
    }

    private record VisitState(boolean inside, Instant lastEntranceTime) {
    }
}
