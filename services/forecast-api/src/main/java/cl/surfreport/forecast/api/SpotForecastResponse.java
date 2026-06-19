package cl.surfreport.forecast.api;

import java.time.Instant;
import java.util.List;

public record SpotForecastResponse(
        String spotId,
        String spotName,
        Instant modelGeneratedAt,
        List<ForecastPointDto> points
) {
    public record ForecastPointDto(
            Instant validTime,
            Double thgt,
            Double tper,
            Double tdir,
            Double shgt,
            Double sper,
            Double sdir,
            Double whgt,
            Double wper,
            Double wdir,
            Double windSpeed10m,
            Double windDirection10m,
            Double windGusts10m,
            Double precipitationMm,
            Double wavePowerKwPerM,
            Double swellPowerKwPerM
    ) {}
}

