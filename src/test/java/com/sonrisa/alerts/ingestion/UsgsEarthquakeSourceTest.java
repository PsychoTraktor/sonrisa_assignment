package com.sonrisa.alerts.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sonrisa.alerts.domain.Event;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * No live network call in either test - normalize() runs against a saved
 * fixture, and poll() runs against a RestClient bound to a MockRestServiceServer.
 */
class UsgsEarthquakeSourceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void normalizeMapsUsgsFeatureToCanonicalEvent() throws IOException {
        UsgsEarthquakeSource source = new UsgsEarthquakeSource(RestClient.builder());
        JsonNode feature = readFixture("/usgs-sample-event.json");

        Event event = source.normalize(feature);

        assertThat(event.getSource()).isEqualTo("usgs");
        assertThat(event.getExternalId()).isEqualTo("us7000abcd");
        assertThat(event.getCategory()).isEqualTo("earthquake");
        assertThat(event.getOccurredAt()).isEqualTo(Instant.ofEpochMilli(1732968000000L));
        assertThat(event.getPayload())
                .containsEntry("magnitude", 4.2)
                .containsEntry("place", "10km NNE of Example City, CA")
                .containsEntry("magType", "mb")
                .containsEntry("longitude", -122.1)
                .containsEntry("latitude", 37.5)
                .containsEntry("depth", 8.3);
    }

    @Test
    void pollFetchesFeaturesFromTheUsgsFeed() throws IOException {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        String feed = readFixtureAsString("/usgs-sample-feed.json");

        server.expect(method(org.springframework.http.HttpMethod.GET))
                .andExpect(requestTo(org.hamcrest.Matchers.containsString("/fdsnws/event/1/query")))
                .andRespond(withSuccess(feed, MediaType.APPLICATION_JSON));

        UsgsEarthquakeSource source = new UsgsEarthquakeSource(builder);

        List<JsonNode> features = source.poll(Instant.parse("2024-01-01T00:00:00Z"));

        assertThat(features).hasSize(2);
        assertThat(features.get(0).path("id").asText()).isEqualTo("us0001");
        assertThat(features.get(1).path("id").asText()).isEqualTo("us0002");
        server.verify();
    }

    private JsonNode readFixture(String resourcePath) throws IOException {
        try (InputStream in = getClass().getResourceAsStream(resourcePath)) {
            return objectMapper.readTree(in);
        }
    }

    private String readFixtureAsString(String resourcePath) throws IOException {
        try (InputStream in = getClass().getResourceAsStream(resourcePath)) {
            return new String(in.readAllBytes());
        }
    }
}
