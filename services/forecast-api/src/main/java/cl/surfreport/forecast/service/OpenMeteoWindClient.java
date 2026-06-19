package cl.surfreport.forecast.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

@ApplicationScoped
public class OpenMeteoWindClient {

    private static final String BASE_URL = "https://api.open-meteo.com/v1/forecast";
    private static final DateTimeFormatter ISO_LOCAL = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final int MAX_FORECAST_DAYS = 16;

    private final HttpClient http = HttpClient.newHttpClient();

    @Inject
    ObjectMapper mapper;

    public WindSeries fetchWindForecastUtc(double lat, double lon) {
        try {
            String url = BASE_URL
                    + "?latitude=" + enc(Double.toString(lat))
                    + "&longitude=" + enc(Double.toString(lon))
                    + "&hourly=" + enc("wind_speed_10m,wind_direction_10m,wind_gusts_10m,precipitation")
                    + "&timezone=" + enc("GMT")
                    + "&timeformat=" + enc("iso8601")
                    + "&forecast_days=" + enc(Integer.toString(MAX_FORECAST_DAYS));

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new IllegalStateException("Open-Meteo HTTP " + resp.statusCode() + ": " + resp.body());
            }

            JsonNode root = mapper.readTree(resp.body());
            JsonNode hourly = root.path("hourly");
            JsonNode times = hourly.path("time");
            JsonNode speed = hourly.path("wind_speed_10m");
            JsonNode dir = hourly.path("wind_direction_10m");
            JsonNode gusts = hourly.path("wind_gusts_10m");
            JsonNode precip = hourly.path("precipitation");

            Map<Instant, WindPoint> out = new HashMap<>();
            int n = times.size();
            for (int i = 0; i < n; i++) {
                String t = times.get(i).asText();
                Instant time = LocalDateTime.parse(t, ISO_LOCAL).toInstant(ZoneOffset.UTC);

                Double s = i < speed.size() && !speed.get(i).isNull() ? speed.get(i).asDouble() : null;
                Double d = i < dir.size() && !dir.get(i).isNull() ? dir.get(i).asDouble() : null;
                Double g = i < gusts.size() && !gusts.get(i).isNull() ? gusts.get(i).asDouble() : null;
                Double pr = i < precip.size() && !precip.get(i).isNull() ? precip.get(i).asDouble() : null;

                out.put(time, new WindPoint(time, s, d, g, pr));
            }

            return new WindSeries(out);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to fetch wind from Open-Meteo", e);
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    public record WindPoint(Instant time, Double windSpeed10m, Double windDirection10m, Double windGusts10m, Double precipitationMm) {}

    public record WindSeries(Map<Instant, WindPoint> byTime) {
        public WindPoint at(Instant t) {
            if (t == null) return null;
            // Forecast points are hourly; match exact time first, otherwise truncate to hour.
            WindPoint exact = byTime.get(t);
            if (exact != null) return exact;
            Instant hour = t.truncatedTo(java.time.temporal.ChronoUnit.HOURS);
            return byTime.get(hour);
        }
    }
}

