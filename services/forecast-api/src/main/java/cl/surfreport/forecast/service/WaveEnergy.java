package cl.surfreport.forecast.service;

public final class WaveEnergy {

    private WaveEnergy() {}

    // Deep-water wave power per meter of crest:
    // P = (ρ g^2 / 64π) * Hs^2 * Te  [W/m]
    // We approximate Te ~ Tp (or use supplied period directly).
    // Output in kW/m.
    private static final double RHO = 1025.0; // kg/m^3
    private static final double G = 9.81;     // m/s^2
    private static final double K = (RHO * G * G) / (64.0 * Math.PI); // W/(m^3*s)

    public static Double wavePowerKwPerM(Double hsMeters, Double periodSeconds) {
        if (hsMeters == null || periodSeconds == null) return null;
        if (!Double.isFinite(hsMeters) || !Double.isFinite(periodSeconds)) return null;
        if (hsMeters <= 0 || periodSeconds <= 0) return null;
        double wPerM = K * hsMeters * hsMeters * periodSeconds;
        return wPerM / 1000.0;
    }
}

