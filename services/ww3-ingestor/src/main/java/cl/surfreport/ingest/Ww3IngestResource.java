package cl.surfreport.ingest;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.time.Instant;

@Path("/ingest")
public class Ww3IngestResource {

    @Inject
    Ww3IngestService ingestService;

    @Inject
    ObjectMapper mapper;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public IngestStatus status() {
        return new IngestStatus("ok", Instant.now().toString());
    }

    @POST
    @Path("/now")
    @Produces(MediaType.APPLICATION_JSON)
    public IngestResult ingestNow() {
        return ingestService.ingestOnce();
    }

    /**
     * Convenience endpoint for local demos (browser-friendly).
     * Prefer POST /ingest/now for programmatic use.
     */
    @GET
    @Path("/now")
    @Produces(MediaType.APPLICATION_JSON)
    public IngestResult ingestNowGet() {
        return ingestService.ingestOnce();
    }
}
