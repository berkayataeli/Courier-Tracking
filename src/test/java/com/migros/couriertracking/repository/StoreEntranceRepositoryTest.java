package com.migros.couriertracking.repository;

import com.migros.couriertracking.domain.StoreEntrance;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class StoreEntranceRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void indexesByCourier() {
        StoreEntranceRepository repository = new StoreEntranceRepository(10);
        repository.save(entrance("a", 0));
        repository.save(entrance("b", 1));
        repository.save(entrance("a", 2));

        assertThat(repository.findByCourierId("a")).extracting(StoreEntrance::time)
                .containsExactly(T0, T0.plusSeconds(2));
        assertThat(repository.findByCourierId("unknown")).isEmpty();
    }

    @Test
    void evictsOldestWhenLimitIsExceeded() {
        StoreEntranceRepository repository = new StoreEntranceRepository(3);
        repository.save(entrance("a", 0));
        repository.save(entrance("b", 1));
        repository.save(entrance("a", 2));
        repository.save(entrance("c", 3));   // evicts a@0
        repository.save(entrance("d", 4));   // evicts b@1 -> courier b has nothing left

        assertThat(repository.count()).isEqualTo(3);
        assertThat(repository.findAll(0, 10)).extracting(StoreEntrance::courierId).containsExactly("a", "c", "d");
        assertThat(repository.findByCourierId("a")).extracting(StoreEntrance::time).containsExactly(T0.plusSeconds(2));
        assertThat(repository.findByCourierId("b")).isEmpty();
    }

    @Test
    void staysConsistentUnderConcurrentWrites() throws Exception {
        StoreEntranceRepository repository = new StoreEntranceRepository(1_000);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<?>> futures = new ArrayList<>();
        for (int t = 0; t < 8; t++) {
            String courier = "c" + t;
            futures.add(pool.submit(() -> {
                for (int i = 0; i < 5_000; i++) {
                    repository.save(entrance(courier, i));
                }
            }));
        }
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();

        assertThat(repository.count()).isEqualTo(1_000);
        assertThat(repository.findAll(0, 2_000)).hasSize(1_000);
        int perCourierTotal = 0;
        for (int t = 0; t < 8; t++) {
            perCourierTotal += repository.findByCourierId("c" + t).size();
        }
        assertThat(perCourierTotal).isEqualTo(1_000);
    }

    @Test
    void paginates() {
        StoreEntranceRepository repository = new StoreEntranceRepository(10);
        for (int i = 0; i < 5; i++) {
            repository.save(entrance("a", i));
        }
        assertThat(repository.findAll(1, 2)).extracting(StoreEntrance::time)
                .containsExactly(T0.plusSeconds(2), T0.plusSeconds(3));
        assertThat(repository.findAll(5, 2)).isEmpty();
    }

    private static StoreEntrance entrance(String courierId, int seconds) {
        return new StoreEntrance(courierId, "Store", T0.plusSeconds(seconds), 10);
    }
}
