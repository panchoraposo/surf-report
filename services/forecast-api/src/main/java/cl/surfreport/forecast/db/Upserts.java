package cl.surfreport.forecast.db;

import cl.surfreport.forecast.model.Spot;
import cl.surfreport.forecast.model.Ww3ForecastPoint;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

@ApplicationScoped
public class Upserts {

    @Inject
    EntityManager em;

    @Transactional
    public void upsertSpot(Spot s) {
        Instant now = Instant.now();
        em.createNativeQuery("""
                insert into spots(
                  id, name, lat, lon,
                  preferred_swell_dir_deg_min, preferred_swell_dir_deg_max,
                  preferred_wind_from_deg_min, preferred_wind_from_deg_max,
                  good_min_height_m, epic_min_height_m,
                  good_min_period_s, epic_min_period_s,
                  good_min_power_kwm, epic_min_power_kwm,
                  epic_max_wind_kmh, epic_max_rain_mmh,
                  preferred_tide, tide_notes, wind_notes,
                  created_at, updated_at
                )
                values (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17, ?18, ?19, now(), now())
                on conflict (id) do update set
                  name = excluded.name,
                  lat = excluded.lat,
                  lon = excluded.lon,
                  preferred_swell_dir_deg_min = excluded.preferred_swell_dir_deg_min,
                  preferred_swell_dir_deg_max = excluded.preferred_swell_dir_deg_max,
                  preferred_wind_from_deg_min = coalesce(excluded.preferred_wind_from_deg_min, spots.preferred_wind_from_deg_min),
                  preferred_wind_from_deg_max = coalesce(excluded.preferred_wind_from_deg_max, spots.preferred_wind_from_deg_max),
                  good_min_height_m = coalesce(excluded.good_min_height_m, spots.good_min_height_m),
                  epic_min_height_m = coalesce(excluded.epic_min_height_m, spots.epic_min_height_m),
                  good_min_period_s = coalesce(excluded.good_min_period_s, spots.good_min_period_s),
                  epic_min_period_s = coalesce(excluded.epic_min_period_s, spots.epic_min_period_s),
                  good_min_power_kwm = coalesce(excluded.good_min_power_kwm, spots.good_min_power_kwm),
                  epic_min_power_kwm = coalesce(excluded.epic_min_power_kwm, spots.epic_min_power_kwm),
                  epic_max_wind_kmh = coalesce(excluded.epic_max_wind_kmh, spots.epic_max_wind_kmh),
                  epic_max_rain_mmh = coalesce(excluded.epic_max_rain_mmh, spots.epic_max_rain_mmh),
                  preferred_tide = coalesce(excluded.preferred_tide, spots.preferred_tide),
                  tide_notes = coalesce(excluded.tide_notes, spots.tide_notes),
                  wind_notes = coalesce(excluded.wind_notes, spots.wind_notes),
                  updated_at = now()
                """)
                .setParameter(1, s.id())
                .setParameter(2, s.name())
                .setParameter(3, s.lat())
                .setParameter(4, s.lon())
                .setParameter(5, s.preferredSwellDirDegMin())
                .setParameter(6, s.preferredSwellDirDegMax())
                .setParameter(7, s.preferredWindFromDegMin())
                .setParameter(8, s.preferredWindFromDegMax())
                .setParameter(9, s.goodMinHeightM())
                .setParameter(10, s.epicMinHeightM())
                .setParameter(11, s.goodMinPeriodS())
                .setParameter(12, s.epicMinPeriodS())
                .setParameter(13, s.goodMinPowerKwPerM())
                .setParameter(14, s.epicMinPowerKwPerM())
                .setParameter(15, s.epicMaxWindKmh())
                .setParameter(16, s.epicMaxRainMmh())
                .setParameter(17, s.preferredTide())
                .setParameter(18, s.tideNotes())
                .setParameter(19, s.windNotes())
                .executeUpdate();
    }

    @Transactional
    public int deleteSpotsExcept(Collection<String> keepIds) {
        if (keepIds == null || keepIds.isEmpty()) return 0;
        @SuppressWarnings("unchecked")
        List<String> existing = em.createNativeQuery("select id from spots").getResultList();
        int removed = 0;
        for (String id : existing) {
            if (keepIds.contains(id)) continue;
            em.createNativeQuery("delete from spots where id = ?1")
                    .setParameter(1, id)
                    .executeUpdate();
            removed++;
        }
        return removed;
    }

    @Transactional
    public long ensureModelRun(String source, Instant generatedAt, Instant startTime, Instant endTime) {
        // Insert if missing
        em.createNativeQuery("""
                insert into model_runs(source, generated_at, start_time, end_time)
                values (?1, ?2, ?3, ?4)
                on conflict (source, generated_at) do nothing
                """)
                .setParameter(1, source)
                .setParameter(2, generatedAt)
                .setParameter(3, startTime)
                .setParameter(4, endTime)
                .executeUpdate();

        Object id = em.createNativeQuery("""
                select id from model_runs where source = ?1 and generated_at = ?2
                """)
                .setParameter(1, source)
                .setParameter(2, generatedAt)
                .getSingleResult();
        return ((Number) id).longValue();
    }

    @Transactional
    public int insertForecastPoints(String spotId, long modelRunId, List<Ww3ForecastPoint> points) {
        int written = 0;
        for (Ww3ForecastPoint p : points) {
            em.createNativeQuery("""
                    insert into forecast_points(
                      spot_id, model_run_id, valid_time,
                      thgt, tper, tdir,
                      shgt, sper, sdir,
                      whgt, wper, wdir
                    ) values (
                      ?1, ?2, ?3,
                      ?4, ?5, ?6,
                      ?7, ?8, ?9,
                      ?10, ?11, ?12
                    )
                    on conflict (spot_id, model_run_id, valid_time) do update set
                      thgt = excluded.thgt,
                      tper = excluded.tper,
                      tdir = excluded.tdir,
                      shgt = excluded.shgt,
                      sper = excluded.sper,
                      sdir = excluded.sdir,
                      whgt = excluded.whgt,
                      wper = excluded.wper,
                      wdir = excluded.wdir
                    """)
                    .setParameter(1, spotId)
                    .setParameter(2, modelRunId)
                    .setParameter(3, Instant.parse(p.validTime()))
                    .setParameter(4, p.Thgt())
                    .setParameter(5, p.Tper())
                    .setParameter(6, p.Tdir())
                    .setParameter(7, p.shgt())
                    .setParameter(8, p.sper())
                    .setParameter(9, p.sdir())
                    .setParameter(10, p.whgt())
                    .setParameter(11, p.wper())
                    .setParameter(12, p.wdir())
                    .executeUpdate();
            written++;
        }
        return written;
    }
}

