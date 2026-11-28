package com.migros.couriertracking.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class CourierControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void tracksEntrancesAndDistanceEndToEnd() throws Exception {
        String batch = """
                [
                  {"time": "2026-01-01T10:00:00Z", "courierId": "c1", "lat": 40.9943307, "lng": 29.1244229},
                  {"time": "2026-01-01T10:00:30Z", "courierId": "c1", "lat": 40.9927807, "lng": 29.1244229},
                  {"time": "2026-01-01T10:00:40Z", "courierId": "c1", "lat": 40.9943307, "lng": 29.1244229},
                  {"time": "2026-01-01T10:00:50Z", "courierId": "c1", "lat": 40.9927807, "lng": 29.1244229}
                ]
                """;
        mockMvc.perform(post("/api/couriers/locations/batch").contentType(MediaType.APPLICATION_JSON).content(batch))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].accepted").value(true));

        // second entry at 10:00:50 is within one minute of the first -> only one entrance
        mockMvc.perform(get("/api/couriers/c1/store-entrances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].storeName").value("Ataşehir MMM Migros"));

        // three legs of ~172.3 m each
        mockMvc.perform(get("/api/couriers/c1/total-distance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDistanceMeters").value(closeTo(517.0, 1.0)));
    }

    @Test
    void ignoresOutOfOrderLocations() throws Exception {
        postLocation("""
                {"time": "2026-01-01T10:01:00Z", "courierId": "c2", "lat": 41.0, "lng": 29.0}
                """).andExpect(jsonPath("$.accepted").value(true));
        postLocation("""
                {"time": "2026-01-01T10:00:00Z", "courierId": "c2", "lat": 41.5, "lng": 29.0}
                """).andExpect(jsonPath("$.accepted").value(false));

        mockMvc.perform(get("/api/couriers/c2/total-distance"))
                .andExpect(jsonPath("$.totalDistanceMeters").value(0.0));
    }

    @Test
    void unknownCourierReturns404() throws Exception {
        mockMvc.perform(get("/api/couriers/ghost/total-distance"))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidLocationReturns400() throws Exception {
        postLocation("""
                {"time": "2026-01-01T10:00:00Z", "courierId": "", "lat": 95.0, "lng": 29.0}
                """).andExpect(status().isBadRequest());
    }

    @Test
    void paginatesAllStoreEntrances() throws Exception {
        String batch = """
                [
                  {"time": "2026-01-01T10:00:00Z", "courierId": "a", "lat": 40.9927807, "lng": 29.1244229},
                  {"time": "2026-01-01T10:00:00Z", "courierId": "b", "lat": 40.9927807, "lng": 29.1244229},
                  {"time": "2026-01-01T10:00:00Z", "courierId": "c", "lat": 40.9927807, "lng": 29.1244229}
                ]
                """;
        mockMvc.perform(post("/api/couriers/locations/batch").contentType(MediaType.APPLICATION_JSON).content(batch));

        mockMvc.perform(get("/api/store-entrances").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].courierId").value("c"))
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(get("/api/store-entrances").param("size", "1000"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsTooLargeBatch() throws Exception {
        String item = "{\"time\": \"2026-01-01T10:00:00Z\", \"courierId\": \"big\", \"lat\": 41.0, \"lng\": 29.0}";
        String batch = "[" + String.join(",", java.util.Collections.nCopies(CourierController.MAX_BATCH_SIZE + 1, item)) + "]";

        mockMvc.perform(post("/api/couriers/locations/batch").contentType(MediaType.APPLICATION_JSON).content(batch))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/couriers/big/total-distance"))
                .andExpect(status().isNotFound());   // nothing from the rejected batch was processed
    }

    @Test
    void listsStores() throws Exception {
        mockMvc.perform(get("/api/stores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)));
    }

    private org.springframework.test.web.servlet.ResultActions postLocation(String body) throws Exception {
        return mockMvc.perform(post("/api/couriers/locations").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
