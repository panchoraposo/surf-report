package cl.surfreport.ingest;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class Ww3IngestScheduler {

    private static final Logger LOG = Logger.getLogger(Ww3IngestScheduler.class);

    @ConfigProperty(name = "surfreport.ww3.scheduleEvery")
    String every;

    @Inject
    Ww3IngestService service;

    @Scheduled(every = "{surfreport.ww3.scheduleEvery}")
    void run() {
        LOG.info("Running scheduled WW3 ingest");
        service.ingestOnce();
    }
}

