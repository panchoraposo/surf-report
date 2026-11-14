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

    @ConfigProperty(name = "surfreport.spots.includeIds", defaultValue = "all")
    String includeIds;

    @Inject
    SpotCatalog spotCatalog;

    @ConfigProperty(name = "surfreport.ww3.openMeteoFallback", defaultValue = "true")
    boolean openMeteoFallback;

    @Inject
    Ww3ErddapClient erddap;

    @Inject
    OpenMeteoMarineClient openMeteo;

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
                FetchResult fetched = fetchForecast(spot, start, end);
                Ww3RawForecastEvent event = new Ww3RawForecastEvent(
                        fetched.source(),
                        now.toString(),
                        start.toString(),
                        end.toString(),
                        spot,
                        fetched.forecast().gridLat(),
                        fetched.forecast().gridLon(),
                        fetched.forecast().points()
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

    private FetchResult fetchForecast(Spot spot, Instant start, Instant end) {
        Exception erddapError = null;
        try {
            Ww3PointForecast erddapForecast = erddap.fetchPointForecast(spot.lat(), spot.lon(), start, end);
            if (hasUsableWaves(erddapForecast)) {
                return new FetchResult("WW3_ERDDAP", erddapForecast);
            }
            erddapError = new IllegalStateException("ERDDAP returned no usable wave heights");
            LOG.warnf("ERDDAP returned no usable waves for %s; falling back to Open-Meteo Marine", spot.id());
        } catch (Exception e) {
            erddapError = e;
            LOG.warnf(e, "ERDDAP unavailable for %s; falling back to Open-Meteo Marine", spot.id());
        }
        if (!openMeteoFallback) {
            if (erddapError instanceof RuntimeException re) throw re;
            throw new IllegalStateException("ERDDAP forecast unusable for " + spot.id(), erddapError);
        }
        return new FetchResult("OPEN_METEO_MARINE", openMeteo.fetchPointForecast(spot.lat(), spot.lon(), start, end));
    }

    static boolean hasUsableWaves(Ww3PointForecast forecast) {
        if (forecast == null || forecast.points() == null) return false;
        int usable = 0;
        for (Ww3ForecastPoint p : forecast.points()) {
            if (p.Thgt() != null || p.shgt() != null) usable++;
            if (usable >= 3) return true;
        }
        return false;
    }

    private record FetchResult(String source, Ww3PointForecast forecast) {}

    private static Set<String> parseIncludeIds(String raw) {
        if (raw == null) return Set.of();
        String s = raw.trim();
        if (s.isEmpty() || s.equalsIgnoreCase("all") || s.equals("*")) return Set.of();
        return java.util.Arrays.stream(s.split(","))
                .map(String::trim)
                .filter(x -> !x.isEmpty())
                .collect(Collectors.toSet());
    }
}

