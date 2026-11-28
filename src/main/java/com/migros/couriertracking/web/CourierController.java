package com.migros.couriertracking.web;

import com.migros.couriertracking.domain.StoreEntrance;
import com.migros.couriertracking.event.CourierLocationPublisher;
import com.migros.couriertracking.repository.StoreEntranceRepository;
import com.migros.couriertracking.tracking.TravelDistanceTracker;
import com.migros.couriertracking.web.dto.LocationRequest;
import com.migros.couriertracking.web.dto.LocationResponse;
import com.migros.couriertracking.web.dto.TotalDistanceResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/couriers")
public class CourierController {

    static final int MAX_BATCH_SIZE = 1000;

    private final CourierLocationPublisher publisher;
    private final TravelDistanceTracker travelDistanceTracker;
    private final StoreEntranceRepository entranceRepository;

    public CourierController(CourierLocationPublisher publisher,
                             TravelDistanceTracker travelDistanceTracker,
                             StoreEntranceRepository entranceRepository) {
        this.publisher = publisher;
        this.travelDistanceTracker = travelDistanceTracker;
        this.entranceRepository = entranceRepository;
    }

    /** Ingests a single streamed geolocation. */
    @PostMapping("/locations")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public LocationResponse addLocation(@Valid @RequestBody LocationRequest request) {
        return process(request);
    }

    /**
     * Ingests several geolocations at once, processed in the given order. Preferred under high load:
     * sending 10-50 buffered locations per request gives 2-5x the throughput of single requests.
     */
    @PostMapping("/locations/batch")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public List<LocationResponse> addLocations(
            @RequestBody @NotEmpty @Size(max = MAX_BATCH_SIZE) List<@Valid LocationRequest> requests) {
        return requests.stream().map(this::process).toList();
    }

    /** Total distance travelled by the courier (the case's getTotalTravelDistance(courierId)). */
    @GetMapping("/{courierId}/total-distance")
    public TotalDistanceResponse getTotalTravelDistance(@PathVariable String courierId) {
        double meters = travelDistanceTracker.getTotalTravelDistance(courierId)
                .orElseThrow(() -> new CourierNotFoundException(courierId));
        return TotalDistanceResponse.ofMeters(courierId, meters);
    }

    @GetMapping("/{courierId}/store-entrances")
    public List<StoreEntrance> getStoreEntrances(@PathVariable String courierId) {
        return entranceRepository.findByCourierId(courierId);
    }

    private LocationResponse process(LocationRequest request) {
        boolean accepted = publisher.publish(request.toDomain());
        return new LocationResponse(request.courierId(), accepted,
                accepted ? "Location processed" : "Ignored: older than the last processed location");
    }
}
