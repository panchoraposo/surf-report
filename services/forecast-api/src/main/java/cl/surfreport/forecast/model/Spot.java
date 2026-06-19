package cl.surfreport.forecast.model;

public record Spot(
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
) {}

