package cl.surfreport.forecast.service;

import cl.surfreport.forecast.api.SpotContextResponse;
import cl.surfreport.forecast.api.SpotContextResponse.DaylightDayDto;
import cl.surfreport.forecast.api.SpotContextResponse.TideDayDto;
import cl.surfreport.forecast.api.SpotContextResponse.TideEventDto;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class SpotContextService {

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("America/Santiago");

    @Inject
    EntityManager em;

    @Inject
    OpenMeteoTideClient tideClient;

    @Inject
    OpenMeteoSunClient sunClient;

    public SpotContextResponse getSpotContext(String spotId, int hours) {
        Object[] spot = (Object[]) em.createNativeQuery("""
                select id, lat, lon
                from spots
                where id = ?1
                """).setParameter(1, spotId).getSingleResult();

        double lat = ((Number) spot[1]).doubleValue();
        double lon = ((Number) spot[2]).doubleValue();

        ZonedDateTime startZ = ZonedDateTime.now(DEFAULT_ZONE).withMinute(0).withSecond(0).withNano(0);
        ZonedDateTime endZ = startZ.plusHours(Math.max(1, Math.min(hours, 240)));

        OpenMeteoTideClient.TideSeries tideForecast;
        try {
            tideForecast = tideClient.fetchSeaLevelHeightMslForecast(lat, lon, DEFAULT_ZONE);
        } catch (Exception e) {
            return new SpotContextResponse(
                    spotId,
                    DEFAULT_ZONE.getId(),
                    new SpotContextResponse.TideDto(List.of(), List.of()),
                    new SpotContextResponse.DaylightDto(List.of())
            );
        }

        OffsetDateTime start = startZ.toOffsetDateTime();
        OffsetDateTime end = endZ.toOffsetDateTime();
        if (tideForecast.maxTime() == null || end.isAfter(tideForecast.maxTime())) {
            return new SpotContextResponse(
                    spotId,
                    DEFAULT_ZONE.getId(),
                    new SpotContextResponse.TideDto(List.of(), List.of()),
                    new SpotContextResponse.DaylightDto(daylightDays(lat, lon))
            );
        }

        OpenMeteoTideClient.TideSeries sliced = tideForecast.slice(start, end);
        List<OpenMeteoTideClient.TideEvent> extrema = sliced.extremaEvents();

        List<TideEventDto> events = new ArrayList<>();
        for (OpenMeteoTideClient.TideEvent e : extrema.stream().sorted(Comparator.comparing(OpenMeteoTideClient.TideEvent::time)).toList()) {
            events.add(new TideEventDto(e.type(), e.time().toString(), e.seaLevelHeightMsl()));
        }

        List<TideDayDto> days = groupByDay(events);
        return new SpotContextResponse(
                spotId,
                DEFAULT_ZONE.getId(),
                new SpotContextResponse.TideDto(events, days),
                new SpotContextResponse.DaylightDto(daylightDays(lat, lon))
        );
    }

    private List<DaylightDayDto> daylightDays(double lat, double lon) {
        try {
            OpenMeteoSunClient.DaylightForecast f = sunClient.fetchDaylightForecast(lat, lon, DEFAULT_ZONE);
            List<DaylightDayDto> out = new ArrayList<>();
            for (OpenMeteoSunClient.DaylightDay d : f.days()) {
                out.add(new DaylightDayDto(d.date().toString(), d.sunrise(), d.sunset()));
            }
            return out;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private static List<TideDayDto> groupByDay(List<TideEventDto> events) {
        Map<String, List<TideEventDto>> byDay = new LinkedHashMap<>();
        for (TideEventDto e : events) {
            String date = OffsetDateTime.parse(e.time()).toLocalDate().toString();
            byDay.computeIfAbsent(date, __ -> new ArrayList<>()).add(e);
        }

        List<TideDayDto> days = new ArrayList<>();
        for (var entry : byDay.entrySet()) {
            List<TideEventDto> highs = entry.getValue().stream().filter(x -> "high".equals(x.type()))
                    .sorted(Comparator.comparing(x -> OffsetDateTime.parse(x.time())))
                    .toList();
            List<TideEventDto> lows = entry.getValue().stream().filter(x -> "low".equals(x.type()))
                    .sorted(Comparator.comparing(x -> OffsetDateTime.parse(x.time())))
                    .toList();
            days.add(new TideDayDto(entry.getKey(), highs, lows));
        }
        return days;
    }
}

