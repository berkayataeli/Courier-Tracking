package com.migros.couriertracking.geo;

import com.migros.couriertracking.domain.GeoPoint;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class HaversineDistanceCalculatorTest {

    private final DistanceCalculator calculator = new HaversineDistanceCalculator();

    @Test
    void samePointIsZero() {
        GeoPoint p = new GeoPoint(40.9923307, 29.1244229);
        assertThat(calculator.distanceInMeters(p, p)).isZero();
    }

    @Test
    void oneThousandthDegreeOfLatitudeIsAbout111Meters() {
        double d = calculator.distanceInMeters(new GeoPoint(41.0, 29.0), new GeoPoint(41.001, 29.0));
        assertThat(d).isCloseTo(111.19, within(0.1));
    }

    @Test
    void distanceBetweenAtasehirAndNovadaStores() {
        // ~1.1 km apart
        double d = calculator.distanceInMeters(
                new GeoPoint(40.9923307, 29.1244229), new GeoPoint(40.986106, 29.1161293));
        assertThat(d).isBetween(950.0, 1050.0);
    }

    @Test
    void isSymmetric() {
        GeoPoint a = new GeoPoint(41.0066851, 28.6552262);
        GeoPoint b = new GeoPoint(41.055783, 29.0210292);
        assertThat(calculator.distanceInMeters(a, b)).isCloseTo(calculator.distanceInMeters(b, a), within(1e-6));
    }
}
