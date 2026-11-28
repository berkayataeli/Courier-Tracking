package com.migros.couriertracking.web;

public class CourierNotFoundException extends RuntimeException {

    public CourierNotFoundException(String courierId) {
        super("No location received yet for courier " + courierId);
    }
}
