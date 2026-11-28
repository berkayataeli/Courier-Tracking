package com.migros.couriertracking.web;

import com.migros.couriertracking.domain.Store;
import com.migros.couriertracking.domain.StoreEntrance;
import com.migros.couriertracking.repository.StoreEntranceRepository;
import com.migros.couriertracking.repository.StoreRepository;
import com.migros.couriertracking.web.dto.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api")
public class StoreController {

    private final StoreRepository storeRepository;
    private final StoreEntranceRepository entranceRepository;

    public StoreController(StoreRepository storeRepository, StoreEntranceRepository entranceRepository) {
        this.storeRepository = storeRepository;
        this.entranceRepository = entranceRepository;
    }

    @GetMapping("/stores")
    public List<Store> getStores() {
        return storeRepository.findAll();
    }

    /** All store entrances, paginated (oldest first). */
    @GetMapping("/store-entrances")
    public PageResponse<StoreEntrance> getAllStoreEntrances(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(500) int size) {
        return new PageResponse<>(entranceRepository.findAll(page, size), page, size, entranceRepository.count());
    }
}
