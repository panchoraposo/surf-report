package cl.surfreport.mcp;

import io.quarkiverse.mcp.server.Tool;
import io.quarkiverse.mcp.server.ToolArg;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.rest.client.inject.RestClient;

@ApplicationScoped
public class SurfTools {

    @Inject
    @RestClient
    ForecastApiClient forecastApi;

    @Tool(description = "Lista los spots disponibles (Chile).")
    public String list_spots() {
        return forecastApi.listSpots();
    }

    @Tool(description = "Obtiene el pronóstico WW3 por spot para las próximas N horas.")
    public String get_spot_forecast(
            @ToolArg(description = "ID del spot, ej: punta_de_lobos") String spotId,
            @ToolArg(description = "Horizon en horas (1..240)") Integer hours
    ) {
        int h = hours == null ? 72 : Math.max(1, Math.min(hours, 240));
        return forecastApi.getSpotForecast(spotId, h);
    }
}

