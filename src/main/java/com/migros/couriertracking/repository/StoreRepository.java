package com.migros.couriertracking.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.migros.couriertracking.config.CourierTrackingProperties;
import com.migros.couriertracking.domain.Store;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * Loads the store list from stores.json once at startup.
 */
@Repository
public class StoreRepository {

    private static final Logger log = LoggerFactory.getLogger(StoreRepository.class);

    private final List<Store> stores;

    public StoreRepository(CourierTrackingProperties properties, ObjectMapper objectMapper) {
        try (InputStream in = properties.storesFile().getInputStream()) {
            this.stores = List.copyOf(objectMapper.readValue(in, new TypeReference<List<Store>>() { }));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load stores from " + properties.storesFile(), e);
        }
        log.info("Loaded {} stores", stores.size());
    }

    public List<Store> findAll() {
        return stores;
    }
}
