package com.migros.couriertracking.tracking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.migros.couriertracking.config.CourierTrackingProperties;
import com.migros.couriertracking.domain.CourierLocation;
import com.migros.couriertracking.domain.StoreEntrance;
import com.migros.couriertracking.geo.GridStoreLocator;
import com.migros.couriertracking.geo.HaversineDistanceCalculator;
import com.migros.couriertracking.geo.StoreLocator;
import com.migros.couriertracking.repository.StoreEntranceRepository;
import com.migros.couriertracking.repository.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StoreEntranceTrackerTest {

    private static final String ATASEHIR = "Ataşehir MMM Migros";
    private static final double STORE_LAT = 40.9923307;
    private static final double STORE_LNG = 29.1244229;
    /** ~50 m north of the store: inside the 100 m radius */
    private static final double INSIDE_LAT = STORE_LAT + 0.00045;
    /** ~220 m north of the store: outside the radius */
    private static final double OUTSIDE_LAT = STORE_LAT + 0.002;

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    private StoreEntranceRepository entranceRepository;
    private StoreEntranceTracker tracker;

    @BeforeEach
    void setUp() {
        CourierTrackingProperties properties =
                new CourierTrackingProperties(new ClassPathResource("stores.json"), 100, Duration.ofMinutes(1));
        entranceRepository = new StoreEntranceRepository();
        StoreLocator locator = new GridStoreLocator(
                new StoreRepository(properties, new ObjectMapper()), new HaversineDistanceCalculator(), properties);
        tracker = new StoreEntranceTracker(locator, entranceRepository, properties);
    }

    @Test
    void keepsStateWhileInsideOrWithinCooldownAndDropsItAfterwards() {
        send("c1", 0, INSIDE_LAT);
        assertThat(tracker.activeStoreCount("c1")).isEqualTo(1);   // inside

        send("c1", 30, OUTSIDE_LAT);
        assertThat(tracker.activeStoreCount("c1")).isEqualTo(1);   // left, but cooldown still running

        send("c1", 61, OUTSIDE_LAT);
        assertThat(tracker.activeStoreCount("c1")).isZero();       // cooldown over -> forgotten
    }

    @Test
    void stateIsKeptWhileStayingInsideLongerThanCooldown() {
        send("c1", 0, INSIDE_LAT);
        send("c1", 300, INSIDE_LAT);
        assertThat(tracker.activeStoreCount("c1")).isEqualTo(1);
        send("c1", 310, OUTSIDE_LAT);
        assertThat(tracker.activeStoreCount("c1")).isZero();
        assertThat(entranceRepository.findByCourierId("c1")).hasSize(1);
    }

    @Test
    void courierFarFromStoresHoldsNoState() {
        send("c1", 0, OUTSIDE_LAT);
        assertThat(tracker.activeStoreCount("c1")).isZero();
    }

    @Test
    void logsEntranceWhenCourierEntersRadius() {
        send("c1", 0, OUTSIDE_LAT);
        send("c1", 10, INSIDE_LAT);

        List<StoreEntrance> entrances = entranceRepository.findByCourierId("c1");
        assertThat(entrances).hasSize(1);
        assertThat(entrances.get(0).storeName()).isEqualTo(ATASEHIR);
        assertThat(entrances.get(0).time()).isEqualTo(T0.plusSeconds(10));
    }

    @Test
    void firstSampleInsideRadiusCountsAsEntrance() {
        send("c1", 0, INSIDE_LAT);
        assertThat(entranceRepository.findByCourierId("c1")).hasSize(1);
    }

    @Test
    void stayingInsideDoesNotCreateNewEntrances() {
        send("c1", 0, INSIDE_LAT);
        send("c1", 30, INSIDE_LAT);
        send("c1", 90, INSIDE_LAT);
        send("c1", 300, INSIDE_LAT);
        assertThat(entranceRepository.findByCourierId("c1")).hasSize(1);
    }

    @Test
    void reentryWithinOneMinuteIsNotCounted() {
        send("c1", 0, INSIDE_LAT);
        send("c1", 20, OUTSIDE_LAT);
        send("c1", 50, INSIDE_LAT);
        assertThat(entranceRepository.findByCourierId("c1")).hasSize(1);
    }

    @Test
    void reentryAfterOneMinuteIsCounted() {
        send("c1", 0, INSIDE_LAT);
        send("c1", 20, OUTSIDE_LAT);
        send("c1", 60, INSIDE_LAT);
        assertThat(entranceRepository.findByCourierId("c1")).hasSize(2);
    }

    @Test
    void cooldownIsMeasuredFromLastCountedEntrance() {
        send("c1", 0, INSIDE_LAT);    // counted
        send("c1", 10, OUTSIDE_LAT);
        send("c1", 40, INSIDE_LAT);   // 40s after counted entrance -> ignored
        send("c1", 50, OUTSIDE_LAT);
        send("c1", 70, INSIDE_LAT);   // 70s after counted entrance -> counted
        assertThat(entranceRepository.findByCourierId("c1"))
                .extracting(StoreEntrance::time)
                .containsExactly(T0, T0.plusSeconds(70));
    }

    @Test
    void couriersAreTrackedIndependently() {
        send("c1", 0, INSIDE_LAT);
        send("c2", 10, INSIDE_LAT);
        assertThat(entranceRepository.findByCourierId("c1")).hasSize(1);
        assertThat(entranceRepository.findByCourierId("c2")).hasSize(1);
    }

    @Test
    void noEntranceWhenFarFromAllStores() {
        send("c1", 0, 39.9);
        assertThat(entranceRepository.count()).isZero();
    }

    private void send(String courierId, long secondsFromStart, double lat) {
        tracker.onLocation(new CourierLocation(courierId, T0.plusSeconds(secondsFromStart), lat, STORE_LNG));
    }
}
