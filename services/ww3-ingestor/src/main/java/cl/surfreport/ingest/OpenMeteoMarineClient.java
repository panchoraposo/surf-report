package cl.surfreport.ingest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class OpenMeteoMarineClient {

    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(30);
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

    @ConfigProperty(name = "surfreport.ww3.openMeteoBaseUrl", defaultValue = "https://marine-api.open-meteo.com/v1/marine")
    String baseUrl;

    @Inject
    ObjectMapper mapper;

    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();

    public Ww3PointForecast fetchPointForecast(double lat, double lon, Instant start, Instant end) {
        try {
            int days = Math.max(1, (int) Math.ceil(Duration.between(start, end).toHours() / 24.0));
            days = Math.min(days, 16);

            String url = baseUrl
                    + "?latitude=" + lat
                    + "&longitude=" + lon
                    + "&hourly=wave_height,wave_period,wave_direction,"
                    + "swell_wave_height,swell_wave_period,swell_wave_direction,"
                    + "wind_wave_height,wind_wave_period,wind_wave_direction"
                    + "&timezone=UTC"
                    + "&timeformat=iso8601"
                    + "&forecast_days=" + days;

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Accept", "application/json")
                    .timeout(HTTP_TIMEOUT)
                    .GET()
                    .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new IllegalStateException("Open-Meteo Marine HTTP " + resp.statusCode() + ": " + truncate(resp.body()));
            }

            JsonNode root = mapper.readTree(resp.body());
            JsonNode hourly = root.path("hourly");
            JsonNode times = hourly.path("time");
            if (!times.isArray() || times.isEmpty()) {
                throw new IllegalStateException("Open-Meteo Marine returned no hourly times");
            }

            List<Ww3ForecastPoint> points = new ArrayList<>();
            for (int i = 0; i < times.size(); i++) {
                Instant t = parseHour(times.get(i).asText());
                if (t.isBefore(start) || t.isAfter(end)) continue;
                points.add(new Ww3ForecastPoint(
                        t.toString(),
                        num(hourly, "wave_height", i),
                        num(hourly, "wave_period", i),
                        num(hourly, "wave_direction", i),
                        num(hourly, "swell_wave_height", i),
                        num(hourly, "swell_wave_period", i),
                        num(hourly, "swell_wave_direction", i),
                        num(hourly, "wind_wave_height", i),
                        num(hourly, "wind_wave_period", i),
                        num(hourly, "wind_wave_direction", i)
                ));
            }

            if (points.isEmpty()) {
                throw new IllegalStateException("Open-Meteo Marine returned no points in requested window");
            }

            double gridLat = root.path("latitude").asDouble(lat);
            double gridLon = root.path("longitude").asDouble(lon);
            return new Ww3PointForecast(gridLat, gridLon, points);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to fetch Open-Meteo Marine forecast", e);
        }
    }

    private static Instant parseHour(String raw) {
        // Open-Meteo iso8601 hourly: "2026-07-31T20:00"
        if (raw.endsWith("Z")) return Instant.parse(raw);
        return LocalDateTime.parse(raw, HOUR).toInstant(ZoneOffset.UTC);
    }

    private static Double num(JsonNode hourly, String field, int i) {
        JsonNode arr = hourly.path(field);
        if (!arr.isArray() || i >= arr.size() || arr.get(i).isNull()) return null;
        return arr.get(i).asDouble();
    }

    private static String truncate(String s) {
        if (s == null) return "";
        return s.length() <= 400 ? s : s.substring(0, 400) + "...";
    }
}
