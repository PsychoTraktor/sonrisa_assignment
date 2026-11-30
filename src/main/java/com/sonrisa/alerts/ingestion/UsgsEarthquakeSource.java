package com.sonrisa.alerts.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.sonrisa.alerts.domain.Event;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Polls the USGS FDSN Event Web Service (public, no API key) for earthquakes
 * reported since a given instant. See https://earthquake.usgs.gov/fdsnws/event/1/
 */
@Component
public class UsgsEarthquakeSource implements EventSource<JsonNode> {

    static final String SOURCE = "usgs";
    private static final String CATEGORY = "earthquake";
    private static final String BASE_URL = "https://earthquake.usgs.gov";

    private final RestClient restClient;

    public UsgsEarthquakeSource(RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder.baseUrl(BASE_URL).build();
    }

    @Override
    public String category() {
        return CATEGORY;
    }

    @Override
    public List<JsonNode> poll(Instant since) {
        JsonNode root = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/fdsnws/event/1/query")
                        .queryParam("format", "geojson")
                        .queryParam("starttime", since.toString())
                        .queryParam("minmagnitude", "0")
                        .build())
                .retrieve()
                .body(JsonNode.class);

        List<JsonNode> features = new ArrayList<>();
        if (root != null && root.path("features").isArray()) {
            root.path("features").forEach(features::add);
        }
        return features;
    }

    @Override
    public Event normalize(JsonNode feature) {
        JsonNode properties = feature.path("properties");
        JsonNode coordinates = feature.path("geometry").path("coordinates");

        String externalId = feature.path("id").asText();
        Instant occurredAt = Instant.ofEpochMilli(properties.path("time").asLong());

        Map<String, Object> payload = new HashMap<>();
        payload.put("magnitude", properties.path("mag").asDouble());
        payload.put("place", properties.path("place").asText(null));
        payload.put("url", properties.path("url").asText(null));
        payload.put("magType", properties.path("magType").asText(null));
        if (coordinates.isArray() && coordinates.size() >= 3) {
            payload.put("longitude", coordinates.get(0).asDouble());
            payload.put("latitude", coordinates.get(1).asDouble());
            payload.put("depth", coordinates.get(2).asDouble());
        }

        return new Event(SOURCE, externalId, CATEGORY, payload, occurredAt);
    }
}
