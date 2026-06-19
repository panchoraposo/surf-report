package cl.surfreport.forecast.config;

import cl.surfreport.forecast.db.Upserts;
import cl.surfreport.forecast.model.Spot;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

@ApplicationScoped
public class SpotSeeder {

    private static final Logger LOG = Logger.getLogger(SpotSeeder.class);

    @Inject
    SpotCatalog catalog;

    @Inject
    Upserts upserts;

    void onStart(@Observes StartupEvent ev) {
        for (Spot s : catalog.loadSpots()) {
            upserts.upsertSpot(s);
        }
        LOG.info("Seeded spots catalog into database");
    }
}

