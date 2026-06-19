package cl.surfreport.forecast.service;

import cl.surfreport.forecast.api.SpotForecastResponse;
import cl.surfreport.forecast.api.WeekendForecastResponse;
import cl.surfreport.forecast.api.WeekendForecastResponse.RecommendationDto;
import cl.surfreport.forecast.api.WeekendForecastResponse.TideDto;
import cl.surfreport.forecast.api.WeekendForecastResponse.TideDayDto;
import cl.surfreport.forecast.api.WeekendForecastResponse.TideEventDto;
import cl.surfreport.forecast.api.WeekendForecastResponse.TidePointDto;
import cl.surfreport.forecast.api.WeekendForecastResponse.WeekendDto;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class WeekendForecastService {

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Santiago");

    @Inject
    EntityManager em;

    @Inject
    OpenMeteoTideClient tideClient;

    public WeekendForecastResponse getWeekendDetail(String spotId, int count) {
        Object[] spot = (Object[]) em.createNativeQuery("""
                select id, name, lat, lon, preferred_tide, tide_notes
                from spots
                where id = ?1
                """).setParameter(1, spotId).getSingleResult();

        String name = (String) spot[1];
        double lat = ((Number) spot[2]).doubleValue();
        double lon = ((Number) spot[3]).doubleValue();
        String preferredTide = (String) spot[4];
        String tideNotes = (String) spot[5];

        List<WeekendDto> weekends = new ArrayList<>();

        OpenMeteoTideClient.TideSeries tideForecast = null;
        OffsetDateTime tideMax = null;
        try {
            tideForecast = tideClient.fetchSeaLevelHeightMslForecast(lat, lon, DEFAULT_ZONE);
            tideMax = tideForecast.maxTime();
        } catch (Exception ignored) {
            // Degrade gracefully: weekends will still return wave points + recommendations.
        }

        ZonedDateTime now = ZonedDateTime.now(DEFAULT_ZONE);
        LocalDate nextSaturday = now.toLocalDate();
        while (nextSaturday.getDayOfWeek() != DayOfWeek.SATURDAY) {
            nextSaturday = nextSaturday.plusDays(1);
        }

        int n = Math.max(1, Math.min(count, 8));
        for (int i = 0; i < n; i++) {
            LocalDate sat = nextSaturday.plusWeeks(i);
            LocalDateTime startLocal = sat.atStartOfDay();
            LocalDateTime endLocal = sat.plusDays(2).atStartOfDay(); // Monday 00:00

            Instant startUtc = startLocal.atZone(DEFAULT_ZONE).toInstant();
            Instant endUtc = endLocal.atZone(DEFAULT_ZONE).toInstant();

            List<SpotForecastResponse.ForecastPointDto> points = loadPointsForRange(spotId, startUtc, endUtc);

            TideDto tideDto;
            try {
                OffsetDateTime start = startLocal.atZone(DEFAULT_ZONE).toOffsetDateTime();
                OffsetDateTime end = endLocal.atZone(DEFAULT_ZONE).toOffsetDateTime();

                if (tideForecast == null || tideMax == null || end.isAfter(tideMax)) {
                    tideDto = new TideDto(List.of(), List.of(), List.of());
                } else {
                    OpenMeteoTideClient.TideSeries sliced = tideForecast.slice(start, end);
                    tideDto = toTideDto(sliced);
                }
            } catch (Exception ignored) {
                tideDto = new TideDto(List.of(), List.of(), List.of());
            }

            List<RecommendationDto> recs = spotRecommendations(preferredTide, tideNotes, sat, tideDto.days());
            if (tideDto.days().isEmpty()) {
                recs = new ArrayList<>(recs);
                recs.add(new RecommendationDto(
                        "Mareas (no disponibles)",
                        null,
                        null,
                        "No se pudo calcular pleamar/bajamar para este fin de semana (fuera del horizonte o error del proveedor)."
                ));
            }

            weekends.add(new WeekendDto(
                    startLocal.atZone(DEFAULT_ZONE).toOffsetDateTime().toString(),
                    endLocal.atZone(DEFAULT_ZONE).toOffsetDateTime().toString(),
                    tideDto,
                    points,
                    recs
            ));
        }

        return new WeekendForecastResponse(spotId, name, DEFAULT_ZONE.getId(), weekends);
    }

    private List<SpotForecastResponse.ForecastPointDto> loadPointsForRange(String spotId, Instant startUtc, Instant endUtc) {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery("""
                select fp.valid_time, fp.thgt, fp.tper, fp.tdir, fp.shgt, fp.sper, fp.sdir, fp.whgt, fp.wper, fp.wdir
                from forecast_points fp
                join model_runs mr on mr.id = fp.model_run_id
                where fp.spot_id = ?1
                  and mr.generated_at = (
                    select max(mr2.generated_at)
                    from model_runs mr2
                    join forecast_points fp2 on fp2.model_run_id = mr2.id
                    where fp2.spot_id = ?1
                  )
                  and fp.valid_time >= ?2
                  and fp.valid_time < ?3
                order by fp.valid_time asc
                """)
                .setParameter(1, spotId)
                .setParameter(2, startUtc)
                .setParameter(3, endUtc)
                .getResultList();

        List<SpotForecastResponse.ForecastPointDto> out = new ArrayList<>();
        for (Object[] p : rows) {
            out.add(new SpotForecastResponse.ForecastPointDto(
                    toInstant(p[0]),
                    (Double) p[1],
                    (Double) p[2],
                    (Double) p[3],
                    (Double) p[4],
                    (Double) p[5],
                    (Double) p[6],
                    (Double) p[7],
                    (Double) p[8],
                    (Double) p[9],
                    null,
                    null,
                    null,
                    null,
                    null,
                    null
            ));
        }
        return out;
    }

    private static TideDto toTideDto(OpenMeteoTideClient.TideSeries tide) {
        List<TidePointDto> series = new ArrayList<>();
        for (OpenMeteoTideClient.TidePoint p : tide.points()) {
            series.add(new TidePointDto(p.time().toString(), p.seaLevelHeightMsl()));
        }

        List<OpenMeteoTideClient.TideEvent> events = tide.extremaEvents();
        List<TideEventDto> eventDtos = new ArrayList<>();

        events.stream()
                .sorted(Comparator.comparing(OpenMeteoTideClient.TideEvent::time))
                .forEach(e -> eventDtos.add(new TideEventDto(e.type(), e.time().toString(), e.seaLevelHeightMsl())));

        List<TideDayDto> days = groupByDay(eventDtos);
        return new TideDto(series, eventDtos, days);
    }

    private static List<TideDayDto> groupByDay(List<TideEventDto> events) {
        Map<LocalDate, List<TideEventDto>> byDay = new LinkedHashMap<>();
        for (TideEventDto e : events) {
            OffsetDateTime t = OffsetDateTime.parse(e.time());
            byDay.computeIfAbsent(t.toLocalDate(), __ -> new ArrayList<>()).add(e);
        }

        List<TideDayDto> days = new ArrayList<>();
        for (var entry : byDay.entrySet()) {
            List<TideEventDto> highs = entry.getValue().stream().filter(x -> "high".equals(x.type()))
                    .sorted(Comparator.comparing(x -> OffsetDateTime.parse(x.time())))
                    .toList();
            List<TideEventDto> lows = entry.getValue().stream().filter(x -> "low".equals(x.type()))
                    .sorted(Comparator.comparing(x -> OffsetDateTime.parse(x.time())))
                    .toList();
            days.add(new TideDayDto(entry.getKey().toString(), highs, lows));
        }
        return days;
    }

    private static List<RecommendationDto> spotRecommendations(String preferredTide, String tideNotes, LocalDate weekendStart, List<TideDayDto> days) {
        String pref = (preferredTide == null ? "" : preferredTide.trim().toLowerCase());
        String prefKind = pref.contains("high") ? "high" : pref.contains("low") ? "low" : "mid";

        List<RecommendationDto> recs = new ArrayList<>();

        String base = (tideNotes == null || tideNotes.isBlank())
                ? "Consejo general: marea media suele ser más consistente; evita el extremo que deje el spot muy seco o muy pasado."
                : tideNotes.trim();

        recs.add(new RecommendationDto("Perfil de marea del spot", null, null, base));

        for (TideDayDto d : days) {
            OffsetDateTime windowCenter = pickCenter(prefKind, d);
            if (windowCenter == null) continue;

            OffsetDateTime start;
            OffsetDateTime end;
            String title;
            String msg;

            if ("high".equals(prefKind)) {
                start = windowCenter.minusHours(2);
                end = windowCenter.plusHours(1);
                title = d.date() + " · Recomendación (pleamar)";
                msg = "Prioriza marea media/alta para tener más agua y mejor entrada. Si está muy grande, acorta cerca de la pleamar.";
            } else if ("low".equals(prefKind)) {
                start = windowCenter.minusHours(1);
                end = windowCenter.plusHours(1);
                title = d.date() + " · Recomendación (bajamar)";
                msg = "Si está chico, la bajamar puede dar más forma/velocidad. Ojo con secciones secas/rocas según el spot.";
            } else {
                start = windowCenter.minusMinutes(90);
                end = windowCenter.plusMinutes(90);
                title = d.date() + " · Recomendación (marea media)";
                msg = "Busca la marea media entre una bajamar y pleamar para consistencia y secciones más amigables.";
            }

            recs.add(new RecommendationDto(title, start.toString(), end.toString(), msg));
        }

        return recs;
    }

    private static OffsetDateTime pickCenter(String prefKind, TideDayDto day) {
        if ("high".equals(prefKind) && !day.highs().isEmpty()) {
            return day.highs().stream()
                    .max(Comparator.comparingDouble(e -> e.seaLevelHeightMsl() == null ? -999 : e.seaLevelHeightMsl()))
                    .map(e -> OffsetDateTime.parse(e.time()))
                    .orElse(null);
        }
        if ("low".equals(prefKind) && !day.lows().isEmpty()) {
            return day.lows().stream()
                    .min(Comparator.comparingDouble(e -> e.seaLevelHeightMsl() == null ? 999 : e.seaLevelHeightMsl()))
                    .map(e -> OffsetDateTime.parse(e.time()))
                    .orElse(null);
        }

        // mid: attempt to find midpoint between first low and first high (in time order)
        List<TideEventDto> ordered = new ArrayList<>();
        ordered.addAll(day.lows());
        ordered.addAll(day.highs());
        ordered.sort(Comparator.comparing(x -> OffsetDateTime.parse(x.time())));
        if (ordered.size() < 2) return null;

        OffsetDateTime a = OffsetDateTime.parse(ordered.get(0).time());
        OffsetDateTime b = OffsetDateTime.parse(ordered.get(1).time());
        long seconds = java.time.Duration.between(a, b).getSeconds();
        return a.plusSeconds(seconds / 2);
    }

    private static Instant toInstant(Object v) {
        if (v == null) return null;
        if (v instanceof Instant i) return i;
        if (v instanceof java.sql.Timestamp ts) return ts.toInstant();
        if (v instanceof java.util.Date d) return d.toInstant();
        if (v instanceof String s) return Instant.parse(s);
        throw new IllegalStateException("Unsupported time type: " + v.getClass());
    }
}

