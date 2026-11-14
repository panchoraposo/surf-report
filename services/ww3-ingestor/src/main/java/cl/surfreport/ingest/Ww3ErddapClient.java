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
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class Ww3ErddapClient {

    private static final DateTimeFormatter ERDDAP_TIME = DateTimeFormatter.ISO_INSTANT;
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(30);
    private static final java.util.regex.Pattern AXIS_MAX = java.util.regex.Pattern.compile(
            "axis maximum=([0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9:.]+Z)(?: \\(and even ([0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9:.]+Z)\\))?"
    );

    @ConfigProperty(name = "surfreport.ww3.erddapBaseUrl")
    String baseUrl;

    @ConfigProperty(name = "surfreport.ww3.bestCell.enabled", defaultValue = "true")
    boolean bestCellEnabled;

    @Inject
    ObjectMapper mapper;

    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();

    private String baseUrlJson() {
        String b = baseUrl == null ? "" : baseUrl.trim();
        int q = b.indexOf('?');
        if (q >= 0) b = b.substring(0, q);
        if (b.endsWith("/")) b = b.substring(0, b.length() - 1);

        // Allow configuring the dataset without specifying an output format.
        // ERDDAP GridDAP JSON requires a ".json" extension:
        //   .../erddap/griddap/<datasetId>.json?var[...]
        if (b.endsWith(".html")) b = b.substring(0, b.length() - 5) + ".json";
        if (!b.endsWith(".json")) b = b + ".json";
        return b;
    }

    public Ww3PointForecast fetchPointForecast(double lat, double lon, Instant start, Instant end) {
        try {
            return fetchPointForecastInternal(lat, lon, start, end, false);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to fetch ERDDAP WW3 forecast", e);
        }
    }

    private Ww3PointForecast fetchPointForecastInternal(double lat, double lon, Instant start, Instant end, boolean retried) throws Exception {
            double lon360 = lon < 0 ? (lon + 360.0) : lon;
            // Prefer a direct single-cell fetch first (fast). If the cell is masked/null, fallback to best-cell search.
            try {
                Ww3PointForecast direct = fetchWithCell(lat, lon, start, end, new GridCell(lat, lon360));
                if (hasUsableData(direct)) return direct;
            } catch (Exception ignored) {
            }

            if (!bestCellEnabled) {
                return fetchWithCell(lat, lon, start, end, new GridCell(lat, lon360));
            }

            // Picking the best ocean cell does not need the full forecast horizon.
            // Limiting it avoids huge ERDDAP responses for long horizons (e.g., 168h).
            Instant cellEnd = start.plus(6, ChronoUnit.HOURS);
            if (cellEnd.isAfter(end)) cellEnd = end;
            GridCell cell = selectBestCell(lat, lon360, start, cellEnd);

            // ERDDAP: specify a single value as start:stride:stop.
            String timeStart = ERDDAP_TIME.format(start);
            String timeEnd = ERDDAP_TIME.format(end);

            try {
                return fetchWithCell(lat, lon, start, end, cell);
            } catch (Exception e) {
                // ERDDAP returns 404 if stop exceeds the dataset's time axis max.
                // When we request a longer horizon than currently available, clamp and retry once.
                if (!retried && e.getMessage() != null && e.getMessage().contains("ERDDAP HTTP 404")) {
                    Instant max = tryParseAxisMaximum(e.getMessage());
                    if (max != null && max.isAfter(start) && max.isBefore(end)) {
                        return fetchPointForecastInternal(lat, lon, start, max, true);
                    }
                }
                throw e;
            }
    }

    private Ww3PointForecast fetchWithCell(double lat, double lon, Instant start, Instant end, GridCell cell) throws Exception {
        String timeStart = ERDDAP_TIME.format(start);
        String timeEnd = ERDDAP_TIME.format(end);

        String[] vars = new String[]{"Thgt", "Tper", "Tdir", "shgt", "sper", "sdir", "whgt", "wper", "wdir"};
        List<String> varExprs = new ArrayList<>();
        for (String v : vars) {
            varExprs.add(v +
                    "[(" + timeStart + "):1:(" + timeEnd + ")]" +
                    "[(0.0):1:(0.0)]" +
                    "[(" + cell.lat + "):1:(" + cell.lat + ")]" +
                    "[(" + cell.lon360 + "):1:(" + cell.lon360 + ")]"
            );
        }

        String query = String.join(",", varExprs);
        URI uri = URI.create(baseUrlJson() + "?" + query);

        HttpRequest req = HttpRequest.newBuilder()
                .uri(uri)
                .header("Accept", "application/json")
                .timeout(HTTP_TIMEOUT)
                .GET()
                .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("ERDDAP HTTP " + resp.statusCode() + ": " + truncate(resp.body()));
        }

        JsonNode root = mapper.readTree(resp.body());
        JsonNode table = root.path("table");
        List<String> colNames = new ArrayList<>();
        for (JsonNode n : table.path("columnNames")) {
            colNames.add(n.asText());
        }

        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < colNames.size(); i++) {
            idx.put(colNames.get(i), i);
        }

        List<Ww3ForecastPoint> points = new ArrayList<>();
        Double gridLat = null;
        Double gridLon = null;

        for (JsonNode row : table.path("rows")) {
            String t = getText(row, idx, "time");
            gridLat = getDouble(row, idx, "latitude");
            gridLon = getDouble(row, idx, "longitude");
            points.add(new Ww3ForecastPoint(
                    t,
                    getDouble(row, idx, "Thgt"),
                    getDouble(row, idx, "Tper"),
                    getDouble(row, idx, "Tdir"),
                    getDouble(row, idx, "shgt"),
                    getDouble(row, idx, "sper"),
                    getDouble(row, idx, "sdir"),
                    getDouble(row, idx, "whgt"),
                    getDouble(row, idx, "wper"),
                    getDouble(row, idx, "wdir")
            ));
        }

        return new Ww3PointForecast(gridLat == null ? lat : gridLat, gridLon == null ? lon : gridLon, points);
    }

    private static boolean hasUsableData(Ww3PointForecast pf) {
        if (pf == null || pf.points() == null) return false;
        int nonNull = 0;
        for (Ww3ForecastPoint p : pf.points()) {
            if (p.Thgt() != null) nonNull++;
            if (nonNull >= 3) return true;
        }
        return false;
    }

    private static Instant tryParseAxisMaximum(String body) {
        if (body == null || body.isBlank()) return null;
        var m = AXIS_MAX.matcher(body);
        if (!m.find()) return null;
        String primary = m.group(1);
        String even = m.group(2);
        // Prefer the more conservative max if present ("and even ...").
        String iso = (even != null && !even.isBlank()) ? even : primary;
        try {
            return Instant.parse(iso);
        } catch (Exception ignored) {
            return null;
        }
    }

    private GridCell selectBestCell(double lat, double lon360, Instant start, Instant end) {
        // WW3 grids can mask coastal/land points with null values.
        // Query a small box around the spot and select the cell with the most non-null Thgt samples.
        // Keep this query small: it's only to find an ocean cell near-coast.
        // Wider box to reliably find an ocean cell near the coast.
        double latMin = lat - 0.5;
        double latMax = lat + 0.5;
        double lonMin = lon360 - 0.5;
        double lonMax = lon360 + 0.5;

        String timeStart = ERDDAP_TIME.format(start);
        String timeEnd = ERDDAP_TIME.format(end);

        String query = "Thgt" +
                // keep it dense but short in time window (caller already clamps end)
                "[(" + timeStart + "):1:(" + timeEnd + ")]" +
                "[(0.0):1:(0.0)]" +
                "[(" + latMin + "):1:(" + latMax + ")]" +
                "[(" + lonMin + "):1:(" + lonMax + ")]";

        URI uri = URI.create(baseUrlJson() + "?" + query);

        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(uri)
                    .header("Accept", "application/json")
                    .timeout(HTTP_TIMEOUT)
                    .GET()
                    .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                return new GridCell(lat, lon360);
            }

            JsonNode root = mapper.readTree(resp.body());
            JsonNode table = root.path("table");
            List<String> colNames = new ArrayList<>();
            for (JsonNode n : table.path("columnNames")) colNames.add(n.asText());
            Map<String, Integer> idx = new HashMap<>();
            for (int i = 0; i < colNames.size(); i++) idx.put(colNames.get(i), i);

            // cellKey -> score
            record Score(int nonNull, double dist2) {}
            Map<String, Score> best = new HashMap<>();

            for (JsonNode row : table.path("rows")) {
                Double rLat = getDouble(row, idx, "latitude");
                Double rLon = getDouble(row, idx, "longitude");
                Double thgt = getDouble(row, idx, "Thgt");
                if (rLat == null || rLon == null) continue;
                String key = rLat + "|" + rLon;
                Score s = best.get(key);
                int nonNull = (s == null ? 0 : s.nonNull) + (thgt == null ? 0 : 1);
                double d2 = (rLat - lat) * (rLat - lat) + (rLon - lon360) * (rLon - lon360);
                best.put(key, new Score(nonNull, d2));
            }

            GridCell chosen = new GridCell(lat, lon360);
            int bestNonNull = -1;
            double bestDist2 = Double.POSITIVE_INFINITY;
            for (Map.Entry<String, Score> e : best.entrySet()) {
                Score s = e.getValue();
                if (s.nonNull < bestNonNull) continue;
                if (s.nonNull == bestNonNull && s.dist2 >= bestDist2) continue;

                String[] parts = e.getKey().split("\\|");
                chosen = new GridCell(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]));
                bestNonNull = s.nonNull;
                bestDist2 = s.dist2;
            }

            return chosen;
        } catch (Exception ignored) {
            return new GridCell(lat, lon360);
        }
    }

    private record GridCell(double lat, double lon360) {}

    public static Instant truncateToHourUtc(Instant in) {
        ZonedDateTime z = in.atZone(ZoneOffset.UTC);
        return z.withMinute(0).withSecond(0).withNano(0).toInstant();
    }

    private static String getText(JsonNode row, Map<String, Integer> idx, String col) {
        Integer i = idx.get(col);
        if (i == null) return null;
        JsonNode v = row.get(i);
        return v == null || v.isNull() ? null : v.asText();
    }

    private static Double getDouble(JsonNode row, Map<String, Integer> idx, String col) {
        Integer i = idx.get(col);
        if (i == null) return null;
        JsonNode v = row.get(i);
        if (v == null || v.isNull()) return null;
        if (v.isNumber()) return v.doubleValue();
        String s = v.asText();
        if (s == null || s.isBlank() || "NaN".equalsIgnoreCase(s)) return null;
        try {
            return Double.parseDouble(s);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String truncate(String s) {
        if (s == null) return "";
        return s.length() <= 600 ? s : s.substring(0, 600) + "...";
    }
}

