package cl.surfreport.forecast.api;

import java.util.List;

public record WeekendForecastResponse(
        String spotId,
        String spotName,
        String timezone,
        List<WeekendDto> weekends
) {
    public record WeekendDto(
            String start,
            String end,
            TideDto tide,
            List<SpotForecastResponse.ForecastPointDto> points,
            List<RecommendationDto> recommendations
    ) {}

    public record TideDto(
            List<TidePointDto> series,
            List<TideEventDto> events,
            List<TideDayDto> days
    ) {}

    public record TidePointDto(
            String time,
            Double seaLevelHeightMsl
    ) {}

    public record TideEventDto(
            String type,
            String time,
            Double seaLevelHeightMsl
    ) {}

    public record TideDayDto(
            String date,
            List<TideEventDto> highs,
            List<TideEventDto> lows
    ) {}

    public record RecommendationDto(
            String title,
            String windowStart,
            String windowEnd,
            String message
    ) {}
}

