package cl.surfreport.ingest;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
public class Ww3IngestService {

    private static final Logger LOG = Logger.getLogger(Ww3IngestService.class);

    @ConfigProperty(name = "surfreport.ww3.horizonHours")
    int horizonHours;

    @ConfigProperty(name = "surfreport.spots.includeIds", defaultValue = "")
    String includeIds;

    @Inject
    SpotCatalog spotCatalog;

    @Inject
    Ww3ErddapClient erddap;

    @Channel("forecast-ww3-raw")
    Emitter<Ww3RawForecastEvent> out;

    public IngestResult ingestOnce() {
        Instant now = Instant.now();
        Instant start = Ww3ErddapClient.truncateToHourUtc(now);
        Instant end = start.plus(horizonHours, ChronoUnit.HOURS);

        List<Spot> all = spotCatalog.loadSpots();
        Set<String> allow = parseIncludeIds(includeIds);
        List<Spot> spots = allow.isEmpty() ? all : all.stream().filter(s -> allow.contains(s.id())).toList();
        List<String> errors = new ArrayList<>();
        int published = 0;

        for (Spot spot : spots) {
            try {
                Ww3PointForecast pf = erddap.fetchPointForecast(spot.lat(), spot.lon(), start, end);
                Ww3RawForecastEvent event = new Ww3RawForecastEvent(
                        "WW3_ERDDAP_WaveWatch_2026",
                        now.toString(),
                        start.toString(),
                        end.toString(),
                        spot,
                        pf.gridLat(),
                        pf.gridLon(),
                        pf.points()
                );
                out.send(event);
                published++;
            } catch (Exception e) {
                String msg = spot.id() + ": " + e.getMessage();
                LOG.warn("WW3 ingest failed for " + spot.id(), e);
                errors.add(msg);
            }
        }

        return new IngestResult(now.toString(), spots.size(), published, errors);
    }

    private static Set<String> parseIncludeIds(String raw) {
        if (raw == null) return Set.of();
        String s = raw.trim();
        if (s.isEmpty()) return Set.of();
        return java.util.Arrays.stream(s.split(","))
                .map(String::trim)
                .filter(x -> !x.isEmpty())
                .collect(Collectors.toSet());
    }
}

