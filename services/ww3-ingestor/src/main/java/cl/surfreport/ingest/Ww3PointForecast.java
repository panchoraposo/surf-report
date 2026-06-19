package cl.surfreport.ingest;

import java.util.List;

public record Ww3PointForecast(double gridLat, double gridLon, List<Ww3ForecastPoint> points) {}

