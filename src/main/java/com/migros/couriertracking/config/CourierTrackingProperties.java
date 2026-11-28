package com.migros.couriertracking.config;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.core.io.Resource;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Externalized settings so radius / cooldown / limits can be tuned without code changes.
 */
@Validated
@ConfigurationProperties(prefix = "courier-tracking")
public record CourierTrackingProperties(
        @NotNull Resource storesFile,
        @Positive double storeRadiusMeters,
        @NotNull Duration reentryCooldown,
        @Positive @DefaultValue("100000") int maxStoredEntrances) {

    @ConstructorBinding
    public CourierTrackingProperties {
    }

    public CourierTrackingProperties(Resource storesFile, double storeRadiusMeters, Duration reentryCooldown) {
        this(storesFile, storeRadiusMeters, reentryCooldown, 100_000);
    }
}
