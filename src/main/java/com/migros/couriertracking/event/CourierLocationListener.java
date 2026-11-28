package com.migros.couriertracking.event;

import com.migros.couriertracking.domain.CourierLocation;

/**
 * Observer pattern: every component interested in courier movements implements
 * this interface and is notified by {@link CourierLocationPublisher}.
 * New features (speed alerts, geofencing, analytics...) can be added as new
 * listeners without touching the ingestion flow.
 */
public interface CourierLocationListener {

    void onLocation(CourierLocation location);
}
