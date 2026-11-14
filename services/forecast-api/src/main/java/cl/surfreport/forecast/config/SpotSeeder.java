package cl.surfreport.forecast.config;

import cl.surfreport.forecast.db.Upserts;
import cl.surfreport.forecast.model.Spot;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.stream.Collectors;

@ApplicationScoped
public class SpotSeeder {

    private static final Logger LOG = Logger.getLogger(SpotSeeder.class);

    @Inject
    SpotCatalog catalog;

    @Inject
    Upserts upserts;

    void onStart(@Observes StartupEvent ev) {
        var spots = catalog.loadSpots();
        for (Spot s : spots) {
            upserts.upsertSpot(s);
        }
        int removed = upserts.deleteSpotsExcept(spots.stream().map(Spot::id).collect(Collectors.toSet()));
        LOG.infof("Seeded spots catalog into database (removed=%d)", removed);
    }
}

