package cl.surfreport.forecast.model;

import java.util.List;

public record Ww3RawForecastEvent(
        String source,
        String generatedAt,
        String startTime,
        String endTime,
        Spot spot,
        double gridLat,
        double gridLon,
        List<Ww3ForecastPoint> points
) {}

