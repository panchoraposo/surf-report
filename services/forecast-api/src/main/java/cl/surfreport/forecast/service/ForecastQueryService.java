package cl.surfreport.forecast.service;

import cl.surfreport.forecast.api.SpotForecastResponse;
import cl.surfreport.forecast.api.SpotSummary;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class ForecastQueryService {

    @Inject
    EntityManager em;

    @Inject
    OpenMeteoWindClient windClient;

    public List<SpotSummary> listSpots() {
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery("""
                select id, name, lat, lon,
                       preferred_swell_dir_deg_min, preferred_swell_dir_deg_max,
                       preferred_wind_from_deg_min, preferred_wind_from_deg_max,
                       good_min_height_m, epic_min_height_m,
                       good_min_period_s, epic_min_period_s,
                       good_min_power_kwm, epic_min_power_kwm,
                       epic_max_wind_kmh, epic_max_rain_mmh,
                       preferred_tide, tide_notes, wind_notes
                from spots
                order by name asc
                """).getResultList();

        List<SpotSummary> out = new ArrayList<>();
        for (Object[] r : rows) {
            out.add(new SpotSummary(
                    (String) r[0],
                    (String) r[1],
                    ((Number) r[2]).doubleValue(),
                    ((Number) r[3]).doubleValue(),
                    (Integer) r[4],
                    (Integer) r[5],
                    (Integer) r[6],
                    (Integer) r[7],
                    (Double) r[8],
                    (Double) r[9],
                    (Double) r[10],
                    (Double) r[11],
                    (Double) r[12],
                    (Double) r[13],
                    (Double) r[14],
                    (Double) r[15],
                    (String) r[16],
                    (String) r[17],
                    (String) r[18]
            ));
        }
        return out;
    }

    public SpotForecastResponse getSpotForecast(String spotId, int hours) {
        Object[] spotRow = (Object[]) em.createNativeQuery("""
                select id, name, lat, lon from spots where id = ?1
                """).setParameter(1, spotId).getSingleResult();

        String name = (String) spotRow[1];
        double lat = ((Number) spotRow[2]).doubleValue();
        double lon = ((Number) spotRow[3]).doubleValue();

        // Latest run for this spot (by generated_at)
        Object genObj = em.createNativeQuery("""
                select max(mr.generated_at)
                from model_runs mr
                join forecast_points fp on fp.model_run_id = mr.id
                where fp.spot_id = ?1
                """).setParameter(1, spotId).getSingleResult();

        Instant generatedAt = toInstant(genObj);

        @SuppressWarnings("unchecked")
        List<Object[]> points = em.createNativeQuery("""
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
                order by fp.valid_time asc
                limit ?2
                """)
                .setParameter(1, spotId)
                .setParameter(2, hours)
                .getResultList();

        OpenMeteoWindClient.WindSeries wind = null;
        try {
            wind = windClient.fetchWindForecastUtc(lat, lon);
        } catch (Exception ignored) {
            // Degrade gracefully: wind fields will be null.
        }

        List<SpotForecastResponse.ForecastPointDto> dto = new ArrayList<>();
        for (Object[] p : points) {
            Instant vt = toInstant(p[0]);
            OpenMeteoWindClient.WindPoint wp = (wind == null) ? null : wind.at(vt);
            Double thgt = (Double) p[1];
            Double tper = (Double) p[2];
            Double shgt = (Double) p[4];
            Double sper = (Double) p[5];
            dto.add(new SpotForecastResponse.ForecastPointDto(
                    vt,
                    thgt,
                    tper,
                    (Double) p[3],
                    shgt,
                    sper,
                    (Double) p[6],
                    (Double) p[7],
                    (Double) p[8],
                    (Double) p[9],
                    wp == null ? null : wp.windSpeed10m(),
                    wp == null ? null : wp.windDirection10m(),
                    wp == null ? null : wp.windGusts10m(),
                    wp == null ? null : wp.precipitationMm(),
                    WaveEnergy.wavePowerKwPerM(thgt, tper),
                    WaveEnergy.wavePowerKwPerM(shgt, sper)
            ));
        }

        return new SpotForecastResponse(spotId, name, generatedAt, dto);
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

