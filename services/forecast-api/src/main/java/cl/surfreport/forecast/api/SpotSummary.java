package cl.surfreport.forecast.api;

public record SpotSummary(
        String id,
        String name,
        double lat,
        double lon,
        Integer preferredSwellDirDegMin,
        Integer preferredSwellDirDegMax,
        Integer preferredWindFromDegMin,
        Integer preferredWindFromDegMax,
        Double goodMinHeightM,
        Double epicMinHeightM,
        Double goodMinPeriodS,
        Double epicMinPeriodS,
        Double goodMinPowerKwPerM,
        Double epicMinPowerKwPerM,
        Double epicMaxWindKmh,
        Double epicMaxRainMmh,
        String preferredTide,
        String tideNotes,
        String windNotes
) {
    public record Status(String status) {}
}

