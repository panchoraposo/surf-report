package cl.surfreport.score;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/")
public class ScoreWorker {

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Status status() {
        return new Status("ok");
    }

    public record Status(String status) {}
}
