package com.migros.couriertracking.web.dto;

import com.migros.couriertracking.domain.CourierLocation;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record LocationRequest(
        @NotNull Instant time,
        @NotBlank String courierId,
        @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double lat,
        @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double lng) {

    public CourierLocation toDomain() {
        return new CourierLocation(courierId.trim(), time, lat, lng);
    }
}
