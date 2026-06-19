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
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class OpenMeteoTideClient {

    private static final String BASE_URL = "https://marine-api.open-meteo.com/v1/marine";
    private static final DateTimeFormatter OPEN_METEO_LOCAL = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final int MAX_FORECAST_DAYS = 16;

    private final HttpClient http = HttpClient.newHttpClient();

    @Inject
    ObjectMapper mapper;

    /**
     * Fetch a forward-looking tide series using Open-Meteo's forecast horizon (up to 16 days).
     * We intentionally avoid start_hour/end_hour because Open-Meteo can reject ranges outside its available window.
     * Callers should slice the returned series to the range they need.
     */
    public TideSeries fetchSeaLevelHeightMslForecast(double lat, double lon, ZoneId zone) {
        try {
            String url = BASE_URL
                    + "?latitude=" + enc(Double.toString(lat))
                    + "&longitude=" + enc(Double.toString(lon))
                    + "&hourly=" + enc("sea_level_height_msl")
                    + "&timezone=" + enc(zone.getId())
                    + "&cell_selection=" + enc("sea")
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
            JsonNode heights = hourly.path("sea_level_height_msl");

            List<TidePoint> points = new ArrayList<>();
            int n = Math.min(times.size(), heights.size());
            for (int i = 0; i < n; i++) {
                String t = times.get(i).asText();
                Double h = heights.get(i).isNull() ? null : heights.get(i).asDouble();
                if (h == null) continue;

                // Open-Meteo returns local timestamps when timezone is set.
                LocalDateTime ldt = LocalDateTime.parse(t, OPEN_METEO_LOCAL);
                ZonedDateTime zdt = ldt.atZone(zone);
                points.add(new TidePoint(zdt.toOffsetDateTime(), h));
            }

            return new TideSeries(points);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to fetch tides from Open-Meteo", e);
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    public record TidePoint(OffsetDateTime time, double seaLevelHeightMsl) {}

    public record TideSeries(List<TidePoint> points) {
        public OffsetDateTime maxTime() {
            if (points.isEmpty()) return null;
            return points.get(points.size() - 1).time();
        }

        public TideSeries slice(OffsetDateTime startInclusive, OffsetDateTime endExclusive) {
            List<TidePoint> out = new ArrayList<>();
            for (TidePoint p : points) {
                if (p.time().isBefore(startInclusive)) continue;
                if (!p.time().isBefore(endExclusive)) break;
                out.add(p);
            }
            return new TideSeries(out);
        }

        public List<TideEvent> extremaEvents() {
            List<TideEvent> out = new ArrayList<>();
            if (points.size() < 3) return out;

            for (int i = 1; i < points.size() - 1; i++) {
                TidePoint prev = points.get(i - 1);
                TidePoint cur = points.get(i);
                TidePoint next = points.get(i + 1);

                double a = prev.seaLevelHeightMsl();
                double b = cur.seaLevelHeightMsl();
                double c = next.seaLevelHeightMsl();

                if (b > a && b > c) out.add(new TideEvent("high", cur.time(), b));
                if (b < a && b < c) out.add(new TideEvent("low", cur.time(), b));
            }

            return out;
        }
    }

    public record TideEvent(String type, OffsetDateTime time, double seaLevelHeightMsl) {}
}

