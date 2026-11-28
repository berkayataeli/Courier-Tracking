package com.migros.couriertracking.repository;

import com.migros.couriertracking.config.CourierTrackingProperties;
import com.migros.couriertracking.domain.StoreEntrance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory, thread-safe storage for recorded store entrances.
 * <ul>
 *     <li>Entrances are also indexed by courier so per-courier queries do not scan every entrance.</li>
 *     <li>Only the most recent {@code maxStoredEntrances} entrances are kept, so memory stays bounded
 *     under sustained load; older ones are evicted (a database would keep the full history).</li>
 * </ul>
 * Writes are serialized (entrances are rare compared to location updates); reads are lock-free.
 */
@Repository
public class StoreEntranceRepository {

    public static final int DEFAULT_MAX_STORED_ENTRANCES = 100_000;

    private final int maxStoredEntrances;
    private final Queue<StoreEntrance> entrances = new ConcurrentLinkedQueue<>();
    private final Map<String, Queue<StoreEntrance>> entrancesByCourier = new ConcurrentHashMap<>();
    private final AtomicLong size = new AtomicLong();

    @Autowired
    public StoreEntranceRepository(CourierTrackingProperties properties) {
        this(properties.maxStoredEntrances());
    }

    public StoreEntranceRepository(int maxStoredEntrances) {
        this.maxStoredEntrances = maxStoredEntrances;
    }

    public StoreEntranceRepository() {
        this(DEFAULT_MAX_STORED_ENTRANCES);
    }

    public synchronized void save(StoreEntrance entrance) {
        entrances.add(entrance);
        entrancesByCourier.computeIfAbsent(entrance.courierId(), id -> new ConcurrentLinkedQueue<>()).add(entrance);
        if (size.incrementAndGet() > maxStoredEntrances) {
            evictOldest();
        }
    }

    /** Entrances are appended in the same order to both queues, so the oldest overall is its courier's oldest. */
    private void evictOldest() {
        StoreEntrance oldest = entrances.poll();
        Queue<StoreEntrance> courierEntrances = entrancesByCourier.get(oldest.courierId());
        courierEntrances.poll();
        if (courierEntrances.isEmpty()) {
            entrancesByCourier.remove(oldest.courierId());
        }
        size.decrementAndGet();
    }

    /**
     * @return one page of the stored entrances, oldest first
     */
    public List<StoreEntrance> findAll(int page, int size) {
        return entrances.stream().skip((long) page * size).limit(size).toList();
    }

    public long count() {
        return size.get();
    }

    public List<StoreEntrance> findByCourierId(String courierId) {
        Queue<StoreEntrance> courierEntrances = entrancesByCourier.get(courierId);
        return courierEntrances == null ? List.of() : List.copyOf(courierEntrances);
    }
}
