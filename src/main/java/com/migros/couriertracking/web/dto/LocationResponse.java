package com.migros.couriertracking.web.dto;

public record LocationResponse(String courierId, boolean accepted, String message) {
}
