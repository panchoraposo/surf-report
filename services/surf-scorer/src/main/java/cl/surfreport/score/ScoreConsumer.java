package cl.surfreport.score;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@ApplicationScoped
public class ScoreConsumer {

    private static final Logger LOG = Logger.getLogger(ScoreConsumer.class);

    @Inject
    ObjectMapper mapper;

    @Inject
    SpotPrefsRepository prefsRepo;

    @Inject
    SurfScoreHeuristics heuristics;

    @Inject
    OpenMeteoWindClient windClient;

    @Inject
    ScoreStore store;

    @Channel("spot-score-updated")
    Emitter<SpotScoreUpdatedEvent> out;

    private record WindCacheEntry(Instant fetchedAt, OpenMeteoWindClient.WindSeries series) {}

    private final Map<String, WindCacheEntry> windCache = new ConcurrentHashMap<>();

    @Incoming("score-in")
    @Transactional
    public void onMessage(Object payload) {
        try {
            JsonNode root = toJsonNode(payload);
            if (root.has("payload")) {
                handleDebezium(root);
            } else if (root.has("spot") && root.has("points")) {
                handleRaw(root);
            } else {
                LOG.debug("Ignoring unknown message format");
            }
        } catch (Exception e) {
            LOG.error("Failed to compute score", e);
            // Avoid fail-stop in reactive messaging; keep consumer alive in dev/demo.
        }
    }

    private void handleRaw(JsonNode root) throws Exception {
        String spotId = root.path("spot").path("id").asText();
        SpotPrefs prefs = prefsRepo.get(spotId);
        OpenMeteoWindClient.WindSeries wind = windForSpot(prefs);

        int scored = 0;
        for (JsonNode p : root.path("points")) {
            Instant t = Instant.parse(p.path("validTime").asText());
            Double thgt = asDouble(p.get("Thgt"));
            Double tper = asDouble(p.get("Tper"));
            Double tdir = asDouble(p.get("Tdir"));
            if (thgt == null || tper == null || tdir == null) continue;
            OpenMeteoWindClient.WindPoint wp = wind == null ? null : wind.at(t);
            ScoreResult r = heuristics.score(
                    prefs,
                    thgt,
                    tper,
                    tdir,
                    asDouble(p.get("whgt")),
                    wp == null ? null : wp.windSpeed10m(),
                    wp == null ? null : wp.windDirection10m(),
                    wp == null ? null : wp.windGusts10m()
            );
            store.upsertScore(spotId, t, r.score0to100(), r.reasonsJson());
            out.send(new SpotScoreUpdatedEvent(
                    spotId,
                    prefs.name(),
                    t.toString(),
                    r.score0to100(),
                    r.idealFor(),
                    mapper.readTree(r.reasonsJson())
            ));
            scored++;
        }
        if (scored > 0) {
            LOG.infof("Scored spot=%s points=%d", spotId, scored);
        }
    }

    private void handleDebezium(JsonNode root) throws Exception {
        JsonNode after = root.path("payload").path("after");
        if (after.isMissingNode() || after.isNull()) return;

        String spotId = after.path("spot_id").asText();
        SpotPrefs prefs = prefsRepo.get(spotId);
        OpenMeteoWindClient.WindSeries wind = windForSpot(prefs);

        Instant validTime = Instant.parse(after.path("valid_time").asText());
        Double thgt = asDouble(after.get("thgt"));
        Double tper = asDouble(after.get("tper"));
        Double tdir = asDouble(after.get("tdir"));
        if (thgt == null || tper == null || tdir == null) return;

        OpenMeteoWindClient.WindPoint wp = wind == null ? null : wind.at(validTime);
        ScoreResult r = heuristics.score(
                prefs,
                thgt,
                tper,
                tdir,
                asDouble(after.get("whgt")),
                wp == null ? null : wp.windSpeed10m(),
                wp == null ? null : wp.windDirection10m(),
                wp == null ? null : wp.windGusts10m()
        );
        store.upsertScore(spotId, validTime, r.score0to100(), r.reasonsJson());
        out.send(new SpotScoreUpdatedEvent(
                spotId,
                prefs.name(),
                validTime.toString(),
                r.score0to100(),
                r.idealFor(),
                mapper.readTree(r.reasonsJson())
        ));
        LOG.infof("Scored spot=%s validTime=%s score=%d", spotId, validTime, r.score0to100());
    }

    private OpenMeteoWindClient.WindSeries windForSpot(SpotPrefs prefs) {
        try {
            String key = prefs.id();
            WindCacheEntry cached = windCache.get(key);
            if (cached != null && Duration.between(cached.fetchedAt(), Instant.now()).toMinutes() < 30) {
                return cached.series();
            }
            OpenMeteoWindClient.WindSeries series = windClient.fetchWindForecastUtc(prefs.lat(), prefs.lon());
            windCache.put(key, new WindCacheEntry(Instant.now(), series));
            return series;
        } catch (Exception ignored) {
            return null;
        }
    }

    private JsonNode toJsonNode(Object payload) throws Exception {
        if (payload == null) return mapper.nullNode();
        if (payload instanceof JsonNode j) return j;
        if (payload instanceof String s) return mapper.readTree(s);
        return mapper.valueToTree(payload);
    }

    private static Double asDouble(JsonNode n) {
        if (n == null || n.isNull() || n.isMissingNode()) return null;
        if (n.isNumber()) return n.doubleValue();
        if (n.isTextual()) {
            String s = n.asText();
            if (s.isBlank() || "NaN".equalsIgnoreCase(s)) return null;
            try {
                return Double.parseDouble(s);
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }
}

