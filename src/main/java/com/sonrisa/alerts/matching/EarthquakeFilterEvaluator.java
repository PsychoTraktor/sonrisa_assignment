package com.sonrisa.alerts.matching;

import org.springframework.stereotype.Component;

import java.util.Map;

/** Earthquake alert rules filter on a minimum magnitude threshold, e.g. {"minMagnitude": 5.0}. */
@Component
public class EarthquakeFilterEvaluator implements CategoryFilterEvaluator {

    @Override
    public String category() {
        return "earthquake";
    }

    @Override
    public boolean matches(Map<String, Object> filters, Map<String, Object> payload) {
        Object minMagnitude = filters.get("minMagnitude");
        if (minMagnitude == null) {
            return true; // no threshold configured - match any earthquake
        }
        return toDouble(payload.get("magnitude")) >= toDouble(minMagnitude);
    }

    private double toDouble(Object value) {
        return value instanceof Number number ? number.doubleValue() : 0.0;
    }
}
