package cl.surfreport.mcp;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

@RegisterRestClient(configKey = "forecast-api")
@Path("/api")
public interface ForecastApiClient {

    @GET
    @Path("/spots")
    @Produces(MediaType.APPLICATION_JSON)
    String listSpots();

    @GET
    @Path("/spots/{spotId}/forecast")
    @Produces(MediaType.APPLICATION_JSON)
    String getSpotForecast(@PathParam("spotId") String spotId, @QueryParam("hours") Integer hours);
}

