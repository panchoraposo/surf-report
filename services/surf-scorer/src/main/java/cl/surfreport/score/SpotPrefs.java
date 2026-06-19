package cl.surfreport.score;

public record SpotPrefs(
        String id,
        String name,
        double lat,
        double lon,
        Integer preferredSwellDirDegMin,
        Integer preferredSwellDirDegMax,
        Integer preferredWindFromDegMin,
        Integer preferredWindFromDegMax,
        Double goodMinPowerKwPerM,
        Double epicMinPowerKwPerM
) {}

