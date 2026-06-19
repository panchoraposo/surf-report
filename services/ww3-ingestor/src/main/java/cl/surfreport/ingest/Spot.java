package cl.surfreport.ingest;

public record Spot(
        String id,
        String name,
        double lat,
        double lon,
        Integer preferredSwellDirDegMin,
        Integer preferredSwellDirDegMax
) {}

