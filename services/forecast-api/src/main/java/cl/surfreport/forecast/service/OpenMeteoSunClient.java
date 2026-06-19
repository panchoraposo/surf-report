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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class OpenMeteoSunClient {

    // Same base as wind: Open-Meteo Forecast API
    private static final String BASE_URL = "https://api.open-meteo.com/v1/forecast";
    private static final int MAX_FORECAST_DAYS = 16;

    private final HttpClient http = HttpClient.newHttpClient();

    @Inject
    ObjectMapper mapper;

    public DaylightForecast fetchDaylightForecast(double lat, double lon, ZoneId zone) {
        try {
            String url = BASE_URL
                    + "?latitude=" + enc(Double.toString(lat))
                    + "&longitude=" + enc(Double.toString(lon))
                    + "&daily=" + enc("sunrise,sunset")
                    + "&timezone=" + enc(zone.getId())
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
            JsonNode daily = root.path("daily");
            JsonNode time = daily.path("time");
            JsonNode sunrise = daily.path("sunrise");
            JsonNode sunset = daily.path("sunset");

            List<DaylightDay> days = new ArrayList<>();
            int n = time.size();
            for (int i = 0; i < n; i++) {
                String date = time.get(i).asText(); // yyyy-mm-dd
                String sr = i < sunrise.size() && !sunrise.get(i).isNull() ? sunrise.get(i).asText() : null;
                String ss = i < sunset.size() && !sunset.get(i).isNull() ? sunset.get(i).asText() : null;
                if (sr == null || ss == null) continue;
                days.add(new DaylightDay(LocalDate.parse(date), sr, ss));
            }

            return new DaylightForecast(days);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to fetch sunrise/sunset from Open-Meteo", e);
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    public record DaylightDay(LocalDate date, String sunrise, String sunset) {}

    public record DaylightForecast(List<DaylightDay> days) {}
}

