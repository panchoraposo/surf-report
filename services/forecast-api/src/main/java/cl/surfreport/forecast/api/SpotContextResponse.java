package cl.surfreport.forecast.api;

import java.util.List;

public record SpotContextResponse(
        String spotId,
        String timezone,
        TideDto tide,
        DaylightDto daylight
) {
    public record TideDto(
            List<TideEventDto> events,
            List<TideDayDto> days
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

    public record DaylightDto(
            List<DaylightDayDto> days
    ) {}

    public record DaylightDayDto(
            String date,
            String sunrise,
            String sunset
    ) {}
}

