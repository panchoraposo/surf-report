package cl.surfreport.forecast;

import cl.surfreport.forecast.api.SpotForecastResponse;
import cl.surfreport.forecast.api.SpotContextResponse;
import cl.surfreport.forecast.api.SpotSummary;
import cl.surfreport.forecast.api.WeekendForecastResponse;
import cl.surfreport.forecast.service.ForecastQueryService;
import cl.surfreport.forecast.service.SpotContextService;
import cl.surfreport.forecast.service.WeekendForecastService;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;

@Path("/api")
@Produces(MediaType.APPLICATION_JSON)
public class ForecastResource {

    private final ForecastQueryService query;
    private final WeekendForecastService weekends;
    private final SpotContextService context;

    public ForecastResource(ForecastQueryService query, WeekendForecastService weekends, SpotContextService context) {
        this.query = query;
        this.weekends = weekends;
        this.context = context;
    }

    @GET
    public SpotSummary.Status status() {
        return new SpotSummary.Status("ok");
    }

    @GET
    @Path("/spots")
    public List<SpotSummary> spots() {
        return query.listSpots();
    }

    @GET
    @Path("/spots/{spotId}/forecast")
    public SpotForecastResponse spotForecast(
            @PathParam("spotId") String spotId,
            @QueryParam("hours") Integer hours
    ) {
        int h = hours == null ? 72 : Math.max(1, Math.min(hours, 240));
        return query.getSpotForecast(spotId, h);
    }

    @GET
    @Path("/spots/{spotId}/weekends")
    public WeekendForecastResponse spotWeekends(
            @PathParam("spotId") String spotId,
            @QueryParam("count") Integer count
    ) {
        int n = count == null ? 4 : Math.max(1, Math.min(count, 8));
        return weekends.getWeekendDetail(spotId, n);
    }

    @GET
    @Path("/spots/{spotId}/context")
    public SpotContextResponse spotContext(
            @PathParam("spotId") String spotId,
            @QueryParam("hours") Integer hours
    ) {
        int h = hours == null ? 96 : Math.max(1, Math.min(hours, 240));
        return context.getSpotContext(spotId, h);
    }
}
