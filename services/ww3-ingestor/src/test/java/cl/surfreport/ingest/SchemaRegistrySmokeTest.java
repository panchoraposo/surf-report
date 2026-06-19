package cl.surfreport.ingest;

import io.quarkus.test.junit.QuarkusTest;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class SchemaRegistrySmokeTest {

    @Channel("forecast-ww3-raw")
    Emitter<Ww3RawForecastEvent> out;

    @ConfigProperty(name = "mp.messaging.connector.smallrye-kafka.apicurio.registry.url")
    String registryUrl;

    @Test
    void shouldAutoRegisterSchemaInApicurio() throws Exception {
        Instant now = Instant.now();
        Spot spot = new Spot("schema_test_spot", "Schema Test Spot", -34.0, -72.0, 210, 320);
        Ww3ForecastPoint p = new Ww3ForecastPoint(now.toString(), 1.2, 12.0, 250.0, null, null, null, 0.2, null, null);
        Ww3RawForecastEvent event = new Ww3RawForecastEvent(
                "schema_test",
                now.toString(),
                now.toString(),
                now.toString(),
                spot,
                -34.0,
                -72.0,
                List.of(p)
        );

        out.send(event);

        String searchUrl = registryUrl + "/search/artifacts?offset=0&limit=200";
        HttpClient client = HttpClient.newHttpClient();
        ObjectMapper mapper = new ObjectMapper();

        int status = -1;
        int count = 0;
        boolean sawWw3Artifact = false;
        for (int i = 0; i < 30; i++) {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(searchUrl))
                    .GET()
                    .build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            status = resp.statusCode();
            if (status == 200) {
                JsonNode root = mapper.readTree(resp.body());
                count = root.path("count").asInt(0);
                for (JsonNode a : root.path("artifacts")) {
                    String id = a.path("artifactId").asText("");
                    String name = a.path("name").asText("");
                    if (id.contains("ww3") || name.contains("ww3") || id.contains("forecast") || name.contains("forecast")) {
                        sawWw3Artifact = true;
                        break;
                    }
                }
                if (count > 0) break;
            }
            Thread.sleep(250);
        }

        assertEquals(200, status, "Expected registry search endpoint to return 200 at " + searchUrl);
        assertTrue(count > 0, "Expected at least one artifact to be registered in the schema registry");
        assertTrue(sawWw3Artifact, "Expected at least one registered artifact to look related to WW3/forecast");
    }
}

