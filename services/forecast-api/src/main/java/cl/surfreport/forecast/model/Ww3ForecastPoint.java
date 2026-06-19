package cl.surfreport.forecast.model;

public record Ww3ForecastPoint(
        String validTime,
        Double Thgt,
        Double Tper,
        Double Tdir,
        Double shgt,
        Double sper,
        Double sdir,
        Double whgt,
        Double wper,
        Double wdir
) {}

