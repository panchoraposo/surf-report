package cl.surfreport.score;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@ApplicationScoped
public class SpotPrefsRepository {

    @Inject
    EntityManager em;

    @Inject
    SpotCatalog catalog;

    private final Map<String, SpotPrefs> cache = new ConcurrentHashMap<>();

    public SpotPrefs get(String spotId) {
        return cache.computeIfAbsent(spotId, this::load);
    }

    private SpotPrefs load(String spotId) {
        // Prefer DB (prod path). In local dev we may not have the schema, so fallback to spots.json.
        try {
            Object[] r = (Object[]) em.createNativeQuery("""
                    select id, name, lat, lon,
                           preferred_swell_dir_deg_min, preferred_swell_dir_deg_max,
                           preferred_wind_from_deg_min, preferred_wind_from_deg_max,
                           good_min_power_kwm, epic_min_power_kwm
                    from spots
                    where id = ?1
                    """)
                    .setParameter(1, spotId)
                    .getSingleResult();

            return new SpotPrefs(
                    (String) r[0],
                    (String) r[1],
                    ((Number) r[2]).doubleValue(),
                    ((Number) r[3]).doubleValue(),
                    (Integer) r[4],
                    (Integer) r[5],
                    (Integer) r[6],
                    (Integer) r[7],
                    (Double) r[8],
                    (Double) r[9]
            );
        } catch (Exception ignored) {
            List<SpotPrefs> all = catalog.load();
            for (SpotPrefs p : all) {
                if (spotId.equals(p.id())) {
                    return p;
                }
            }
            throw new IllegalStateException("Unknown spot: " + spotId);
        }
    }
}

