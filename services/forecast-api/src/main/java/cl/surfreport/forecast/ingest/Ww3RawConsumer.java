package cl.surfreport.forecast.ingest;

import cl.surfreport.forecast.db.Upserts;
import cl.surfreport.forecast.model.Ww3RawForecastEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.jboss.logging.Logger;

import java.time.Instant;

@ApplicationScoped
public class Ww3RawConsumer {

    private static final Logger LOG = Logger.getLogger(Ww3RawConsumer.class);

    @Inject
    ObjectMapper mapper;

    @Inject
    Upserts upserts;

    @Incoming("forecast-ww3-raw-in")
    @Transactional
    public void onMessage(Object payload) {
        try {
            JsonNode node = toJsonNode(payload);
            Ww3RawForecastEvent event = mapper.treeToValue(node, Ww3RawForecastEvent.class);
            upserts.upsertSpot(event.spot());
            long runId = upserts.ensureModelRun(
                    event.source(),
                    Instant.parse(event.generatedAt()),
                    Instant.parse(event.startTime()),
                    Instant.parse(event.endTime())
            );
            int points = upserts.insertForecastPoints(event.spot().id(), runId, event.points());
            LOG.infof("Stored WW3 forecast spot=%s runId=%d points=%d", event.spot().id(), runId, points);
        } catch (Exception e) {
            LOG.error("Failed to process WW3 raw message", e);
            throw new RuntimeException(e);
        }
    }

    private JsonNode toJsonNode(Object payload) throws Exception {
        if (payload == null) return mapper.nullNode();
        if (payload instanceof JsonNode j) return j;
        if (payload instanceof String s) return mapper.readTree(s);
        return mapper.valueToTree(payload);
    }
}

