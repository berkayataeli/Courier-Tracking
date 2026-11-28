package com.migros.couriertracking.event;

import com.migros.couriertracking.domain.CourierLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Observer pattern subject. Distributes each accepted location to all registered listeners.
 * <p>
 * Locations of the same courier are processed one at a time (per-courier lock) so listeners
 * always see a courier's samples in order, while different couriers are processed in parallel.
 * Samples older than the courier's last processed sample are dropped.
 */
@Component
public class CourierLocationPublisher {

    private static final Logger log = LoggerFactory.getLogger(CourierLocationPublisher.class);

    private final List<CourierLocationListener> listeners;
    private final Map<String, Object> courierLocks = new ConcurrentHashMap<>();
    private final Map<String, Instant> lastProcessedTimes = new ConcurrentHashMap<>();

    public CourierLocationPublisher(List<CourierLocationListener> listeners) {
        this.listeners = List.copyOf(listeners);
    }

    /**
     * @return {@code true} if the location was published, {@code false} if it was out of order and ignored
     */
    public boolean publish(CourierLocation location) {
        Object lock = courierLocks.computeIfAbsent(location.courierId(), id -> new Object());
        synchronized (lock) {
            Instant last = lastProcessedTimes.get(location.courierId());
            if (last != null && location.time().isBefore(last)) {
                log.warn("Ignoring out-of-order location for courier {}: {} is before last processed {}",
                        location.courierId(), location.time(), last);
                return false;
            }
            lastProcessedTimes.put(location.courierId(), location.time());
            listeners.forEach(listener -> listener.onLocation(location));
            return true;
        }
    }
}
